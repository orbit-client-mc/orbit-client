//! `pack.json`: which Modrinth pack a folder holds and every file the pack put in it. A file stays
//! the launcher's while it, or its `.disabled` twin, still has the recorded hash. `saves/` is the
//! player's and is not recorded.

use std::fs;
use std::io::{self, Read};
use std::path::Path;
use std::time::{SystemTime, UNIX_EPOCH};

use serde::{Deserialize, Serialize};
use serde_json::Value;
use thiserror::Error;

use super::index::is_loader_version;
use super::java_for;
use super::path::instance_path;

pub const FILE_NAME: &str = "pack.json";
pub const SCHEMA: u64 = 1;
pub const MAX_NAME_CHARS: usize = 100;
/// Where an icon may come from; the window's content policy allows no other.
pub const ICON_ORIGIN: &str = "https://cdn.modrinth.com/";
/// Far above what the limits on a pack's files can add up to.
const MAX_RECORD_BYTES: u64 = 8 * 1024 * 1024;

/// Which part of the `.mrpack` a file came from.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "kebab-case")]
pub enum Origin {
    Index,
    Overrides,
    ClientOverrides,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PlacedFile {
    pub path: String,
    pub sha512: String,
    pub size: u64,
    pub origin: Origin,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PackRecord {
    pub schema: u64,
    pub id: String,
    pub name: String,
    pub project_id: String,
    pub version_id: String,
    pub version_number: String,
    pub minecraft: String,
    pub loader_version: String,
    pub mrpack_sha512: String,
    /// Seconds since 1970.
    pub installed_at: u64,
    pub icon_url: Option<String>,
    pub files: Vec<PlacedFile>,
}

/// Why there is no pack to use. The UI receives it by name.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Error, Serialize)]
#[serde(rename_all = "camelCase")]
pub enum RecordError {
    #[error("there is no such modpack")]
    Missing,
    #[error("pack.json was damaged and has been set aside")]
    Corrupt,
    #[error("pack.json was written by a newer launcher")]
    NewerSchema,
    #[error("pack.json could not be read")]
    Unreadable,
}

/// The values the launcher goes on to use as paths or addresses are checked like any input.
fn is_usable(record: &PackRecord) -> bool {
    record.schema == SCHEMA
        && record.id == format!("pack-{}", record.project_id)
        && record.name.chars().count() <= MAX_NAME_CHARS
        && java_for(&record.minecraft).is_some()
        && is_loader_version(&record.loader_version)
        && record
            .icon_url
            .as_ref()
            .is_none_or(|url| url.starts_with(ICON_ORIGIN))
        && record
            .files
            .iter()
            .all(|file| instance_path(&file.path).is_some())
}

fn read_bounded(path: &Path) -> io::Result<Vec<u8>> {
    let mut bytes = Vec::new();
    fs::File::open(path)?
        .take(MAX_RECORD_BYTES + 1)
        .read_to_end(&mut bytes)?;
    Ok(bytes)
}

fn set_aside(path: &Path) -> RecordError {
    let millis = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map_or(0, |elapsed| elapsed.as_millis());
    match fs::rename(path, path.with_extension(format!("json.corrupt-{millis}"))) {
        Ok(()) => RecordError::Corrupt,
        Err(_) => RecordError::Unreadable,
    }
}

/// The record of the pack in `dir`, which has to be the one of `project_id`. Windows ignores case
/// in folder names and Modrinth ids do not, so a folder can hold another project's pack: that
/// counts as missing and stays as it is.
pub fn load(dir: &Path, project_id: &str) -> Result<PackRecord, RecordError> {
    let path = dir.join(FILE_NAME);
    let bytes = read_bounded(&path).map_err(|error| match error.kind() {
        io::ErrorKind::NotFound => RecordError::Missing,
        _ => RecordError::Unreadable,
    })?;
    if bytes.len() as u64 > MAX_RECORD_BYTES {
        return Err(set_aside(&path));
    }
    let Ok(root) = serde_json::from_slice::<Value>(&bytes) else {
        return Err(set_aside(&path));
    };
    if root
        .get("schema")
        .and_then(Value::as_u64)
        .is_some_and(|schema| schema > SCHEMA)
    {
        return Err(RecordError::NewerSchema);
    }
    match serde_json::from_value::<PackRecord>(root) {
        Ok(record) if is_usable(&record) => {
            if record.project_id == project_id {
                Ok(record)
            } else {
                Err(RecordError::Missing)
            }
        }
        _ => Err(set_aside(&path)),
    }
}

/// What a `pack.json` of any schema says it is, without changing or judging it.
pub struct Claim {
    pub project_id: Option<String>,
    pub name: Option<String>,
    pub schema: Option<u64>,
}

pub fn claim(dir: &Path) -> Option<Claim> {
    let bytes = read_bounded(&dir.join(FILE_NAME)).ok()?;
    if bytes.len() as u64 > MAX_RECORD_BYTES {
        return None;
    }
    let root: Value = serde_json::from_slice(&bytes).ok()?;
    let text = |key: &str| root.get(key)?.as_str().map(str::to_owned);
    Some(Claim {
        project_id: text("projectId"),
        name: text("name"),
        schema: root.get("schema").and_then(Value::as_u64),
    })
}

pub fn save(dir: &Path, record: &PackRecord) -> io::Result<()> {
    let json = serde_json::to_vec_pretty(record)?;
    crate::atomic_file::replace(&dir.join(FILE_NAME), &json)
}

#[cfg(test)]
#[path = "record_tests.rs"]
mod tests;
