//! The `mods/` folder of a Fabric instance and `instance.json`, which says what in it is the
//! launcher's. Only files listed there are ever updated or removed, and one is removed only while its
//! content is still what the launcher installed: a jar the player puts in by hand stays as it is.
//! Disabling a mod is renaming it to `.jar.disabled`.
//!
//! A sync is [`plan`], [`Plan::begin`], the downloads and [`Plan::commit`], all under the install
//! lock.

use std::fs;
use std::io;
use std::path::{Path, PathBuf};
use std::time::{SystemTime, UNIX_EPOCH};

use serde::{Deserialize, Serialize};
use serde_json::Value;
use thiserror::Error;

use super::pack::PackMod;
use crate::game::modpack::path::is_file_name;
use crate::game::mojang::fetch::{Checksum, Download, file_matches, has_checksum};

const SCHEMA: u64 = 1;
const RECORD: &str = "instance.json";
/// The source of the mods that come with the launcher.
pub(super) const BASE: &str = "base";
/// The source of the mods a modpack came with.
pub(crate) const PACK: &str = "pack";
const DISABLED: &str = ".disabled";

#[derive(Debug, Error)]
pub enum ModsError {
    #[error("instance.json uses schema {0}, written by a newer launcher")]
    NewerSchema(u64),
    #[error("could not prepare the mods folder: {0}")]
    Storage(#[from] io::Error),
}

/// What `instance.json` says about the instance itself.
#[derive(Debug, Clone, Copy)]
pub struct Identity<'a> {
    pub id: &'a str,
    pub minecraft: &'a str,
    pub mode: &'a str,
    pub loader: &'a str,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub(super) struct ModEntry {
    pub(super) file: String,
    pub(super) source: String,
    pub(super) project_id: String,
    pub(super) version_id: String,
    pub(super) sha512: String,
    pub(super) enabled: bool,
    pub(super) dependency: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub(super) struct Record {
    schema: u64,
    id: String,
    minecraft: String,
    mode: String,
    loader: String,
    pub(super) mods: Vec<ModEntry>,
}

impl Record {
    fn new(identity: Identity<'_>, mods: Vec<ModEntry>) -> Self {
        Self {
            schema: SCHEMA,
            id: identity.id.to_owned(),
            minecraft: identity.minecraft.to_owned(),
            mode: identity.mode.to_owned(),
            loader: identity.loader.to_owned(),
            mods,
        }
    }
}

/// A jar a modpack put in `mods/`.
#[derive(Debug, Clone)]
pub(crate) struct PackJar {
    /// Its name while enabled.
    pub(crate) file: String,
    /// Empty when the pack does not say.
    pub(crate) project_id: String,
    pub(crate) version_id: String,
    pub(crate) sha512: String,
    pub(crate) enabled: bool,
}

/// The `instance.json` of a folder a modpack has just been installed in.
pub(crate) fn save_pack(
    dir: &Path,
    identity: Identity<'_>,
    jars: Vec<PackJar>,
) -> Result<(), ModsError> {
    let entries = jars
        .into_iter()
        .map(|jar| ModEntry {
            file: jar.file,
            source: PACK.to_owned(),
            project_id: jar.project_id,
            version_id: jar.version_id,
            sha512: jar.sha512,
            enabled: jar.enabled,
            dependency: false,
        })
        .collect();
    save(dir, &Record::new(identity, entries))
}

/// Every recorded entry, base ones first.
pub(super) fn entries(dir: &Path) -> Result<Vec<ModEntry>, ModsError> {
    let (mut base, others) = read(&dir.join(RECORD))?;
    base.extend(others);
    Ok(base)
}

/// The record as it is, or an empty one for an instance that has none yet.
pub(super) fn load(dir: &Path, identity: Identity<'_>) -> Result<Record, ModsError> {
    Ok(Record::new(identity, entries(dir)?))
}

pub(super) fn save(dir: &Path, record: &Record) -> Result<(), ModsError> {
    let json = serde_json::to_vec_pretty(record).map_err(io::Error::from)?;
    crate::atomic_file::replace(&dir.join(RECORD), &json)?;
    Ok(())
}

/// What it takes to bring the folder in step.
#[derive(Debug)]
pub struct Plan {
    /// The base mods to have, each at its place. Those already right are not fetched again.
    pub downloads: Vec<Download>,
    /// Files to remove, each with the hash it must still have.
    stale: Vec<(PathBuf, String)>,
    /// What was recorded before this sync.
    owned: Vec<ModEntry>,
    record: Record,
    path: PathBuf,
}

pub(super) fn disabled(path: &Path) -> PathBuf {
    let mut name = path.as_os_str().to_owned();
    name.push(DISABLED);
    PathBuf::from(name)
}

/// Windows ignores case in file names, beyond ASCII too. This is close to how it compares them;
/// where it matters, before writing, the disk itself is asked.
pub(super) fn same_name(a: &str, b: &str) -> bool {
    a.to_lowercase() == b.to_lowercase()
}

/// The base entries recorded earlier, and the ones from elsewhere, which are carried over untouched.
fn read(path: &Path) -> Result<(Vec<ModEntry>, Vec<ModEntry>), ModsError> {
    let bytes = match fs::read(path) {
        Ok(bytes) => bytes,
        Err(error) if error.kind() == io::ErrorKind::NotFound => return Ok(Default::default()),
        Err(error) => return Err(error.into()),
    };
    let root = serde_json::from_slice::<Value>(&bytes).ok();
    if let Some(newer) = root
        .as_ref()
        .and_then(|root| root.get("schema")?.as_u64())
        .filter(|schema| *schema > SCHEMA)
    {
        return Err(ModsError::NewerSchema(newer));
    }
    match root.and_then(|root| serde_json::from_value::<Record>(root).ok()) {
        Some(record) if record.schema == SCHEMA => {
            Ok(record.mods.into_iter().partition(|m| m.source == BASE))
        }
        _ => {
            let millis = SystemTime::now()
                .duration_since(UNIX_EPOCH)
                .map_or(0, |elapsed| elapsed.as_millis());
            fs::rename(path, path.with_extension(format!("json.corrupt-{millis}")))?;
            Ok(Default::default())
        }
    }
}

pub fn plan(dir: &Path, identity: Identity<'_>, wanted: &[PackMod]) -> Result<Plan, ModsError> {
    let path = dir.join(RECORD);
    let (owned, mut entries) = read(&path)?;
    let mods = dir.join("mods");
    fs::create_dir_all(&mods)?;

    let mut downloads = Vec::new();
    let mut stale = Vec::new();
    let added: Vec<String> = entries.iter().map(|m| m.project_id.clone()).collect();
    for want in wanted.iter().filter(|w| !added.contains(&w.project_id)) {
        let enabled_path = mods.join(&want.file);
        let disabled_path = disabled(&enabled_path);
        let checksum = Checksum::Sha512(want.sha512.clone());
        // Windows ignores case in file names, and so does every comparison here.
        let is_ours = owned.iter().any(|m| same_name(&m.file, &want.file));
        let is_players = !is_ours
            && [&enabled_path, &disabled_path]
                .iter()
                .any(|path| path.exists() && !file_matches(path, &checksum, want.size));
        if is_players {
            continue;
        }
        // An older version the player disabled counts even if the new one is already there, left
        // by a sync that never finished.
        let was_disabled = owned.iter().any(|m| {
            m.project_id == want.project_id
                && !same_name(&m.file, &want.file)
                && is_file_name(&m.file)
                && disabled(&mods.join(&m.file)).exists()
        });
        let is_disabled = was_disabled || (disabled_path.exists() && !enabled_path.exists());
        if is_disabled && enabled_path.exists() {
            stale.push((enabled_path.clone(), want.sha512.clone()));
        }
        let dest = if is_disabled {
            disabled_path
        } else {
            enabled_path
        };
        // A disabled copy of this very version is left as it is: it does not run.
        let is_kept = is_disabled && dest.exists();
        if !is_kept {
            downloads.push(Download {
                url: want.url.clone(),
                dest,
                checksum,
                size: want.size,
            });
        }
        entries.push(ModEntry {
            file: want.file.clone(),
            source: BASE.to_owned(),
            project_id: want.project_id.clone(),
            version_id: want.version_id.clone(),
            sha512: want.sha512.clone(),
            enabled: !is_disabled,
            dependency: want.dependency,
        });
    }

    for old in &owned {
        let is_gone = !wanted.iter().any(|want| same_name(&want.file, &old.file));
        if is_gone && is_file_name(&old.file) {
            let file = mods.join(&old.file);
            stale.push((disabled(&file), old.sha512.clone()));
            stale.push((file, old.sha512.clone()));
        }
    }
    Ok(Plan {
        downloads,
        stale,
        owned,
        record: Record {
            schema: SCHEMA,
            id: identity.id.to_owned(),
            minecraft: identity.minecraft.to_owned(),
            mode: identity.mode.to_owned(),
            loader: identity.loader.to_owned(),
            mods: entries,
        },
        path,
    })
}

impl Plan {
    /// Records, before anything is downloaded, what is about to arrive next to what was there, so
    /// that a sync cut short leaves no file the launcher no longer knows is its own.
    pub fn begin(&self) -> Result<(), ModsError> {
        let mut record = self.record.clone();
        for old in &self.owned {
            if !record.mods.iter().any(|m| same_name(&m.file, &old.file)) {
                record.mods.push(old.clone());
            }
        }
        self.save(&record)
    }

    /// Removes what the pack no longer has and records the result.
    pub fn commit(self) -> Result<(), ModsError> {
        let ours = self
            .stale
            .iter()
            .filter(|(file, sha512)| has_checksum(file, &Checksum::Sha512(sha512.clone())));
        for (file, _) in ours {
            match fs::remove_file(file) {
                Err(error) if error.kind() != io::ErrorKind::NotFound => return Err(error.into()),
                _ => {}
            }
        }
        self.save(&self.record)
    }

    fn save(&self, record: &Record) -> Result<(), ModsError> {
        let json = serde_json::to_vec_pretty(record).map_err(io::Error::from)?;
        crate::atomic_file::replace(&self.path, &json)?;
        Ok(())
    }
}

/// Whether every base mod is there, enabled or not. Cheap; a launch still hashes each one.
pub fn in_place(dir: &Path, wanted: &[PackMod]) -> bool {
    let mods = dir.join("mods");
    let added: Vec<String> = read(&dir.join(RECORD))
        .map(|(_, others)| others.into_iter().map(|m| m.project_id).collect())
        .unwrap_or_default();
    wanted
        .iter()
        .filter(|w| !added.contains(&w.project_id))
        .all(|want| {
            let file = mods.join(&want.file);
            file.is_file() || disabled(&file).is_file()
        })
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::game::mojang::fetch::sha512_hex;

    const IDENTITY: Identity<'static> = Identity {
        id: "26.1.2-orbit",
        minecraft: "26.1.2",
        mode: "orbit",
        loader: "0.20.1",
    };

    fn pack_mod(file: &str, project: &str, body: &[u8]) -> PackMod {
        PackMod {
            file: file.to_owned(),
            project_id: project.to_owned(),
            version_id: format!("v-{file}"),
            url: format!("https://cdn.modrinth.com/{file}"),
            sha512: sha512_hex(body),
            size: body.len() as u64,
            dependency: false,
        }
    }

    /// Plans, "downloads" what the plan asks for from `bodies`, and commits.
    fn sync(dir: &Path, wanted: &[PackMod], bodies: &[(&str, &[u8])]) -> Vec<String> {
        let plan = plan(dir, IDENTITY, wanted).unwrap();
        plan.begin().unwrap();
        let mut fetched = Vec::new();
        for download in &plan.downloads {
            if file_matches(&download.dest, &download.checksum, download.size) {
                continue;
            }
            let name = download.url.rsplit('/').next().unwrap();
            let body = bodies.iter().find(|(n, _)| *n == name).unwrap().1;
            fs::create_dir_all(download.dest.parent().unwrap()).unwrap();
            fs::write(&download.dest, body).unwrap();
            fetched.push(name.to_owned());
        }
        plan.commit().unwrap();
        fetched
    }

    fn record(dir: &Path) -> serde_json::Value {
        serde_json::from_slice(&fs::read(dir.join("instance.json")).unwrap()).unwrap()
    }

    fn names(dir: &Path) -> Vec<String> {
        let mut names: Vec<String> = fs::read_dir(dir.join("mods"))
            .unwrap()
            .map(|entry| entry.unwrap().file_name().to_string_lossy().into_owned())
            .collect();
        names.sort();
        names
    }

    #[test]
    fn installs_the_pack_and_records_it_as_schema_1() {
        let dir = tempfile::tempdir().unwrap();
        let wanted = [pack_mod("a-1.jar", "A", b"a1")];

        sync(dir.path(), &wanted, &[("a-1.jar", b"a1")]);

        assert_eq!(names(dir.path()), ["a-1.jar"]);
        assert_eq!(
            record(dir.path()),
            serde_json::json!({
                "schema": 1, "id": "26.1.2-orbit", "minecraft": "26.1.2", "mode": "orbit",
                "loader": "0.20.1",
                "mods": [{
                    "file": "a-1.jar", "source": "base", "projectId": "A",
                    "versionId": "v-a-1.jar", "sha512": sha512_hex(b"a1"),
                    "enabled": true, "dependency": false,
                }],
            })
        );
        assert!(in_place(dir.path(), &wanted));
    }

    #[test]
    fn an_update_removes_the_old_file_and_leaves_the_players_own_jars() {
        let dir = tempfile::tempdir().unwrap();
        sync(
            dir.path(),
            &[pack_mod("a-1.jar", "A", b"a1")],
            &[("a-1.jar", b"a1")],
        );
        fs::write(dir.path().join("mods/mine.jar"), b"mine").unwrap();

        sync(
            dir.path(),
            &[pack_mod("a-2.jar", "A", b"a2")],
            &[("a-2.jar", b"a2")],
        );

        assert_eq!(names(dir.path()), ["a-2.jar", "mine.jar"]);
    }

    #[test]
    fn a_changed_base_mod_is_downloaded_again() {
        let dir = tempfile::tempdir().unwrap();
        let wanted = [pack_mod("a-1.jar", "A", b"a1")];
        sync(dir.path(), &wanted, &[("a-1.jar", b"a1")]);
        fs::write(dir.path().join("mods/a-1.jar"), b"xx").unwrap();

        let fetched = sync(dir.path(), &wanted, &[("a-1.jar", b"a1")]);

        assert_eq!(fetched, ["a-1.jar"]);
    }

    #[test]
    fn a_disabled_mod_stays_disabled_also_across_an_update() {
        let dir = tempfile::tempdir().unwrap();
        let first = [pack_mod("a-1.jar", "A", b"a1")];
        sync(dir.path(), &first, &[("a-1.jar", b"a1")]);
        fs::rename(
            dir.path().join("mods/a-1.jar"),
            dir.path().join("mods/a-1.jar.disabled"),
        )
        .unwrap();

        assert!(sync(dir.path(), &first, &[]).is_empty());
        assert_eq!(record(dir.path())["mods"][0]["enabled"], false);
        assert!(in_place(dir.path(), &first));

        sync(
            dir.path(),
            &[pack_mod("a-2.jar", "A", b"a2")],
            &[("a-2.jar", b"a2")],
        );

        assert_eq!(names(dir.path()), ["a-2.jar.disabled"]);
        assert_eq!(record(dir.path())["mods"][0]["enabled"], false);
    }

    #[test]
    fn a_jar_the_player_put_under_a_base_name_is_not_touched() {
        let dir = tempfile::tempdir().unwrap();
        fs::create_dir_all(dir.path().join("mods")).unwrap();
        fs::write(dir.path().join("mods/a-1.jar"), b"their own build").unwrap();

        let fetched = sync(dir.path(), &[pack_mod("a-1.jar", "A", b"a1")], &[]);

        assert!(fetched.is_empty());
        assert_eq!(
            fs::read(dir.path().join("mods/a-1.jar")).unwrap(),
            b"their own build"
        );
        assert_eq!(record(dir.path())["mods"], serde_json::json!([]));
    }

    #[test]
    fn a_players_disabled_jar_under_a_base_name_is_never_claimed() {
        let dir = tempfile::tempdir().unwrap();
        fs::create_dir_all(dir.path().join("mods")).unwrap();
        fs::write(dir.path().join("mods/a-1.jar.disabled"), b"their own build").unwrap();

        let fetched = sync(dir.path(), &[pack_mod("a-1.jar", "A", b"a1")], &[]);
        sync(
            dir.path(),
            &[pack_mod("a-2.jar", "A", b"a2")],
            &[("a-2.jar", b"a2")],
        );

        assert!(fetched.is_empty());
        assert_eq!(
            fs::read(dir.path().join("mods/a-1.jar.disabled")).unwrap(),
            b"their own build"
        );
    }

    #[test]
    fn an_old_file_the_player_changed_is_not_deleted() {
        let dir = tempfile::tempdir().unwrap();
        sync(
            dir.path(),
            &[pack_mod("a-1.jar", "A", b"a1")],
            &[("a-1.jar", b"a1")],
        );
        fs::write(dir.path().join("mods/a-1.jar.disabled"), b"their own copy").unwrap();
        fs::remove_file(dir.path().join("mods/a-1.jar")).unwrap();

        sync(dir.path(), &[], &[]);

        assert_eq!(names(dir.path()), ["a-1.jar.disabled"]);
    }

    /// A sync that downloaded `file` and never got to commit.
    fn interrupted(dir: &Path, wanted: &[PackMod], file: &str, body: &[u8]) {
        let plan = plan(dir, IDENTITY, wanted).unwrap();
        plan.begin().unwrap();
        fs::write(dir.join("mods").join(file), body).unwrap();
    }

    #[test]
    fn what_an_interrupted_update_downloaded_is_not_left_behind_by_the_next_one() {
        let dir = tempfile::tempdir().unwrap();
        sync(
            dir.path(),
            &[pack_mod("a-1.jar", "A", b"a1")],
            &[("a-1.jar", b"a1")],
        );
        interrupted(
            dir.path(),
            &[pack_mod("a-2.jar", "A", b"a2")],
            "a-2.jar",
            b"a2",
        );

        sync(
            dir.path(),
            &[pack_mod("a-3.jar", "A", b"a3")],
            &[("a-3.jar", b"a3")],
        );

        assert_eq!(names(dir.path()), ["a-3.jar"]);
    }

    #[test]
    fn disabling_the_old_version_after_an_interrupted_update_is_respected() {
        let dir = tempfile::tempdir().unwrap();
        sync(
            dir.path(),
            &[pack_mod("a-1.jar", "A", b"a1")],
            &[("a-1.jar", b"a1")],
        );
        let next = [pack_mod("a-2.jar", "A", b"a2")];
        interrupted(dir.path(), &next, "a-2.jar", b"a2");
        fs::rename(
            dir.path().join("mods/a-1.jar"),
            dir.path().join("mods/a-1.jar.disabled"),
        )
        .unwrap();

        sync(dir.path(), &next, &[("a-2.jar", b"a2")]);

        assert_eq!(names(dir.path()), ["a-2.jar.disabled"]);
    }

    #[test]
    fn a_name_that_only_changes_its_case_keeps_the_mod() {
        for new_body in [b"a1", b"a2"] {
            let dir = tempfile::tempdir().unwrap();
            sync(
                dir.path(),
                &[pack_mod("Mod.jar", "A", b"a1")],
                &[("Mod.jar", b"a1")],
            );
            let renamed = [pack_mod("mod.jar", "A", new_body)];

            sync(dir.path(), &renamed, &[("mod.jar", new_body)]);

            assert_eq!(fs::read(dir.path().join("mods/mod.jar")).unwrap(), new_body);
        }
    }

    #[test]
    fn a_mode_without_base_mods_removes_nothing() {
        let dir = tempfile::tempdir().unwrap();
        fs::create_dir_all(dir.path().join("mods")).unwrap();
        fs::write(dir.path().join("mods/mine.jar"), b"mine").unwrap();

        sync(dir.path(), &[], &[]);

        assert_eq!(names(dir.path()), ["mine.jar"]);
    }

    #[test]
    fn entries_from_other_sources_are_kept_and_never_deleted() {
        let dir = tempfile::tempdir().unwrap();
        fs::create_dir_all(dir.path().join("mods")).unwrap();
        fs::write(dir.path().join("mods/added.jar"), b"added").unwrap();
        let added = serde_json::json!({
            "file": "added.jar", "source": "modrinth", "projectId": "Z", "versionId": "z1",
            "sha512": "00", "enabled": true, "dependency": false,
        });
        fs::write(
            dir.path().join("instance.json"),
            serde_json::to_vec(&serde_json::json!({
                "schema": 1, "id": "26.1.2-orbit", "minecraft": "26.1.2", "mode": "orbit",
                "loader": "0.20.1", "mods": [added],
            }))
            .unwrap(),
        )
        .unwrap();

        sync(dir.path(), &[], &[]);

        assert_eq!(names(dir.path()), ["added.jar"]);
        assert_eq!(record(dir.path())["mods"], serde_json::json!([added]));
    }

    #[test]
    fn a_recorded_name_that_leaves_the_folder_deletes_nothing() {
        let dir = tempfile::tempdir().unwrap();
        fs::write(dir.path().join("precious.jar"), b"keep").unwrap();
        fs::write(
            dir.path().join("instance.json"),
            r#"{"schema":1,"id":"x","minecraft":"x","mode":"orbit","loader":"x","mods":[
                {"file":"../precious.jar","source":"base","projectId":"P","versionId":"v",
                 "sha512":"00","enabled":true,"dependency":false}]}"#,
        )
        .unwrap();

        sync(dir.path(), &[], &[]);

        assert!(dir.path().join("precious.jar").exists());
    }

    #[test]
    fn a_newer_schema_is_left_alone() {
        let dir = tempfile::tempdir().unwrap();
        let newer = r#"{"schema":2}"#;
        fs::write(dir.path().join("instance.json"), newer).unwrap();

        let error = plan(dir.path(), IDENTITY, &[]).err().unwrap();

        assert!(error.to_string().contains("newer"), "{error}");
        assert_eq!(
            fs::read_to_string(dir.path().join("instance.json")).unwrap(),
            newer
        );
    }

    #[test]
    fn a_corrupt_record_is_set_aside() {
        let dir = tempfile::tempdir().unwrap();
        fs::write(dir.path().join("instance.json"), b"{not json").unwrap();

        sync(dir.path(), &[], &[]);

        assert_eq!(record(dir.path())["schema"], 1);
        let aside = fs::read_dir(dir.path()).unwrap().any(|entry| {
            let name = entry.unwrap().file_name().to_string_lossy().into_owned();
            name.starts_with("instance.json.corrupt-")
        });
        assert!(aside);
    }
}
