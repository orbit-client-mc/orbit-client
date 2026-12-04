//! Every folder isolation has given access to, so uninstalling the launcher can take it all back.
//! Written before the grants, so a launch that stops halfway still leaves a full list.
//!
//! It lives at the root of the launcher's data folder, which the game can list but not read or
//! write. One grant per line, `kind`, `container` and `path` separated by tabs, which Windows does
//! not allow in a path.

use std::collections::BTreeSet;
use std::fs;
use std::io;
use std::path::{Path, PathBuf};

use crate::atomic_file;

/// The file in the launcher's data folder.
pub const LEDGER_FILE: &str = "isolation-grants.tsv";

/// One grant, as recorded.
#[derive(Debug, Clone, PartialEq, Eq, PartialOrd, Ord)]
pub enum Grant {
    /// An instance folder, and all under it, to its own container.
    Container { name: String, path: PathBuf },
    /// Game files, and all under them, to the capability every container holds.
    GameFiles(PathBuf),
    /// One folder above those, listable by that capability and nothing under it.
    ListOnly(PathBuf),
}

impl Grant {
    fn to_line(&self) -> String {
        let (kind, name, path) = match self {
            Self::Container { name, path } => ("container", name.as_str(), path),
            Self::GameFiles(path) => ("files", "", path),
            Self::ListOnly(path) => ("list", "", path),
        };
        format!("{kind}\t{name}\t{}", path.display())
    }

    /// A line this file wrote; anything else, such as a hand edit, is skipped.
    fn from_line(line: &str) -> Option<Self> {
        let mut fields = line.splitn(3, '\t');
        let (kind, name, path) = (fields.next()?, fields.next()?, fields.next()?);
        let path = PathBuf::from(path);
        if !path.is_absolute() {
            return None;
        }
        match (kind, name) {
            ("container", name) if !name.is_empty() => Some(Self::Container {
                name: name.to_owned(),
                path,
            }),
            ("files", "") => Some(Self::GameFiles(path)),
            ("list", "") => Some(Self::ListOnly(path)),
            _ => None,
        }
    }
}

/// The grants recorded in `file`; none when it does not exist.
pub fn read(file: &Path) -> io::Result<BTreeSet<Grant>> {
    match fs::read_to_string(file) {
        Ok(text) => Ok(text.lines().filter_map(Grant::from_line).collect()),
        Err(error) if error.kind() == io::ErrorKind::NotFound => Ok(BTreeSet::new()),
        Err(error) => Err(error),
    }
}

/// Adds `grants` to `file`, which is never left half written.
pub fn record(file: &Path, grants: impl IntoIterator<Item = Grant>) -> io::Result<()> {
    let mut all = read(file)?;
    let before = all.len();
    all.extend(grants);
    if all.len() == before && file.exists() {
        return Ok(());
    }
    let text: String = all.iter().map(|grant| grant.to_line() + "\n").collect();
    atomic_file::replace(file, text.as_bytes())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn grants(root: &Path) -> Vec<Grant> {
        vec![
            Grant::Container {
                name: "pvpclient.game.pack-a".to_owned(),
                path: root.join("instances").join("pack a"),
            },
            Grant::GameFiles(root.join("shared")),
            Grant::ListOnly(root.to_owned()),
        ]
    }

    #[test]
    fn what_is_recorded_is_read_back_once_however_often_it_is_recorded() {
        let dir = tempfile::TempDir::new().expect("temp");
        let file = dir.path().join(LEDGER_FILE);

        record(&file, grants(dir.path())).expect("records");
        record(&file, grants(dir.path())).expect("records again");

        let read_back: Vec<Grant> = read(&file).expect("reads").into_iter().collect();
        let mut expected = grants(dir.path());
        expected.sort();
        assert_eq!(read_back, expected);
    }

    #[test]
    fn a_missing_file_is_no_grants() {
        let dir = tempfile::TempDir::new().expect("temp");

        assert!(
            read(&dir.path().join(LEDGER_FILE))
                .expect("reads")
                .is_empty()
        );
    }

    #[test]
    fn lines_it_did_not_write_are_skipped() {
        let dir = tempfile::TempDir::new().expect("temp");
        let file = dir.path().join(LEDGER_FILE);
        let good = Grant::GameFiles(dir.path().join("shared"));
        let text = format!(
            "{}\nfiles\t\trelative\\path\ncontainer\t\tC:\\no-name\nsomething else\n",
            good.to_line()
        );
        fs::write(&file, text).expect("writes");

        assert_eq!(
            read(&file).expect("reads").into_iter().collect::<Vec<_>>(),
            [good]
        );
    }
}
