//! Installing a modpack. Everything is put together in `instances/.staging-<id>/`, which nothing
//! launches, and only a finished folder is renamed to `pack-<id>/`. A failure or a cancel throws
//! the staging folder away and touches nothing else.

use std::fs::{self, File, TryLockError};
use std::future::Future;
use std::io;
use std::path::{Path, PathBuf};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use serde::Serialize;
use tokio::sync::watch;

use super::INSTANCE_MODE;
use super::archive::{OverrideFile, PackArchive};
use super::error::PackError;
use super::index::{self, IndexFile, cdn_ids};
use super::merge::merge;
use super::path::instance_path;
use super::record::{self, MAX_NAME_CHARS, Origin, PackRecord, PlacedFile};
use super::remove::{delete_tree, is_held};
use crate::game::fabric::mods::{self, Identity, PackJar};
use crate::game::fabric::profile::{self, FabricEndpoints, Resolved};
use crate::game::mojang::fetch::{Checksum, Download};
use crate::game::mojang::install::{InstallProgress, Installer, download_all, require_space};
use crate::game::target::PackId;
use crate::modrinth::{ModVersion, Modrinth, PackProject};

/// The launcher's own folder inside the staging one; no pack can write there.
const WORK: &str = ".pvpclient";
const DISABLED: &str = ".disabled";
/// An antivirus or Explorer can hold files that were just written for a moment.
const RENAME_ATTEMPTS: u32 = 20;
const RENAME_PAUSE: Duration = Duration::from_millis(250);

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
#[serde(rename_all = "lowercase")]
pub enum PackStage {
    /// The `.mrpack` itself.
    Pack,
    Files,
    Extracting,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct PackProgress {
    pub stage: PackStage,
    pub done_bytes: u64,
    pub total_bytes: u64,
}

/// Turns true when the player asks to stop.
#[derive(Debug, Clone)]
pub struct Cancel(pub watch::Receiver<bool>);

impl Cancel {
    fn check(&self) -> Result<(), PackError> {
        if *self.0.borrow() {
            Err(PackError::Cancelled)
        } else {
            Ok(())
        }
    }

    /// Drops `work` if the player stops first. Only for work that is safe to drop: downloads and
    /// waits, never something still writing on another thread.
    async fn unless<T, E>(
        &mut self,
        work: impl Future<Output = Result<T, E>>,
    ) -> Result<T, PackError>
    where
        PackError: From<E>,
    {
        let stopped = async {
            if self.0.wait_for(|stop| *stop).await.is_err() {
                std::future::pending::<()>().await;
            }
        };
        tokio::select! {
            biased;
            () = stopped => Err(PackError::Cancelled),
            outcome = work => Ok(outcome?),
        }
    }
}

/// What an install works with.
pub struct Installation<'a> {
    pub data_dir: &'a Path,
    pub modrinth: &'a Modrinth,
    pub fabric: &'a FabricEndpoints,
    /// Its lock is the one on `shared/`.
    pub installer: &'a Installer,
    pub progress: &'a (dyn Fn(PackProgress) + Send + Sync),
}

/// A `.mrpack` that has passed every check.
struct Contents {
    archive: PackArchive,
    loader: String,
    /// The files of the index that no override replaces.
    wanted: Vec<IndexFile>,
    overrides: Vec<OverrideFile>,
    override_bytes: u64,
    skipped: usize,
}

/// One file the pack put in the staging folder.
struct Put {
    file: PlacedFile,
    enabled: bool,
    /// The Modrinth project and version, when the pack says where the file is from.
    ids: (String, String),
}

async fn blocking<T: Send + 'static>(
    work: impl FnOnce() -> Result<T, PackError> + Send + 'static,
) -> Result<T, PackError> {
    tokio::task::spawn_blocking(work)
        .await
        .map_err(|error| PackError::Storage {
            message: error.to_string(),
        })?
}

fn disk(error: io::Error) -> PackError {
    PackError::Storage {
        message: error.to_string(),
    }
}

/// Held while this pack is installed, so that two launchers never share a staging folder. It sits
/// outside that folder, which gets renamed.
fn lock_staging(instances: &Path, pack: &PackId) -> Result<File, PackError> {
    fs::create_dir_all(instances).map_err(disk)?;
    let file = File::options()
        .create(true)
        .truncate(false)
        .write(true)
        .open(instances.join(format!(".staging-{}.lock", pack.project_id())))
        .map_err(disk)?;
    match file.try_lock() {
        Ok(()) => Ok(file),
        Err(TryLockError::WouldBlock) => Err(PackError::Busy),
        Err(TryLockError::Error(error)) => Err(disk(error)),
    }
}

/// Nothing is ever installed over an existing folder.
fn refuse_taken(folder: &Path, pack: &PackId) -> Result<(), PackError> {
    match folder.symlink_metadata() {
        Err(error) if error.kind() == io::ErrorKind::NotFound => Ok(()),
        Err(error) => Err(disk(error)),
        Ok(_) => match record::load(folder, pack.project_id()) {
            Ok(_) => Err(PackError::AlreadyInstalled),
            Err(_) => Err(PackError::FolderInTheWay {
                folder: folder.to_string_lossy().into_owned(),
            }),
        },
    }
}

fn clear(folder: &Path) -> Result<(), PackError> {
    delete_tree(folder).map_err(disk)
}

fn check_space(bytes: u64, folder: &Path) -> Result<(), PackError> {
    let free = fs4::available_space(folder).map_err(disk)?;
    Ok(require_space(bytes, free)?)
}

fn open_pack(mrpack: &Path, minecraft: &str, files_origin: &str) -> Result<Contents, PackError> {
    let mut archive = PackArchive::open(mrpack)?;
    let index = index::parse(&archive.index()?, minecraft, files_origin)?;
    let overrides = archive.overrides()?;
    let wanted = merge(
        &index.files,
        overrides.files.iter().map(|file| file.path.as_str()),
    )?
    .into_iter()
    .cloned()
    .collect();
    Ok(Contents {
        archive,
        loader: index.loader,
        wanted,
        override_bytes: overrides.declared_bytes(),
        skipped: index.skipped + overrides.skipped,
        overrides: overrides.files,
    })
}

/// Gives each downloaded file its name. They were downloaded under numbers, so no name of the
/// pack's can collide with a temporary one.
fn place(downloads: &Path, staging: &Path, wanted: &[IndexFile]) -> Result<Vec<Put>, PackError> {
    let mut placed = Vec::with_capacity(wanted.len());
    for (number, file) in wanted.iter().enumerate() {
        let relative = instance_path(&file.path).ok_or_else(|| PackError::InvalidPack {
            message: format!("unsafe path {:?}", file.path),
        })?;
        let mut target = staging.join(relative).into_os_string();
        if !file.enabled {
            target.push(DISABLED);
        }
        let target = PathBuf::from(target);
        if let Some(parent) = target.parent() {
            fs::create_dir_all(parent).map_err(disk)?;
        }
        // The disk has the last word on whether two names are one: a rename would replace.
        if target.symlink_metadata().is_ok() {
            return Err(PackError::InvalidPack {
                message: format!("two files are named {:?}", file.path),
            });
        }
        fs::rename(downloads.join(number.to_string()), target).map_err(disk)?;
        placed.push(Put {
            file: PlacedFile {
                path: file.path.clone(),
                sha512: file.sha512.to_ascii_lowercase(),
                size: file.size,
                origin: Origin::Index,
            },
            enabled: file.enabled,
            ids: cdn_ids(&file.url).unwrap_or_default(),
        });
    }
    Ok(placed)
}

/// The jar in `mods/` that a path is, and whether it is enabled by its name.
fn mod_jar(path: &str) -> Option<(&str, bool)> {
    let (folder, name) = path.split_once('/')?;
    if !folder.eq_ignore_ascii_case("mods") || name.contains('/') {
        return None;
    }
    let (name, enabled) = match name.len().checked_sub(DISABLED.len()) {
        Some(at) if name.is_char_boundary(at) && name[at..].eq_ignore_ascii_case(DISABLED) => {
            (&name[..at], false)
        }
        _ => (name, true),
    };
    name.to_ascii_lowercase()
        .ends_with(".jar")
        .then_some((name, enabled))
}

/// One entry for each jar. Where a pack brings a jar and its disabled twin, the enabled one is
/// the entry.
fn jars(placed: &[Put]) -> Vec<PackJar> {
    let mut jars: Vec<PackJar> = Vec::new();
    for put in placed {
        let Some((name, enabled_name)) = mod_jar(&put.file.path) else {
            continue;
        };
        let jar = PackJar {
            file: name.to_owned(),
            project_id: put.ids.0.clone(),
            version_id: put.ids.1.clone(),
            sha512: put.file.sha512.clone(),
            enabled: put.enabled && enabled_name,
        };
        match jars
            .iter_mut()
            .find(|other| other.file.to_lowercase() == jar.file.to_lowercase())
        {
            Some(other) if jar.enabled => *other = jar,
            Some(_) => {}
            None => jars.push(jar),
        }
    }
    jars
}

/// What the player keeps and no update may touch.
fn is_save(path: &str) -> bool {
    path.split('/')
        .next()
        .is_some_and(|top| top.eq_ignore_ascii_case("saves"))
}

/// Plain text of a bounded length, or `fallback` if nothing is left.
fn plain(text: &str, fallback: &str) -> String {
    let clean: String = text
        .chars()
        .filter(|c| !c.is_control())
        .take(MAX_NAME_CHARS)
        .collect();
    match clean.trim() {
        "" => fallback.to_owned(),
        trimmed => trimmed.to_owned(),
    }
}

/// A pack that is now installed.
#[derive(Debug)]
pub struct Done {
    pub record: PackRecord,
    /// Files of the pack left out because of where they go or what they are.
    pub skipped: usize,
}

struct Finished {
    done: Done,
    /// A loader profile asked for during this install, still to be saved.
    profile: Option<Resolved>,
}

impl Installation<'_> {
    pub async fn run(
        &self,
        pack: &PackId,
        minecraft: &str,
        chosen: Option<&str>,
        mut cancel: Cancel,
    ) -> Result<Done, PackError> {
        let instances = self.data_dir.join("instances");
        let _staging_lock = lock_staging(&instances, pack)?;
        let folder = pack.instance_dir(self.data_dir);
        refuse_taken(&folder, pack)?;
        let staging = instances.join(format!(".staging-{}", pack.project_id()));
        let leftover = staging.clone();
        blocking(move || clear(&leftover)).await?;

        let outcome = async {
            let finished = self
                .build(pack, minecraft, chosen, &staging, &mut cancel)
                .await?;
            self.publish(pack, &staging, &folder, finished, &mut cancel)
                .await
        }
        .await;
        if outcome.is_err() {
            // Best effort: what stays is thrown away by the next install of this pack.
            let _ = blocking(move || clear(&staging)).await;
        }
        outcome
    }

    async fn build(
        &self,
        pack: &PackId,
        minecraft: &str,
        chosen: Option<&str>,
        staging: &Path,
        cancel: &mut Cancel,
    ) -> Result<Finished, PackError> {
        let id = pack.project_id();
        let version = match chosen {
            Some(version) => {
                cancel
                    .unless(self.modrinth.pack_version(id, version, minecraft))
                    .await?
            }
            None => cancel
                .unless(self.modrinth.best_pack_version(id, minecraft))
                .await?
                .ok_or(PackError::NoCompatibleVersion)?,
        };
        let project = cancel.unless(self.modrinth.pack_project(id)).await?;

        let work = staging.join(WORK);
        fs::create_dir_all(&work).map_err(disk)?;
        check_space(version.size, &work)?;
        let mrpack = work.join("pack.mrpack");
        let download = Download {
            url: version.url.clone(),
            dest: mrpack.clone(),
            checksum: Checksum::Sha512(version.sha512.clone()),
            size: version.size,
        };
        self.download(PackStage::Pack, vec![download], cancel)
            .await?;

        let origin = self.modrinth.files_origin().to_owned();
        let wanted_minecraft = minecraft.to_owned();
        let contents = blocking(move || open_pack(&mrpack, &wanted_minecraft, &origin)).await?;
        cancel.check()?;

        let shared = self.data_dir.join("shared");
        let saved = profile::load(&shared, self.fabric, minecraft, &contents.loader);
        let profile = match saved {
            Some(_) => None,
            None => Some(
                cancel
                    .unless(profile::resolve(self.fabric, minecraft, &contents.loader))
                    .await?,
            ),
        };

        let file_bytes: u64 = contents.wanted.iter().map(|file| file.size).sum();
        check_space(file_bytes.saturating_add(contents.override_bytes), &work)?;
        let downloads_dir = work.join("files");
        let downloads = contents
            .wanted
            .iter()
            .enumerate()
            .map(|(number, file)| Download {
                url: file.url.clone(),
                dest: downloads_dir.join(number.to_string()),
                checksum: Checksum::Sha512(file.sha512.clone()),
                size: file.size,
            })
            .collect();
        self.download(PackStage::Files, downloads, cancel).await?;

        let total = contents.override_bytes;
        let skipped = contents.skipped;
        self.report(PackStage::Extracting, 0, total);
        let root = staging.to_owned();
        let loader = contents.loader.clone();
        // Awaited to its end even if the player stops: it is writing into the folder.
        let placed = blocking(move || {
            let mut contents = contents;
            let mut placed = place(&downloads_dir, &root, &contents.wanted)?;
            let extracted = contents.archive.extract(&contents.overrides, &root)?;
            placed.extend(extracted.into_iter().map(|file| Put {
                file,
                enabled: true,
                ids: Default::default(),
            }));
            drop(contents);
            clear(&root.join(WORK))?;
            Ok(placed)
        })
        .await?;
        cancel.check()?;
        self.report(PackStage::Extracting, total, total);

        let record = describe(pack, minecraft, &loader, &version, &project, &placed);
        let identity = Identity {
            id: &record.id,
            minecraft,
            mode: INSTANCE_MODE,
            loader: &loader,
        };
        mods::save_pack(staging, identity, jars(&placed)).map_err(|error| PackError::Storage {
            message: error.to_string(),
        })?;
        record::save(staging, &record).map_err(disk)?;
        Ok(Finished {
            done: Done { record, skipped },
            profile,
        })
    }

    async fn publish(
        &self,
        pack: &PackId,
        staging: &Path,
        folder: &Path,
        finished: Finished,
        cancel: &mut Cancel,
    ) -> Result<Done, PackError> {
        // A launch or a mod change may hold it; the player can stop waiting.
        let _shared = cancel.unless(self.installer.lock()).await?;
        cancel.check()?;
        refuse_taken(folder, pack)?;
        if let Some(profile) = finished.profile {
            let shared = self.data_dir.join("shared");
            blocking(move || Ok(profile.save(&shared)?)).await?;
        }
        let mut attempt = 1;
        loop {
            let Err(error) = fs::rename(staging, folder) else {
                return Ok(finished.done);
            };
            if !is_held(&error) {
                return Err(disk(error));
            }
            if attempt == RENAME_ATTEMPTS {
                return Err(PackError::PublishDenied {
                    message: error.to_string(),
                });
            }
            attempt += 1;
            cancel
                .unless(async {
                    tokio::time::sleep(RENAME_PAUSE).await;
                    Ok::<_, PackError>(())
                })
                .await?;
        }
    }

    async fn download(
        &self,
        stage: PackStage,
        files: Vec<Download>,
        cancel: &mut Cancel,
    ) -> Result<(), PackError> {
        let fetcher = self.modrinth.file_fetcher()?;
        let report = |progress: InstallProgress| {
            self.report(stage, progress.done_bytes, progress.total_bytes);
        };
        cancel.unless(download_all(&fetcher, files, &report)).await
    }

    fn report(&self, stage: PackStage, done_bytes: u64, total_bytes: u64) {
        (self.progress)(PackProgress {
            stage,
            done_bytes,
            total_bytes,
        });
    }
}

/// `pack.json` for what was put in the folder.
fn describe(
    pack: &PackId,
    minecraft: &str,
    loader: &str,
    version: &ModVersion,
    project: &PackProject,
    placed: &[Put],
) -> PackRecord {
    PackRecord {
        schema: record::SCHEMA,
        id: pack.folder_name(),
        name: plain(&project.title, pack.project_id()),
        project_id: pack.project_id().to_owned(),
        version_id: version.id.clone(),
        version_number: plain(&version.number, &version.id),
        minecraft: minecraft.to_owned(),
        loader_version: loader.to_owned(),
        mrpack_sha512: version.sha512.to_ascii_lowercase(),
        installed_at: SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map_or(0, |elapsed| elapsed.as_secs()),
        icon_url: project.icon_url.clone(),
        files: placed
            .iter()
            .filter(|put| !is_save(&put.file.path))
            .map(|put| put.file.clone())
            .collect(),
    }
}

#[cfg(test)]
#[path = "install_tests.rs"]
mod tests;
