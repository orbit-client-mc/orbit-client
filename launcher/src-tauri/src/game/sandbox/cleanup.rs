//! Taking back everything isolation granted, for the uninstaller: what the ledger recorded, the
//! system folders of the administrator setup, and the container of every instance folder. Run as
//! administrator, it takes no input but the player's own data folder.
//!
//! Only SIDs of the launcher's own are taken off, whatever the ledger says: the capability, and
//! containers whose name starts with [`NAME_PREFIX`]. A ledger someone else wrote can then do no
//! more than take those off other folders.

use std::collections::BTreeSet;
use std::fs;
use std::io;
use std::path::{Path, PathBuf};

use super::ledger::{self, Grant, LEDGER_FILE};
use super::{NAME_PREFIX, acl, name_for, walk, win};

/// The only argument of the uninstaller's run. It takes no value.
pub const ELEVATED_CLEANUP_FLAG: &str = "--orbit-isolation-cleanup";

/// What the uninstaller runs. Returns the process exit code: 0 when everything was taken back.
pub fn run_elevated_cleanup(data_dir_name: &str) -> i32 {
    let Some(roaming) = std::env::var_os("APPDATA") else {
        eprintln!("isolation cleanup: no APPDATA folder");
        return 1;
    };
    let failures = undo(&PathBuf::from(roaming).join(data_dir_name), true);
    for failure in &failures {
        eprintln!("isolation cleanup: {failure}");
    }
    i32::from(!failures.is_empty())
}

/// Takes back every grant of the launcher in `data_dir`, and in the system folders when
/// `system_folders` says so. Returns what could not be taken back; the ledger is kept until
/// nothing is left.
pub fn undo(data_dir: &Path, system_folders: bool) -> Vec<String> {
    let ledger_file = data_dir.join(LEDGER_FILE);
    let mut failures = Vec::new();
    let grants = match grants_to_undo(data_dir, &ledger_file, system_folders) {
        Ok(grants) => grants,
        Err(error) => return vec![format!("reading what was granted: {error}")],
    };
    let capability = match win::game_files_capability() {
        Ok(capability) => capability,
        Err(error) => return vec![format!("the game files capability: {error}")],
    };
    for grant in &grants {
        if let Err(error) = undo_one(grant, &capability) {
            failures.push(format!("{grant:?}: {error}"));
        }
    }
    if failures.is_empty()
        && let Err(error) = remove_if_there(&ledger_file)
    {
        failures.push(format!("{}: {error}", ledger_file.display()));
    }
    failures
}

fn grants_to_undo(
    data_dir: &Path,
    ledger_file: &Path,
    system_folders: bool,
) -> io::Result<BTreeSet<Grant>> {
    let mut grants = ledger::read(ledger_file)?;
    if system_folders {
        grants.extend(walk::system_folders()?.into_iter().map(Grant::ListOnly));
    }
    // Instances isolated before the ledger existed.
    if let Ok(entries) = fs::read_dir(data_dir.join("instances")) {
        grants.extend(
            entries
                .filter_map(Result::ok)
                .map(|entry| entry.path())
                .filter(|path| path.is_dir())
                .map(|path| Grant::Container {
                    name: name_for(&path),
                    path,
                }),
        );
    }
    Ok(grants)
}

fn undo_one(grant: &Grant, capability: &acl::OwnedSid) -> io::Result<()> {
    match grant {
        Grant::Container { name, path } => {
            if !name.starts_with(NAME_PREFIX) {
                return Ok(());
            }
            if path.exists() {
                acl::revoke_inherited(path, &win::derived_sid(name)?)?;
            }
            win::delete_profile(name)
        }
        Grant::GameFiles(path) if path.exists() => acl::revoke_inherited(path, capability),
        Grant::ListOnly(path) if path.exists() => acl::revoke_here_only(path, capability),
        Grant::GameFiles(_) | Grant::ListOnly(_) => Ok(()),
    }
}

fn remove_if_there(file: &Path) -> io::Result<()> {
    match fs::remove_file(file) {
        Err(error) if error.kind() == io::ErrorKind::NotFound => Ok(()),
        other => other,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// Grants made by hand inside a temporary folder, as `prepare` makes them, so taking them back
    /// touches nothing above it: the real folders above keep the real launcher's grants.
    #[test]
    fn every_recorded_grant_is_taken_back_and_the_ledger_goes() {
        let data = tempfile::TempDir::new().expect("temp");
        let (shared, java) = (data.path().join("shared"), data.path().join("jdk"));
        let instance = data.path().join("instances").join("cleanup-test");
        for folder in [&shared, &java, &instance] {
            std::fs::create_dir_all(folder).expect("folder");
        }
        let name = format!("{NAME_PREFIX}test-cleanup-{}", std::process::id());
        let container = win::derived_sid(&name).expect("sid");
        let capability = win::game_files_capability().expect("capability");
        acl::grant_inherited(&instance, &container, 0x0013_01BF).expect("instance");
        for folder in [&shared, &java] {
            acl::grant_inherited(folder, &capability, 0x0012_00A9).expect("files");
        }
        acl::grant_here_only(data.path(), &capability).expect("list");
        let recorded = [
            Grant::Container {
                name,
                path: instance.clone(),
            },
            Grant::GameFiles(shared.clone()),
            Grant::GameFiles(java.clone()),
            Grant::ListOnly(data.path().to_owned()),
        ];
        ledger::record(&data.path().join(LEDGER_FILE), recorded).expect("records");

        let failures = undo(data.path(), false);

        assert!(failures.is_empty(), "{failures:?}");
        assert!(!acl::grants_inherited(&instance, &container).expect("checks"));
        for folder in [&shared, &java] {
            assert!(!acl::grants_inherited(folder, &capability).expect("checks"));
        }
        assert!(!acl::can_list(data.path(), &[&capability]).expect("checks"));
        assert!(!data.path().join(LEDGER_FILE).exists());
    }

    #[test]
    fn containers_that_are_not_the_launchers_are_left_alone() {
        let capability = win::game_files_capability().expect("capability");
        let foreign = Grant::Container {
            name: "Microsoft.SomeApp_8wekyb3d8bbwe".to_owned(),
            path: std::env::temp_dir(),
        };

        // A grant for another app's container would need its SID: nothing is looked up.
        assert!(undo_one(&foreign, &capability).is_ok());
    }
}
