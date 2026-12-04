use serde::Serialize;
use thiserror::Error;

use crate::auth::AuthError;

use super::fabric::mods::ModsError;
use super::jvm_args::{IssueCode, JvmArgsError};
use super::modpack::record::RecordError;
use super::mojang::install::InstallError;
use super::sandbox::SandboxError;
use super::sources::GameFilesError;

/// Everything that can stop a launch. Serialized as `{ "kind": "...", ...details }`; the UI owns the
/// player-facing wording and the next step, so the messages here are for logs. Never carries the
/// access token: only paths, codes and OS error text.
#[derive(Debug, Error, Serialize, Clone, PartialEq, Eq)]
#[serde(
    tag = "kind",
    rename_all = "camelCase",
    rename_all_fields = "camelCase"
)]
pub enum GameError {
    #[error("no Java {major} runtime was found")]
    JavaNotFound { major: u32 },
    #[error("could not download {url}: {message}")]
    DownloadFailed { url: String, message: String },
    #[error("{file} does not match its published size or hash")]
    DownloadCorrupt { file: String },
    #[error("unexpected version metadata: {message}")]
    VersionMetadata { message: String },
    #[error("not enough disk space: {needed_mb} MB needed, {free_mb} MB free")]
    DiskSpace { needed_mb: u64, free_mb: u64 },
    /// The player stopped the download; not a failure.
    #[error("the installation was cancelled")]
    InstallCancelled,
    #[error("no client jar in {libs_dir}; build it with `gradlew remapJar`")]
    ProjectJarMissing { libs_dir: String },
    /// The published 1.8.9 client could not be downloaded, and none was downloaded before.
    #[error("the Orbit client could not be downloaded: {message}")]
    ClientUnavailable { message: String },
    #[error("Loom's classpath list does not exist: {path}")]
    ClasspathListMissing { path: String },
    #[error("{what} is missing: {path}")]
    FilesMissing { what: String, path: String },
    #[error("the extra argument {arg:?} is not allowed ({code:?})")]
    InvalidJvmArgs {
        arg: Option<String>,
        code: IssueCode,
    },
    #[error("the memory must be a whole number of GB within the supported range (got {gb})")]
    MemoryOutOfRange { gb: u32 },
    #[error("the account's {field} is not in the shape the game accepts")]
    InvalidSession { field: String },
    #[error("could not start a session: {error}")]
    Session { error: AuthError },
    #[error("the modpack cannot be played: {problem}")]
    ModpackUnavailable { problem: RecordError },
    #[error("the game is already starting or running")]
    AlreadyRunning,
    #[error("files are being imported into the game folder")]
    ImportInProgress,
    #[error("could not prepare the game folder: {message}")]
    Instance { message: String },
    #[error("could not start Java: {message}")]
    Spawn { message: String },
    /// The isolated launch could not be set up. The game is never started without isolation instead.
    #[error("could not isolate the game ({step}): {message}")]
    Isolation { step: String, message: String },
}

impl From<JvmArgsError> for GameError {
    fn from(error: JvmArgsError) -> Self {
        match error {
            JvmArgsError::MemoryOutOfRange { gb } => Self::MemoryOutOfRange { gb },
            JvmArgsError::Rejected { arg, code } => Self::InvalidJvmArgs { arg, code },
        }
    }
}

impl From<SandboxError> for GameError {
    fn from(error: SandboxError) -> Self {
        Self::Isolation {
            step: error.step.to_owned(),
            message: error.message,
        }
    }
}

impl From<GameFilesError> for GameError {
    fn from(error: GameFilesError) -> Self {
        match error {
            GameFilesError::ClasspathListMissing { path } => Self::ClasspathListMissing { path },
            GameFilesError::FileMissing { what, path } => Self::FilesMissing { what, path },
        }
    }
}

const BYTES_PER_MB: u64 = 1024 * 1024;

impl From<ModsError> for GameError {
    fn from(error: ModsError) -> Self {
        Self::Instance {
            message: error.to_string(),
        }
    }
}

impl From<InstallError> for GameError {
    fn from(error: InstallError) -> Self {
        match error {
            InstallError::Network { url, message } => Self::DownloadFailed { url, message },
            InstallError::Integrity { file } => Self::DownloadCorrupt { file },
            InstallError::Untrusted { url } => Self::VersionMetadata {
                message: format!("refused to download from {url}"),
            },
            InstallError::Metadata { message } => Self::VersionMetadata { message },
            InstallError::DiskSpace { needed, free } => Self::DiskSpace {
                needed_mb: needed.div_ceil(BYTES_PER_MB),
                free_mb: free / BYTES_PER_MB,
            },
            InstallError::Storage { message } => Self::Instance { message },
        }
    }
}

impl From<AuthError> for GameError {
    fn from(error: AuthError) -> Self {
        Self::Session { error }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn serializes_with_a_kind_tag_and_its_details() {
        let json = serde_json::to_string(&GameError::ProjectJarMissing {
            libs_dir: "C:/x/build/libs".to_owned(),
        })
        .unwrap();

        assert_eq!(
            json,
            r#"{"kind":"projectJarMissing","libsDir":"C:/x/build/libs"}"#
        );
    }

    #[test]
    fn a_session_error_nests_the_auth_error_untouched() {
        let json = serde_json::to_string(&GameError::from(AuthError::SignInRequired)).unwrap();

        assert_eq!(
            json,
            r#"{"kind":"session","error":{"kind":"signInRequired"}}"#
        );
    }

    #[test]
    fn a_rejected_argument_keeps_the_code_the_editor_also_uses() {
        let error = GameError::from(JvmArgsError::Rejected {
            arg: Some("-cp".to_owned()),
            code: IssueCode::Classpath,
        });

        assert_eq!(
            serde_json::to_string(&error).unwrap(),
            r#"{"kind":"invalidJvmArgs","arg":"-cp","code":"classpath"}"#
        );
    }
}
