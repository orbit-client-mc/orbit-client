//! A whole launch, from settings and an account to a running process, in a made-up world: a fake
//! project build, fake Gradle and Loom caches and the `fake_java` example. Minecraft never starts.

mod game_support;

use std::fs;
use std::path::{Path, PathBuf};
use std::sync::Arc;
use std::sync::atomic::{AtomicBool, Ordering};
use std::time::Duration;

use game_support::{Recorder, fake_java, is_exited, is_running};
use launcher_lib::auth::{AuthError, MinecraftSession, Secret};
use launcher_lib::game::GameError;
use launcher_lib::game::instance::Instance;
use launcher_lib::game::java::JavaSearch;
use launcher_lib::game::jvm_args::{GcPreset, IssueCode, JvmSettings};
use launcher_lib::game::service::GameService;
use launcher_lib::game::sources::LocalLayout;
use launcher_lib::game::supervisor::{EventSink, GameStatus};

const TOKEN: &str = "eyJhbGciOiJIUzI1NiJ9.eyJ4Ijoie30.c2lnbmF0dXJl";
const UUID: &str = "148f1abc635241fa9c91f666c3b04082";
const WAIT: Duration = Duration::from_secs(30);

struct World {
    _root: tempfile::TempDir,
    project: PathBuf,
    instance: PathBuf,
    layout: LocalLayout,
}

fn write(path: &Path, bytes: &[u8]) -> PathBuf {
    fs::create_dir_all(path.parent().unwrap()).unwrap();
    fs::write(path, bytes).unwrap();
    path.to_owned()
}

fn cached(gradle: &Path, group: &str, artifact: &str, version: &str) -> PathBuf {
    let path = gradle
        .join("caches/modules-2/files-2.1")
        .join(group)
        .join(artifact)
        .join(version)
        .join("0123456789abcdef")
        .join(format!("{artifact}-{version}.jar"));
    write(&path, artifact.as_bytes())
}

fn world(with_jar: bool) -> World {
    let root = tempfile::tempdir().unwrap();
    let project = root.path().join("project");
    let gradle = root.path().join("gradle");

    let classpath = [
        cached(&gradle, "org.slf4j", "slf4j-api", "2.0.17"),
        cached(&gradle, "net.ornithemc.osl-gen2", "core", "0.12.0+mc14w27a"),
        cached(&gradle, "net.fabricmc", "fabric-loader", "0.20.1"),
    ];
    for module in ["asm", "asm-analysis", "asm-commons", "asm-tree", "asm-util"] {
        cached(&gradle, "org.ow2.asm", module, "9.10.1");
    }
    cached(
        &gradle,
        "net.fabricmc",
        "sponge-mixin",
        "0.17.5+mixin.0.8.7",
    );
    let list: Vec<String> = classpath
        .iter()
        .map(|p| p.to_string_lossy().into_owned())
        .collect();
    write(
        &project.join("mod/legacy/.gradle/loom-cache/remapClasspath.txt"),
        list.join(";").as_bytes(),
    );

    let loom = gradle.join("caches/fabric-loom");
    write(&loom.join("1.8.9/minecraft-client.jar"), b"vanilla");
    write(
        &loom.join("1.8.9/calamus-gen2-intermediary-v2.tiny"),
        b"tiny\t2\t0\tofficial\tintermediary",
    );
    write(&loom.join("assets/indexes/1.8.9-1.8.json"), b"{}");
    fs::create_dir_all(loom.join("assets/objects")).unwrap();
    if with_jar {
        write(
            &project.join("mod/legacy/build/libs/pvpclient-0.1.0+mc1.8.9.jar"),
            b"client build",
        );
    }
    World {
        instance: root.path().join("data/instances/default"),
        layout: LocalLayout {
            project_root: project.clone(),
            gradle_home: gradle,
        },
        project,
        _root: root,
    }
}

fn service(world: &World, recorder: &Arc<Recorder>) -> Arc<GameService> {
    let search = JavaSearch {
        explicit: Some(fake_java()),
        ..JavaSearch::default()
    };
    Arc::new(GameService::new(
        Arc::clone(recorder) as Arc<dyn EventSink>,
        Instance::new(world.instance.clone()),
        world.layout.clone(),
        search,
    ))
}

fn settings(extra_args: &str) -> JvmSettings {
    JvmSettings {
        memory_gb: 1,
        gc: GcPreset::Default,
        always_pre_touch: false,
        disable_explicit_gc: false,
        big_code_cache: false,
        extra_args: extra_args.to_owned(),
    }
}

/// Picks what the fake Java does. The extra arguments cannot say it (only real JVM options pass), so
/// the mode waits in the game folder, which is where the process starts.
fn fake_mode(world: &World, mode: &str) {
    write(&world.instance.join("fake-java.mode"), mode.as_bytes());
}

async fn session_ok() -> Result<MinecraftSession, AuthError> {
    Ok(MinecraftSession::new(
        "EnzoL_".to_owned(),
        UUID.to_owned(),
        Secret::new(TOKEN),
    ))
}

#[tokio::test]
async fn readiness_is_clean_when_everything_is_in_place() {
    let world = world(true);
    let recorder = Recorder::new();

    let readiness = service(&world, &recorder).readiness().await;

    assert_eq!(readiness.problems, []);
    assert_eq!(readiness.java.unwrap().major, 21);
    assert!(readiness.jar.is_some());
    assert!(!readiness.instance_dir.is_empty());
}

#[tokio::test]
async fn readiness_lists_every_problem_at_once() {
    let world = world(false);
    fs::remove_file(
        world
            .project
            .join("mod/legacy/.gradle/loom-cache/remapClasspath.txt"),
    )
    .unwrap();
    let recorder = Recorder::new();
    let no_java = Arc::new(GameService::new(
        Arc::clone(&recorder) as Arc<dyn EventSink>,
        Instance::new(world.instance.clone()),
        world.layout.clone(),
        JavaSearch::default(),
    ));

    let readiness = no_java.readiness().await;

    assert!(readiness.java.is_none() && readiness.jar.is_none());
    assert!(
        readiness
            .problems
            .contains(&GameError::JavaNotFound { major: 21 })
    );
    assert!(
        readiness
            .problems
            .iter()
            .any(|p| matches!(p, GameError::ProjectJarMissing { .. }))
    );
    assert!(
        readiness
            .problems
            .iter()
            .any(|p| matches!(p, GameError::ClasspathListMissing { .. }))
    );
}

#[tokio::test]
async fn launches_with_the_session_prepares_the_folder_and_never_leaks_the_token() {
    let world = world(true);
    let recorder = Recorder::new();
    let service = service(&world, &recorder);

    service.launch(settings(""), session_ok).await.unwrap();
    recorder.wait_for_status(WAIT, is_exited).await;

    let lines = service.logs();
    let args = lines
        .iter()
        .find(|line| line.text.contains("(fake) args:"))
        .expect("the fake echoed its arguments");
    for expected in [
        "--username EnzoL_",
        "--uuid 148f1abc635241fa9c91f666c3b04082",
        "--userType msa",
        "-cp ",
        "KnotClient",
    ] {
        assert!(
            args.text.contains(expected),
            "{expected} missing from {}",
            args.text
        );
    }
    assert!(args.text.contains("--accessToken <redacted>"));
    assert!(lines.iter().all(|line| !line.text.contains(TOKEN)));
    assert!(
        world
            .instance
            .join("mods/pvpclient-0.1.0+mc1.8.9.jar")
            .is_file()
    );
    assert!(
        world
            .instance
            .join("mods/core-0.12.0+mc14w27a.jar")
            .is_file()
    );
    assert!(world.instance.join(".pvpclient/log4j2.xml").is_file());
    assert!(
        world
            .instance
            .join(".pvpclient/intermediary/mappings/mappings.tiny")
            .is_file()
    );
}

#[tokio::test]
async fn gradle_flags_pasted_into_the_extra_arguments_are_refused_before_java_starts() {
    let world = world(true);
    let recorder = Recorder::new();
    let service = service(&world, &recorder);

    let error = service
        .launch(
            settings("-Pshaderpack=\"Mellow Shader v2.2.zip\" -Pgputimers"),
            session_ok,
        )
        .await
        .unwrap_err();

    assert_eq!(
        error,
        GameError::InvalidJvmArgs {
            arg: Some("-Pshaderpack=Mellow Shader v2.2.zip".to_owned()),
            code: IssueCode::GradleProperty
        }
    );
    assert_eq!(recorder.statuses(), [], "Java was never started");
}

#[tokio::test]
async fn a_rejected_argument_stops_before_anything_changes() {
    let world = world(true);
    let recorder = Recorder::new();
    let service = service(&world, &recorder);
    let asked = Arc::new(AtomicBool::new(false));
    let asked_in_closure = Arc::clone(&asked);

    let error = service
        .launch(settings("-Xss1M -javaagent:evil.jar"), move || {
            asked_in_closure.store(true, Ordering::SeqCst);
            session_ok()
        })
        .await
        .unwrap_err();

    assert_eq!(
        error,
        GameError::InvalidJvmArgs {
            arg: Some("-javaagent:evil.jar".to_owned()),
            code: IssueCode::Agent
        }
    );
    assert!(
        !asked.load(Ordering::SeqCst),
        "no session may be requested for a launch that cannot happen"
    );
    assert_eq!(recorder.statuses(), [], "not even a Starting event");
    assert!(!world.instance.exists(), "nothing was prepared");
}

#[tokio::test]
async fn missing_files_are_reported_before_a_session_is_requested() {
    let world = world(false);
    let recorder = Recorder::new();
    let service = service(&world, &recorder);
    let asked = Arc::new(AtomicBool::new(false));
    let asked_in_closure = Arc::clone(&asked);

    let error = service
        .launch(settings(""), move || {
            asked_in_closure.store(true, Ordering::SeqCst);
            session_ok()
        })
        .await
        .unwrap_err();

    assert!(
        matches!(error, GameError::ProjectJarMissing { .. }),
        "{error:?}"
    );
    assert!(!asked.load(Ordering::SeqCst));
    assert_eq!(
        recorder.statuses(),
        [GameStatus::Starting, GameStatus::Idle]
    );
}

#[tokio::test]
async fn a_session_failure_releases_the_status_and_says_why() {
    let world = world(true);
    let recorder = Recorder::new();
    let service = service(&world, &recorder);

    let error = service
        .launch(settings(""), || async { Err(AuthError::SignInRequired) })
        .await
        .unwrap_err();

    assert_eq!(
        error,
        GameError::Session {
            error: AuthError::SignInRequired
        }
    );
    assert_eq!(service.status(), GameStatus::Idle);
}

#[tokio::test]
async fn a_second_launch_is_refused_while_the_game_runs_and_stop_ends_it() {
    let world = world(true);
    let recorder = Recorder::new();
    let service = service(&world, &recorder);
    fake_mode(&world, "hang");

    service.launch(settings(""), session_ok).await.unwrap();
    recorder.wait_for_status(WAIT, is_running).await;
    let second = service.launch(settings(""), session_ok).await.unwrap_err();

    assert_eq!(second, GameError::AlreadyRunning);
    assert!(service.stop());
    let exited = recorder.wait_for_status(WAIT, is_exited).await;
    assert!(
        matches!(exited, GameStatus::Exited { crashed: false, .. }),
        "{exited:?}"
    );
}

#[tokio::test]
async fn a_crashing_game_is_reported_as_a_crash() {
    let world = world(true);
    let recorder = Recorder::new();
    let service = service(&world, &recorder);
    fake_mode(&world, "crash");

    service.launch(settings(""), session_ok).await.unwrap();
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
}
