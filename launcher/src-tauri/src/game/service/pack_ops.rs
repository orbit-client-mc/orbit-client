//! Modpacks as the window sees them: searching, listing, installing and removing.

use std::fs;
use std::io;
use std::path::Path;
use std::sync::{Arc, Mutex, PoisonError};
use std::time::SystemTime;

use serde::Serialize;
use tokio::sync::watch;

use super::GameService;
use super::mod_ops::game_has_open;
use crate::game::GameError;
use crate::game::modpack::error::PackError;
use crate::game::modpack::install::{Cancel, Installation, PackProgress};
use crate::game::modpack::java_for;
use crate::game::modpack::record::{self, PackRecord, RecordError};
use crate::game::modpack::remove::{self, PackRemoved};
use crate::game::mojang::install::Installer;
use crate::game::sandbox;
use crate::game::target::{PackId, PlayTarget};
use crate::modrinth::SearchPage;
use crate::settings::SavedSettings;

/// An installed modpack, or a pack folder that cannot be played.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct PackSummary {
    /// The Modrinth project: the pack is chosen as `pack:<id>`.
    pub id: String,
    pub name: Option<String>,
    pub version_number: Option<String>,
    pub minecraft: Option<String>,
    pub icon_url: Option<String>,
    /// Why it cannot be played; its other fields are empty then.
    pub problem: Option<RecordError>,
}

impl From<PackRecord> for PackSummary {
    fn from(record: PackRecord) -> Self {
        Self {
            id: record.project_id,
            name: Some(record.name),
            version_number: Some(record.version_number),
            minecraft: Some(record.minecraft),
            icon_url: record.icon_url,
            problem: None,
        }
    }
}

impl PackSummary {
    fn unusable(id: &str, problem: RecordError) -> Self {
        Self {
            id: id.to_owned(),
            name: None,
            version_number: None,
            minecraft: None,
            icon_url: None,
            problem: Some(problem),
        }
    }
}

/// What an install ends with.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct PackInstalled {
    pub pack: PackSummary,
    /// Files of the pack that were left out: programs that run on a double click, and files only
    /// the launcher writes.
    pub skipped_files: usize,
}

/// The one install this launcher may be running, and the way to stop it.
pub(super) type InstallSlot = Mutex<Option<watch::Sender<bool>>>;

/// Frees the slot when the install ends, however it ends.
struct Slot<'a>(&'a InstallSlot);

impl Drop for Slot<'_> {
    fn drop(&mut self) {
        *self.0.lock().unwrap_or_else(PoisonError::into_inner) = None;
    }
}

fn supported(minecraft: &str) -> Result<u32, PackError> {
    java_for(minecraft).ok_or_else(|| PackError::UnsupportedMinecraft {
        minecraft: minecraft.to_owned(),
    })
}

fn failed(error: tokio::task::JoinError) -> PackError {
    PackError::Storage {
        message: error.to_string(),
    }
}

/// Every `pack-<id>` folder, by the exact name it has on disk.
fn list(data_dir: &Path) -> Result<Vec<PackSummary>, PackError> {
    let disk = |error: io::Error| PackError::Storage {
        message: error.to_string(),
    };
    let entries = match fs::read_dir(data_dir.join("instances")) {
        Ok(entries) => entries,
        Err(error) if error.kind() == io::ErrorKind::NotFound => return Ok(Vec::new()),
        Err(error) => return Err(disk(error)),
    };
    let mut packs = Vec::new();
    for entry in entries {
        let entry = entry.map_err(disk)?;
        // A link is not a folder of ours.
        if !entry.file_type().map_err(disk)?.is_dir() {
            continue;
        }
        let name = entry.file_name();
        let Some(pack) = name
            .to_str()
            .and_then(|name| name.strip_prefix("pack-"))
            .and_then(PackId::new)
        else {
            continue;
        };
        packs.push(match record::load(&entry.path(), pack.project_id()) {
            Ok(record) => record.into(),
            Err(problem) => PackSummary::unusable(pack.project_id(), problem),
        });
    }
    packs.sort_by_cached_key(|pack| {
        let name = pack.name.as_deref().unwrap_or_default().to_lowercase();
        (pack.problem.is_some(), name, pack.id.clone())
    });
    Ok(packs)
}

impl GameService {
    fn installing(&self) -> std::sync::MutexGuard<'_, Option<watch::Sender<bool>>> {
        self.installing_pack
            .lock()
            .unwrap_or_else(PoisonError::into_inner)
    }

    /// Fabric modpacks on Modrinth for `minecraft`.
    pub async fn packs_search(
        &self,
        minecraft: &str,
        query: &str,
        offset: u32,
    ) -> Result<SearchPage, PackError> {
        supported(minecraft)?;
        Ok(self.modrinth.search_packs(minecraft, query, offset).await?)
    }

    pub async fn packs_list(self: &Arc<Self>) -> Result<Vec<PackSummary>, PackError> {
        let Some(vanilla) = &self.vanilla else {
            return Ok(Vec::new());
        };
        let data_dir = vanilla.data_dir.clone();
        let packs = tokio::task::spawn_blocking(move || list(&data_dir))
            .await
            .map_err(failed)?;
        // What a removal could not delete goes now, without making the list wait for it.
        let instances = vanilla.data_dir.join("instances");
        drop(tokio::task::spawn_blocking(move || {
            remove::sweep(&instances)
        }));
        packs
    }

    /// Installs the newest version of a Modrinth modpack for `minecraft`. It does not stop
    /// anything from being played while it downloads.
    pub async fn packs_install(
        self: &Arc<Self>,
        project: &str,
        minecraft: &str,
        progress: &(dyn Fn(PackProgress) + Send + Sync),
    ) -> Result<PackInstalled, PackError> {
        self.packs_install_version(project, minecraft, None, progress)
            .await
    }

    /// The same, with the version the player chose.
    pub async fn packs_install_version(
        self: &Arc<Self>,
        project: &str,
        minecraft: &str,
        version: Option<&str>,
        progress: &(dyn Fn(PackProgress) + Send + Sync),
    ) -> Result<PackInstalled, PackError> {
        let pack = PackId::new(project).ok_or_else(|| PackError::InvalidResponse {
            message: "malformed project id".to_owned(),
        })?;
        let major = supported(minecraft)?;
        let vanilla = self.vanilla.as_ref().ok_or_else(|| PackError::Storage {
            message: "this launcher cannot download games".to_owned(),
        })?;

        let (stop, stopped) = watch::channel(false);
        {
            let mut installing = self.installing();
            if installing.is_some() {
                return Err(PackError::Busy);
            }
            *installing = Some(stop);
        }
        let _slot = Slot(&self.installing_pack);

        // Java first: without it, everything would be downloaded for nothing.
        let this = Arc::clone(self);
        tokio::task::spawn_blocking(move || this.require_java(major))
            .await
            .map_err(failed)?
            .map_err(|error| match error {
                GameError::JavaNotFound { major } => PackError::JavaNotFound { major },
                other => PackError::Storage {
                    message: other.to_string(),
                },
            })?;

        let installation = Installation {
            data_dir: &vanilla.data_dir,
            modrinth: &self.modrinth,
            fabric: &self.fabric_endpoints,
            installer: &vanilla.installer,
            progress,
        };
        let done = installation
            .run(&pack, minecraft, version, Cancel(stopped))
            .await?;
        Ok(PackInstalled {
            pack: done.record.into(),
            skipped_files: done.skipped,
        })
    }

    /// Removes a pack, or a damaged pack folder, keeping its worlds and screenshots. Refused
    /// under the same conditions as a change to its mods.
    pub async fn packs_remove(self: &Arc<Self>, project: &str) -> Result<PackRemoved, PackError> {
        let pack = PackId::new(project).ok_or(PackError::NotInstalled)?;
        let this = Arc::clone(self);
        tokio::task::spawn_blocking(move || this.remove_pack(&pack))
            .await
            .map_err(failed)?
    }

    fn remove_pack(&self, pack: &PackId) -> Result<PackRemoved, PackError> {
        let vanilla = self.vanilla.as_ref().ok_or(PackError::NotInstalled)?;
        let removed = self.detach_pack(&vanilla.data_dir, &vanilla.installer, pack)?;
        // The pack is gone already: deleting what is left of it keeps nothing else waiting.
        remove::sweep(&vanilla.data_dir.join("instances"));
        Ok(removed)
    }

    /// Takes the pack's folder out of use, which is all that needs the folder to be free.
    fn detach_pack(
        &self,
        data_dir: &Path,
        installer: &Installer,
        pack: &PackId,
    ) -> Result<PackRemoved, PackError> {
        // No launch starts here until this is done, and none is running.
        let _changing = self.begin_change().map_err(|_| PackError::GameRunning)?;
        // Nor in another launcher, which holds the lock until its game is up.
        let _lock = installer.try_lock()?.ok_or(PackError::GameRunning)?;
        let folder =
            remove::find(&data_dir.join("instances"), pack)?.ok_or(PackError::NotInstalled)?;
        if game_has_open(&folder) {
            return Err(PackError::GameRunning);
        }
        let removed = remove::remove(data_dir, &folder, pack, SystemTime::now())?;
        // Its grants went with the folder; the AppContainer profile is all that is left of it.
        if let Err(error) = sandbox::delete(&sandbox::name_for(&folder)) {
            eprintln!(
                "could not remove the container of {}: {error}",
                folder.display()
            );
        }
        Ok(removed)
    }

    /// Whether the pack is there to be played.
    pub async fn has_pack(self: &Arc<Self>, pack: &PackId) -> bool {
        let (this, pack) = (Arc::clone(self), pack.clone());
        tokio::task::spawn_blocking(move || this.pack_record(&pack).is_ok())
            .await
            .unwrap_or(false)
    }

    /// What to show of the saved settings: a choice of a modpack that is no longer there counts as
    /// no choice. The file keeps it.
    pub async fn usable_settings(self: &Arc<Self>, mut saved: SavedSettings) -> SavedSettings {
        if let Some(PlayTarget::Pack(pack)) = &saved.target
            && !self.has_pack(pack).await
        {
            saved.target = None;
        }
        saved
    }

    /// Returns whether there was an install to stop.
    pub fn packs_install_cancel(&self) -> bool {
        self.installing()
            .as_ref()
            .is_some_and(|stop| stop.send(true).is_ok())
    }
}
