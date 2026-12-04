//! Up to 1.18.2 the native libraries come inside jars the game does not open: the launcher takes
//! them out into the instance's natives folder before each launch.

use std::fs::{self, File};
use std::io::Read;
use std::path::{Path, PathBuf};

use zip::ZipArchive;

use super::fetch::storage;
use super::install::{InstallError, safe_relative};

const MAX_FILE_BYTES: u64 = 64 * 1024 * 1024;
const MAX_TOTAL_BYTES: u64 = 256 * 1024 * 1024;
/// All of them together hold a few dozen files.
const MAX_ENTRIES: usize = 5000;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct NativeJar {
    pub path: PathBuf,
    /// Names starting with one of these stay in the jar.
    pub exclude: Vec<String>,
}

fn bad(message: impl Into<String>) -> InstallError {
    InstallError::Metadata {
        message: message.into(),
    }
}

/// Puts the content of every jar under `dir`. A file that is already as it should be is left
/// alone, since a running game may be holding it.
pub fn extract(jars: &[NativeJar], dir: &Path) -> Result<(), InstallError> {
    let mut total = 0;
    let mut entries = 0;
    for jar in jars {
        let file = File::open(&jar.path).map_err(storage)?;
        let mut zip = ZipArchive::new(file).map_err(|error| bad(error.to_string()))?;
        entries += zip.len();
        if entries > MAX_ENTRIES {
            return Err(bad("the native libraries hold too many files"));
        }
        for number in 0..zip.len() {
            let entry = zip
                .by_index(number)
                .map_err(|error| bad(error.to_string()))?;
            let name = entry
                .name()
                .map_err(|error| bad(error.to_string()))?
                .into_owned();
            let is_excluded = jar
                .exclude
                .iter()
                .any(|prefix| name.starts_with(prefix.as_str()));
            if entry.is_dir() || is_excluded {
                continue;
            }
            let dest = dir.join(safe_relative(&name)?);
            // What the zip says about sizes is not trusted: what comes out is counted.
            let mut content = Vec::new();
            entry
                .take(MAX_FILE_BYTES + 1)
                .read_to_end(&mut content)
                .map_err(|error| bad(error.to_string()))?;
            let size = content.len() as u64;
            total += size;
            if size > MAX_FILE_BYTES || total > MAX_TOTAL_BYTES {
                return Err(bad("the native libraries are too large"));
            }
            if fs::read(&dest).is_ok_and(|there| there == content) {
                continue;
            }
            crate::atomic_file::replace(&dest, &content).map_err(storage)?;
        }
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use std::io::Write;

    use super::*;

    fn jar(dir: &Path, entries: &[(&str, &[u8])]) -> NativeJar {
        let path = dir.join("natives.jar");
        let mut zip = zip::ZipWriter::new(File::create(&path).unwrap());
        for (name, content) in entries {
            zip.start_file(*name, zip::write::SimpleFileOptions::default())
                .unwrap();
            zip.write_all(content).unwrap();
        }
        zip.finish().unwrap();
        NativeJar {
            path,
            exclude: vec!["META-INF/".to_owned()],
        }
    }

    #[test]
    fn takes_out_everything_but_what_is_excluded() {
        let root = tempfile::tempdir().unwrap();
        let dir = root.path().join("natives");
        let jar = jar(
            root.path(),
            &[
                ("META-INF/MANIFEST.MF", b"m"),
                ("lwjgl.dll", b"one"),
                ("windows/x64/more.dll", b"two"),
            ],
        );

        extract(&[jar], &dir).unwrap();

        assert_eq!(fs::read(dir.join("lwjgl.dll")).unwrap(), b"one");
        assert_eq!(fs::read(dir.join("windows/x64/more.dll")).unwrap(), b"two");
        assert!(!dir.join("META-INF").exists());
    }

    #[test]
    fn never_writes_outside_the_folder() {
        for name in [
            "../outside.dll",
            "a/../../outside.dll",
            "/outside.dll",
            "C:/outside.dll",
            "..\\outside.dll",
            "stream.dll:hidden",
        ] {
            let root = tempfile::tempdir().unwrap();
            let dir = root.path().join("deep/natives");
            let jar = jar(root.path(), &[(name, b"x")]);

            let outcome = extract(&[jar], &dir);

            assert!(outcome.is_err(), "{name}: {outcome:?}");
            assert!(!root.path().join("outside.dll").exists(), "{name}");
            assert!(!root.path().join("deep/outside.dll").exists(), "{name}");
        }
    }

    #[test]
    fn never_writes_to_a_name_windows_takes_for_a_device() {
        for name in [
            "CON",
            "COM1",
            "nul.dll",
            "windows/aux/lwjgl.dll",
            "lpt9.txt",
        ] {
            let root = tempfile::tempdir().unwrap();
            let jar = jar(root.path(), &[(name, b"x")]);

            let outcome = extract(&[jar], &root.path().join("natives"));

            assert!(
                matches!(outcome, Err(InstallError::Metadata { .. })),
                "{name}: {outcome:?}"
            );
        }
    }

    #[test]
    fn a_jar_with_far_more_files_than_any_native_library_has_is_refused() {
        let root = tempfile::tempdir().unwrap();
        let names: Vec<String> = (0..=5000).map(|n| format!("{n}.dll")).collect();
        let entries: Vec<(&str, &[u8])> = names.iter().map(|n| (n.as_str(), &b""[..])).collect();
        let jar = jar(root.path(), &entries);
        let dir = root.path().join("natives");

        let outcome = extract(&[jar], &dir);

        assert!(outcome.is_err(), "{outcome:?}");
        assert!(!dir.exists(), "nothing is written before it is refused");
    }

    #[test]
    fn replaces_what_changed_and_leaves_what_did_not() {
        let root = tempfile::tempdir().unwrap();
        let dir = root.path().join("natives");
        fs::create_dir_all(&dir).unwrap();
        fs::write(dir.join("same.dll"), b"same").unwrap();
        fs::write(dir.join("old.dll"), b"old").unwrap();
        let mut held = fs::metadata(dir.join("same.dll")).unwrap().permissions();
        // A read-only file cannot be replaced: extracting works only if it is not touched.
        held.set_readonly(true);
        fs::set_permissions(dir.join("same.dll"), held).unwrap();
        let jar = jar(root.path(), &[("same.dll", b"same"), ("old.dll", b"new")]);

        extract(&[jar], &dir).unwrap();

        assert_eq!(fs::read(dir.join("old.dll")).unwrap(), b"new");
    }

    #[test]
    fn a_jar_that_unpacks_to_far_too_much_is_refused() {
        let root = tempfile::tempdir().unwrap();
        let huge = vec![0_u8; usize::try_from(MAX_FILE_BYTES).unwrap() + 1];
        let jar = jar(root.path(), &[("huge.dll", &huge)]);

        let outcome = extract(&[jar], &root.path().join("natives"));

        assert!(outcome.is_err());
    }
}
