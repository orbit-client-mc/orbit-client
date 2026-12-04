//! What a choice that runs a downloaded version means for a launch, whether it is one of the fixed
//! targets or an installed modpack.

use std::path::{Path, PathBuf};
use std::sync::Arc;

use super::{GameService, Readiness, Vanilla, task_failed};
use crate::game::GameError;
use crate::game::fabric::profile::{self, LoaderProfile};
use crate::game::java;
use crate::game::modpack::java_for;
use crate::game::modpack::record::{self, PackRecord, RecordError};
use crate::game::mojang::fetch::{Checksum, Download};
use crate::game::mojang::install::{InstallError, InstallLock, safe_relative};
use crate::game::target::{LaunchTarget, PackId, PlayTarget};

/// A choice that runs a downloaded version.
pub(super) enum Downloaded {
    Fixed {
        target: LaunchTarget,
        version: String,
    },
    Pack {
        pack: PackId,
        record: Box<PackRecord>,
    },
}

impl Downloaded {
    pub(super) fn version(&self) -> &str {
        match self {
            Self::Fixed { version, .. } => version,
            Self::Pack { record, .. } => &record.minecraft,
        }
    }

    pub(super) fn java_major(&self) -> u32 {
        match self {
            Self::Fixed { target, .. } => target.java_major(),
            Self::Pack { record, .. } => pack_java(record),
        }
    }

    pub(super) fn instance_dir(&self, data_dir: &Path) -> PathBuf {
        match self {
            Self::Fixed { target, .. } => target.instance_dir(data_dir),
            Self::Pack { pack, .. } => pack.instance_dir(data_dir),
        }
    }
}

/// What Fabric adds to the downloaded version.
pub(super) struct Loader {
    pub(super) main_class: String,
    pub(super) jvm_args: Vec<String>,
    /// Each at its place in `shared/`.
    pub(super) libraries: Vec<Download>,
}

/// A record only loads with a version a pack can be installed for.
fn pack_java(record: &PackRecord) -> u32 {
    java_for(&record.minecraft).unwrap_or_default()
}

/// The libraries as files to have in `shared/`.
pub(super) fn library_downloads<'a>(
    libraries: impl IntoIterator<Item = &'a crate::game::fabric::pack::PackLibrary>,
    shared: &Path,
) -> Result<Vec<Download>, InstallError> {
    let folder = shared.join("libraries");
    libraries
        .into_iter()
        .map(|library| {
            Ok(Download {
                url: library.url.clone(),
                dest: folder.join(safe_relative(&library.path)?),
                checksum: Checksum::Sha1(library.sha1.clone()),
                size: library.size,
            })
        })
        .collect()
}

fn has_its_size(download: &Download) -> bool {
    std::fs::metadata(&download.dest).is_ok_and(|meta| meta.len() == download.size)
}

pub(super) fn all_have_their_size(downloads: &[Download]) -> bool {
    downloads.iter().all(has_its_size)
}

impl GameService {
    /// The installed modpack's record. It may set a damaged one aside.
    pub(super) fn pack_record(&self, pack: &PackId) -> Result<PackRecord, GameError> {
        let unavailable = |problem| GameError::ModpackUnavailable { problem };
        let vanilla = self
            .vanilla
            .as_ref()
            .ok_or_else(|| unavailable(RecordError::Missing))?;
        record::load(&pack.instance_dir(&vanilla.data_dir), pack.project_id()).map_err(unavailable)
    }

    pub(super) async fn pack_readiness(self: &Arc<Self>, pack: PackId) -> Readiness {
        let (this, wanted) = (Arc::clone(self), pack.clone());
        let checked = tokio::task::spawn_blocking(move || {
            let record = this.pack_record(&wanted)?;
            let major = pack_java(&record);
            let installed = this.is_pack_installed(&record);
            Ok::<_, GameError>((record.minecraft, major, this.java(major), installed))
        })
        .await
        .unwrap_or_else(|error| Err(task_failed(error)));
        let (minecraft, java_major, java, installed, problems) = match checked {
            Ok((minecraft, major, java, installed)) => {
                let missing = java.is_none().then_some(GameError::JavaNotFound {
                    major: java::to_install(major),
                });
                let problems = missing.into_iter().collect();
                (Some(minecraft), major, java, Some(installed), problems)
            }
            Err(problem) => (None, 0, None, None, vec![problem]),
        };
        let instance_dir = match &self.vanilla {
            Some(vanilla) => pack.instance_dir(&vanilla.data_dir),
            None => self.instance.dir().to_owned(),
        };
        Readiness {
            target: PlayTarget::Pack(pack),
            minecraft,
            java_major,
            installed,
            java,
            jar: None,
            problems,
            instance_dir: instance_dir.to_string_lossy().into_owned(),
        }
    }

    fn saved_profile(
        &self,
        vanilla: &Vanilla,
        minecraft: &str,
        loader: &str,
    ) -> Option<LoaderProfile> {
        profile::load(
            &vanilla.data_dir.join("shared"),
            &self.fabric_endpoints,
            minecraft,
            loader,
        )
    }

    /// Whether the loader's profile is saved and its libraries are there. Cheap: nothing is hashed.
    pub(super) fn is_loader_installed(
        &self,
        vanilla: &Vanilla,
        minecraft: &str,
        loader: &str,
    ) -> bool {
        self.saved_profile(vanilla, minecraft, loader)
            .is_some_and(|profile| {
                library_downloads(&profile.libraries, &vanilla.data_dir.join("shared"))
                    .is_ok_and(|libraries| all_have_their_size(&libraries))
            })
    }

    /// Whether everything the pack needs from `shared/` is there.
    pub(super) fn is_pack_installed(&self, record: &PackRecord) -> bool {
        self.vanilla.as_ref().is_some_and(|vanilla| {
            vanilla.installer.is_installed(&record.minecraft)
                && self.is_loader_installed(vanilla, &record.minecraft, &record.loader_version)
        })
    }

    /// A loader, from its saved profile, or asked for and saved if there is none. The caller
    /// holds the install lock.
    pub(super) async fn loader_for(
        &self,
        _lock: &InstallLock,
        vanilla: &Vanilla,
        minecraft: &str,
        loader: &str,
    ) -> Result<Loader, GameError> {
        let shared = vanilla.data_dir.join("shared");
        let profile = match self.saved_profile(vanilla, minecraft, loader) {
            Some(profile) => profile,
            None => {
                let resolved = profile::resolve(&self.fabric_endpoints, minecraft, loader).await?;
                resolved.save(&shared)?;
                resolved.profile
            }
        };
        Ok(Loader {
            libraries: library_downloads(&profile.libraries, &shared)?,
            main_class: profile.main_class,
            jvm_args: profile.jvm_args,
        })
    }
}
