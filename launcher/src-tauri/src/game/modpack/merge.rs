//! The index and the overrides write into one folder: an override wins over a download, and what
//! is left has to be able to exist side by side.

use std::collections::HashSet;

use super::index::{IndexError, IndexFile, is_mod_path};
use super::path::PathSet;

const DISABLED: &str = ".disabled";

/// What a file is, so that a mod and its disabled name count as one.
fn identity(path: &str) -> String {
    let path = path.to_lowercase();
    match path.strip_suffix(DISABLED) {
        Some(base) if is_mod_path(base) => base.to_owned(),
        _ => path,
    }
}

/// The files of the index that still have to be downloaded, given what the overrides write.
pub fn merge<'a, 'b>(
    index: &'a [IndexFile],
    overrides: impl IntoIterator<Item = &'b str>,
) -> Result<Vec<&'a IndexFile>, IndexError> {
    let overrides: Vec<&str> = overrides.into_iter().collect();
    let replaced: HashSet<String> = overrides.iter().map(|path| identity(path)).collect();
    let kept: Vec<&IndexFile> = index
        .iter()
        .filter(|file| !replaced.contains(&identity(&file.path)))
        .collect();

    let mut together = PathSet::default();
    let downloads = kept.iter().map(|file| {
        if file.enabled {
            file.path.clone()
        } else {
            format!("{}{DISABLED}", file.path)
        }
    });
    for path in downloads.chain(overrides.iter().map(|path| (*path).to_owned())) {
        if !together.insert(&path) {
            return Err(IndexError::UnsafePath(path));
        }
    }
    Ok(kept)
}

#[cfg(test)]
#[path = "merge_tests.rs"]
mod tests;
