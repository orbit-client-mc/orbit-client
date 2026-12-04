//! What the player does with an instance's mods: see them, add one from Modrinth with what it
//! requires, disable, enable and remove. The rules of [`super::mods`] hold here too: only recorded
//! files are changed, one is deleted only while its content is what the launcher put there, and
//! nothing is ever written over.
//!
//! Whoever changes something holds the install lock and makes sure no game is using the folder.

use std::collections::{HashMap, HashSet};
use std::fs;
use std::io;
use std::path::{Path, PathBuf};

use serde::Serialize;
use thiserror::Error;

use super::mods::{self, BASE, Identity, ModEntry, ModsError, PACK, Record, disabled, same_name};
use super::pack::PackMod;
use crate::game::modpack::path::is_file_name;
use crate::game::mojang::fetch::{Checksum, Download, has_checksum};
use crate::game::mojang::install::{InstallError, require_space};
use crate::modrinth::{Channel, DependencyKind, ModVersion, Modrinth};

const MODRINTH: &str = "modrinth";
/// More than any sensible chain of requirements.
const MAX_MODS_AT_ONCE: usize = 30;
/// Distinct requirements looked at for one addition, also the ones already satisfied.
const MAX_REQUIREMENTS: usize = 100;
const STAGING: &str = ".pvpclient/mod-staging";

#[derive(Debug, Clone, PartialEq, Eq, Error, Serialize)]
#[serde(
    tag = "kind",
    rename_all = "camelCase",
    rename_all_fields = "camelCase"
)]
pub enum ModsOpError {
    #[error("this target does not take mods")]
    NoModsForTarget,
    #[error("mods cannot change while a game is starting or running")]
    Busy,
    #[error("already installed")]
    AlreadyInstalled,
    #[error("{name} has no version for this Minecraft and Fabric")]
    NoCompatibleVersion { name: String },
    #[error("another version of {name} is needed than the one installed")]
    VersionConflict { name: String },
    #[error("{name} says it does not work with {with}")]
    Incompatible { name: String, with: String },
    #[error("there is already a file named {file}")]
    NameTaken { file: String },
    #[error("too many required mods")]
    TooMany,
    #[error("this file cannot be changed from the launcher")]
    NotAllowed,
    #[error("unexpected answer from Modrinth: {message}")]
    InvalidResponse { message: String },
    #[error("could not reach Modrinth: {message}")]
    Network { message: String },
    #[error("{file} does not match its published size or hash")]
    Integrity { file: String },
    #[error("not enough disk space")]
    DiskSpace { needed_mb: u64, free_mb: u64 },
    #[error("{message}")]
    Storage { message: String },
}

impl From<InstallError> for ModsOpError {
    fn from(error: InstallError) -> Self {
        const MB: u64 = 1024 * 1024;
        match error {
            InstallError::Network { message, .. } => Self::Network { message },
            InstallError::Integrity { file } => Self::Integrity { file },
            InstallError::Untrusted { url } => Self::InvalidResponse {
                message: format!("refused to download from {url}"),
            },
            InstallError::Metadata { message } => Self::InvalidResponse { message },
            InstallError::DiskSpace { needed, free } => Self::DiskSpace {
                needed_mb: needed.div_ceil(MB),
                free_mb: free / MB,
            },
            InstallError::Storage { message } => Self::Storage { message },
        }
    }
}

impl From<ModsError> for ModsOpError {
    fn from(error: ModsError) -> Self {
        Self::Storage {
            message: error.to_string(),
        }
    }
}

fn storage(error: io::Error) -> ModsOpError {
    ModsOpError::Storage {
        message: error.to_string(),
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub enum ModSource {
    /// Comes with Orbit.
    Base,
    Modrinth,
    /// Came with the modpack.
    Pack,
    /// Put in the folder by hand; shown and never touched.
    Local,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct InstalledMod {
    /// The name without `.disabled`.
    pub file: String,
    pub source: ModSource,
    pub project_id: Option<String>,
    /// Which version of the project this is, when it is known.
    pub version_id: Option<String>,
    pub enabled: bool,
    /// `false` for a base mod not downloaded yet, or a file that disappeared.
    pub present: bool,
    pub dependency: bool,
    pub toggleable: bool,
    pub removable: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Added {
    /// The mod asked for first, then what it required.
    pub files: Vec<String>,
    /// Files it requires that the player has disabled.
    pub disabled_dependencies: Vec<String>,
    /// Added files that are a beta or an alpha, for want of a release.
    pub prereleases: Vec<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Removed {
    /// The file had been changed, so it stays on disk as one of the player's.
    pub kept_file: bool,
}

/// One instance and what the launcher brings to it.
#[derive(Debug, Clone)]
pub struct ModFolder {
    pub dir: PathBuf,
    /// The base mods of the target; empty for plain Fabric.
    pub base: Vec<PackMod>,
}

/// The `.jar` and `.jar.disabled` names in `mods/`, without `.disabled`, with whether each runs.
fn files_in(mods_dir: &Path) -> Result<Vec<(String, bool)>, ModsOpError> {
    let entries = match fs::read_dir(mods_dir) {
        Ok(entries) => entries,
        Err(error) if error.kind() == io::ErrorKind::NotFound => return Ok(Vec::new()),
        Err(error) => return Err(storage(error)),
    };
    let mut found = Vec::new();
    for entry in entries {
        let entry = entry.map_err(storage)?;
        if !entry.path().is_file() {
            continue;
        }
        let name = entry.file_name().to_string_lossy().into_owned();
        let (name, enabled) = match strip_suffix(&name, ".disabled") {
            Some(rest) => (rest.to_owned(), false),
            None => (name, true),
        };
        if strip_suffix(&name, ".jar").is_some() {
            found.push((name, enabled));
        }
    }
    // Of a jar and a disabled twin, the running one comes first: it is the one listed.
    found.sort_by_cached_key(|(name, enabled)| (name.to_lowercase(), !enabled));
    Ok(found)
}

fn strip_suffix<'a>(name: &'a str, suffix: &str) -> Option<&'a str> {
    let split = name.len().checked_sub(suffix.len())?;
    let (rest, end) = name.split_at_checked(split)?;
    end.eq_ignore_ascii_case(suffix).then_some(rest)
}

impl ModFolder {
    fn mods_dir(&self) -> PathBuf {
        self.dir.join("mods")
    }

    /// Whether the file runs, is disabled or is not there.
    fn state(&self, file: &str) -> Option<bool> {
        if !is_file_name(file) {
            return None;
        }
        let path = self.mods_dir().join(file);
        if path.is_file() {
            Some(true)
        } else {
            disabled(&path).is_file().then_some(false)
        }
    }

    pub fn list(&self) -> Result<Vec<InstalledMod>, ModsOpError> {
        let entries = mods::entries(&self.dir)?;
        let mut listed = Vec::new();
        // Base mods first, in the pack's order, also the ones the first launch will bring.
        for base in &self.base {
            let recorded = entries
                .iter()
                .find(|m| m.source == BASE && m.project_id == base.project_id);
            let file = recorded.map_or(&base.file, |m| &m.file);
            let state = self.state(file);
            listed.push(InstalledMod {
                file: file.clone(),
                source: ModSource::Base,
                project_id: Some(base.project_id.clone()),
                version_id: Some(recorded.map_or(&base.version_id, |m| &m.version_id).clone()),
                enabled: state.unwrap_or(true),
                present: state.is_some(),
                dependency: base.dependency,
                toggleable: recorded.is_some() && state.is_some(),
                removable: false,
            });
        }
        for entry in entries.iter().filter(|m| m.source != BASE) {
            let state = self.state(&entry.file);
            let source = match entry.source.as_str() {
                MODRINTH => ModSource::Modrinth,
                PACK => ModSource::Pack,
                _ => ModSource::Local,
            };
            listed.push(InstalledMod {
                file: entry.file.clone(),
                source,
                // A pack can carry a mod whose project the launcher cannot tell.
                project_id: Some(entry.project_id.clone()).filter(|id| !id.is_empty()),
                version_id: Some(entry.version_id.clone()).filter(|id| !id.is_empty()),
                enabled: state.unwrap_or(entry.enabled),
                present: state.is_some(),
                dependency: entry.dependency,
                toggleable: source != ModSource::Local && state.is_some(),
                removable: source == ModSource::Modrinth,
            });
        }
        for (file, enabled) in files_in(&self.mods_dir())? {
            if listed.iter().any(|m| same_name(&m.file, &file)) {
                continue;
            }
            listed.push(InstalledMod {
                file,
                source: ModSource::Local,
                project_id: None,
                version_id: None,
                enabled,
                present: true,
                dependency: false,
                toggleable: false,
                removable: false,
            });
        }
        Ok(listed)
    }

    /// The recorded entry the launcher may change, by file name.
    fn ours(record: &Record, file: &str) -> Result<usize, ModsOpError> {
        record
            .mods
            .iter()
            .position(|m| {
                same_name(&m.file, file)
                    && is_file_name(&m.file)
                    && [BASE, MODRINTH, PACK].contains(&m.source.as_str())
            })
            .ok_or(ModsOpError::NotAllowed)
    }

    pub fn set_enabled(
        &self,
        identity: Identity<'_>,
        file: &str,
        enabled: bool,
    ) -> Result<(), ModsOpError> {
        let mut record = mods::load(&self.dir, identity)?;
        let index = Self::ours(&record, file)?;
        let path = self.mods_dir().join(&record.mods[index].file);
        let (from, to) = if enabled {
            (disabled(&path), path.clone())
        } else {
            (path.clone(), disabled(&path))
        };
        if from.is_file() {
            let checksum = Checksum::Sha512(record.mods[index].sha512.clone());
            if !has_checksum(&from, &checksum) {
                return Err(ModsOpError::NotAllowed);
            }
            if to.exists() {
                return Err(ModsOpError::NameTaken {
                    file: record.mods[index].file.clone(),
                });
            }
            fs::rename(from, to).map_err(storage)?;
        } else if !to.is_file() {
            return Err(ModsOpError::NotAllowed);
        }
        record.mods[index].enabled = enabled;
        mods::save(&self.dir, &record)?;
        Ok(())
    }

    /// Only for what was added from Modrinth: a base mod would come back, and a local one is the
    /// player's.
    pub fn remove(&self, identity: Identity<'_>, file: &str) -> Result<Removed, ModsOpError> {
        let mut record = mods::load(&self.dir, identity)?;
        let index = Self::ours(&record, file)?;
        if record.mods[index].source != MODRINTH {
            return Err(ModsOpError::NotAllowed);
        }
        let entry = record.mods.remove(index);
        let path = self.mods_dir().join(&entry.file);
        let checksum = Checksum::Sha512(entry.sha512);
        let mut kept_file = false;
        for candidate in [disabled(&path), path] {
            if !candidate.is_file() {
                continue;
            }
            if has_checksum(&candidate, &checksum) {
                fs::remove_file(candidate).map_err(storage)?;
            } else {
                kept_file = true;
            }
        }
        mods::save(&self.dir, &record)?;
        Ok(Removed { kept_file })
    }

    /// Everything adding `project` takes, or why it cannot be done. Nothing is written.
    /// `version` is the one the player chose; without it, the best one is taken.
    pub async fn resolve(
        &self,
        modrinth: &Modrinth,
        minecraft: &str,
        project: &str,
        version: Option<&str>,
    ) -> Result<Resolution, ModsOpError> {
        let present = self.present_projects()?;
        if present.contains_key(project) {
            return Err(ModsOpError::AlreadyInstalled);
        }
        let name_of = async |project: &str| {
            let title = modrinth.title(project).await;
            title.unwrap_or_else(|| project.to_owned())
        };
        let mut chosen: Vec<(ModVersion, bool)> = Vec::new();
        let mut disabled_dependencies = Vec::new();
        let mut incompatible = Vec::new();
        // Requirements pinned to a version go first, so a later unpinned one finds them chosen.
        let mut wanted = std::collections::VecDeque::from([Want {
            project: Some(project.to_owned()),
            version: version.map(str::to_owned),
            may_be_for_another_loader: false,
        }]);
        let mut seen = HashSet::new();
        while let Some(want) = wanted.pop_front() {
            if !seen.insert(want.clone()) {
                continue;
            }
            if seen.len() > MAX_REQUIREMENTS {
                return Err(ModsOpError::TooMany);
            }
            let may_be_for_another_loader = want.may_be_for_another_loader;
            let (project, pinned) = match (want.project, want.version) {
                (Some(project), version) => (project, version.map(Pinned::Id)),
                (None, Some(version)) => {
                    let version = modrinth.version(&version, minecraft).await?;
                    (version.project_id.clone(), Some(Pinned::Loaded(version)))
                }
                (None, None) => {
                    return Err(ModsOpError::InvalidResponse {
                        message: "a requirement that names no mod".to_owned(),
                    });
                }
            };
            let have = chosen
                .iter()
                .find(|(version, _)| version.project_id == project)
                .map(|(version, _)| version.id.as_str())
                .or_else(|| present.get(&project).map(|p| p.version.as_str()));
            if let Some(have) = have {
                if pinned.as_ref().is_some_and(|pinned| pinned.id() != have) {
                    return Err(ModsOpError::VersionConflict {
                        name: name_of(&project).await,
                    });
                }
                if let Some(installed) = present.get(&project)
                    && !installed.enabled
                    && !disabled_dependencies.contains(&installed.file)
                {
                    disabled_dependencies.push(installed.file.clone());
                }
                continue;
            }
            if chosen.len() == MAX_MODS_AT_ONCE {
                return Err(ModsOpError::TooMany);
            }
            let version = match pinned {
                Some(Pinned::Loaded(version)) => version,
                Some(Pinned::Id(id)) => modrinth.version(&id, minecraft).await?,
                None => match modrinth.best_version(&project, minecraft).await? {
                    Some(version) => version,
                    None if may_be_for_another_loader
                        && modrinth.never_supports_fabric(&project).await =>
                    {
                        continue;
                    }
                    None => {
                        return Err(ModsOpError::NoCompatibleVersion {
                            name: name_of(&project).await,
                        });
                    }
                },
            };
            if version.project_id != project {
                return Err(ModsOpError::InvalidResponse {
                    message: "a requirement that points at another mod".to_owned(),
                });
            }
            for dependency in &version.dependencies {
                match dependency.kind {
                    DependencyKind::Required => {
                        let want = Want {
                            project: dependency.project_id.clone(),
                            version: dependency.version_id.clone(),
                            may_be_for_another_loader: version.serves_other_loaders,
                        };
                        if want.version.is_some() {
                            wanted.push_front(want);
                        } else {
                            wanted.push_back(want);
                        }
                    }
                    DependencyKind::Incompatible => {
                        incompatible.push((project.clone(), dependency.clone()));
                    }
                    DependencyKind::Optional | DependencyKind::Embedded => {}
                }
            }
            let is_dependency = !chosen.is_empty();
            chosen.push((version, is_dependency));
        }
        for (declared_by, other) in incompatible {
            let clashes = |id: &str, version: &str| match (&other.project_id, &other.version_id) {
                (project, Some(wrong)) => {
                    wrong == version && project.as_deref().is_none_or(|p| p == id)
                }
                (Some(project), None) => project == id,
                (None, None) => false,
            };
            let with = present
                .iter()
                .filter(|(_, installed)| installed.enabled)
                .map(|(id, installed)| (id.as_str(), installed.version.as_str()))
                .chain(
                    chosen
                        .iter()
                        .map(|(v, _)| (v.project_id.as_str(), v.id.as_str())),
                )
                .find(|(id, version)| *id != declared_by && clashes(id, version));
            if let Some((with, _)) = with {
                return Err(ModsOpError::Incompatible {
                    name: name_of(&declared_by).await,
                    with: name_of(with).await,
                });
            }
        }
        self.check_names(&chosen)?;
        Ok(Resolution {
            versions: chosen,
            disabled_dependencies,
            is_version_chosen: version.is_some(),
        })
    }

    /// By project id: everything recorded, and the base mods still to be downloaded.
    fn present_projects(&self) -> Result<HashMap<String, Present>, ModsOpError> {
        let mut present = HashMap::new();
        for base in &self.base {
            present.insert(
                base.project_id.clone(),
                Present {
                    version: base.version_id.clone(),
                    file: base.file.clone(),
                    enabled: self.state(&base.file).unwrap_or(true),
                },
            );
        }
        for entry in mods::entries(&self.dir)? {
            let state = self.state(&entry.file);
            // A recorded file that is gone does not satisfy anything, and neither does one
            // whose project is unknown.
            if entry.project_id.is_empty() || (entry.source != BASE && state.is_none()) {
                continue;
            }
            present.insert(
                entry.project_id,
                Present {
                    version: entry.version_id,
                    enabled: state.unwrap_or(true),
                    file: entry.file,
                },
            );
        }
        Ok(present)
    }

    /// No new file may take the place of one that is there, belongs to the record or will arrive.
    fn check_names(&self, chosen: &[(ModVersion, bool)]) -> Result<(), ModsOpError> {
        let mut taken: Vec<String> = files_in(&self.mods_dir())?
            .into_iter()
            .map(|(name, _)| name)
            .collect();
        taken.extend(self.base.iter().map(|m| m.file.clone()));
        taken.extend(
            mods::entries(&self.dir)?
                .into_iter()
                .filter(|m| self.state(&m.file).is_some() || m.source == BASE)
                .map(|m| m.file),
        );
        for (version, _) in chosen {
            if taken.iter().any(|name| same_name(name, &version.file)) {
                return Err(ModsOpError::NameTaken {
                    file: version.file.clone(),
                });
            }
            taken.push(version.file.clone());
        }
        Ok(())
    }

    /// Downloads into a staging folder and moves into `mods/` only once everything has arrived and
    /// been verified, so a failure or a cancel leaves `mods/` as it was.
    pub async fn apply(
        &self,
        modrinth: &Modrinth,
        identity: Identity<'_>,
        resolution: Resolution,
    ) -> Result<Added, ModsOpError> {
        let staging = self.dir.join(STAGING);
        clear(&staging)?;
        fs::create_dir_all(&staging).map_err(storage)?;
        let outcome = self
            .stage_and_place(modrinth, identity, resolution, &staging)
            .await;
        // Best effort: it is cleared again before the next use.
        let _ = clear(&staging);
        outcome
    }

    async fn stage_and_place(
        &self,
        modrinth: &Modrinth,
        identity: Identity<'_>,
        resolution: Resolution,
        staging: &Path,
    ) -> Result<Added, ModsOpError> {
        let total = resolution.versions.iter().map(|(v, _)| v.size).sum();
        let free = fs4::available_space(staging).map_err(storage)?;
        require_space(total, free)?;
        let fetcher = modrinth.file_fetcher()?;
        for (version, _) in &resolution.versions {
            let download = Download {
                url: version.url.clone(),
                dest: staging.join(&version.file),
                checksum: Checksum::Sha512(version.sha512.clone()),
                size: version.size,
            };
            fetcher.file(&download, &|_| {}).await?;
        }
        // Again, now that the downloads are over: the player may have dropped a file in meanwhile.
        self.check_names(&resolution.versions)?;

        let before = mods::load(&self.dir, identity)?;
        let mut record = before.clone();
        for (version, is_dependency) in &resolution.versions {
            // An earlier entry for the project, or for the name, can only be one whose file is
            // gone.
            record.mods.retain(|m| {
                m.source == BASE
                    || (m.project_id != version.project_id && !same_name(&m.file, &version.file))
            });
            record.mods.push(ModEntry {
                file: version.file.clone(),
                source: MODRINTH.to_owned(),
                project_id: version.project_id.clone(),
                version_id: version.id.clone(),
                sha512: version.sha512.clone(),
                enabled: true,
                dependency: *is_dependency,
            });
        }
        // Recorded before moving: a cut here leaves entries without files, never files that
        // nothing claims.
        mods::save(&self.dir, &record)?;
        fs::create_dir_all(self.mods_dir()).map_err(storage)?;
        let mut placed = Vec::new();
        // The mod asked for goes last: after a cut it is not there without what it requires, and
        // adding it again works.
        for (version, _) in resolution.versions.iter().rev() {
            let dest = self.mods_dir().join(&version.file);
            // A rename replaces what is there. Only the disk knows every name it takes for this
            // one, so it is asked right before.
            let moved = if dest.exists() || disabled(&dest).exists() {
                Err(ModsOpError::NameTaken {
                    file: version.file.clone(),
                })
            } else {
                fs::rename(staging.join(&version.file), &dest).map_err(storage)
            };
            if let Err(error) = moved {
                mods::save(&self.dir, &rolled_back(before, record, &placed))?;
                return Err(error);
            }
            placed.push((dest, version.project_id.clone()));
        }
        let files = |keep: &dyn Fn(&ModVersion) -> bool| {
            resolution
                .versions
                .iter()
                .filter(|(v, _)| keep(v))
                .map(|(v, _)| v.file.clone())
                .collect()
        };
        // What the player picked by hand is no surprise, whatever its channel.
        let picked = resolution
            .versions
            .first()
            .filter(|_| resolution.is_version_chosen)
            .map(|(v, _)| v.id.as_str());
        Ok(Added {
            files: files(&|_| true),
            prereleases: files(&|v| v.channel != Channel::Release && picked != Some(v.id.as_str())),
            disabled_dependencies: resolution.disabled_dependencies,
        })
    }
}

/// Takes back what was placed and returns the record to keep: the one from before, plus the entry
/// of any file that could not be taken back, so that the launcher can still manage it.
fn rolled_back(mut before: Record, after: Record, placed: &[(PathBuf, String)]) -> Record {
    for (file, project) in placed {
        let gone = match fs::remove_file(file) {
            Ok(()) => true,
            Err(error) => error.kind() == io::ErrorKind::NotFound,
        };
        if !gone {
            before
                .mods
                .retain(|m| m.source == BASE || &m.project_id != project);
            let kept = after
                .mods
                .iter()
                .filter(|m| m.source != BASE && &m.project_id == project);
            before.mods.extend(kept.cloned());
        }
    }
    before
}

fn clear(staging: &Path) -> Result<(), ModsOpError> {
    match fs::remove_dir_all(staging) {
        Err(error) if error.kind() != io::ErrorKind::NotFound => Err(storage(error)),
        _ => Ok(()),
    }
}

/// A requirement still to be looked at.
#[derive(Clone, PartialEq, Eq, Hash)]
struct Want {
    project: Option<String>,
    version: Option<String>,
    may_be_for_another_loader: bool,
}

enum Pinned {
    Id(String),
    Loaded(ModVersion),
}

impl Pinned {
    fn id(&self) -> &str {
        match self {
            Self::Id(id) => id,
            Self::Loaded(version) => &version.id,
        }
    }
}

struct Present {
    version: String,
    file: String,
    enabled: bool,
}

/// What [`ModFolder::apply`] will add.
#[derive(Debug)]
pub struct Resolution {
    /// The mod asked for, then its requirements; the flag says which are requirements.
    versions: Vec<(ModVersion, bool)>,
    disabled_dependencies: Vec<String>,
    is_version_chosen: bool,
}
