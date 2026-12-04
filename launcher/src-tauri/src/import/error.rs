use std::io;

use serde::Serialize;
use thiserror::Error;

use super::servers::SourceOrInstance;

/// Why an import did not happen. Serialized as `{ "kind": "...", ...details }`; the UI owns the
/// wording.
#[derive(Debug, Error, Serialize, Clone, PartialEq, Eq)]
#[serde(
    tag = "kind",
    rename_all = "camelCase",
    rename_all_fields = "camelCase"
)]
pub enum ImportError {
    #[error("nothing was selected to import")]
    NothingSelected,
    #[error("that folder is no longer there")]
    SourceNotFound,
    #[error("the resource pack {name:?} is no longer there")]
    PackNotFound { name: String },
    #[error("the source has no settings in the 1.8 format")]
    SettingsUnavailable,
    #[error("the {which:?} server list cannot be read")]
    InvalidServers { which: SourceOrInstance },
    #[error("the game is starting or running, and would overwrite the settings when it closes")]
    GameRunning,
    #[error("another import is in progress")]
    Busy,
    #[error("could not copy the files: {message}")]
    Io { message: String },
}

impl From<io::Error> for ImportError {
    fn from(error: io::Error) -> Self {
        Self::Io {
            message: error.to_string(),
        }
    }
}
