//! The import itself. Everything is read and checked before anything is written, and the packs are
//! copied before settings and servers change: they are what can fill the disk, and a failure there
//! leaves the other files as they were.

use std::fs;
use std::io;
use std::path::{Path, PathBuf};

use serde::{Deserialize, Serialize};

use super::ImportError;
use super::packs::{self, Pack};
use super::servers::{self, SourceOrInstance};
use super::settings::{self, Wanted};
use super::sources::{self, ImportRoots, ImportSource, MAX_SETTINGS_BYTES};
use crate::atomic_file::replace;

const SETTINGS_FILE: &str = "options.txt";
const SERVERS_FILE: &str = "servers.dat";
const MAX_BACKUPS_PER_STAMP: u32 = 100;

/// What the player picked from a source.
#[derive(Debug, Clone, Default, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Selection {
    pub controls: bool,
    pub options: bool,
    pub servers: bool,
    /// Pack names as the scan listed them. They are only compared with that list, never used as
    /// paths.
    pub resource_packs: Vec<String>,
}

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct ImportReport {
    pub controls_imported: bool,
    pub options_imported: bool,
    /// The source's selected resource packs are now the game's, because all of them are there.
    pub selected_packs_applied: bool,
    pub servers_added: usize,
    pub packs_copied: u32,
    /// Already in the game folder, so left as they were.
    pub packs_skipped: u32,
    /// Where the replaced files were kept, when any was replaced.
    pub backup_dir: Option<String>,
}

/// A file of the game folder about to change.
struct Change {
    name: &'static str,
    content: Vec<u8>,
    previous: Option<Vec<u8>>,
}

/// Looks the source up again by its id, so only folders a scan finds can be imported.
pub fn find_source(roots: &ImportRoots, id: &str) -> Result<ImportSource, ImportError> {
    sources::scan(roots, None)
        .sources
        .into_iter()
        .find(|source| source.id == id)
        .ok_or(ImportError::SourceNotFound)
}

/// `stamp` names the backup folder; the caller passes the current time.
pub fn run(
    source: &ImportSource,
    selection: &Selection,
    game_dir: &Path,
    stamp: u128,
) -> Result<ImportReport, ImportError> {
    let wants_settings = selection.controls || selection.options;
    if !(wants_settings || selection.servers || !selection.resource_packs.is_empty()) {
        return Err(ImportError::NothingSelected);
    }
    let chosen = chosen_packs(source, &selection.resource_packs)?;
    let mut report = ImportReport::default();
    let mut changes = Vec::new();

    if wants_settings {
        let (change, selected_packs_applied) =
            settings_change(source, selection, &chosen, game_dir)?;
        changes.push(change);
        report.controls_imported = selection.controls;
        report.options_imported = selection.options;
        report.selected_packs_applied = selected_packs_applied;
    }

    if selection.servers {
        let (change, added) = servers_change(source, game_dir)?;
        report.servers_added = added;
        changes.extend(change);
    }

    if !chosen.is_empty() {
        let copied = packs::copy_new(
            &chosen,
            &game_dir.join("resourcepacks"),
            &game_dir.join(".pvpclient").join("staging"),
        )?;
        report.packs_copied = copied.copied;
        report.packs_skipped = copied.skipped;
    }

    report.backup_dir =
        apply(&changes, game_dir, stamp)?.map(|dir| dir.to_string_lossy().into_owned());
    Ok(report)
}

fn chosen_packs(source: &ImportSource, names: &[String]) -> Result<Vec<Pack>, ImportError> {
    let found = packs::list(&source.dir.join("resourcepacks"));
    names
        .iter()
        .map(|name| {
            found
                .iter()
                .find(|pack| pack.display_name() == *name)
                .cloned()
                .ok_or_else(|| ImportError::PackNotFound { name: name.clone() })
        })
        .collect()
}

/// The new `options.txt`, and whether it takes the source's selected packs: only along with the
/// other options, and only if every one of them will be in the game folder.
fn settings_change(
    source: &ImportSource,
    selection: &Selection,
    chosen: &[Pack],
    game_dir: &Path,
) -> Result<(Change, bool), ImportError> {
    let incoming = sources::settings_of(&source.dir).ok_or(ImportError::SettingsUnavailable)?;
    let previous = read_existing(&game_dir.join(SETTINGS_FILE), MAX_SETTINGS_BYTES)?;
    let current = previous.as_deref().map(settings::decode);
    let selected = settings::selected_packs(&incoming);
    let mut available = packs::list(&game_dir.join("resourcepacks"));
    available.extend_from_slice(chosen);
    let take_selected_packs = selection.options
        && !selected.is_empty()
        && selected
            .iter()
            .all(|name| available.iter().any(|pack| pack.display_name() == *name));
    let wanted = Wanted {
        controls: selection.controls,
        options: selection.options,
        selected_packs: take_selected_packs,
    };
    let content = settings::merge(&incoming, current.as_deref(), wanted).into_bytes();
    check_size(SETTINGS_FILE, &content, MAX_SETTINGS_BYTES)?;
    let change = Change {
        name: SETTINGS_FILE,
        content,
        previous,
    };
    Ok((change, take_selected_packs))
}

/// The merged server list, when it has something new, and how many servers it adds.
fn servers_change(
    source: &ImportSource,
    game_dir: &Path,
) -> Result<(Option<Change>, usize), ImportError> {
    let invalid = |which| ImportError::InvalidServers { which };
    let incoming = sources::read_bounded(&source.dir.join(SERVERS_FILE), servers::MAX_FILE_BYTES)
        .ok_or(invalid(SourceOrInstance::Source))?;
    let previous = read_existing(&game_dir.join(SERVERS_FILE), servers::MAX_FILE_BYTES)?;
    let merged = servers::merge(previous.as_deref(), &incoming).map_err(invalid)?;
    check_size(SERVERS_FILE, &merged.bytes, servers::MAX_FILE_BYTES)?;
    let change = (merged.added > 0).then_some(Change {
        name: SERVERS_FILE,
        content: merged.bytes,
        previous,
    });
    Ok((change, merged.added))
}

/// The game folder's current file: `None` when there is none. One that is there but cannot be read
/// is an error, so it is never replaced without a backup.
fn read_existing(path: &Path, limit: u64) -> Result<Option<Vec<u8>>, ImportError> {
    if !path.try_exists()? {
        return Ok(None);
    }
    sources::read_bounded(path, limit)
        .map(Some)
        .ok_or_else(|| ImportError::Io {
            message: format!("cannot read {}", path.display()),
        })
}

/// A result larger than what is read back could never be imported over again.
fn check_size(name: &str, content: &[u8], limit: u64) -> Result<(), ImportError> {
    if content.len() as u64 > limit {
        return Err(ImportError::Io {
            message: format!("the merged {name} would be too large"),
        });
    }
    Ok(())
}

/// Backs up every file about to be replaced, then writes them: all of them, or none.
fn apply(changes: &[Change], game_dir: &Path, stamp: u128) -> io::Result<Option<PathBuf>> {
    let backup_dir = back_up(changes, game_dir, stamp)?;
    for (index, change) in changes.iter().enumerate() {
        if let Err(error) = replace(&game_dir.join(change.name), &change.content) {
            return Err(match restore(&changes[..index], game_dir) {
                Ok(()) => error,
                Err(restoring) => io::Error::other(format!(
                    "{error}; not every file could be put back ({restoring}); the previous ones \
                     are in {backup_dir:?}"
                )),
            });
        }
    }
    Ok(backup_dir)
}

fn back_up(changes: &[Change], game_dir: &Path, stamp: u128) -> io::Result<Option<PathBuf>> {
    if changes.iter().all(|change| change.previous.is_none()) {
        return Ok(None);
    }
    let dir = new_backup_dir(&game_dir.join(".pvpclient").join("backups"), stamp)?;
    for change in changes {
        if let Some(previous) = &change.previous {
            fs::write(dir.join(change.name), previous)?;
        }
    }
    Ok(Some(dir))
}

/// A folder that did not exist: an earlier backup is never written over.
fn new_backup_dir(parent: &Path, stamp: u128) -> io::Result<PathBuf> {
    fs::create_dir_all(parent)?;
    let mut name = format!("import-{stamp}");
    for attempt in 2..=MAX_BACKUPS_PER_STAMP {
        let dir = parent.join(&name);
        match fs::create_dir(&dir) {
            Ok(()) => return Ok(dir),
            Err(error) if error.kind() == io::ErrorKind::AlreadyExists => {
                name = format!("import-{stamp}-{attempt}");
            }
            Err(error) => return Err(error),
        }
    }
    Err(io::Error::other("no free name for the backup folder"))
}

/// Puts back what was already replaced.
fn restore(replaced: &[Change], game_dir: &Path) -> io::Result<()> {
    for change in replaced {
        let path = game_dir.join(change.name);
        match &change.previous {
            Some(previous) => replace(&path, previous)?,
            None => fs::remove_file(path)?,
        }
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::import::servers::tests::list_of;

    fn everything() -> Selection {
        Selection {
            controls: true,
            options: true,
            servers: true,
            resource_packs: vec!["a.zip".to_owned()],
        }
    }

    struct Fixture {
        root: tempfile::TempDir,
        game_dir: PathBuf,
        source_dir: PathBuf,
    }

    impl Fixture {
        fn new() -> Self {
            let root = tempfile::tempdir().unwrap();
            let source_dir = root.path().join("appdata").join(".minecraft");
            let game_dir = root.path().join("game");
            write(
                &source_dir.join("options.txt"),
                b"key_key.attack:-100\nfov:1.0\nresourcePacks:[\"a.zip\"]\n",
            );
            write(&source_dir.join("servers.dat"), &list_of(&["new.net"]));
            write(&source_dir.join("resourcepacks/a.zip"), b"pack");
            Self {
                root,
                game_dir,
                source_dir,
            }
        }

        fn import(&self, selection: Selection) -> Result<ImportReport, ImportError> {
            let roots = ImportRoots {
                app_data: Some(self.root.path().join("appdata")),
                user_profile: None,
            };
            let source = find_source(&roots, "vanilla").unwrap();
            run(&source, &selection, &self.game_dir, 7)
        }
    }

    fn write(path: &Path, content: &[u8]) {
        fs::create_dir_all(path.parent().unwrap()).unwrap();
        fs::write(path, content).unwrap();
    }

    #[test]
    fn fills_an_empty_game_folder_without_backups() {
        let fixture = Fixture::new();

        let report = fixture.import(everything()).unwrap();

        assert_eq!(
            report,
            ImportReport {
                controls_imported: true,
                options_imported: true,
                selected_packs_applied: true,
                servers_added: 1,
                packs_copied: 1,
                packs_skipped: 0,
                backup_dir: None,
            }
        );
        assert!(fixture.game_dir.join("resourcepacks/a.zip").is_file());
    }

    #[test]
    fn keeps_the_replaced_files_in_a_backup() {
        let fixture = Fixture::new();
        let settings = b"fov:0.2\nmine:1\n";
        let list = list_of(&["mine.net"]);
        write(&fixture.game_dir.join("options.txt"), settings);
        write(&fixture.game_dir.join("servers.dat"), &list);

        let report = fixture.import(everything()).unwrap();

        let backup = PathBuf::from(report.backup_dir.unwrap());
        assert_eq!(fs::read(backup.join("options.txt")).unwrap(), settings);
        assert_eq!(fs::read(backup.join("servers.dat")).unwrap(), list);
        assert_eq!(
            fs::read(fixture.game_dir.join("servers.dat")).unwrap(),
            list_of(&["mine.net", "new.net"])
        );
        let merged = fs::read_to_string(fixture.game_dir.join("options.txt")).unwrap();
        assert!(merged.starts_with("fov:1.0\nmine:1\n"), "{merged}");
    }

    #[test]
    fn never_changes_the_source() {
        let fixture = Fixture::new();
        let settings = fs::read(fixture.source_dir.join("options.txt")).unwrap();

        fixture.import(everything()).unwrap();

        assert_eq!(
            fs::read(fixture.source_dir.join("options.txt")).unwrap(),
            settings
        );
        assert_eq!(fs::read_dir(&fixture.source_dir).unwrap().count(), 3);
    }

    #[test]
    fn a_broken_server_list_of_the_instance_stops_everything_before_writing() {
        let fixture = Fixture::new();
        write(&fixture.game_dir.join("servers.dat"), b"broken");

        let result = fixture.import(everything());

        assert_eq!(
            result,
            Err(ImportError::InvalidServers {
                which: SourceOrInstance::Instance
            })
        );
        assert!(!fixture.game_dir.join("options.txt").exists());
        assert!(!fixture.game_dir.join("resourcepacks").exists());
    }

    #[test]
    fn a_failed_write_puts_back_what_was_already_replaced() {
        let fixture = Fixture::new();
        write(&fixture.game_dir.join("options.txt"), b"fov:0.2\n");
        write(
            &fixture.game_dir.join("servers.dat"),
            &list_of(&["mine.net"]),
        );
        // The server list cannot be written aside: a folder sits where its temporary file goes.
        fs::create_dir(fixture.game_dir.join("servers.dat.pvpclient-part")).unwrap();

        let result = fixture.import(everything());

        assert!(matches!(result, Err(ImportError::Io { .. })), "{result:?}");
        assert_eq!(
            fs::read(fixture.game_dir.join("options.txt")).unwrap(),
            b"fov:0.2\n"
        );
        assert!(!fixture.game_dir.join("options.txt.pvpclient-part").exists());
    }

    #[test]
    fn an_earlier_backup_is_never_overwritten() {
        let fixture = Fixture::new();
        write(&fixture.game_dir.join("options.txt"), b"fov:0.2\n");
        let controls = || Selection {
            controls: true,
            ..Selection::default()
        };

        let first = fixture.import(controls()).unwrap().backup_dir.unwrap();
        let second = fixture.import(controls()).unwrap().backup_dir.unwrap();

        assert_ne!(first, second);
        assert_eq!(
            fs::read(PathBuf::from(first).join("options.txt")).unwrap(),
            b"fov:0.2\n"
        );
    }

    #[test]
    fn a_pack_named_like_a_temporary_file_is_left_alone() {
        let fixture = Fixture::new();
        let theirs = fixture.game_dir.join("resourcepacks/a.zip.pvpclient-part");
        write(&theirs.join("pack.mcmeta"), b"{}");

        fixture.import(everything()).unwrap();

        assert!(theirs.join("pack.mcmeta").is_file());
        assert!(fixture.game_dir.join("resourcepacks/a.zip").is_file());
    }

    #[test]
    fn imports_only_what_was_selected() {
        let fixture = Fixture::new();

        fixture
            .import(Selection {
                servers: true,
                ..Selection::default()
            })
            .unwrap();

        assert!(fixture.game_dir.join("servers.dat").is_file());
        assert!(!fixture.game_dir.join("options.txt").exists());
        assert!(!fixture.game_dir.join("resourcepacks").exists());
    }

    #[test]
    fn copies_only_the_chosen_packs() {
        let fixture = Fixture::new();
        write(&fixture.source_dir.join("resourcepacks/b.zip"), b"other");

        fixture
            .import(Selection {
                resource_packs: vec!["b.zip".to_owned()],
                ..Selection::default()
            })
            .unwrap();

        assert!(fixture.game_dir.join("resourcepacks/b.zip").is_file());
        assert!(!fixture.game_dir.join("resourcepacks/a.zip").exists());
    }

    #[test]
    fn keeps_the_selected_pack_of_the_instance_when_the_sources_one_does_not_come() {
        let fixture = Fixture::new();
        write(
            &fixture.game_dir.join("options.txt"),
            b"resourcePacks:[\"mine.zip\"]\n",
        );

        let report = fixture
            .import(Selection {
                options: true,
                ..Selection::default()
            })
            .unwrap();

        assert!(!report.selected_packs_applied);
        let merged = fs::read_to_string(fixture.game_dir.join("options.txt")).unwrap();
        assert_eq!(merged, "resourcePacks:[\"mine.zip\"]\nfov:1.0\n");
    }

    #[test]
    fn a_pack_name_that_is_not_listed_is_refused_and_nothing_is_written() {
        let fixture = Fixture::new();

        let result = fixture.import(Selection {
            servers: true,
            resource_packs: vec!["../options.txt".to_owned()],
            ..Selection::default()
        });

        assert_eq!(
            result,
            Err(ImportError::PackNotFound {
                name: "../options.txt".to_owned()
            })
        );
        assert!(!fixture.game_dir.exists());
    }

    #[test]
    fn an_empty_selection_is_refused() {
        let fixture = Fixture::new();

        assert_eq!(
            fixture.import(Selection::default()),
            Err(ImportError::NothingSelected)
        );
    }

    #[test]
    fn an_unknown_id_is_refused() {
        assert_eq!(
            find_source(&ImportRoots::default(), "../../etc").unwrap_err(),
            ImportError::SourceNotFound
        );
    }
}
