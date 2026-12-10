//! The mods of the Fabric targets, seen through the service so that no mod changes under a game.

use std::path::Path;
use std::sync::Arc;

use super::{Changing, FolderBusy, GameService};
use crate::game::carry_over::carry_over;
use crate::game::fabric::manage::{Added, InstalledMod, ModFolder, ModsOpError, Removed};
use crate::game::fabric::mods::Identity;
use crate::game::modpack::INSTANCE_MODE;
use crate::game::mojang::install::InstallLock;
use crate::game::supervisor::GameStatus;
use crate::game::target::{LaunchTarget, PackId, PlayTarget};
use crate::modrinth::{ProjectPage, SearchPage, VersionSummary};

struct Target {
    folder: ModFolder,
    minecraft: String,
    mode: &'static str,
    id: String,
    loader: String,
    /// The modpack whose folder this is.
    pack: Option<PackId>,
}

impl Target {
    fn identity(&self) -> Identity<'_> {
        Identity {
            id: &self.id,
            minecraft: &self.minecraft,
            mode: self.mode,
            loader: &self.loader,
        }
    }
}

/// Whether a game is running in the instance, also one this process did not start. Minecraft keeps
/// its log open the whole session, and Windows refuses to open exclusively a file someone has open.
#[cfg(windows)]
pub(super) fn game_has_open(dir: &Path) -> bool {
    use std::os::windows::fs::OpenOptionsExt;
    const SHARING_VIOLATION: i32 = 32;

    let opened = std::fs::OpenOptions::new()
        .read(true)
        .share_mode(0)
        .open(dir.join("logs/latest.log"));
    matches!(opened, Err(error) if error.raw_os_error() == Some(SHARING_VIOLATION))
}

#[cfg(not(windows))]
pub(super) fn game_has_open(_dir: &Path) -> bool {
    false
}

/// What a mod change does to the files a game may be using.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum Change {
    /// Only new files: nothing a running game holds is touched, and it loads them the next time.
    Adds,
    /// Renames or deletes a jar, which a running game has open.
    Edits,
}

/// A launch under way is preparing a mods folder. A running game does not forbid changes by itself:
/// whether it is using the instance being changed is told by its log, see `claim`.
fn forbids_mod_changes(status: &GameStatus) -> bool {
    matches!(status, GameStatus::Starting)
}

fn failed(error: tokio::task::JoinError) -> ModsOpError {
    ModsOpError::Storage {
        message: error.to_string(),
    }
}

impl GameService {
    fn mod_target(&self, target: PlayTarget) -> Result<Target, ModsOpError> {
        match target {
            PlayTarget::Fixed(target) => self.fixed_mod_target(target),
            PlayTarget::Pack(pack) => self.pack_mod_target(pack),
        }
    }

    fn pack_mod_target(&self, pack: PackId) -> Result<Target, ModsOpError> {
        let vanilla = self.vanilla.as_ref().ok_or(ModsOpError::NoModsForTarget)?;
        let record = self
            .pack_record(&pack)
            .map_err(|_| ModsOpError::NoModsForTarget)?;
        Ok(Target {
            folder: ModFolder {
                dir: pack.instance_dir(&vanilla.data_dir),
                base: Vec::new(),
            },
            minecraft: record.minecraft,
            mode: INSTANCE_MODE,
            id: pack.folder_name(),
            loader: record.loader_version,
            pack: Some(pack),
        })
    }

    fn fixed_mod_target(&self, target: LaunchTarget) -> Result<Target, ModsOpError> {
        let (Some(vanilla), Some(minecraft), Some(mode)) = (
            &self.vanilla,
            target.downloaded_version(),
            target.fabric_mode(),
        ) else {
            return Err(ModsOpError::NoModsForTarget);
        };
        let base = self.base_mods(target);
        Ok(Target {
            folder: ModFolder {
                dir: target.instance_dir(&vanilla.data_dir),
                base,
            },
            minecraft,
            mode,
            id: target.id(),
            loader: self.fabric.loader.clone(),
            pack: None,
        })
    }

    /// Reserves the game folders: no launch or import starts until the result is dropped. A launch
    /// does the opposite order, flag after status, so at least one of the two sees the other.
    pub(super) fn begin_change(&self) -> Result<Changing<'_>, FolderBusy> {
        self.begin_change_unless(|status| {
            matches!(status, GameStatus::Starting | GameStatus::Running { .. })
        })
    }

    fn begin_change_unless(
        &self,
        forbids: impl FnOnce(&GameStatus) -> bool,
    ) -> Result<Changing<'_>, FolderBusy> {
        use std::sync::atomic::Ordering;

        if self.changing_folder.swap(true, Ordering::SeqCst) {
            return Err(FolderBusy::AlreadyChanging);
        }
        let changing = Changing(&self.changing_folder);
        if forbids(&self.supervisor.status()) {
            return Err(FolderBusy::GameRunning);
        }
        Ok(changing)
    }

    /// The right to change the target's mods, held until it is dropped. Never waits: another copy
    /// of the launcher installing or starting a game is `Busy`, and so is editing the mods of an
    /// instance a game is using.
    async fn claim(&self, target: &Target, change: Change) -> Result<InstallLock, ModsOpError> {
        let vanilla = self.vanilla.as_ref().ok_or(ModsOpError::NoModsForTarget)?;
        let lock = vanilla.installer.try_lock()?.ok_or(ModsOpError::Busy)?;
        // After the lock: a launch keeps it until its game has had time to open the log.
        if change == Change::Edits && game_has_open(&target.folder.dir) {
            return Err(ModsOpError::Busy);
        }
        // Also after it: the pack could have been removed meanwhile.
        if let Some(pack) = &target.pack {
            self.pack_record(pack)
                .map_err(|_| ModsOpError::NoModsForTarget)?;
        }
        // Under the lock and before the change writes anything in the folder.
        // The copy can be long: worlds come with it.
        let (data_dir, id) = (vanilla.data_dir.clone(), target.id.clone());
        tokio::task::spawn_blocking(move || carry_over(&data_dir, &id))
            .await
            .map_err(failed)?
            .map_err(|error| ModsOpError::Storage {
                message: error.to_string(),
            })?;
        Ok(lock)
    }

    pub async fn mods_search(
        &self,
        target: impl Into<PlayTarget>,
        query: &str,
        offset: u32,
    ) -> Result<SearchPage, ModsOpError> {
        let target = self.mod_target(target.into())?;
        Ok(self
            .modrinth
            .search(&target.minecraft, query, offset)
            .await?)
    }

    pub async fn mods_list(
        self: &Arc<Self>,
        target: impl Into<PlayTarget>,
    ) -> Result<Vec<InstalledMod>, ModsOpError> {
        let target = self.mod_target(target.into())?;
        tokio::task::spawn_blocking(move || target.folder.list())
            .await
            .map_err(failed)?
    }

    /// The page of a mod or a modpack.
    pub async fn project_page(&self, project: &str) -> Result<ProjectPage, ModsOpError> {
        Ok(self.modrinth.page(project).await?)
    }

    /// The versions of a project for any Minecraft the launcher plays mods on.
    pub async fn project_versions(
        &self,
        project: &str,
    ) -> Result<Vec<VersionSummary>, ModsOpError> {
        Ok(self.modrinth.versions(project).await?)
    }

    /// Adds the best version of a Modrinth project with everything it requires.
    pub async fn mods_install(
        &self,
        target: impl Into<PlayTarget>,
        project: &str,
    ) -> Result<Added, ModsOpError> {
        self.mods_install_version(target, project, None).await
    }

    /// The same, with the version the player chose.
    pub async fn mods_install_version(
        &self,
        target: impl Into<PlayTarget>,
        project: &str,
        version: Option<&str>,
    ) -> Result<Added, ModsOpError> {
        let target = self.mod_target(target.into())?;
        let _changing = self
            .begin_change_unless(forbids_mod_changes)
            .map_err(|_| ModsOpError::Busy)?;
        let _lock = self.claim(&target, Change::Adds).await?;
        let resolution = target
            .folder
            .resolve(&self.modrinth, &target.minecraft, project, version)
            .await?;
        target
            .folder
            .apply(&self.modrinth, target.identity(), resolution)
            .await
    }

    pub async fn mods_set_enabled(
        self: &Arc<Self>,
        target: impl Into<PlayTarget>,
        file: &str,
        enabled: bool,
    ) -> Result<(), ModsOpError> {
        let target = self.mod_target(target.into())?;
        let _changing = self
            .begin_change_unless(forbids_mod_changes)
            .map_err(|_| ModsOpError::Busy)?;
        let _lock = self.claim(&target, Change::Edits).await?;
        let file = file.to_owned();
        tokio::task::spawn_blocking(move || {
            target.folder.set_enabled(target.identity(), &file, enabled)
        })
        .await
        .map_err(failed)?
    }

    pub async fn mods_remove(
        self: &Arc<Self>,
        target: impl Into<PlayTarget>,
        file: &str,
    ) -> Result<Removed, ModsOpError> {
        let target = self.mod_target(target.into())?;
        let _changing = self
            .begin_change_unless(forbids_mod_changes)
            .map_err(|_| ModsOpError::Busy)?;
        let _lock = self.claim(&target, Change::Edits).await?;
        let file = file.to_owned();
        tokio::task::spawn_blocking(move || target.folder.remove(target.identity(), &file))
            .await
            .map_err(failed)?
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::game::mojang::fetch::Endpoints;

    #[test]
    fn only_a_launch_under_way_forbids_every_mod_change() {
        assert!(forbids_mod_changes(&GameStatus::Starting));
        assert!(!forbids_mod_changes(&GameStatus::Running {
            pid: 1,
            started_at: 0
        }));
        assert!(!forbids_mod_changes(&GameStatus::Idle));
    }

    #[tokio::test]
    async fn no_mod_changes_while_a_game_is_starting() {
        let data = tempfile::tempdir().unwrap();
        let service = super::super::tests::service_with(|service| {
            service.with_vanilla(data.path().to_owned(), Endpoints::mojang())
        });
        let _reservation = service.supervisor.begin().unwrap();
        let target = LaunchTarget::FABRIC_263;

        let install = service.mods_install(target, "AAA").await.map(|_| ());
        let toggle = service.mods_set_enabled(target, "a.jar", false).await;
        let remove = service.mods_remove(target, "a.jar").await.map(|_| ());

        for outcome in [install, toggle, remove] {
            assert_eq!(outcome, Err(ModsOpError::Busy));
        }
        assert!(!data.path().join("instances").exists());
    }
}
