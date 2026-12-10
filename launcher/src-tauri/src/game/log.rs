//! The game's output as the launcher shows it: classified lines, with the session token removed.

use serde::Serialize;

/// Ordered from least to most severe, so `level >= LogLevel::Warn` filters.
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Serialize)]
#[serde(rename_all = "camelCase")]
pub enum LogLevel {
    Debug,
    Info,
    Warn,
    Error,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub enum LogStream {
    Stdout,
    Stderr,
    /// A line the launcher wrote itself.
    Launcher,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct LogLine {
    /// Position in this launch's output, from 0; lets the UI drop a line it already has.
    pub seq: u64,
    pub level: LogLevel,
    pub stream: LogStream,
    pub text: String,
}

/// The level in a `[HH:mm:ss] [thread/LEVEL] ...` line, which is the layout of the launcher's own
/// log4j configuration. `None` for continuation lines (stack traces, the mod list).
pub fn level_of_prefixed_line(text: &str) -> Option<LogLevel> {
    let rest = text.strip_prefix('[')?;
    let (time, rest) = rest.split_once("] [")?;
    let is_clock = time.len() == 8
        && time.bytes().enumerate().all(|(i, b)| {
            if i == 2 || i == 5 {
                b == b':'
            } else {
                b.is_ascii_digit()
            }
        });
    if !is_clock {
        return None;
    }
    let (thread_and_level, _) = rest.split_once(']')?;
    let level = thread_and_level.rsplit_once('/')?.1;
    match level {
        "TRACE" | "DEBUG" => Some(LogLevel::Debug),
        "INFO" => Some(LogLevel::Info),
        "WARN" => Some(LogLevel::Warn),
        "ERROR" | "FATAL" => Some(LogLevel::Error),
        _ => None,
    }
}

/// Classifies lines one at a time. A prefixed line sets the level; a line without a prefix belongs
/// to the one before it (a stack trace under an error is part of the error), except on stderr
/// before any prefixed line, where it is an error: that is where Java reports why it could not start.
#[derive(Debug, Default)]
pub struct Classifier {
    last: Option<LogLevel>,
}

impl Classifier {
    pub fn classify(&mut self, text: &str, stream: LogStream) -> LogLevel {
        if let Some(level) = level_of_prefixed_line(text) {
            self.last = Some(level);
            return level;
        }
        match (self.last, stream) {
            (Some(level), _) => level,
            (None, LogStream::Stderr) => LogLevel::Error,
            (None, _) => LogLevel::Info,
        }
    }
}

/// Removes exact secrets from text. The game already hides its own session id, but anything that
/// prints the launch arguments (a crash report, a wrapper) must not leak the access token.
#[derive(Debug, Clone)]
pub struct Redactor {
    secrets: Vec<String>,
}

pub const REDACTED: &str = "<redacted>";
/// Shorter values would also match ordinary words.
const MIN_SECRET_LEN: usize = 8;

impl Redactor {
    pub fn new(secrets: impl IntoIterator<Item = String>) -> Self {
        Self {
            secrets: secrets
                .into_iter()
                .filter(|secret| secret.len() >= MIN_SECRET_LEN)
                .collect(),
        }
    }

    pub fn redact(&self, text: &str) -> String {
        self.secrets.iter().fold(text.to_owned(), |text, secret| {
            text.replace(secret.as_str(), REDACTED)
        })
    }

    /// [`Self::redact`] for a file that need not be UTF-8 (a JVM crash report is in the system's code
    /// page). `None` when no secret is in it, so a clean file is never rewritten.
    pub fn redact_bytes(&self, bytes: &[u8]) -> Option<Vec<u8>> {
        let mut redacted: Option<Vec<u8>> = None;
        for secret in &self.secrets {
            let source = redacted.as_deref().unwrap_or(bytes);
            if let Some(next) = replace_all(source, secret.as_bytes(), REDACTED.as_bytes()) {
                redacted = Some(next);
            }
        }
        redacted
    }
}

/// `haystack` with every `needle` replaced, or `None` when there is none. `needle` is never empty:
/// secrets shorter than [`MIN_SECRET_LEN`] are dropped when the redactor is built.
fn replace_all(haystack: &[u8], needle: &[u8], with: &[u8]) -> Option<Vec<u8>> {
    let mut out = Vec::with_capacity(haystack.len());
    let mut found = false;
    let mut at = 0;
    while at < haystack.len() {
        if haystack[at..].starts_with(needle) {
            out.extend_from_slice(with);
            at += needle.len();
            found = true;
        } else {
            out.push(haystack[at]);
            at += 1;
        }
    }
    found.then_some(out)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reads_every_level_from_a_prefixed_line() {
        let cases = [
            (
                "[04:07:49] [Client thread/INFO] (Minecraft) hi",
                LogLevel::Info,
            ),
            ("[04:07:49] [main/WARN] (FabricLoader) hi", LogLevel::Warn),
            (
                "[04:07:49] [main/ERROR] (FabricLoader/Mixin) hi",
                LogLevel::Error,
            ),
            ("[04:07:49] [main/FATAL] (x) hi", LogLevel::Error),
            ("[04:07:49] [main/DEBUG] (x) hi", LogLevel::Debug),
            ("[04:07:49] [main/TRACE] (x) hi", LogLevel::Debug),
        ];
        for (line, level) in cases {
            assert_eq!(level_of_prefixed_line(line), Some(level), "{line}");
        }
    }

    #[test]
    fn a_thread_name_with_a_slash_still_gives_the_level() {
        let line = "[04:07:49] [Server/Worker-1/INFO] (x) hi";

        assert_eq!(level_of_prefixed_line(line), Some(LogLevel::Info));
    }

    #[test]
    fn lines_without_the_prefix_have_no_level_of_their_own() {
        for line in [
            "\t- fabricloader 0.20.1",
            "Exception in thread \"main\" java.lang.Error",
            "[not a clock] [x/INFO] hi",
            "[04:07:49] no thread",
            "",
        ] {
            assert_eq!(level_of_prefixed_line(line), None, "{line:?}");
        }
    }

    #[test]
    fn a_stack_trace_takes_the_level_of_the_error_above_it() {
        let mut classifier = Classifier::default();

        classifier.classify("[04:07:49] [main/ERROR] (x) boom", LogStream::Stdout);
        let level =
            classifier.classify("\tat net.minecraft.Foo.bar(Foo.java:1)", LogStream::Stdout);

        assert_eq!(level, LogLevel::Error);
    }

    #[test]
    fn plain_stderr_before_any_log_line_is_an_error() {
        let mut classifier = Classifier::default();

        assert_eq!(
            classifier.classify(
                "Error: Could not find or load main class X",
                LogStream::Stderr
            ),
            LogLevel::Error
        );
    }

    #[test]
    fn plain_stdout_before_any_log_line_is_info() {
        let mut classifier = Classifier::default();

        assert_eq!(
            classifier.classify("Setting user: X", LogStream::Stdout),
            LogLevel::Info
        );
    }

    #[test]
    fn removes_every_occurrence_of_a_secret() {
        let redactor = Redactor::new(["eyJhbGciOi.payload.sig".to_owned()]);

        let text = redactor
            .redact("--accessToken eyJhbGciOi.payload.sig and again eyJhbGciOi.payload.sig");

        assert_eq!(text, "--accessToken <redacted> and again <redacted>");
    }

    #[test]
    fn ignores_values_too_short_to_be_a_token() {
        let redactor = Redactor::new(["0".to_owned(), "abc".to_owned()]);

        assert_eq!(redactor.redact("0 abc 0abc"), "0 abc 0abc");
    }

    #[test]
    fn redacts_bytes_that_are_not_utf8_and_reports_none_when_clean() {
        let redactor = Redactor::new(["supersecretvalue".to_owned()]);

        assert_eq!(
            redactor.redact_bytes(b"a\xffsupersecretvalue b supersecretvalue"),
            Some(b"a\xff<redacted> b <redacted>".to_vec())
        );
        assert_eq!(redactor.redact_bytes(b"nothing\xff"), None);
    }

    #[test]
    fn leaves_text_without_the_secret_untouched() {
        let redactor = Redactor::new(["supersecretvalue".to_owned()]);

        assert_eq!(redactor.redact("nothing to hide"), "nothing to hide");
    }
}
