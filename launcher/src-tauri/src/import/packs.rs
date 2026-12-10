//! Resource packs: zip files, or folders with a `pack.mcmeta`. A pack the instance already has is
//! never overwritten. Links are not followed, so a copy cannot wander out of the pack.

use std::ffi::OsString;
use std::fs;
use std::io;
use std::path::{Path, PathBuf};

const MAX_DEPTH: u32 = 32;

#[derive(Debug, Clone)]
pub struct Pack {
    /// Kept as the system gives it: the settings refer to packs by their exact file name.
    name: OsString,
    path: PathBuf,
    pub bytes: u64,
}

impl Pack {
    /// The name to show and to pick the pack by.
    pub fn display_name(&self) -> String {
        self.name.to_string_lossy().into_owned()
    }
}

#[derive(Debug, Clone, Copy, Default, PartialEq, Eq)]
pub struct Copied {
    pub copied: u32,
    pub skipped: u32,
}

/// The packs in `dir`; empty when there is no such folder.
pub fn list(dir: &Path) -> Vec<Pack> {
    let Ok(entries) = fs::read_dir(dir) else {
        return Vec::new();
    };
    entries
        .filter_map(Result::ok)
        .filter_map(|entry| {
            let kind = entry.file_type().ok()?;
            let path = entry.path();
            let is_zip = kind.is_file()
                && path
                    .extension()
                    .is_some_and(|extension| extension.eq_ignore_ascii_case("zip"));
            let is_folder = kind.is_dir() && path.join("pack.mcmeta").is_file();
            (is_zip || is_folder).then(|| Pack {
                name: entry.file_name(),
                bytes: size(&path, 0),
                path,
            })
        })
        .collect()
}

fn size(path: &Path, depth: u32) -> u64 {
    let Ok(metadata) = fs::symlink_metadata(path) else {
        return 0;
    };
    if metadata.is_file() {
        return metadata.len();
    }
    if !metadata.is_dir() || depth >= MAX_DEPTH {
        return 0;
    }
    fs::read_dir(path)
        .map(|entries| {
            entries
                .filter_map(Result::ok)
                .map(|entry| size(&entry.path(), depth + 1))
                .sum()
        })
        .unwrap_or(0)
}

/// Copies the packs `target_dir` does not have. Each one is written in `staging_dir`, which the
/// launcher owns and must be on the same drive, and then moved in: a full disk or a closed launcher
/// never leaves half a pack where the game lists them.
pub fn copy_new(packs: &[Pack], target_dir: &Path, staging_dir: &Path) -> io::Result<Copied> {
    fs::create_dir_all(target_dir)?;
    // Whatever an interrupted copy left behind.
    remove(staging_dir)?;
    fs::create_dir_all(staging_dir)?;
    let mut result = Copied::default();
    for pack in packs {
        let target = target_dir.join(&pack.name);
        if target.exists() {
            result.skipped += 1;
            continue;
        }
        let part = staging_dir.join(&pack.name);
        // Looked up again after the copy, which can be long: the rename would replace a file.
        let moved = copy_tree(&pack.path, &part, 0).and_then(|()| {
            if target.exists() {
                return Ok(false);
            }
            fs::rename(&part, &target).map(|()| true)
        });
        match moved {
            Ok(true) => {}
            Ok(false) => {
                remove(&part)?;
                result.skipped += 1;
                continue;
            }
            Err(error) => {
                // The copy's own error is the one worth reporting.
                let _ = remove(&part);
                return Err(error);
            }
        }
        result.copied += 1;
    }
    Ok(result)
}

/// Links are skipped, not followed.
pub(crate) fn copy_tree(source: &Path, target: &Path, depth: u32) -> io::Result<()> {
    let metadata = fs::symlink_metadata(source)?;
    if metadata.is_file() {
        return fs::copy(source, target).map(drop);
    }
    if !metadata.is_dir() {
        return Ok(());
    }
    if depth >= MAX_DEPTH {
        return Err(io::Error::other("the folders are nested too deeply"));
    }
    fs::create_dir(target)?;
    for entry in fs::read_dir(source)? {
        let entry = entry?;
        copy_tree(&entry.path(), &target.join(entry.file_name()), depth + 1)?;
    }
    Ok(())
}

pub(crate) fn remove(path: &Path) -> io::Result<()> {
    match fs::symlink_metadata(path) {
        Ok(metadata) if metadata.is_dir() => fs::remove_dir_all(path),
        Ok(_) => fs::remove_file(path),
        Err(error) if error.kind() == io::ErrorKind::NotFound => Ok(()),
        Err(error) => Err(error),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn write(path: &Path, content: &str) {
        fs::create_dir_all(path.parent().unwrap()).unwrap();
        fs::write(path, content).unwrap();
    }

    #[test]
    fn lists_zips_and_folder_packs_only() {
        let root = tempfile::tempdir().unwrap();
        write(&root.path().join("! §bIce [32x].zip"), "zip");
        write(&root.path().join("folder").join("pack.mcmeta"), "{}");
        write(&root.path().join("not-a-pack").join("a.txt"), "x");
        write(&root.path().join("notes.txt"), "x");

        let mut names: Vec<_> = list(root.path())
            .into_iter()
            .map(|pack| pack.display_name())
            .collect();
        names.sort();

        assert_eq!(names, ["! §bIce [32x].zip", "folder"]);
    }

    #[test]
    fn copies_new_packs_and_leaves_existing_ones_alone() {
        let root = tempfile::tempdir().unwrap();
        let source = root.path().join("source");
        let target = root.path().join("target");
        write(&source.join("kept.zip"), "from the source");
        write(&source.join("folder").join("pack.mcmeta"), "{}");
        write(&source.join("folder").join("assets").join("a.png"), "png");
        write(&target.join("kept.zip"), "mine");

        let result = copy_new(&list(&source), &target, &root.path().join("staging")).unwrap();

        assert_eq!(
            result,
            Copied {
                copied: 1,
                skipped: 1
            }
        );
        assert_eq!(fs::read_to_string(target.join("kept.zip")).unwrap(), "mine");
        assert!(target.join("folder").join("assets").join("a.png").is_file());
        assert_eq!(fs::read_dir(&target).unwrap().count(), 2);
    }

    #[test]
    fn a_failed_copy_leaves_nothing_behind() {
        let root = tempfile::tempdir().unwrap();
        let target = root.path().join("target");
        let gone = Pack {
            name: "gone.zip".into(),
            path: root.path().join("gone.zip"),
            bytes: 0,
        };

        assert!(copy_new(&[gone], &target, &root.path().join("staging")).is_err());
        assert_eq!(fs::read_dir(&target).unwrap().count(), 0);
    }

    #[test]
    fn a_missing_folder_has_no_packs() {
        assert!(list(Path::new("Z:/does/not/exist")).is_empty());
    }
}
