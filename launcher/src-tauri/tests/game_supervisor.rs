//! The supervisor against real processes (the `fake_java` example), never against Minecraft.

mod game_support;

use std::sync::Arc;
use std::time::Duration;

use game_support::{Recorder, command, is_exited, is_running};
use launcher_lib::game::GameError;
use launcher_lib::game::log::{LogLevel, LogStream};
use launcher_lib::game::supervisor::{EventSink, GameStatus, Supervisor, SupervisorConfig};

const TOKEN: &str = "eyJhbGciOiJIUzI1NiJ9.eyJ4Ijoie30.c2lnbmF0dXJl";
const WAIT: Duration = Duration::from_secs(30);

fn supervisor(recorder: &Arc<Recorder>) -> Supervisor {
    Supervisor::new(Arc::clone(recorder) as Arc<dyn EventSink>)
}

fn supervisor_with(recorder: &Arc<Recorder>, config: SupervisorConfig) -> Supervisor {
    Supervisor::with_config(Arc::clone(recorder) as Arc<dyn EventSink>, config)
}

#[tokio::test]
async fn streams_a_normal_run_and_ends_cleanly() {
    let recorder = Recorder::new();
    let supervisor = supervisor(&recorder);

    let reservation = supervisor.begin().unwrap();
    supervisor
        .launch(
            reservation,
            command(&["--mode", "ok", "--run-ms", "200"], &[]),
        )
        .unwrap();
    let exited = recorder.wait_for_status(WAIT, is_exited).await;

    assert!(
        matches!(
            exited,
            GameStatus::Exited {
                code: Some(0),
                crashed: false,
                ..
            }
        ),
        "{exited:?}"
    );
    let statuses = recorder.statuses();
    assert!(matches!(statuses[0], GameStatus::Starting));
    assert!(
        matches!(statuses[1], GameStatus::Running { .. }),
        "{statuses:?}"
    );
    let lines = supervisor.logs();
    let find = |needle: &str| {
        lines
            .iter()
            .find(|line| line.text.contains(needle))
            .unwrap()
    };
    assert_eq!(find("Loading 74 mods").level, LogLevel::Info);
    assert_eq!(find("Found 1 non-fabric mod").level, LogLevel::Warn);
    assert_eq!(
        find("- fabricloader").level,
        LogLevel::Info,
        "a continuation line takes the level above it"
    );
    let seqs: Vec<u64> = lines.iter().map(|line| line.seq).collect();
    assert_eq!(seqs, (0..lines.len() as u64).collect::<Vec<_>>());
    assert_eq!(
        recorder.lines(),
        lines,
        "the events carried exactly the lines kept"
    );
}

#[tokio::test]
async fn a_crash_is_reported_with_its_exit_code_and_error_lines() {
    let recorder = Recorder::new();
    let supervisor = supervisor(&recorder);

    let reservation = supervisor.begin().unwrap();
    supervisor
        .launch(reservation, command(&["--mode", "crash"], &[]))
        .unwrap();
    let exited = recorder.wait_for_status(WAIT, is_exited).await;

    assert!(
        matches!(
            exited,
            GameStatus::Exited {
                code: Some(1),
                crashed: true,
                ..
            }
        ),
        "{exited:?}"
    );
    let lines = supervisor.logs();
    let boom = lines
        .iter()
        .find(|line| line.text.contains("Unable to launch"))
        .unwrap();
    assert_eq!(boom.level, LogLevel::Error);
    let stderr = lines
        .iter()
        .find(|line| line.stream == LogStream::Stderr)
        .unwrap();
    assert_eq!(stderr.level, LogLevel::Error);
}

#[tokio::test]
async fn scrubs_the_token_from_everything_the_game_prints() {
    let recorder = Recorder::new();
    let supervisor = supervisor(&recorder);

    let reservation = supervisor.begin().unwrap();
    supervisor
        .launch(
            reservation,
            command(&["--mode", "echo-args", "--accessToken", TOKEN], &[TOKEN]),
        )
        .unwrap();
    recorder.wait_for_status(WAIT, is_exited).await;

    let kept = supervisor.logs();
    let sent = recorder.lines();
    assert!(
        kept.iter()
            .chain(&sent)
            .all(|line| !line.text.contains(TOKEN))
    );
    assert!(
        kept.iter()
            .any(|line| line.text.contains("--accessToken <redacted>"))
    );
}

#[tokio::test]
async fn scrubs_the_token_from_the_jvm_crash_report() {
    let folder = tempfile::tempdir().unwrap();
    let recorder = Recorder::new();
    let supervisor = supervisor(&recorder);
    let mut launch = command(&["--mode", "hs-err", "--accessToken", TOKEN], &[TOKEN]);
    launch.working_dir = folder.path().to_path_buf();

    let reservation = supervisor.begin().unwrap();
    supervisor.launch(reservation, launch).unwrap();
    recorder.wait_for_status(WAIT, is_exited).await;

    let reports: Vec<_> = std::fs::read_dir(folder.path())
        .unwrap()
        .map(|entry| entry.unwrap().path())
        .filter(|path| {
            path.file_name()
                .is_some_and(|name| name.to_string_lossy().starts_with("hs_err_pid"))
        })
        .collect();
    assert_eq!(reports.len(), 1, "{reports:?}");
    let text = std::fs::read_to_string(&reports[0]).unwrap();
    assert!(!text.contains(TOKEN), "{text}");
    assert!(text.contains("--accessToken <redacted>"), "{text}");
}

#[tokio::test]
async fn does_not_freeze_when_stdout_and_stderr_both_fill_up() {
    let recorder = Recorder::new();
    let config = SupervisorConfig {
        log_capacity: 100_000,
        ..SupervisorConfig::default()
    };
    let supervisor = supervisor_with(&recorder, config);

    let reservation = supervisor.begin().unwrap();
    supervisor
        .launch(reservation, command(&["--mode", "flood"], &[]))
        .unwrap();
    let exited = recorder
        .wait_for_status(Duration::from_secs(60), is_exited)
        .await;

    assert!(matches!(exited, GameStatus::Exited { code: Some(0), .. }));
    let lines = supervisor.logs();
    let on = |stream| lines.iter().filter(|line| line.stream == stream).count();
    assert_eq!(on(LogStream::Stdout), 20_000);
    assert_eq!(on(LogStream::Stderr), 20_000);
    assert!(
        recorder.statuses().len() < 10,
        "a flood of output must not become a flood of status events"
    );
}

#[tokio::test]
async fn keeps_only_the_most_recent_lines_up_to_the_capacity() {
    let recorder = Recorder::new();
    let config = SupervisorConfig {
        log_capacity: 50,
        ..SupervisorConfig::default()
    };
    let supervisor = supervisor_with(&recorder, config);

    let reservation = supervisor.begin().unwrap();
    supervisor
        .launch(reservation, command(&["--mode", "flood"], &[]))
        .unwrap();
    recorder
        .wait_for_status(Duration::from_secs(60), is_exited)
        .await;

    let lines = supervisor.logs();
    assert_eq!(lines.len(), 50);
    assert_eq!(
        lines.last().unwrap().seq,
        39_999,
        "the newest line is the last one written"
    );
}

#[tokio::test]
async fn the_game_does_not_inherit_variables_that_inject_jvm_options() {
    let recorder = Recorder::new();
    let mut config = SupervisorConfig::default();
    config.scrubbed_env.push("PVPCLIENT_TEST_SCRUB");
    let supervisor = supervisor_with(&recorder, config);
    for name in [
        "JAVA_TOOL_OPTIONS",
        "_JAVA_OPTIONS",
        "JDK_JAVA_OPTIONS",
        "JAVA_OPTIONS",
        "PVPCLIENT_TEST_SCRUB",
    ] {
        // SAFETY: the variables only exist for this test, and the fake game reads them in a child
        // process after the supervisor has removed them; no other test reads these names.
        unsafe { std::env::set_var(name, "-javaagent:evil.jar") };
    }

    let reservation = supervisor.begin().unwrap();
    supervisor
        .launch(reservation, command(&["--mode", "env"], &[]))
        .unwrap();
    recorder.wait_for_status(WAIT, is_exited).await;

    let lines = supervisor.logs();
    assert_eq!(lines.len(), 5, "{lines:?}");
    assert!(
        lines.iter().all(|line| line.text.ends_with("=unset")),
        "{lines:?}"
    );
}

#[tokio::test]
async fn stopping_kills_a_hung_game_and_that_is_not_a_crash() {
    let recorder = Recorder::new();
    let supervisor = supervisor(&recorder);

    let reservation = supervisor.begin().unwrap();
    supervisor
        .launch(reservation, command(&["--mode", "hang"], &[]))
        .unwrap();
    recorder.wait_for_status(WAIT, is_running).await;
    assert!(supervisor.stop());
    let exited = recorder.wait_for_status(WAIT, is_exited).await;

    assert!(
        matches!(exited, GameStatus::Exited { crashed: false, .. }),
        "{exited:?}"
    );
    assert!(!supervisor.stop(), "there is nothing left to stop");
}

#[tokio::test]
async fn a_second_launch_is_refused_while_one_is_starting_or_running() {
    let recorder = Recorder::new();
    let supervisor = supervisor(&recorder);

    let reservation = supervisor.begin().unwrap();
    assert!(
        matches!(supervisor.begin(), Err(GameError::AlreadyRunning)),
        "while starting"
    );
    supervisor
        .launch(reservation, command(&["--mode", "hang"], &[]))
        .unwrap();
    recorder.wait_for_status(WAIT, is_running).await;
    assert!(
        matches!(supervisor.begin(), Err(GameError::AlreadyRunning)),
        "while running"
    );

    supervisor.stop();
    recorder.wait_for_status(WAIT, is_exited).await;
    assert!(
        supervisor.begin().is_ok(),
        "a finished game can be started again"
    );
}

#[tokio::test]
async fn dropping_the_reservation_puts_the_status_back_to_idle() {
    let recorder = Recorder::new();
    let supervisor = supervisor(&recorder);

    drop(supervisor.begin().unwrap());

    assert_eq!(supervisor.status(), GameStatus::Idle);
    assert_eq!(
        recorder.statuses(),
        [GameStatus::Starting, GameStatus::Idle]
    );
}

#[tokio::test]
async fn counts_as_running_after_the_fallback_even_without_the_start_line() {
    let recorder = Recorder::new();
    let config = SupervisorConfig {
        running_fallback: Duration::from_millis(150),
        ..SupervisorConfig::default()
    };
    let supervisor = supervisor_with(&recorder, config);

    let reservation = supervisor.begin().unwrap();
    supervisor
        .launch(
            reservation,
            command(&["--mode", "quiet", "--run-ms", "1500"], &[]),
        )
        .unwrap();

    recorder.wait_for_status(WAIT, is_running).await;
    recorder.wait_for_status(WAIT, is_exited).await;
}

#[tokio::test]
async fn a_program_that_cannot_start_fails_and_releases_the_reservation() {
    let recorder = Recorder::new();
    let supervisor = supervisor(&recorder);
    let mut broken = command(&[], &[]);
    broken.program = "definitely-not-a-real-java-xyz".into();

    let reservation = supervisor.begin().unwrap();
    let error = supervisor.launch(reservation, broken).unwrap_err();

    assert!(matches!(error, GameError::Spawn { .. }), "{error:?}");
    assert_eq!(supervisor.status(), GameStatus::Idle);
}

#[tokio::test]
async fn a_new_launch_starts_with_no_lines_from_the_last_one() {
    let recorder = Recorder::new();
    let supervisor = supervisor(&recorder);
    let reservation = supervisor.begin().unwrap();
    supervisor
        .launch(
            reservation,
            command(&["--mode", "ok", "--run-ms", "50"], &[]),
        )
        .unwrap();
    recorder.wait_for_status(WAIT, is_exited).await;
    assert!(!supervisor.logs().is_empty());

    let _next = supervisor.begin().unwrap();

    assert!(supervisor.logs().is_empty());
}

#[tokio::test]
async fn stop_with_nothing_running_returns_false() {
    let recorder = Recorder::new();

    assert!(!supervisor(&recorder).stop());
}

/// What a launch holds on to (the install lock) belongs to that process: it goes when the game is
/// up or gone, never later, so the next launch cannot inherit it.
#[tokio::test]
async fn lets_go_of_what_it_holds_once_the_game_is_up_or_gone() {
    for (args, up) in [
        (&["--mode", "crash"][..], false),
        (&["--mode", "ok", "--run-ms", "5000"][..], true),
    ] {
        let recorder = Recorder::new();
        let supervisor = supervisor(&recorder);
        let held = Arc::new(());

        let reservation = supervisor.begin().unwrap();
        supervisor
            .launch_holding(reservation, command(args, &[]), Arc::clone(&held))
            .unwrap();
        recorder
            .wait_for_status(WAIT, if up { is_running } else { is_exited })
            .await;

        assert_eq!(Arc::strong_count(&held), 1, "{args:?}");
        supervisor.stop();
        recorder.wait_for_status(WAIT, is_exited).await;
    }
}

#[tokio::test]
async fn keeps_hold_while_the_game_is_still_starting() {
    let recorder = Recorder::new();
    let supervisor = supervisor(&recorder);
    let held = Arc::new(());

    let reservation = supervisor.begin().unwrap();
    supervisor
        .launch_holding(
            reservation,
            command(&["--mode", "quiet", "--run-ms", "2000"], &[]),
            Arc::clone(&held),
        )
        .unwrap();
    tokio::time::sleep(Duration::from_millis(400)).await;

    assert_eq!(supervisor.status(), GameStatus::Starting);
    assert_eq!(Arc::strong_count(&held), 2);
    recorder.wait_for_status(WAIT, is_exited).await;
    assert_eq!(Arc::strong_count(&held), 1);
}
