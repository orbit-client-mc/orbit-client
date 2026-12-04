//! The 1.8.9 client on a PC without this repository's build: the pinned files of
//! [`LegacyPack`](crate::game::sources::published::LegacyPack) and Orbit's jar from the newest
//! release, downloaded into `shared/` and started like the local build.

use std::future::Future;
use std::path::PathBuf;
use std::sync::Arc;

use tokio::sync::oneshot;

use super::{GameService, Readiness, task_failed};
use crate::auth::{AuthError, MinecraftSession};
use crate::game::GameError;
use crate::game::command::{self, LaunchCommand, LaunchInputs};
use crate::game::java;
use crate::game::mojang::install::InstallLock;
use crate::game::sources::published;
use crate::game::target::LaunchTarget;

impl GameService {
    fn shared_dir(&self) -> Result<PathBuf, GameError> {
        Ok(self.vanilla()?.data_dir.join("shared"))
    }

    /// Whether a launch would find everything in place. Cheap: nothing is hashed.
    fn published_in_place(&self) -> bool {
        let (Ok(shared), Some(jar)) = (self.shared_dir(), self.orbit_jar(&self.legacy.minecraft))
        else {
            return false;
        };
        let orbit_there = published::orbit_download(&shared, &jar)
            .is_ok_and(|file| std::fs::metadata(&file.dest).is_ok_and(|m| m.len() == file.size));
        let vanilla = self.vanilla().ok();
        orbit_there
            && vanilla.is_some_and(|v| v.installer.is_installed(&LaunchTarget::Orbit189.id()))
            && self.legacy.is_in_place(&shared)
    }

    pub(super) async fn published_readiness(self: &Arc<Self>) -> Readiness {
        let this = Arc::clone(self);
        let checked = tokio::task::spawn_blocking(move || {
            let major = java::REQUIRED_MAJOR;
            let java = this.java(major);
            let mut problems = Vec::new();
            if java.is_none() {
                problems.push(GameError::JavaNotFound {
                    major: java::to_install(major),
                });
            }
            if let Err(error) = this.vanilla() {
                problems.push(error);
            }
            (java, this.published_in_place(), problems)
        })
        .await;
        let (java, installed, problems) = checked.unwrap_or_else(|error| {
            let problem = GameError::Instance {
                message: error.to_string(),
            };
            (None, false, vec![problem])
        });
        Readiness {
            target: LaunchTarget::Orbit189.into(),
            minecraft: Some(self.legacy.minecraft.clone()),
            java_major: java::REQUIRED_MAJOR,
            installed: Some(installed),
            java,
            jar: None,
            problems,
            instance_dir: self.instance.dir().to_string_lossy().into_owned(),
        }
    }

    /// Downloads what is missing, then builds the command. The install lock it returns stays taken
    /// until the game is up, as for a downloaded version.
    pub(super) async fn prepare_published<F, Fut>(
        self: &Arc<Self>,
        jvm_args: Vec<String>,
        cancelled: oneshot::Receiver<()>,
        fetch_session: F,
    ) -> Result<(LaunchCommand, InstallLock), GameError>
    where
        F: FnOnce() -> Fut,
        Fut: Future<Output = Result<MinecraftSession, AuthError>>,
    {
        let vanilla = self.vanilla()?;
        let shared = vanilla.data_dir.join("shared");
        let minecraft = self.legacy.minecraft.clone();
        let installing = async {
            // Java first: without it, the download would be for nothing.
            let this = Arc::clone(self);
            let java = tokio::task::spawn_blocking(move || this.require_java(java::REQUIRED_MAJOR))
                .await
                .map_err(task_failed)??;
            // A release without a jar for this version leaves the kept one in place.
            let newest = self
                .newest_orbit_release(&minecraft, "")
                .await
                .filter(|newest| newest.jar.is_some());
            let orbit = match &newest {
                Some(newest) => newest.jar.clone(),
                None => self.orbit_jar(&minecraft),
            }
            .ok_or_else(|| GameError::ClientUnavailable {
                message: "no release could be read, and none was downloaded before".to_owned(),
            })?;

            let lock = vanilla.installer.lock().await?;
            let orbit_file = published::orbit_download(&shared, &orbit)?;
            let orbit_path = orbit_file.dest.clone();
            let mut files = self.legacy.downloads(&shared)?;
            files.push(orbit_file);
            let mut origins = self.legacy.origins();
            if let Some(source) = &self.orbit_release {
                origins.extend(source.origins.iter().cloned());
            }
            vanilla
                .installer
                .install_pinned(
                    &lock,
                    &LaunchTarget::Orbit189.id(),
                    files,
                    &self.legacy.asset_index,
                    &origins,
                    &|progress| self.supervisor.progress(&progress),
                )
                .await?;
            let (pack, at) = (self.legacy.clone(), shared.clone());
            let game_files = tokio::task::spawn_blocking(move || {
                pack.extract_mappings(&at)
                    .map_err(|error| GameError::Instance {
                        message: format!("could not read the intermediary mappings: {error}"),
                    })?;
                Ok::<_, GameError>(pack.files(&at)?)
            })
            .await
            .map_err(task_failed)??;
            // Its jar is in place now: from here on it is what a launch without network plays.
            // The older jar goes only once the kept manifest no longer names it.
            if let Some(newest) = newest
                && self
                    .keep_release(vanilla.data_dir.clone(), minecraft.clone(), newest.manifest)
                    .await
            {
                self.remove_older_jars(shared.clone(), minecraft.clone(), orbit.file)
                    .await;
            }
            Ok::<_, GameError>((java, orbit_path, game_files, lock))
        };
        let outcome = tokio::select! {
            outcome = installing => outcome,
            // Dropping the other branch aborts its downloads.
            Ok(()) = cancelled => Err(GameError::InstallCancelled),
        };
        let (java, orbit_path, files, lock) = outcome?;
        // Not interrupted by a cancel: it can be renewing the account's saved login.
        let session = fetch_session().await?;

        let this = Arc::clone(self);
        let command = tokio::task::spawn_blocking(move || -> Result<_, GameError> {
            let prepared = this.instance.prepare(&orbit_path, &files)?;
            command::build(LaunchInputs {
                java: &java,
                files: &files,
                prepared: &prepared,
                instance_dir: this.instance.dir(),
                jvm_args,
                session: &session,
            })
        })
        .await
        .map_err(task_failed)??;
        Ok((command, lock))
    }

    /// Older releases' jars are only disk space once a newer one is in place.
    async fn remove_older_jars(&self, shared: PathBuf, minecraft: String, current: String) {
        let removed = tokio::task::spawn_blocking(move || {
            published::remove_older_orbit_jars(&shared, &minecraft, &current)
        })
        .await;
        if let Ok(Err(error)) = removed {
            let text = format!("could not remove an older Orbit jar: {error}");
            self.supervisor.note(crate::game::log::LogLevel::Warn, text);
        }
    }
}
