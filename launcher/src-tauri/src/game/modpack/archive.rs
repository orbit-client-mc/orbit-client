//! The `.mrpack` itself, a zip. Entries are read one by one and written only where [`super::path`]
//! allows; the library's own extraction is never used. Sizes are counted while reading, whatever
//! the zip declares. Blocking.

use std::collections::{BTreeMap, HashSet};
use std::fs::{self, File};
use std::io::{self, Read, Write};
use std::path::Path;

use sha2::{Digest, Sha512};
use thiserror::Error;
use zip::{CompressionMethod, ZipArchive};

use super::path::{PathSet, instance_path, is_click_to_run, is_launcher_path};
use super::record::{Origin, PlacedFile};

pub const MAX_INDEX_BYTES: u64 = 4 * 1024 * 1024;
pub const MAX_OVERRIDES: usize = 5000;
pub const MAX_OVERRIDE_BYTES: u64 = 256 * 1024 * 1024;
pub const MAX_OVERRIDES_BYTES: u64 = 512 * 1024 * 1024;
/// Folder entries and what the launcher ignores count here too.
const MAX_ENTRIES: usize = 20_000;
const INDEX: &str = "modrinth.index.json";
/// In the order they apply: the later one wins. `server-overrides/` is not for a client.
const FOLDERS: &[(&str, Origin)] = &[
    ("overrides/", Origin::Overrides),
    ("client-overrides/", Origin::ClientOverrides),
];
const BUFFER: usize = 64 * 1024;

/// For a file of `mods/`, the name it has whether it is on or off.
fn mod_name(path: &str) -> Option<String> {
    let path = path.to_lowercase();
    let name = path.strip_suffix(".disabled").unwrap_or(&path);
    (name.starts_with("mods/") && name.ends_with(".jar")).then(|| name.to_owned())
}

#[derive(Debug, Clone, PartialEq, Eq, Error)]
pub enum ArchiveError {
    #[error("the pack's file is not valid: {0}")]
    Invalid(String),
    #[error("the pack is larger than the launcher accepts")]
    TooLarge,
    #[error("the pack wants to write to an unsafe path: {0:?}")]
    UnsafePath(String),
    #[error("could not write the pack's files: {0}")]
    Storage(String),
}

/// One file the overrides put in the instance.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct OverrideFile {
    pub path: String,
    pub origin: Origin,
    entry: usize,
    declared_size: u64,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Overrides {
    /// One per destination, already resolved between the two folders.
    pub files: Vec<OverrideFile>,
    pub skipped: usize,
}

impl Overrides {
    /// What the zip says they take once extracted, to check the disk before writing.
    pub fn declared_bytes(&self) -> u64 {
        self.files.iter().map(|file| file.declared_size).sum()
    }
}

pub struct PackArchive {
    zip: ZipArchive<File>,
}

fn invalid(error: impl ToString) -> ArchiveError {
    ArchiveError::Invalid(error.to_string())
}

fn storage(error: io::Error) -> ArchiveError {
    ArchiveError::Storage(error.to_string())
}

impl PackArchive {
    pub fn open(path: &Path) -> Result<Self, ArchiveError> {
        let zip = ZipArchive::new(File::open(path).map_err(storage)?).map_err(invalid)?;
        if zip.has_duplicate_names() {
            return Err(invalid("two entries have the same name"));
        }
        if zip.len() > MAX_ENTRIES {
            return Err(ArchiveError::TooLarge);
        }
        Ok(Self { zip })
    }

    /// The bytes of `modrinth.index.json`.
    pub fn index(&mut self) -> Result<Vec<u8>, ArchiveError> {
        let entry = self.zip.by_name(INDEX).map_err(invalid)?;
        let mut bytes = Vec::new();
        entry
            .take(MAX_INDEX_BYTES + 1)
            .read_to_end(&mut bytes)
            .map_err(invalid)?;
        if bytes.len() as u64 > MAX_INDEX_BYTES {
            return Err(ArchiveError::TooLarge);
        }
        Ok(bytes)
    }

    /// What the overrides would write, checked before anything is written.
    pub fn overrides(&mut self) -> Result<Overrides, ArchiveError> {
        let mut found: Vec<Vec<OverrideFile>> = FOLDERS.iter().map(|_| Vec::new()).collect();
        let mut seen: Vec<PathSet> = FOLDERS.iter().map(|_| PathSet::default()).collect();
        let mut entries = 0;
        let mut skipped = 0;
        let mut declared: u64 = 0;
        for number in 0..self.zip.len() {
            // Raw: only what the zip says about the entry, whatever it is packed with.
            let entry = self.zip.by_index_raw(number).map_err(invalid)?;
            let name = entry.name().map_err(invalid)?.into_owned();
            if name.contains('\\') {
                return Err(ArchiveError::UnsafePath(name));
            }
            let Some((folder, path)) = FOLDERS
                .iter()
                .enumerate()
                .find_map(|(at, (prefix, _))| Some((at, name.strip_prefix(prefix)?)))
            else {
                continue;
            };
            if entry.is_symlink() {
                return Err(invalid(format!("{name:?} is a link")));
            }
            if entry.is_dir() {
                continue;
            }
            if instance_path(path).is_none() {
                return Err(ArchiveError::UnsafePath(name));
            }
            entries += 1;
            let size = entry.size();
            declared = declared.saturating_add(size);
            if entries > MAX_OVERRIDES
                || size > MAX_OVERRIDE_BYTES
                || declared > MAX_OVERRIDES_BYTES
            {
                return Err(ArchiveError::TooLarge);
            }
            if is_launcher_path(path) || is_click_to_run(path) {
                skipped += 1;
                continue;
            }
            if entry.encrypted() {
                return Err(invalid(format!("{name:?} is encrypted")));
            }
            if !matches!(
                entry.compression(),
                CompressionMethod::Stored | CompressionMethod::Deflated
            ) {
                return Err(invalid(format!("{name:?} uses an unsupported compression")));
            }
            if !seen[folder].insert(path) {
                return Err(ArchiveError::UnsafePath(name));
            }
            found[folder].push(OverrideFile {
                path: path.to_owned(),
                origin: FOLDERS[folder].1,
                entry: number,
                declared_size: size,
            });
        }

        // A mod and its disabled name are one mod: what the later folder says about it replaces
        // both names of the earlier one.
        if let [earlier, later] = &mut found[..] {
            let replaced: HashSet<String> =
                later.iter().filter_map(|f| mod_name(&f.path)).collect();
            earlier.retain(|f| mod_name(&f.path).is_none_or(|name| !replaced.contains(&name)));
        }
        let by_destination: BTreeMap<String, OverrideFile> = found
            .into_iter()
            .flatten()
            .map(|file| (file.path.to_lowercase(), file))
            .collect();
        let mut together = PathSet::default();
        for file in by_destination.values() {
            if !together.insert(&file.path) {
                return Err(ArchiveError::UnsafePath(file.path.clone()));
            }
        }
        Ok(Overrides {
            files: by_destination.into_values().collect(),
            skipped,
        })
    }

    /// Writes `files`, which come from [`Self::overrides`], under `dest`, and says what each one
    /// holds. It never writes over a file. On failure, what it already wrote is left for the
    /// caller to throw away with the folder.
    pub fn extract(
        &mut self,
        files: &[OverrideFile],
        dest: &Path,
    ) -> Result<Vec<PlacedFile>, ArchiveError> {
        let mut placed = Vec::with_capacity(files.len());
        let mut total: u64 = 0;
        let mut buffer = vec![0; BUFFER];
        for file in files {
            let relative = instance_path(&file.path)
                .ok_or_else(|| ArchiveError::UnsafePath(file.path.clone()))?;
            let target = dest.join(relative);
            if let Some(parent) = target.parent() {
                fs::create_dir_all(parent).map_err(storage)?;
            }
            let mut entry = self.zip.by_index(file.entry).map_err(invalid)?;
            let mut output = File::create_new(&target).map_err(storage)?;
            let mut hasher = Sha512::new();
            let mut size: u64 = 0;
            loop {
                let read = match entry.read(&mut buffer) {
                    Ok(0) => break,
                    Ok(read) => read,
                    Err(error) if error.kind() == io::ErrorKind::Interrupted => continue,
                    Err(error) => return Err(invalid(error)),
                };
                size += read as u64;
                total += read as u64;
                if size > file.declared_size {
                    return Err(invalid(format!(
                        "{:?} is longer than it says it is",
                        file.path
                    )));
                }
                if total > MAX_OVERRIDES_BYTES {
                    return Err(ArchiveError::TooLarge);
                }
                hasher.update(&buffer[..read]);
                output.write_all(&buffer[..read]).map_err(storage)?;
            }
            placed.push(PlacedFile {
                path: file.path.clone(),
                sha512: hasher
                    .finalize()
                    .iter()
                    .map(|byte| format!("{byte:02x}"))
                    .collect(),
                size,
                origin: file.origin,
            });
        }
        Ok(placed)
    }
}

#[cfg(test)]
#[path = "archive_tests.rs"]
mod tests;
