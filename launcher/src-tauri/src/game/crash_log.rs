//! The JVM's fatal-error report, `hs_err_pid<pid>.log`, written in the game's folder when the JVM
//! itself dies. Its "VM Arguments" section repeats the command line, which holds `--accessToken`, and
//! the game's own log4j never sees that file, so the launcher takes the token out once the game is gone.

use std::io;
use std::path::Path;

use crate::atomic_file;

use super::log::Redactor;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Scrubbed {
    /// There was no report, or it held no secret.
    Nothing,
    /// The report is still there, with the secret replaced.
    Redacted,
    /// The secret could not be replaced, so the whole report was deleted.
    Deleted,
}

fn report_name(pid: u32) -> String {
    format!("hs_err_pid{pid}.log")
}

/// Removes the secrets from the crash report the process `pid` left in `dir`. Call it once that
/// process has ended, so the report is complete. An error means the secret may still be on disk.
pub fn scrub(dir: &Path, pid: u32, redactor: &Redactor) -> io::Result<Scrubbed> {
    let path = dir.join(report_name(pid));
    let bytes = match std::fs::read(&path) {
        Ok(bytes) => bytes,
        Err(error) if error.kind() == io::ErrorKind::NotFound => return Ok(Scrubbed::Nothing),
        Err(error) => return Err(error),
    };
    let Some(clean) = redactor.redact_bytes(&bytes) else {
        return Ok(Scrubbed::Nothing);
    };
    match atomic_file::replace(&path, &clean) {
        Ok(()) => Ok(Scrubbed::Redacted),
        // A report that cannot be rewritten is better gone than left with the token in it.
        Err(_) => std::fs::remove_file(&path).map(|()| Scrubbed::Deleted),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const TOKEN: &str = "eyJhbGciOiJIUzI1NiJ9.eyJ4Ijoie30.c2lnbmF0dXJl";

    fn redactor() -> Redactor {
        Redactor::new([TOKEN.to_owned()])
    }

    #[test]
    fn replaces_the_token_in_the_report_of_that_process() {
        let dir = tempfile::tempdir().unwrap();
        let path = dir.path().join("hs_err_pid42.log");
        std::fs::write(
            &path,
            format!("java_command: x --accessToken {TOKEN} --uuid 1\n"),
        )
        .unwrap();

        let outcome = scrub(dir.path(), 42, &redactor()).unwrap();

        assert_eq!(outcome, Scrubbed::Redacted);
        assert_eq!(
            std::fs::read_to_string(&path).unwrap(),
            "java_command: x --accessToken <redacted> --uuid 1\n"
        );
    }

    #[test]
    fn leaves_other_processes_reports_alone() {
        let dir = tempfile::tempdir().unwrap();
        let other = dir.path().join("hs_err_pid7.log");
        std::fs::write(&other, TOKEN).unwrap();

        let outcome = scrub(dir.path(), 42, &redactor()).unwrap();

        assert_eq!(outcome, Scrubbed::Nothing);
        assert_eq!(std::fs::read_to_string(&other).unwrap(), TOKEN);
    }

    #[test]
    fn a_report_without_the_token_is_not_rewritten() {
        let dir = tempfile::tempdir().unwrap();
        let path = dir.path().join("hs_err_pid42.log");
        std::fs::write(&path, b"no secret here \xff\xfe").unwrap();

        let outcome = scrub(dir.path(), 42, &redactor()).unwrap();

        assert_eq!(outcome, Scrubbed::Nothing);
        assert_eq!(std::fs::read(&path).unwrap(), b"no secret here \xff\xfe");
    }

    #[test]
    fn keeps_the_rest_of_a_report_that_is_not_utf8() {
        let dir = tempfile::tempdir().unwrap();
        let path = dir.path().join("hs_err_pid42.log");
        let mut report = b"caf\xe9 ".to_vec();
        report.extend_from_slice(TOKEN.as_bytes());
        std::fs::write(&path, report).unwrap();

        scrub(dir.path(), 42, &redactor()).unwrap();

        assert_eq!(std::fs::read(&path).unwrap(), b"caf\xe9 <redacted>");
    }

    #[test]
    fn no_report_is_not_an_error() {
        let dir = tempfile::tempdir().unwrap();

        assert_eq!(
            scrub(dir.path(), 42, &redactor()).unwrap(),
            Scrubbed::Nothing
        );
    }
}
