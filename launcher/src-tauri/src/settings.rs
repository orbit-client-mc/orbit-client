//! `settings.json`: what the player changed in the launcher, which is the Java settings and what
//! they chose to play. No secret belongs here.
//!
//! The webview is the untrusted side and the file can be edited by hand, so both are checked. The
//! extra arguments are kept as typed, even half written: `jvm_args::compose` is what validates them,
//! at every launch.
//!
//! Launchers with profiles kept these settings per profile in `profiles.json`. While there is no
//! `settings.json`, the ones of the profile that was selected are carried over. The old file is only
//! read, never changed.

use std::fs;
use std::io::{self, Read};
use std::path::{Path, PathBuf};
use std::time::{SystemTime, UNIX_EPOCH};

use serde::{Deserialize, Serialize};
use serde_json::Value;
use thiserror::Error;

use crate::atomic_file;
use crate::game::jvm_args::{JvmSettings, MAX_EXTRA_ARGS_CHARS, MAX_MEMORY_GB, MIN_MEMORY_GB};
use crate::game::target::PlayTarget;

const FILE_NAME: &str = "settings.json";
const SCHEMA: u64 = 1;
const LEGACY_FILE_NAME: &str = "profiles.json";
const LEGACY_SCHEMA: u64 = 1;
/// The profile a launcher with profiles started on until another one was selected.
const LEGACY_DEFAULT_PROFILE: &str = "main";
/// Far above what a full set of extra arguments takes, and above any old `profiles.json`.
const MAX_FILE_BYTES: u64 = 1024 * 1024;

#[derive(Debug, Clone, PartialEq, Eq, Error, Serialize)]
#[serde(tag = "kind", rename_all = "camelCase")]
pub enum SettingsError {
    #[error("could not read or write settings.json: {message}")]
    Storage { message: String },
    #[error("settings.json uses schema {schema}, which this launcher does not understand")]
    NewerSchema { schema: u64 },
    #[error("invalid {field}")]
    Invalid { field: &'static str },
}

/// What the file holds, and what the UI receives.
#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize)]
pub struct SavedSettings {
    /// The Java settings, once the player has changed them.
    #[serde(skip_serializing_if = "Option::is_none")]
    pub jvm: Option<JvmSettings>,
    /// What the player chose to play, once they have chosen.
    #[serde(skip_serializing_if = "Option::is_none")]
    pub target: Option<PlayTarget>,
    /// Whether downloaded versions and modpacks run isolated, once the player has chosen.
    #[serde(rename = "isolateGame", skip_serializing_if = "Option::is_none")]
    pub isolate_game: Option<bool>,
}

pub struct SettingsStore {
    path: PathBuf,
    saved: SavedSettings,
}

/// The shape on disk.
#[derive(Serialize)]
struct FileData<'a> {
    schema: u64,
    #[serde(flatten)]
    saved: &'a SavedSettings,
}

impl SettingsStore {
    /// Reads `settings.json` from `dir`. A corrupt file is moved aside, and one whose settings had
    /// to be dropped is copied first, so nothing the player had is lost. A file written by a newer
    /// launcher is an error, so it is never overwritten.
    pub fn load(dir: &Path) -> Result<Self, SettingsError> {
        let path = dir.join(FILE_NAME);
        let Some(bytes) = read_bounded(&path).map_err(|error| storage_error(&error))? else {
            return Self::carried_over(dir, path);
        };
        // A file cut at the size limit is not valid JSON, so it ends up with the corrupt ones.
        let root: Option<Value> = serde_json::from_slice(&bytes).ok();
        let schema = root.as_ref().and_then(|root| root.get("schema")?.as_u64());
        match (root, schema) {
            (Some(root), Some(SCHEMA)) => {
                let entry = root.get("jvm").filter(|entry| !entry.is_null());
                let jvm = entry.and_then(valid_settings);
                let is_dropped = entry.is_some() && jvm.is_none();
                // One this launcher does not know is only forgotten: the default is played.
                let target = root
                    .get("target")
                    .and_then(|entry| PlayTarget::deserialize(entry).ok());
                let isolate_game = root.get("isolateGame").and_then(Value::as_bool);
                let mut store = Self {
                    path,
                    saved: SavedSettings {
                        jvm,
                        target,
                        isolate_game,
                    },
                };
                if is_dropped {
                    fs::copy(&store.path, aside(&store.path, "discarded"))
                        .map_err(|error| storage_error(&error))?;
                    // Rewritten without what was dropped, so the next start makes no other copy.
                    store.commit(store.saved.clone())?;
                }
                Ok(store)
            }
            (_, Some(newer)) if newer > SCHEMA => Err(SettingsError::NewerSchema { schema: newer }),
            _ => {
                fs::rename(&path, aside(&path, "corrupt"))
                    .map_err(|error| storage_error(&error))?;
                Ok(Self::empty(path))
            }
        }
    }

    pub fn saved(&self) -> &SavedSettings {
        &self.saved
    }

    pub fn save_jvm(&mut self, jvm: JvmSettings) -> Result<(), SettingsError> {
        check_settings(&jvm)?;
        self.commit(SavedSettings {
            jvm: Some(jvm),
            ..self.saved.clone()
        })
    }

    pub fn save_target(&mut self, target: PlayTarget) -> Result<(), SettingsError> {
        self.commit(SavedSettings {
            target: Some(target),
            ..self.saved.clone()
        })
    }

    pub fn save_isolation(&mut self, isolate: bool) -> Result<(), SettingsError> {
        self.commit(SavedSettings {
            isolate_game: Some(isolate),
            ..self.saved.clone()
        })
    }

    fn empty(path: PathBuf) -> Self {
        Self {
            path,
            saved: SavedSettings::default(),
        }
    }

    /// The first start without profiles. Nothing is written when there is nothing to carry over.
    fn carried_over(dir: &Path, path: PathBuf) -> Result<Self, SettingsError> {
        let mut store = Self::empty(path);
        let legacy =
            read_bounded(&dir.join(LEGACY_FILE_NAME)).map_err(|error| storage_error(&error))?;
        if let Some(jvm) = legacy.and_then(|bytes| selected_profile_settings(&bytes)) {
            store.save_jvm(jvm)?;
        }
        Ok(store)
    }

    /// Writes the new state first and only then adopts it, so a failed write changes nothing.
    fn commit(&mut self, next: SavedSettings) -> Result<(), SettingsError> {
        let data = FileData {
            schema: SCHEMA,
            saved: &next,
        };
        let json = serde_json::to_vec_pretty(&data).map_err(|error| SettingsError::Storage {
            message: error.to_string(),
        })?;
        atomic_file::replace(&self.path, &json).map_err(|error| storage_error(&error))?;
        self.saved = next;
        Ok(())
    }
}

/// The Java settings an old `profiles.json` holds for its selected profile, if it holds valid ones.
fn selected_profile_settings(bytes: &[u8]) -> Option<JvmSettings> {
    let root: Value = serde_json::from_slice(bytes).ok()?;
    if root.get("schema")?.as_u64()? != LEGACY_SCHEMA {
        return None;
    }
    let selected = root
        .get("selectedProfile")
        .and_then(Value::as_str)
        .unwrap_or(LEGACY_DEFAULT_PROFILE);
    valid_settings(root.get("profiles")?.get(selected)?)
}

fn valid_settings(entry: &Value) -> Option<JvmSettings> {
    JvmSettings::deserialize(entry)
        .ok()
        .filter(|jvm| check_settings(jvm).is_ok())
}

/// `None` when there is no file. Reads at most one byte past the limit.
fn read_bounded(path: &Path) -> io::Result<Option<Vec<u8>>> {
    let file = match fs::File::open(path) {
        Ok(file) => file,
        Err(error) if error.kind() == io::ErrorKind::NotFound => return Ok(None),
        Err(error) => return Err(error),
    };
    let mut bytes = Vec::new();
    file.take(MAX_FILE_BYTES + 1).read_to_end(&mut bytes)?;
    if bytes.len() as u64 > MAX_FILE_BYTES {
        bytes.clear();
    }
    Ok(Some(bytes))
}

fn check_settings(jvm: &JvmSettings) -> Result<(), SettingsError> {
    if !(MIN_MEMORY_GB..=MAX_MEMORY_GB).contains(&jvm.memory_gb) {
        return Err(SettingsError::Invalid { field: "memory" });
    }
    if jvm.extra_args.chars().count() > MAX_EXTRA_ARGS_CHARS {
        return Err(SettingsError::Invalid {
            field: "extra arguments",
        });
    }
    Ok(())
}

fn aside(path: &Path, reason: &str) -> PathBuf {
    let millis = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map_or(0, |elapsed| elapsed.as_millis());
    path.with_extension(format!("json.{reason}-{millis}"))
}

fn storage_error(error: &io::Error) -> SettingsError {
    SettingsError::Storage {
        message: error.to_string(),
    }
}

#[cfg(test)]
mod tests {
    use tempfile::TempDir;

    use super::*;
    use crate::game::jvm_args::GcPreset;
    use crate::game::target::LaunchTarget;

    #[test]
    fn the_chosen_target_and_the_java_settings_do_not_overwrite_each_other() {
        let dir = TempDir::new().unwrap();
        let mut store = SettingsStore::load(dir.path()).unwrap();

        store
            .save_target(LaunchTarget::VANILLA_2612.into())
            .unwrap();
        store.save_jvm(settings(5)).unwrap();

        let reloaded = SettingsStore::load(dir.path()).unwrap();
        assert_eq!(
            reloaded.saved().target,
            Some(PlayTarget::Fixed(LaunchTarget::VANILLA_2612))
        );
        assert_eq!(reloaded.saved().jvm, Some(settings(5)));
    }

    #[test]
    fn a_chosen_modpack_is_remembered() {
        let dir = TempDir::new().unwrap();
        let pack = PlayTarget::parse("pack:AbC123").unwrap();
        let mut store = SettingsStore::load(dir.path()).unwrap();
        store.save_target(pack.clone()).unwrap();

        let reloaded = SettingsStore::load(dir.path()).unwrap();

        assert_eq!(reloaded.saved().target, Some(pack));
    }

    #[test]
    fn the_isolation_choice_is_kept_with_the_other_settings() {
        let dir = TempDir::new().unwrap();
        let mut store = SettingsStore::load(dir.path()).unwrap();
        store.save_jvm(settings(5)).unwrap();

        store.save_isolation(true).unwrap();

        let reloaded = SettingsStore::load(dir.path()).unwrap();
        assert_eq!(reloaded.saved().isolate_game, Some(true));
        assert_eq!(reloaded.saved().jvm, Some(settings(5)));
        let json: Value =
            serde_json::from_str(&fs::read_to_string(dir.path().join(FILE_NAME)).unwrap()).unwrap();
        assert_eq!(json["isolateGame"], true);
        assert_eq!(json["schema"], 1);
    }

    #[test]
    fn an_isolation_choice_that_is_not_a_boolean_is_no_choice() {
        let dir = TempDir::new().unwrap();
        fs::write(
            dir.path().join(FILE_NAME),
            r#"{"schema":1,"isolateGame":"yes"}"#,
        )
        .unwrap();

        let store = SettingsStore::load(dir.path()).unwrap();

        assert_eq!(store.saved().isolate_game, None);
    }

    #[test]
    fn a_target_this_launcher_does_not_know_is_ignored() {
        for unknown in ["99-x", "pack:../x"] {
            let dir = TempDir::new().unwrap();
            fs::write(
                dir.path().join(FILE_NAME),
                format!(r#"{{"schema":1,"target":"{unknown}"}}"#),
            )
            .unwrap();

            let store = SettingsStore::load(dir.path()).unwrap();

            assert_eq!(store.saved().target, None, "{unknown}");
        }
    }

    fn settings(memory_gb: u32) -> JvmSettings {
        JvmSettings {
            memory_gb,
            gc: GcPreset::G1,
            always_pre_touch: true,
            disable_explicit_gc: false,
            big_code_cache: true,
            extra_args: "-Xss2M".to_owned(),
        }
    }

    fn entry(memory_gb: u32) -> String {
        format!(
            r#"{{"memoryGb":{memory_gb},"gc":"g1","alwaysPreTouch":true,
                "disableExplicitGc":false,"bigCodeCache":true,"extraArgs":"-Xss2M"}}"#
        )
    }

    fn file(dir: &TempDir) -> PathBuf {
        dir.path().join("settings.json")
    }

    fn legacy(dir: &TempDir) -> PathBuf {
        dir.path().join("profiles.json")
    }

    fn load(dir: &TempDir) -> SettingsStore {
        SettingsStore::load(dir.path()).expect("loads")
    }

    fn files_starting_with(dir: &TempDir, prefix: &str) -> Vec<PathBuf> {
        fs::read_dir(dir.path())
            .expect("lists")
            .map(|entry| entry.expect("entry").path())
            .filter(|path| {
                path.file_name()
                    .is_some_and(|name| name.to_string_lossy().starts_with(prefix))
            })
            .collect()
    }

    #[test]
    fn a_missing_file_means_nothing_was_changed() {
        let dir = TempDir::new().expect("temp");

        assert_eq!(load(&dir).saved(), &SavedSettings::default());
        assert!(!file(&dir).exists());
    }

    #[test]
    fn what_is_saved_is_there_after_reopening() {
        let dir = TempDir::new().expect("temp");

        load(&dir).save_jvm(settings(6)).expect("saves");

        assert_eq!(load(&dir).saved().jvm, Some(settings(6)));
    }

    #[test]
    fn the_file_uses_the_same_names_as_the_ui() {
        let dir = TempDir::new().expect("temp");

        load(&dir).save_jvm(settings(6)).expect("saves");

        let json: Value =
            serde_json::from_str(&fs::read_to_string(file(&dir)).expect("reads")).expect("json");
        assert_eq!(json["schema"], 1);
        assert_eq!(json["jvm"]["memoryGb"], 6);
        assert_eq!(json["jvm"]["gc"], "g1");
        assert_eq!(json["jvm"]["alwaysPreTouch"], true);
    }

    #[test]
    fn half_typed_extra_arguments_are_kept_as_they_are() {
        let dir = TempDir::new().expect("temp");
        let typed = JvmSettings {
            extra_args: "-Dfile.encoding=\"UTF".to_owned(),
            ..settings(4)
        };

        load(&dir).save_jvm(typed.clone()).expect("saves");

        assert_eq!(load(&dir).saved().jvm, Some(typed));
    }

    #[test]
    fn invalid_settings_are_refused_and_nothing_is_written() {
        let dir = TempDir::new().expect("temp");
        let mut store = load(&dir);
        let too_long = JvmSettings {
            extra_args: "a".repeat(MAX_EXTRA_ARGS_CHARS + 1),
            ..settings(3)
        };

        assert!(store.save_jvm(settings(0)).is_err());
        assert!(store.save_jvm(settings(MAX_MEMORY_GB + 1)).is_err());
        assert!(store.save_jvm(too_long).is_err());
        assert!(!file(&dir).exists());
    }

    #[test]
    fn the_selected_profile_is_carried_over_and_the_old_file_is_left_alone() {
        let dir = TempDir::new().expect("temp");
        let original = format!(
            r#"{{"schema":1,"selectedProfile":"practice",
                "profiles":{{"main":{},"practice":{}}}}}"#,
            entry(6),
            entry(4)
        );
        fs::write(legacy(&dir), &original).expect("writes");

        assert_eq!(load(&dir).saved().jvm, Some(settings(4)));

        assert!(file(&dir).exists());
        assert_eq!(fs::read_to_string(legacy(&dir)).expect("reads"), original);
    }

    #[test]
    fn with_no_selection_the_first_profile_is_carried_over() {
        let dir = TempDir::new().expect("temp");
        let original = format!(r#"{{"schema":1,"profiles":{{"main":{}}}}}"#, entry(6));
        fs::write(legacy(&dir), original).expect("writes");

        assert_eq!(load(&dir).saved().jvm, Some(settings(6)));
    }

    #[test]
    fn once_there_are_settings_the_old_file_no_longer_counts() {
        let dir = TempDir::new().expect("temp");
        load(&dir).save_jvm(settings(8)).expect("saves");
        let original = format!(r#"{{"schema":1,"profiles":{{"main":{}}}}}"#, entry(6));
        fs::write(legacy(&dir), original).expect("writes");

        assert_eq!(load(&dir).saved().jvm, Some(settings(8)));
    }

    #[test]
    fn nothing_is_carried_over_from_an_old_file_without_usable_settings() {
        let unchanged_profile = format!(
            r#"{{"schema":1,"selectedProfile":"beta","profiles":{{"main":{}}}}}"#,
            entry(6)
        );
        let newer = format!(r#"{{"schema":2,"profiles":{{"main":{}}}}}"#, entry(6));
        let invalid = format!(r#"{{"schema":1,"profiles":{{"main":{}}}}}"#, entry(900));
        for content in ["not json", "[]", &unchanged_profile, &newer, &invalid] {
            let dir = TempDir::new().expect("temp");
            fs::write(legacy(&dir), content).expect("writes");

            assert_eq!(load(&dir).saved(), &SavedSettings::default(), "{content}");
            assert!(!file(&dir).exists(), "{content}");
            assert_eq!(fs::read_to_string(legacy(&dir)).expect("reads"), content);
        }
    }

    #[test]
    fn invalid_saved_settings_are_dropped_after_copying_the_file() {
        let dir = TempDir::new().expect("temp");
        let original = format!(r#"{{"schema":1,"jvm":{}}}"#, entry(900));
        fs::write(file(&dir), &original).expect("writes");

        assert_eq!(load(&dir).saved(), &SavedSettings::default());

        let copies = files_starting_with(&dir, "settings.json.discarded-");
        assert_eq!(copies.len(), 1);
        assert_eq!(fs::read_to_string(&copies[0]).expect("reads"), original);
        // Opening again finds a clean file, so copies do not pile up with every start.
        std::thread::sleep(std::time::Duration::from_millis(5));
        load(&dir);
        assert_eq!(
            files_starting_with(&dir, "settings.json.discarded-").len(),
            1
        );
    }

    #[test]
    fn a_corrupt_file_is_moved_aside_not_deleted() {
        for content in ["not json", "[1]", "{\"jvm\":{}}", "{\"schema\":0}"] {
            let dir = TempDir::new().expect("temp");
            fs::write(file(&dir), content).expect("writes");

            assert_eq!(load(&dir).saved(), &SavedSettings::default(), "{content}");
            let aside = files_starting_with(&dir, "settings.json.corrupt-");
            assert_eq!(aside.len(), 1, "{content}");
            assert_eq!(fs::read_to_string(&aside[0]).expect("reads"), content);
        }
    }

    #[test]
    fn a_file_from_a_newer_launcher_is_never_touched() {
        let dir = TempDir::new().expect("temp");
        fs::write(file(&dir), "{\"schema\":2,\"anything\":true}").expect("writes");

        let error = SettingsStore::load(dir.path()).err().expect("refused");

        assert_eq!(error, SettingsError::NewerSchema { schema: 2 });
        assert_eq!(
            fs::read_to_string(file(&dir)).expect("reads"),
            "{\"schema\":2,\"anything\":true}"
        );
    }

    #[test]
    fn a_failed_write_changes_nothing() {
        let dir = TempDir::new().expect("temp");
        let folder = dir.path().join("data");
        let mut store = SettingsStore::load(&folder).expect("loads");
        store.save_jvm(settings(6)).expect("saves");
        fs::remove_dir_all(&folder).expect("removes");
        fs::write(&folder, "in the way").expect("blocks");

        assert!(store.save_jvm(settings(8)).is_err());

        assert_eq!(store.saved().jvm, Some(settings(6)));
    }
}
