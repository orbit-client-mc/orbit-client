//! `modrinth.index.json`: what a pack wants downloaded and which loader it needs. Pure: it only
//! reads the text, and anything out of bounds refuses the whole pack.

use std::collections::HashMap;

use reqwest::Url;
use serde::Deserialize;
use thiserror::Error;

use super::path::{PathSet, instance_path, is_click_to_run, is_launcher_path};
use crate::modrinth::is_id;

pub const MAX_FILES: usize = 1000;
pub const MAX_FILE_BYTES: u64 = 512 * 1024 * 1024;
pub const MAX_TOTAL_BYTES: u64 = 2 * 1024 * 1024 * 1024;
const MAX_LOADER_CHARS: usize = 32;
const FORMAT: u64 = 1;
const LOADER: &str = "fabric-loader";

#[derive(Debug, Clone, PartialEq, Eq, Error)]
pub enum IndexError {
    #[error("the pack's index is not valid: {0}")]
    Invalid(String),
    #[error("this kind of pack is not supported: {0}")]
    Unsupported(String),
    #[error("the pack is larger than the launcher accepts")]
    TooLarge,
    #[error("the pack wants to write to an unsafe path: {0:?}")]
    UnsafePath(String),
}

/// One file to download.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct IndexFile {
    pub path: String,
    pub url: String,
    pub sha512: String,
    pub size: u64,
    /// `false` for an optional mod, which is installed disabled.
    pub enabled: bool,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PackIndex {
    pub loader: String,
    pub files: Vec<IndexFile>,
    /// Files left out because of where they go or what they are.
    pub skipped: usize,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Header {
    format_version: u64,
    game: String,
}

#[derive(Deserialize)]
struct Body {
    files: Vec<RawFile>,
    dependencies: HashMap<String, String>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct RawFile {
    path: String,
    #[serde(default)]
    hashes: HashMap<String, String>,
    #[serde(default)]
    env: Option<Env>,
    #[serde(default)]
    downloads: Vec<String>,
    #[serde(default)]
    file_size: u64,
}

#[derive(Deserialize)]
struct Env {
    client: Option<String>,
}

fn invalid(message: impl Into<String>) -> IndexError {
    IndexError::Invalid(message.into())
}

fn unsupported(message: impl Into<String>) -> IndexError {
    IndexError::Unsupported(message.into())
}

/// A loader version, which ends up in addresses and file names: digits separated by dots.
pub fn is_loader_version(version: &str) -> bool {
    version.len() <= MAX_LOADER_CHARS
        && version
            .split('.')
            .all(|part| !part.is_empty() && part.bytes().all(|b| b.is_ascii_digit()))
}

/// The project and version a file on Modrinth's file server belongs to, if its address says so.
pub fn cdn_ids(url: &str) -> Option<(String, String)> {
    let url = Url::parse(url).ok()?;
    let parts: Vec<&str> = url.path_segments()?.collect();
    match parts.as_slice() {
        ["data", project, "versions", version, _file] if is_id(project) && is_id(version) => {
            Some(((*project).to_owned(), (*version).to_owned()))
        }
        _ => None,
    }
}

fn is_on(origin: &str, url: &str) -> bool {
    Url::parse(url).is_ok_and(|url| url.origin().ascii_serialization() == origin)
}

/// A mod is a jar right inside `mods/`.
pub fn is_mod_path(path: &str) -> bool {
    path.split_once('/').is_some_and(|(folder, name)| {
        folder.eq_ignore_ascii_case("mods")
            && !name.contains('/')
            && name.to_ascii_lowercase().ends_with(".jar")
    })
}

fn loader_of(
    dependencies: &HashMap<String, String>,
    minecraft: &str,
) -> Result<String, IndexError> {
    if dependencies.get("minecraft").map(String::as_str) != Some(minecraft) {
        return Err(unsupported(format!("it is not for Minecraft {minecraft}")));
    }
    match dependencies.get(LOADER) {
        Some(loader) if dependencies.len() == 2 && is_loader_version(loader) => Ok(loader.clone()),
        _ => Err(unsupported("it needs something other than Fabric")),
    }
}

/// `None` for a file the client does not get; otherwise whether it comes enabled.
fn client_side(file: &RawFile) -> Result<Option<bool>, IndexError> {
    match file.env.as_ref().and_then(|env| env.client.as_deref()) {
        None | Some("required") => Ok(Some(true)),
        Some("optional") => Ok(is_mod_path(&file.path).then_some(false)),
        Some("unsupported") => Ok(None),
        Some(other) => Err(invalid(format!("unknown client side {other:?}"))),
    }
}

fn index_file(file: RawFile, enabled: bool, origin: &str) -> Result<IndexFile, IndexError> {
    let sha512 = file
        .hashes
        .get("sha512")
        .filter(|hash| hash.len() == 128 && hash.bytes().all(|b| b.is_ascii_hexdigit()))
        .ok_or_else(|| invalid(format!("{:?} has no usable hash", file.path)))?
        .clone();
    if file.file_size == 0 || file.file_size > MAX_FILE_BYTES {
        return Err(invalid(format!("{:?} has an unusable size", file.path)));
    }
    let url = file
        .downloads
        .into_iter()
        .find(|url| is_on(origin, url))
        .ok_or_else(|| {
            invalid(format!(
                "{:?} cannot be downloaded from Modrinth",
                file.path
            ))
        })?;
    Ok(IndexFile {
        path: file.path,
        url,
        sha512,
        size: file.file_size,
        enabled,
    })
}

/// Reads the index of a pack for `minecraft`. Downloads may only come from `files_origin`.
pub fn parse(bytes: &[u8], minecraft: &str, files_origin: &str) -> Result<PackIndex, IndexError> {
    let json = |error: serde_json::Error| invalid(error.to_string());
    let header: Header = serde_json::from_slice(bytes).map_err(json)?;
    if header.format_version != FORMAT || header.game != "minecraft" {
        return Err(unsupported(
            "it is not a Minecraft pack this launcher reads",
        ));
    }
    let body: Body = serde_json::from_slice(bytes).map_err(json)?;
    let loader = loader_of(&body.dependencies, minecraft)?;
    if body.files.len() > MAX_FILES {
        return Err(IndexError::TooLarge);
    }

    let mut files = Vec::new();
    let mut taken = PathSet::default();
    let mut skipped = 0;
    let mut total: u64 = 0;
    for raw in body.files {
        if instance_path(&raw.path).is_none() {
            return Err(IndexError::UnsafePath(raw.path));
        }
        let Some(enabled) = client_side(&raw)? else {
            continue;
        };
        if is_launcher_path(&raw.path) || is_click_to_run(&raw.path) {
            skipped += 1;
            continue;
        }
        // A disabled mod is written under another name, which has to be free as well.
        let is_free =
            taken.insert(&raw.path) && (enabled || taken.insert(&format!("{}.disabled", raw.path)));
        if !is_free {
            return Err(IndexError::UnsafePath(raw.path));
        }
        let file = index_file(raw, enabled, files_origin)?;
        total = total.saturating_add(file.size);
        if total > MAX_TOTAL_BYTES {
            return Err(IndexError::TooLarge);
        }
        files.push(file);
    }
    Ok(PackIndex {
        loader,
        files,
        skipped,
    })
}

#[cfg(test)]
#[path = "index_tests.rs"]
mod tests;
