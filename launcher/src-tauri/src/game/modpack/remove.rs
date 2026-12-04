//! Removing a modpack. The player's worlds and screenshots are moved to `kept/` first, by renames
//! that delete nothing; then the folder is renamed so that the pack no longer exists, and only
//! then deleted. Stopping at any point loses nothing of the player's. Deleting never follows a
//! link. Blocking.

use std::fs;
use std::io;
use std::path::{Path, PathBuf};
use std::thread;
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use serde::Serialize;

use super::error::PackError;
use super::path::is_file_name;
use super::record;
use crate::game::target::PackId;

/// What the player made, and keeps.
const KEPT: &[&str] = &["saves", "screenshots"];
/// Folders of removed packs that are still to be deleted.
const REMOVING: &str = ".removing-";
const RENAME_ATTEMPTS: u32 = 8;
const RENAME_PAUSE: Duration = Duration::from_millis(250);
/// Short, so that what is kept does not run into the length Windows allows a path.
const MAX_LABEL_CHARS: usize = 32;
const SECONDS_PER_DAY: u64 = 24 * 60 * 60;

#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct PackRemoved {
    /// Where the worlds and screenshots are now, if there were any.
    pub kept_dir: Option<String>,
}

fn disk(error: io::Error) -> PackError {
    PackError::Storage {
        message: error.to_string(),
    }
}

/// Whether Windows refused because something has a file open.
pub(super) fn is_held(error: &io::Error) -> bool {
    const SHARING_VIOLATION: i32 = 32;
    error.kind() == io::ErrorKind::PermissionDenied
        || error.raw_os_error() == Some(SHARING_VIOLATION)
}

/// Deletes a folder without following a link, not even when the folder itself is one.
pub(super) fn delete_tree(path: &Path) -> io::Result<()> {
    let outcome = match path.symlink_metadata() {
        Ok(found) if found.file_type().is_symlink() => {
            fs::remove_dir(path).or_else(|_| fs::remove_file(path))
        }
        Ok(_) => fs::remove_dir_all(path),
        Err(error) => Err(error),
    };
    match outcome {
        Err(error) if error.kind() == io::ErrorKind::NotFound => Ok(()),
        other => other,
    }
}

/// The pack's folder by the exact name it has on disk. NTFS ignores case and Modrinth ids do not,
/// so asking for the path would find another project's folder. A link is not a pack's folder.
pub fn find(instances: &Path, pack: &PackId) -> Result<Option<PathBuf>, PackError> {
    let entries = match fs::read_dir(instances) {
        Ok(entries) => entries,
        Err(error) if error.kind() == io::ErrorKind::NotFound => return Ok(None),
        Err(error) => return Err(disk(error)),
    };
    let name = pack.folder_name();
    for entry in entries {
        let entry = entry.map_err(disk)?;
        if entry.file_name().to_str() == Some(name.as_str()) {
            let is_folder = entry.file_type().map_err(disk)?.is_dir();
            return Ok(is_folder.then(|| entry.path()));
        }
    }
    Ok(None)
}

/// A rename that waits a little for whoever holds a file inside.
fn rename_patiently(from: &Path, to: &Path) -> Result<(), PackError> {
    let mut attempt = 1;
    loop {
        match fs::rename(from, to) {
            Ok(()) => return Ok(()),
            Err(error) if is_held(&error) && attempt < RENAME_ATTEMPTS => {
                thread::sleep(RENAME_PAUSE);
                attempt += 1;
            }
            Err(error) if is_held(&error) => {
                return Err(PackError::RemoveDenied {
                    message: format!("{}: {error}", from.display()),
                });
            }
            Err(error) => return Err(disk(error)),
        }
    }
}

/// Whether there is anything under that name worth keeping: a file, a link, or a folder that is
/// not empty.
fn holds_something(path: &Path) -> Result<bool, PackError> {
    match path.symlink_metadata() {
        Ok(found) if found.is_dir() => Ok(fs::read_dir(path).map_err(disk)?.next().is_some()),
        Ok(_) => Ok(true),
        Err(error) if error.kind() == io::ErrorKind::NotFound => Ok(false),
        Err(error) => Err(disk(error)),
    }
}

/// The year, month and day in UTC.
fn date(at: SystemTime) -> String {
    let seconds = at.duration_since(UNIX_EPOCH).map_or(0, |d| d.as_secs());
    // Howard Hinnant's days-to-civil, for days after 1970.
    let days = seconds / SECONDS_PER_DAY + 719_468;
    let era = days / 146_097;
    let day_of_era = days % 146_097;
    let year_of_era =
        (day_of_era - day_of_era / 1460 + day_of_era / 36_524 - day_of_era / 146_096) / 365;
    let day_of_year = day_of_era - (365 * year_of_era + year_of_era / 4 - year_of_era / 100);
    let shifted_month = (5 * day_of_year + 2) / 153;
    let day = day_of_year - (153 * shifted_month + 2) / 5 + 1;
    let month = if shifted_month < 10 {
        shifted_month + 3
    } else {
        shifted_month - 9
    };
    let year = year_of_era + era * 400 + u64::from(month <= 2);
    format!("{year:04}-{month:02}-{day:02}")
}

/// The pack's name as part of a folder name.
fn label(name: &str, fallback: &str) -> String {
    let cleaned: String = name
        .chars()
        .map(|c| {
            if c.is_control() || r#"\/:*?"<>|"#.contains(c) {
                '_'
            } else {
                c
            }
        })
        .take(MAX_LABEL_CHARS)
        .collect();
    let cleaned = cleaned.trim_matches(|c: char| c == '.' || c.is_whitespace());
    if is_file_name(cleaned) {
        cleaned.to_owned()
    } else {
        fallback.to_owned()
    }
}

/// A folder in `kept/` that did not exist.
fn new_folder(kept: &Path, name: &str) -> Result<PathBuf, PackError> {
    fs::create_dir_all(kept).map_err(disk)?;
    let mut number = 1;
    loop {
        let candidate = match number {
            1 => kept.join(name),
            _ => kept.join(format!("{name} ({number})")),
        };
        match fs::create_dir(&candidate) {
            Ok(()) => return Ok(candidate),
            Err(error) if error.kind() == io::ErrorKind::AlreadyExists => number += 1,
            Err(error) => return Err(disk(error)),
        }
    }
}

/// A link among what is kept that leads back into the pack would arrive in `kept/` leading to
/// nothing. Looks at the kept folders and at each world.
fn link_into_pack(folder: &Path) -> Option<PathBuf> {
    let root = fs::canonicalize(folder).ok()?;
    let mut candidates: Vec<PathBuf> = KEPT.iter().map(|name| folder.join(name)).collect();
    if let Ok(worlds) = fs::read_dir(folder.join("saves")) {
        candidates.extend(worlds.flatten().map(|world| world.path()));
    }
    candidates.into_iter().find(|path| {
        path.symlink_metadata()
            .is_ok_and(|found| found.file_type().is_symlink())
            && fs::canonicalize(path).is_ok_and(|target| target.starts_with(&root))
    })
}

/// What has been moved out of a pack's folder.
struct Kept {
    dir: PathBuf,
    moved: Vec<&'static str>,
}

impl Kept {
    /// Puts everything back after `cause` stopped the removal, and answers with it. Whatever
    /// cannot go back stays in `kept/`, with the pack's record, and the answer says where.
    fn undo(self, folder: &Path, cause: PackError) -> PackError {
        let mut is_all_back = true;
        for name in self.moved.iter().rev() {
            is_all_back &= rename_patiently(&self.dir.join(name), &folder.join(name)).is_ok();
        }
        if !is_all_back {
            return PackError::LeftInKept {
                kept_dir: self.dir.to_string_lossy().into_owned(),
            };
        }
        let _ = fs::remove_file(self.dir.join(record::FILE_NAME));
        // Only if it is empty.
        let _ = fs::remove_dir(&self.dir);
        cause
    }
}

fn keep(
    data_dir: &Path,
    folder: &Path,
    name: &str,
    now: SystemTime,
) -> Result<Option<Kept>, PackError> {
    let mut wanted = Vec::new();
    for entry in KEPT {
        if holds_something(&folder.join(entry))? {
            wanted.push(*entry);
        }
    }
    if wanted.is_empty() {
        return Ok(None);
    }
    let dir = new_folder(&data_dir.join("kept"), &format!("{name} {}", date(now)))?;
    let mut kept = Kept {
        dir,
        moved: Vec::new(),
    };
    let record = folder.join(record::FILE_NAME);
    if record.is_file()
        && let Err(error) = fs::copy(record, kept.dir.join(record::FILE_NAME))
    {
        return Err(kept.undo(folder, disk(error)));
    }
    for entry in wanted {
        if let Err(error) = rename_patiently(&folder.join(entry), &kept.dir.join(entry)) {
            return Err(kept.undo(folder, error));
        }
        kept.moved.push(entry);
    }
    Ok(Some(kept))
}

/// Deletes what is left of removed packs. Best effort: what cannot go now goes another time. A
/// folder with that name is no longer anyone's, so this needs no lock.
pub fn sweep(instances: &Path) {
    let Ok(entries) = fs::read_dir(instances) else {
        return;
    };
    for entry in entries.flatten() {
        if entry.file_name().to_string_lossy().starts_with(REMOVING) {
            let _ = delete_tree(&entry.path());
        }
    }
}

/// Removes the pack in `folder`, which [`find`] found: what is left of it is for [`sweep`]. The
/// caller holds the install lock and has made sure no game is using the folder.
pub fn remove(
    data_dir: &Path,
    folder: &Path,
    pack: &PackId,
    now: SystemTime,
) -> Result<PackRemoved, PackError> {
    let claim = record::claim(folder);
    if let Some(claim) = &claim {
        if claim
            .project_id
            .as_deref()
            .is_some_and(|id| id != pack.project_id())
        {
            return Err(PackError::FolderInTheWay {
                folder: folder.to_string_lossy().into_owned(),
            });
        }
        if claim.schema.is_some_and(|schema| schema > record::SCHEMA) {
            return Err(PackError::NewerLauncher);
        }
    }
    if let Some(link) = link_into_pack(folder) {
        return Err(PackError::LinkedIntoPack {
            path: link.to_string_lossy().into_owned(),
        });
    }
    let name = claim.and_then(|claim| claim.name).unwrap_or_default();
    let kept = keep(data_dir, folder, &label(&name, pack.project_id()), now)?;

    let instances = data_dir.join("instances");
    let millis = now.duration_since(UNIX_EPOCH).map_or(0, |d| d.as_millis());
    let removing = instances.join(format!("{REMOVING}{}-{millis}", pack.project_id()));
    if let Err(error) = rename_patiently(folder, &removing) {
        return Err(match kept {
            Some(kept) => kept.undo(folder, error),
            None => error,
        });
    }
    Ok(PackRemoved {
        kept_dir: kept.map(|kept| kept.dir.to_string_lossy().into_owned()),
    })
}

#[cfg(test)]
#[path = "remove_tests.rs"]
mod tests;
