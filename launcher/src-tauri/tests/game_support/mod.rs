//! Helpers for the launch tests: the fake `java` and a recorder for the supervisor's events.
#![allow(dead_code)]

use std::path::PathBuf;
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

use launcher_lib::game::command::LaunchCommand;
use launcher_lib::game::log::LogLine;
use launcher_lib::game::supervisor::{EventSink, GameStatus};

/// `target/<profile>/examples/fake_java`, which `cargo test` builds with the other examples.
pub fn fake_java() -> PathBuf {
    let exe = std::env::current_exe().expect("the test executable has a path");
    let profile_dir = exe
        .parent()
        .and_then(|deps| deps.parent())
        .expect("the test executable lives in target/<profile>/deps");
    let path = profile_dir
        .join("examples")
        .join(format!("fake_java{}", std::env::consts::EXE_SUFFIX));
    assert!(
        path.is_file(),
        "{} is missing: run plain `cargo test` (it builds examples) or `cargo build --example fake_java`",
        path.display()
    );
    path
}

pub fn command(args: &[&str], secrets: &[&str]) -> LaunchCommand {
    LaunchCommand {
        program: fake_java(),
        args: args.iter().map(|arg| (*arg).to_owned()).collect(),
        working_dir: std::env::temp_dir(),
        secrets: secrets.iter().map(|secret| (*secret).to_owned()).collect(),
        started_marker: launcher_lib::game::command::CLIENT_STARTED_MARKER,
        container: None,
    }
}

#[derive(Default)]
pub struct Recorder {
    statuses: Mutex<Vec<GameStatus>>,
    lines: Mutex<Vec<LogLine>>,
}

impl Recorder {
    pub fn new() -> Arc<Self> {
        Arc::new(Self::default())
    }

    pub fn statuses(&self) -> Vec<GameStatus> {
        self.statuses.lock().unwrap().clone()
    }

    pub fn lines(&self) -> Vec<LogLine> {
        self.lines.lock().unwrap().clone()
    }

    /// Waits until a recorded status satisfies `wanted`, or fails the test after `timeout`.
    pub async fn wait_for_status(
        &self,
        timeout: Duration,
        wanted: impl Fn(&GameStatus) -> bool,
    ) -> GameStatus {
        let deadline = Instant::now() + timeout;
        loop {
            if let Some(found) = self.statuses().into_iter().find(|status| wanted(status)) {
                return found;
            }
            assert!(
                Instant::now() < deadline,
                "timed out waiting for a status; saw {:?}",
                self.statuses()
            );
            tokio::time::sleep(Duration::from_millis(20)).await;
        }
    }
}

impl EventSink for Recorder {
    fn status(&self, status: &GameStatus) {
        self.statuses.lock().unwrap().push(status.clone());
    }

    fn logs(&self, lines: &[LogLine]) {
        self.lines.lock().unwrap().extend_from_slice(lines);
    }
}

pub fn is_exited(status: &GameStatus) -> bool {
    matches!(status, GameStatus::Exited { .. })
}

pub fn is_running(status: &GameStatus) -> bool {
    matches!(status, GameStatus::Running { .. })
}
