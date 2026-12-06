//! Runs the game process and reports on it.
//!
//! stdout and stderr are drained on their own tasks: if either pipe filled up the game would freeze
//! on its next log line. Every line is classified and scrubbed of the session token before anything
//! sees it, the last lines are kept for a window opened later, and changes are pushed to the UI
//! through an [`EventSink`] (batched, so a burst of output is a handful of events, not thousands).

use std::collections::VecDeque;
use std::future::pending;
use std::io;
use std::path::PathBuf;
use std::pin::Pin;
use std::process::{ExitStatus, Stdio};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

use serde::Serialize;
use tokio::io::{AsyncBufReadExt, AsyncRead, BufReader};
use tokio::process::{Child, Command};
use tokio::sync::{mpsc, oneshot};
use tokio::time::{MissedTickBehavior, Sleep, interval, sleep};

use super::GameError;
use super::command::LaunchCommand;
use super::crash_log::{self, Scrubbed};
use super::java::JVM_ENV_OPTIONS;
use super::log::{Classifier, LogLine, LogStream, Redactor};
use super::mojang::install::InstallProgress;
use super::sandbox::{self, ContainedChild};

const MAX_LINE_CHARS: usize = 8192;
/// How long to keep reading after the process exits, in case something it started holds the pipes.
const PIPE_GRACE: Duration = Duration::from_secs(2);

#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(
    tag = "state",
    rename_all = "camelCase",
    rename_all_fields = "camelCase"
)]
pub enum GameStatus {
    Idle,
    /// Preparing the launch, or waiting for the client to come up. A new launch begins with this
    /// status, and with it the previous launch's lines are gone.
    Starting,
    Running {
        pid: u32,
        /// Seconds since the Unix epoch.
        started_at: u64,
    },
    Exited {
        code: Option<i32>,
        /// It ended on its own with an error. A game the player closed from the launcher is not one.
        crashed: bool,
        ran_seconds: u64,
    },
}

/// Where the supervisor reports to. The Tauri implementation emits events; tests record them.
pub trait EventSink: Send + Sync + 'static {
    fn status(&self, status: &GameStatus);
    fn logs(&self, lines: &[LogLine]);
    /// How far the download that precedes a launch has got.
    fn progress(&self, _progress: &InstallProgress) {}
}

#[derive(Debug, Clone)]
pub struct SupervisorConfig {
    pub flush_every: Duration,
    /// After this long alive, a client that never printed its start line still counts as running.
    pub running_fallback: Duration,
    pub log_capacity: usize,
    /// Variables the game must not inherit: each lets the environment inject JVM options.
    pub scrubbed_env: Vec<&'static str>,
}

impl Default for SupervisorConfig {
    fn default() -> Self {
        Self {
            flush_every: Duration::from_millis(100),
            running_fallback: Duration::from_secs(90),
            log_capacity: 5000,
            scrubbed_env: JVM_ENV_OPTIONS.to_vec(),
        }
    }
}

struct Inner {
    status: GameStatus,
    logs: VecDeque<LogLine>,
    next_seq: u64,
    stop: Option<oneshot::Sender<()>>,
}

struct Shared {
    inner: Mutex<Inner>,
    sink: Arc<dyn EventSink>,
    config: SupervisorConfig,
}

impl Shared {
    fn lock(&self) -> MutexGuard<'_, Inner> {
        // A panic while holding the lock leaves plain data behind; carrying on beats freezing the UI.
        self.inner.lock().unwrap_or_else(PoisonError::into_inner)
    }

    fn set_status(&self, status: GameStatus) {
        self.lock().status = status.clone();
        self.sink.status(&status);
    }

    fn record(&self, level: super::log::LogLevel, stream: LogStream, text: String) -> LogLine {
        let mut inner = self.lock();
        let line = LogLine {
            seq: inner.next_seq,
            level,
            stream,
            text,
        };
        inner.next_seq += 1;
        if inner.logs.len() == self.config.log_capacity {
            inner.logs.pop_front();
        }
        inner.logs.push_back(line.clone());
        line
    }

    fn mark_running(&self, pid: u32) {
        let started_at = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map_or(0, |elapsed| elapsed.as_secs());
        let changed = {
            let mut inner = self.lock();
            let starting = inner.status == GameStatus::Starting;
            if starting {
                inner.status = GameStatus::Running { pid, started_at };
            }
            starting
        };
        if changed {
            self.sink.status(&GameStatus::Running { pid, started_at });
        }
    }
}

#[derive(Clone)]
pub struct Supervisor {
    shared: Arc<Shared>,
}

/// The right to launch, taken with [`Supervisor::begin`]. Dropping it without launching puts the
/// status back to idle, so an error halfway through preparing never leaves the UI on "starting".
pub struct Reservation {
    shared: Arc<Shared>,
    armed: bool,
}

impl Drop for Reservation {
    fn drop(&mut self) {
        if self.armed {
            self.shared.set_status(GameStatus::Idle);
        }
    }
}

impl Supervisor {
    pub fn new(sink: Arc<dyn EventSink>) -> Self {
        Self::with_config(sink, SupervisorConfig::default())
    }

    pub fn with_config(sink: Arc<dyn EventSink>, config: SupervisorConfig) -> Self {
        Self {
            shared: Arc::new(Shared {
                inner: Mutex::new(Inner {
                    status: GameStatus::Idle,
                    logs: VecDeque::new(),
                    next_seq: 0,
                    stop: None,
                }),
                sink,
                config,
            }),
        }
    }

    pub fn status(&self) -> GameStatus {
        self.shared.lock().status.clone()
    }

    pub fn logs(&self) -> Vec<LogLine> {
        self.shared.lock().logs.iter().cloned().collect()
    }

    /// Moves to `Starting` and clears the last launch's lines. Fails while a game is starting or
    /// running, so a double click cannot start two.
    pub fn begin(&self) -> Result<Reservation, GameError> {
        {
            let mut inner = self.shared.lock();
            if matches!(
                inner.status,
                GameStatus::Starting | GameStatus::Running { .. }
            ) {
                return Err(GameError::AlreadyRunning);
            }
            inner.status = GameStatus::Starting;
            inner.logs.clear();
            inner.next_seq = 0;
            inner.stop = None;
        }
        self.shared.sink.status(&GameStatus::Starting);
        Ok(Reservation {
            shared: Arc::clone(&self.shared),
            armed: true,
        })
    }

    /// Passes on the download that happens while the status is `Starting`.
    pub fn progress(&self, progress: &InstallProgress) {
        self.shared.sink.progress(progress);
    }

    /// A line of the launcher's own in the log the player sees, such as a warning while preparing.
    pub fn note(&self, level: super::log::LogLevel, text: String) {
        let line = self.shared.record(level, LogStream::Launcher, text);
        self.shared.sink.logs(&[line]);
    }

    /// Starts the process and returns; the rest happens on a background task.
    pub fn launch(
        &self,
        reservation: Reservation,
        command: LaunchCommand,
    ) -> Result<(), GameError> {
        self.launch_holding(reservation, command, ())
    }

    /// [`Self::launch`], keeping `held` until this game is up or gone. It belongs to this process
    /// alone, so a following launch never finds it still taken.
    pub fn launch_holding(
        &self,
        mut reservation: Reservation,
        command: LaunchCommand,
        held: impl Send + 'static,
    ) -> Result<(), GameError> {
        let child = match &command.container {
            Some(container) => sandbox::spawn(
                container,
                &command.program,
                &command.args,
                &command.working_dir,
                &self.shared.config.scrubbed_env,
            )
            .map(GameChild::Contained)
            .map_err(|error| GameError::Isolation {
                step: "start".to_owned(),
                message: error.to_string(),
            })?,
            None => self.spawn_plain(&command).map(GameChild::Plain)?,
        };

        reservation.armed = false;
        let (stop, stopped) = oneshot::channel();
        self.shared.lock().stop = Some(stop);
        let redactor = Redactor::new(command.secrets);
        tokio::spawn(drive(
            Arc::clone(&self.shared),
            child,
            stopped,
            redactor,
            command.working_dir,
            command.started_marker,
            held,
        ));
        Ok(())
    }

    fn spawn_plain(&self, command: &LaunchCommand) -> Result<Child, GameError> {
        let mut process = Command::new(&command.program);
        process
            .args(&command.args)
            .current_dir(&command.working_dir)
            .stdin(Stdio::null())
            .stdout(Stdio::piped())
            .stderr(Stdio::piped())
            .kill_on_drop(false);
        for name in &self.shared.config.scrubbed_env {
            process.env_remove(name);
        }
        hide_console(&mut process);
        process.spawn().map_err(|error| GameError::Spawn {
            message: error.to_string(),
        })
    }

    /// Kills the game. Returns whether there was one to stop.
    pub fn stop(&self) -> bool {
        let stop = self.shared.lock().stop.take();
        // The receiver is gone only when the process already ended, which is also "stopped".
        stop.is_some_and(|stop| stop.send(()).is_ok())
    }
}

/// The game's process, started as usual or inside its AppContainer.
enum GameChild {
    Plain(Child),
    Contained(ContainedChild),
}

type Output = Box<dyn AsyncRead + Unpin + Send>;

impl GameChild {
    fn id(&self) -> u32 {
        match self {
            Self::Plain(child) => child.id().unwrap_or(0),
            Self::Contained(child) => child.id(),
        }
    }

    fn take_output(&mut self) -> (Option<Output>, Option<Output>) {
        fn boxed(reader: impl AsyncRead + Unpin + Send + 'static) -> Output {
            Box::new(reader)
        }
        match self {
            Self::Plain(child) => (
                child.stdout.take().map(boxed),
                child.stderr.take().map(boxed),
            ),
            Self::Contained(child) => (
                child.take_stdout().map(boxed),
                child.take_stderr().map(boxed),
            ),
        }
    }

    /// Cancel safe, as `select!` needs: both kinds keep waiting for the same exit.
    async fn wait(&mut self) -> io::Result<ExitStatus> {
        match self {
            Self::Plain(child) => child.wait().await,
            Self::Contained(child) => child.wait().await,
        }
    }

    fn start_kill(&mut self) -> io::Result<()> {
        match self {
            Self::Plain(child) => child.start_kill(),
            Self::Contained(child) => child.start_kill(),
        }
    }
}

#[cfg(windows)]
fn hide_console(command: &mut Command) {
    const CREATE_NO_WINDOW: u32 = 0x0800_0000;
    command.creation_flags(CREATE_NO_WINDOW);
}

#[cfg(not(windows))]
fn hide_console(_command: &mut Command) {}

/// Reads lines until the pipe closes. A broken pipe ends the stream like EOF does: either way there
/// is nothing more to read.
async fn pump(
    reader: impl AsyncRead + Unpin,
    stream: LogStream,
    lines: mpsc::UnboundedSender<(LogStream, String)>,
) {
    let mut reader = BufReader::new(reader);
    let mut buffer = Vec::new();
    loop {
        buffer.clear();
        match reader.read_until(b'\n', &mut buffer).await {
            Ok(0) | Err(_) => break,
            Ok(_) => {
                let text = String::from_utf8_lossy(&buffer);
                let text = text.trim_end_matches(['\n', '\r']).to_owned();
                if lines.send((stream, text)).is_err() {
                    break;
                }
            }
        }
    }
}

fn truncated(text: String) -> String {
    match text.char_indices().nth(MAX_LINE_CHARS) {
        Some((end, _)) => format!("{}…", &text[..end]),
        None => text,
    }
}

/// Takes the session token out of the JVM's crash report, if it left one, before the player can
/// open it or send it to someone. Says so in the game log when the report could not be kept.
async fn scrub_crash_report(shared: &Shared, dir: PathBuf, pid: u32, redactor: Redactor) {
    let outcome = tokio::task::spawn_blocking(move || crash_log::scrub(&dir, pid, &redactor)).await;
    let note = match outcome {
        Ok(Ok(Scrubbed::Nothing | Scrubbed::Redacted)) => return,
        Ok(Ok(Scrubbed::Deleted)) => (
            super::log::LogLevel::Warn,
            "the JVM crash report was deleted: it held the session token and could not be cleaned"
                .to_owned(),
        ),
        Ok(Err(error)) => (
            super::log::LogLevel::Error,
            format!("could not remove the session token from the JVM crash report: {error}"),
        ),
        Err(error) => (
            super::log::LogLevel::Error,
            format!("could not check the JVM crash report for the session token: {error}"),
        ),
    };
    let line = shared.record(note.0, LogStream::Launcher, note.1);
    shared.sink.logs(&[line]);
}

async fn drive(
    shared: Arc<Shared>,
    mut child: GameChild,
    stop: oneshot::Receiver<()>,
    redactor: Redactor,
    working_dir: PathBuf,
    started_marker: &'static str,
    held: impl Send + 'static,
) {
    // Let go of before the status says the game is up or over.
    let mut held = Some(held);
    let started = Instant::now();
    let pid = child.id();
    let (sender, mut lines) = mpsc::unbounded_channel();
    let (stdout, stderr) = child.take_output();
    if let Some(stdout) = stdout {
        tokio::spawn(pump(stdout, LogStream::Stdout, sender.clone()));
    }
    if let Some(stderr) = stderr {
        tokio::spawn(pump(stderr, LogStream::Stderr, sender.clone()));
    }
    drop(sender);

    let mut classifier = Classifier::default();
    let mut batch: Vec<LogLine> = Vec::new();
    let mut ticker = interval(shared.config.flush_every);
    ticker.set_missed_tick_behavior(MissedTickBehavior::Delay);
    let fallback = sleep(shared.config.running_fallback);
    tokio::pin!(fallback);
    let mut fallback_pending = true;
    let mut stop = stop;
    let mut stop_pending = true;
    let mut stopped_by_player = false;
    let mut exit: Option<io::Result<ExitStatus>> = None;
    let mut grace: Option<Pin<Box<Sleep>>> = None;

    loop {
        tokio::select! {
            received = lines.recv() => {
                let Some((stream, raw)) = received else { break };
                let text = truncated(redactor.redact(&raw));
                if text.contains(started_marker) {
                    held = None;
                    shared.mark_running(pid);
                }
                let level = classifier.classify(&text, stream);
                batch.push(shared.record(level, stream, text));
            }
            _ = ticker.tick() => {
                if !batch.is_empty() {
                    shared.sink.logs(&batch);
                    batch.clear();
                }
            }
            () = &mut fallback, if fallback_pending => {
                fallback_pending = false;
                held = None;
                shared.mark_running(pid);
            }
            asked = &mut stop, if stop_pending => {
                stop_pending = false;
                if asked.is_ok() {
                    stopped_by_player = true;
                    // The process may have just ended on its own; then there is nothing to kill.
                    if let Err(error) = child.start_kill() {
                        let text = format!("could not stop the game: {error}");
                        batch.push(shared.record(super::log::LogLevel::Error, LogStream::Launcher, text));
                    }
                }
            }
            result = child.wait(), if exit.is_none() => {
                exit = Some(result);
                grace = Some(Box::pin(sleep(PIPE_GRACE)));
            }
            () = async {
                match grace.as_mut() {
                    Some(grace) => grace.await,
                    None => pending().await,
                }
            }, if grace.is_some() => break,
        }
    }

    if !batch.is_empty() {
        shared.sink.logs(&batch);
    }
    let result = match exit {
        Some(result) => result,
        None => child.wait().await,
    };
    scrub_crash_report(&shared, working_dir, pid, redactor).await;
    let (code, success) = match &result {
        Ok(status) => (status.code(), status.success()),
        Err(_) => (None, false),
    };
    let status = GameStatus::Exited {
        code,
        crashed: !stopped_by_player && !success,
        ran_seconds: started.elapsed().as_secs(),
    };
    shared.lock().stop = None;
    drop(held);
    shared.set_status(status);
}
