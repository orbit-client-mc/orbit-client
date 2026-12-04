use serde::Serialize;
use thiserror::Error;

use super::archive::ArchiveError;
use super::index::IndexError;
use crate::game::mojang::install::InstallError;

const BYTES_PER_MB: u64 = 1024 * 1024;

/// Why something about modpacks did not happen. Serialized as `{ "kind": "...", ...details }`; the
/// UI owns the wording, so the messages here are for logs.
#[derive(Debug, Error, Serialize, Clone, PartialEq, Eq)]
#[serde(
    tag = "kind",
    rename_all = "camelCase",
    rename_all_fields = "camelCase"
)]
pub enum PackError {
    #[error("a modpack is already being installed")]
    Busy,
    #[error("the modpack is already installed")]
    AlreadyInstalled,
    /// The pack's folder exists and holds no usable `pack.json`.
    #[error("there is already a folder at {folder}")]
    FolderInTheWay { folder: String },
    #[error("there is no such modpack")]
    NotInstalled,
    #[error("modpacks cannot be removed while a game is starting or running")]
    GameRunning,
    /// Removing failed and part of what the player made could not be put back; nothing was
    /// deleted.
    #[error("part of what was being kept is still at {kept_dir}")]
    LeftInKept { kept_dir: String },
    /// A world or screenshot folder is a link to somewhere the removal would delete.
    #[error("{path} is a link into the pack itself")]
    LinkedIntoPack { path: String },
    /// It may keep what the player made where this launcher does not know to look.
    #[error("the pack was installed by a newer launcher")]
    NewerLauncher,
    /// Something has a file of the pack open; nothing was deleted.
    #[error("the pack could not be removed: {message}")]
    RemoveDenied { message: String },
    #[error("modpacks for Minecraft {minecraft} are not supported")]
    UnsupportedMinecraft { minecraft: String },
    #[error("the modpack has no Fabric version for this Minecraft")]
    NoCompatibleVersion,
    #[error("no Java {major} runtime was found")]
    JavaNotFound { major: u32 },
    /// The player stopped it; not a failure.
    #[error("the installation was cancelled")]
    Cancelled,
    /// What the pack holds was refused.
    #[error("{message}")]
    InvalidPack { message: String },
    #[error("the pack is larger than the launcher accepts")]
    TooLarge,
    #[error("unexpected answer: {message}")]
    InvalidResponse { message: String },
    #[error("could not download {url}: {message}")]
    Network { url: String, message: String },
    #[error("{file} does not match its published size or hash")]
    Integrity { file: String },
    #[error("not enough disk space: {needed_mb} MB needed, {free_mb} MB free")]
    DiskSpace { needed_mb: u64, free_mb: u64 },
    /// Everything was ready and Windows would not let the folder take its name.
    #[error("the finished folder could not be put in place: {message}")]
    PublishDenied { message: String },
    #[error("{message}")]
    Storage { message: String },
}

impl From<InstallError> for PackError {
    fn from(error: InstallError) -> Self {
        match error {
            InstallError::Network { url, message } => Self::Network { url, message },
            InstallError::Integrity { file } => Self::Integrity { file },
            InstallError::Untrusted { url } => Self::InvalidResponse {
                message: format!("refused to download from {url}"),
            },
            InstallError::Metadata { message } => Self::InvalidResponse { message },
            InstallError::DiskSpace { needed, free } => Self::DiskSpace {
                needed_mb: needed.div_ceil(BYTES_PER_MB),
                free_mb: free / BYTES_PER_MB,
            },
            InstallError::Storage { message } => Self::Storage { message },
        }
    }
}

impl From<IndexError> for PackError {
    fn from(error: IndexError) -> Self {
        match error {
            IndexError::TooLarge => Self::TooLarge,
            other => Self::InvalidPack {
                message: other.to_string(),
            },
        }
    }
}

impl From<ArchiveError> for PackError {
    fn from(error: ArchiveError) -> Self {
        match error {
            ArchiveError::TooLarge => Self::TooLarge,
            ArchiveError::Storage(message) => Self::Storage { message },
            other => Self::InvalidPack {
                message: other.to_string(),
            },
        }
    }
}
