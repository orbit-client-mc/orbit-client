//! Ties the pieces together: what is needed to launch, whether it is there, and the launch itself.
//!
//! The order of a launch is chosen so a failure costs as little as possible: arguments are checked
//! before anything changes, the files are found before the network is asked for a session, and the
//! session is fetched last so its token is as fresh as possible when the game starts.

use std::collections::HashMap;
use std::future::Future;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};

use serde::Serialize;
use tokio::sync::oneshot;

use crate::auth::{AuthError, MinecraftSession};
use crate::game::mojang::install::InstallLock;
use crate::modrinth::{Modrinth, ModrinthEndpoints};

use super::GameError;
use super::carry_over::carry_over;
use super::catalog::{self, GameVersions};
use super::command::{self, LaunchCommand, LaunchInputs};
use super::fabric::mods::{self, Identity};
use super::fabric::pack::{FabricPack, PackMod};
use super::fabric::profile::FabricEndpoints;
use super::instance::Instance;
use super::java::{self, JavaRuntime, JavaSearch};
use super::jvm_args::{self, JvmSettings};
use super::log::{LogLevel, LogLine};
use super::modpack::record::RecordError;
use super::mojang::command::{self as vanilla_command, FabricLaunch, VanillaInputs};
use super::mojang::fetch::Endpoints;
use super::mojang::install::Installer;
use super::mojang::natives;
use super::project::{self, ProjectJar};
use super::release::{self, ReleaseSource};
use super::sandbox::Isolation;
use super::sources::published::LegacyPack;
use super::sources::{self, GameFiles, LocalLayout};
use super::supervisor::{EventSink, GameStatus, Reservation, Supervisor, SupervisorConfig};
use super::target::{LaunchTarget, PlayTarget};

/// What a launch would find right now, for the screen that shows it before the player presses Play.
#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Readiness {
    pub target: PlayTarget,
    /// The Minecraft version this choice plays; `None` for the local client build and for a
    /// modpack that is not there.
    pub minecraft: Option<String>,
    /// The major version this choice runs on; 0 for a modpack that is not there.
    pub java_major: u32,
    /// Whether what this choice downloads is all there; `None` for the local client build.
    pub installed: Option<bool>,
    pub java: Option<JavaRuntime>,
    pub jar: Option<ProjectJar>,
    /// Everything that would stop a launch; empty when it would go ahead.
    pub problems: Vec<GameError>,
    pub instance_dir: String,
}

/// Why the game folder cannot be changed right now.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum FolderBusy {
    GameRunning,
    AlreadyChanging,
}

mod choice;
mod contain;
mod mod_ops;
mod pack_ops;
mod published;

pub use pack_ops::{PackInstalled, PackSummary};

use super::mojang::fetch::all_have_their_size;
use choice::{Downloaded, Loader, library_downloads};

/// Lowers the flag when dropped, also if the work panics.
struct Changing<'a>(&'a AtomicBool);

impl Drop for Changing<'_> {
    fn drop(&mut self) {
        self.0.store(false, Ordering::SeqCst);
    }
}

/// Where downloaded versions go: `shared/` and one folder per target under the launcher's data folder.
struct Vanilla {
    data_dir: PathBuf,
    installer: Installer,
}

struct Resolved {
    java: JavaRuntime,
    /// The client's own jar.
    jar: PathBuf,
    files: GameFiles,
}

pub struct GameService {
    supervisor: Supervisor,
    instance: Instance,
    /// Where the local 1.8.9 build is. Without it, the 1.8.9 client is the published one.
    layout: Option<LocalLayout>,
    search: JavaSearch,
    java: Mutex<HashMap<u32, JavaRuntime>>,
    changing_folder: AtomicBool,
    vanilla: Option<Vanilla>,
    fabric: FabricPack,
    /// The files of the published 1.8.9 client.
    legacy: LegacyPack,
    fabric_endpoints: FabricEndpoints,
    modrinth: Modrinth,
    /// Where Orbit's own jar for the Orbit mode comes from; without it the mode has only the pinned
    /// mods.
    orbit_release: Option<ReleaseSource>,
    /// Present from the start of a vanilla launch until its process is spawned. Whoever takes it
    /// decides: `stop` cancels the launch, the launch goes ahead.
    cancel_install: Mutex<Option<oneshot::Sender<()>>>,
    installing_pack: pack_ops::InstallSlot,
}

impl GameService {
    pub fn new(
        sink: Arc<dyn EventSink>,
        instance: Instance,
        layout: impl Into<Option<LocalLayout>>,
        search: JavaSearch,
    ) -> Self {
        Self::with_config(sink, instance, layout, search, SupervisorConfig::default())
    }

    pub fn with_config(
        sink: Arc<dyn EventSink>,
        instance: Instance,
        layout: impl Into<Option<LocalLayout>>,
        search: JavaSearch,
        config: SupervisorConfig,
    ) -> Self {
        Self {
            supervisor: Supervisor::with_config(sink, config),
            instance,
            layout: layout.into(),
            search,
            java: Mutex::new(HashMap::new()),
            changing_folder: AtomicBool::new(false),
            vanilla: None,
            fabric: FabricPack::for_26_3(),
            legacy: LegacyPack::for_1_8_9(),
            fabric_endpoints: FabricEndpoints::production(),
            modrinth: Modrinth::new(ModrinthEndpoints::production()),
            orbit_release: None,
            cancel_install: Mutex::new(None),
            installing_pack: Mutex::new(None),
        }
    }

    /// Lets the service install and start vanilla versions under `data_dir`.
    pub fn with_vanilla(mut self, data_dir: PathBuf, endpoints: Endpoints) -> Self {
        let installer = Installer::new(data_dir.join("shared"), endpoints);
        self.vanilla = Some(Vanilla {
            data_dir,
            installer,
        });
        self
    }

    /// Replaces the pinned Fabric files; tests point them at a local server.
    pub fn with_fabric_pack(mut self, pack: FabricPack) -> Self {
        self.fabric = pack;
        self
    }

    /// Replaces the pinned files of the published 1.8.9 client; tests point them at a local server.
    pub fn with_legacy_pack(mut self, pack: LegacyPack) -> Self {
        self.legacy = pack;
        self
    }

    /// Points the loader profiles of modpacks somewhere else; tests use a local server.
    pub fn with_fabric_endpoints(mut self, endpoints: FabricEndpoints) -> Self {
        self.fabric_endpoints = endpoints;
        self
    }

    /// Points the mod search and downloads somewhere else; tests use a local server.
    pub fn with_modrinth(mut self, endpoints: ModrinthEndpoints) -> Self {
        self.modrinth = Modrinth::new(endpoints);
        self
    }

    /// Adds Orbit's own jar, from the repository's releases, to the Orbit mode.
    pub fn with_orbit_release(mut self, source: ReleaseSource) -> Self {
        self.orbit_release = Some(source);
        self
    }

    /// The mods the launcher itself puts in the target's folder.
    fn base_mods(&self, target: LaunchTarget) -> Vec<PackMod> {
        self.base_mods_with(target, self.orbit_jar(&self.fabric.minecraft))
    }

    /// The same with `orbit` as Orbit's own jar.
    fn base_mods_with(&self, target: LaunchTarget, orbit: Option<PackMod>) -> Vec<PackMod> {
        match target {
            LaunchTarget::Orbit263 => {
                let mut mods = self.fabric.mods.clone();
                mods.extend(orbit);
                mods
            }
            _ => Vec::new(),
        }
    }

    /// Orbit's jar for `minecraft` as the last release kept for it lists it. Reads a small file.
    fn orbit_jar(&self, minecraft: &str) -> Option<PackMod> {
        let (source, vanilla) = (self.orbit_release.as_ref()?, self.vanilla.as_ref()?);
        release::kept_jar(&vanilla.data_dir, minecraft, &source.download_prefix)
    }

    /// Reads the newest release's jar for `minecraft` before an Orbit launch. A release that lists
    /// none for it counts as no newer jar. `Err` says why there is none, and the log says what the
    /// launch does instead; `without` ends that line when no jar was kept either.
    async fn newest_orbit_release(
        &self,
        minecraft: &str,
        without: &str,
    ) -> Result<release::Newest, String> {
        let Some(source) = &self.orbit_release else {
            return Err("the launcher has no release to read".to_owned());
        };
        let error = match release::newest(source, minecraft).await {
            Ok(newest) if newest.jar.is_some() => return Ok(newest),
            Ok(_) => format!("the newest release has no jar for Minecraft {minecraft}"),
            Err(error) => error.to_string(),
        };
        let text = match self.orbit_jar(minecraft) {
            Some(jar) => format!(
                "could not check for a newer Orbit client ({error}); starting {}",
                jar.version_id
            ),
            None => format!("could not get the Orbit client ({error}){without}"),
        };
        self.supervisor.note(LogLevel::Warn, text);
        Err(error)
    }

    /// Keeps `manifest` as what a launch of `minecraft` without network plays, once its jar is in
    /// place. A failure only costs that: the log says so, and it returns `false`.
    async fn keep_release(&self, data_dir: PathBuf, minecraft: String, manifest: Vec<u8>) -> bool {
        let kept =
            tokio::task::spawn_blocking(move || release::keep(&data_dir, &minecraft, &manifest))
                .await;
        let error = match kept {
            Ok(Ok(())) => return true,
            Ok(Err(error)) => error.to_string(),
            Err(error) => error.to_string(),
        };
        let text = format!("could not keep the Orbit release for later: {error}");
        self.supervisor.note(LogLevel::Warn, text);
        false
    }

    /// Whether `minecraft`'s Fabric is the one the launcher ships pinned. The others are asked
    /// from Fabric and kept in `shared/`.
    fn has_pinned_loader(&self, minecraft: &str) -> bool {
        self.fabric.minecraft == minecraft
    }

    /// The loader of a fixed Fabric target. The caller holds the install lock.
    async fn fixed_loader(
        &self,
        lock: &InstallLock,
        vanilla: &Vanilla,
        minecraft: &str,
    ) -> Result<Loader, GameError> {
        if !self.has_pinned_loader(minecraft) {
            return self
                .loader_for(lock, vanilla, minecraft, &self.fabric.loader)
                .await;
        }
        Ok(Loader {
            libraries: library_downloads(&self.fabric.libraries, &vanilla.data_dir.join("shared"))?,
            main_class: self.fabric.main_class.clone(),
            jvm_args: self.fabric.jvm_args.clone(),
        })
    }

    /// Whether everything the target needs is already downloaded. Cheap: nothing is hashed.
    fn is_installed(&self, target: LaunchTarget, version: &str) -> bool {
        let Some(vanilla) = &self.vanilla else {
            return false;
        };
        if !vanilla.installer.is_installed(version) {
            return false;
        }
        if target.fabric_mode().is_none() {
            return true;
        }
        let has_loader = if self.has_pinned_loader(version) {
            library_downloads(&self.fabric.libraries, &vanilla.data_dir.join("shared"))
                .is_ok_and(|libraries| all_have_their_size(&libraries))
        } else {
            self.is_loader_installed(vanilla, version, &self.fabric.loader)
        };
        has_loader
            && mods::in_place(
                &target.instance_dir(&vanilla.data_dir),
                &self.base_mods(target),
            )
    }

    /// The versions the window offers.
    pub async fn game_versions(&self) -> GameVersions {
        match &self.vanilla {
            Some(vanilla) => {
                catalog::load(
                    &vanilla.data_dir.join("shared"),
                    vanilla.installer.endpoints(),
                    &self.fabric_endpoints,
                )
                .await
            }
            None => GameVersions::fallback(),
        }
    }

    pub fn status(&self) -> GameStatus {
        self.supervisor.status()
    }

    pub fn logs(&self) -> Vec<LogLine> {
        self.supervisor.logs()
    }

    /// Cancels a launch that has not spawned the game yet, otherwise stops the game.
    pub fn stop(&self) -> bool {
        let cancel = self.pending_cancel().take();
        if let Some(cancel) = cancel {
            // Nobody listening means the download just ended; the launch still sees it was taken.
            let _ = cancel.send(());
            return true;
        }
        self.supervisor.stop()
    }

    fn pending_cancel(&self) -> MutexGuard<'_, Option<oneshot::Sender<()>>> {
        self.cancel_install
            .lock()
            .unwrap_or_else(PoisonError::into_inner)
    }

    fn check_folder_is_free(&self) -> Result<(), GameError> {
        if self.changing_folder.load(Ordering::SeqCst) {
            return Err(GameError::ImportInProgress);
        }
        Ok(())
    }

    pub fn game_dir(&self) -> &Path {
        self.instance.dir()
    }

    /// Runs `work` on the game folder while no game can be using it: refused while one is starting
    /// or running, and no launch starts until it returns. It blocks, so call it off the async
    /// threads.
    pub fn change_folder<T>(&self, work: impl FnOnce(&Path) -> T) -> Result<T, FolderBusy> {
        if self.changing_folder.swap(true, Ordering::SeqCst) {
            return Err(FolderBusy::AlreadyChanging);
        }
        let _changing = Changing(&self.changing_folder);
        // The flag goes up before the status is read, and a launch does the opposite, so at least
        // one of the two sees the other.
        if matches!(
            self.supervisor.status(),
            GameStatus::Starting | GameStatus::Running { .. }
        ) {
            return Err(FolderBusy::GameRunning);
        }
        Ok(work(self.instance.dir()))
    }

    /// The Java of this major found last time while it is still on disk, otherwise a new search (it
    /// runs `java -version` on each candidate, so call it off the async threads).
    fn java(&self, major: u32) -> Option<JavaRuntime> {
        let mut cached = self.java.lock().unwrap_or_else(PoisonError::into_inner);
        if let Some(runtime) = cached.get(&major)
            && runtime.path.is_file()
        {
            return Some(runtime.clone());
        }
        let found = std::iter::once(major)
            .chain(Some(java::to_install(major)).filter(|other| *other != major))
            .find_map(|major| java::find_major(&self.search, major, java::probe))?;
        cached.insert(major, found.clone());
        Some(found)
    }

    fn require_java(&self, major: u32) -> Result<JavaRuntime, GameError> {
        self.java(major).ok_or(GameError::JavaNotFound {
            major: java::to_install(major),
        })
    }

    fn vanilla(&self) -> Result<&Vanilla, GameError> {
        self.vanilla.as_ref().ok_or_else(|| GameError::Instance {
            message: "vanilla versions are not set up".to_owned(),
        })
    }

    /// The local build's files. Blocking.
    fn resolve(&self, layout: &LocalLayout) -> Result<Resolved, GameError> {
        let java = self.require_java(java::REQUIRED_MAJOR)?;
        let jar = project::locate_jar(&layout.project_root).ok_or_else(|| {
            GameError::ProjectJarMissing {
                libs_dir: project::libs_dir(&layout.project_root)
                    .to_string_lossy()
                    .into_owned(),
            }
        })?;
        let files = sources::resolve(layout)?;
        Ok(Resolved {
            java,
            jar: jar.path,
            files,
        })
    }

    /// Checks every requirement of the 1.8.9 client without launching it.
    pub async fn readiness(self: &Arc<Self>) -> Readiness {
        self.readiness_for(LaunchTarget::Orbit189).await
    }

    /// Checks every requirement without launching, collecting all the problems at once. A downloaded
    /// version that is not downloaded yet is not a problem: pressing Play downloads it.
    pub async fn readiness_for(self: &Arc<Self>, target: impl Into<PlayTarget>) -> Readiness {
        match target.into() {
            PlayTarget::Fixed(target) => self.fixed_readiness(target).await,
            PlayTarget::Pack(pack) => self.pack_readiness(pack).await,
        }
    }

    async fn fixed_readiness(self: &Arc<Self>, target: LaunchTarget) -> Readiness {
        if target == LaunchTarget::Orbit189 && self.layout.is_none() {
            return self.published_readiness().await;
        }
        let this = Arc::clone(self);
        let checked = tokio::task::spawn_blocking(move || {
            let major = target.java_major();
            let java = this.java(major);
            let mut problems = Vec::new();
            if java.is_none() {
                problems.push(GameError::JavaNotFound {
                    major: java::to_install(major),
                });
            }
            let Some(layout) = this
                .layout
                .as_ref()
                .filter(|_| target.downloaded_version().is_none())
            else {
                return (java, None, problems);
            };
            let jar = project::locate_jar(&layout.project_root);
            if jar.is_none() {
                problems.push(GameError::ProjectJarMissing {
                    libs_dir: project::libs_dir(&layout.project_root)
                        .to_string_lossy()
                        .into_owned(),
                });
            }
            if let Err(error) = sources::resolve(layout) {
                problems.push(error.into());
            }
            (java, jar, problems)
        })
        .await;
        let (java, jar, problems) = checked.unwrap_or_else(|error| {
            let problem = GameError::Instance {
                message: error.to_string(),
            };
            (None, None, vec![problem])
        });
        let installed = target
            .downloaded_version()
            .map(|version| self.is_installed(target, &version));
        let instance_dir = match &self.vanilla {
            Some(vanilla) if target.downloaded_version().is_some() => {
                target.instance_dir(&vanilla.data_dir)
            }
            _ => self.instance.dir().to_owned(),
        };
        Readiness {
            target: target.into(),
            minecraft: target.downloaded_version(),
            java_major: target.java_major(),
            installed,
            java,
            jar,
            problems,
            instance_dir: instance_dir.to_string_lossy().into_owned(),
        }
    }

    /// Starts the 1.8.9 client; see [`GameService::launch_target`].
    pub async fn launch<F, Fut>(
        self: &Arc<Self>,
        jvm: JvmSettings,
        fetch_session: F,
    ) -> Result<(), GameError>
    where
        F: FnOnce() -> Fut,
        Fut: Future<Output = Result<MinecraftSession, AuthError>>,
    {
        self.launch_target(LaunchTarget::Orbit189, jvm, fetch_session)
            .await
    }

    /// Starts the game, downloading a vanilla version first if it is not all there.
    /// `fetch_session` is called once everything else is ready and gives the account's session; its
    /// token goes to the process and nowhere else.
    pub async fn launch_target<F, Fut>(
        self: &Arc<Self>,
        target: impl Into<PlayTarget>,
        jvm: JvmSettings,
        fetch_session: F,
    ) -> Result<(), GameError>
    where
        F: FnOnce() -> Fut,
        Fut: Future<Output = Result<MinecraftSession, AuthError>>,
    {
        self.launch_target_with(target, jvm, Isolation::Off, fetch_session)
            .await
    }

    /// [`Self::launch_target`], isolated as `isolation` says. Only downloaded versions and modpacks
    /// are isolated: the local 1.8.9 build reads the Gradle caches in the player's home folder, and the
    /// published one starts the same way.
    pub async fn launch_target_with<F, Fut>(
        self: &Arc<Self>,
        target: impl Into<PlayTarget>,
        jvm: JvmSettings,
        isolation: Isolation,
        fetch_session: F,
    ) -> Result<(), GameError>
    where
        F: FnOnce() -> Fut,
        Fut: Future<Output = Result<MinecraftSession, AuthError>>,
    {
        let jvm_args = jvm_args::compose(&jvm)?;
        // A modpack that is not there is found out before `begin`, which clears the last run's
        // output.
        let downloaded = match target.into() {
            PlayTarget::Fixed(target) => target
                .downloaded_version()
                .map(|version| Downloaded::Fixed { target, version }),
            PlayTarget::Pack(pack) => {
                let record = Box::new(self.pack_record(&pack)?);
                Some(Downloaded::Pack { pack, record })
            }
        };
        // Asked before `begin` for the same reason, and again after it, in case an import
        // started in between.
        self.check_folder_is_free()?;
        let reservation = self.supervisor.begin()?;
        self.check_folder_is_free()?;

        if let Some(choice) = downloaded {
            return self
                .launch_cancellable(reservation, |cancelled| {
                    self.prepare_downloaded(choice, jvm_args, isolation, cancelled, fetch_session)
                })
                .await;
        }
        let Some(layout) = self.layout.clone() else {
            return self
                .launch_cancellable(reservation, |cancelled| {
                    self.prepare_published(jvm_args, cancelled, fetch_session)
                })
                .await;
        };

        let this = Arc::clone(self);
        let resolved = tokio::task::spawn_blocking(move || this.resolve(&layout))
            .await
            .map_err(task_failed)??;
        let session = fetch_session().await?;
        let command = self.command_189(resolved, jvm_args, session).await?;

        self.supervisor.launch(reservation, command)
    }

    /// Runs a launch that downloads first, which `stop` can cancel until the game is spawned.
    /// Puts the 1.8.9 client's mods and mappings in the game folder and builds its command line.
    async fn command_189(
        self: &Arc<Self>,
        resolved: Resolved,
        jvm_args: Vec<String>,
        session: MinecraftSession,
    ) -> Result<LaunchCommand, GameError> {
        let this = Arc::clone(self);
        tokio::task::spawn_blocking(move || {
            let prepared = this.instance.prepare(&resolved.jar, &resolved.files)?;
            command::build(LaunchInputs {
                java: &resolved.java,
                files: &resolved.files,
                prepared: &prepared,
                instance_dir: this.instance.dir(),
                jvm_args,
                session: &session,
            })
        })
        .await
        .map_err(task_failed)?
    }

    async fn launch_cancellable<P>(
        self: &Arc<Self>,
        reservation: Reservation,
        prepare: impl FnOnce(oneshot::Receiver<()>) -> P,
    ) -> Result<(), GameError>
    where
        P: Future<Output = Result<(LaunchCommand, InstallLock), GameError>>,
    {
        // Listening for a cancel starts before anything slow does.
        let (cancel, cancelled) = oneshot::channel();
        *self.pending_cancel() = Some(cancel);
        let prepared = prepare(cancelled).await;

        // Held while the process is spawned, so a `stop` finds either the launch or the game.
        let mut pending = self.pending_cancel();
        if pending.take().is_none() {
            return Err(GameError::InstallCancelled);
        }
        let (command, lock) = prepared?;
        // The install lock stays taken until the game is up: until then it may not have opened its
        // log, and another copy of the launcher would not know it is there.
        self.supervisor.launch_holding(reservation, command, lock)
    }

    async fn prepare_downloaded<F, Fut>(
        self: &Arc<Self>,
        choice: Downloaded,
        jvm_args: Vec<String>,
        isolation: Isolation,
        cancelled: oneshot::Receiver<()>,
        fetch_session: F,
    ) -> Result<(LaunchCommand, InstallLock), GameError>
    where
        F: FnOnce() -> Fut,
        Fut: Future<Output = Result<MinecraftSession, AuthError>>,
    {
        let vanilla = self.vanilla()?;
        let major = choice.java_major();
        let version = choice.version().to_owned();
        let instance = Instance::new(choice.instance_dir(&vanilla.data_dir));
        let installing = async {
            // Java first: without it, hundreds of MB would be downloaded for nothing.
            let this = Arc::clone(self);
            let java = tokio::task::spawn_blocking(move || this.require_java(major))
                .await
                .map_err(task_failed)??;
            let newest = match &choice {
                Downloaded::Fixed {
                    target: LaunchTarget::Orbit263,
                    ..
                } => {
                    let minecraft = &self.fabric.minecraft;
                    self.newest_orbit_release(minecraft, "; starting without it")
                        .await
                        .ok()
                }
                _ => None,
            };
            // Held from reading the mods folder until the game is up: no mod changes in between.
            let mut lock = vanilla.installer.lock().await?;
            // The loader and the base mods are downloaded with the version: one progress bar.
            let mut extra = Vec::new();
            let mut mod_plan = None;
            let loader = match &choice {
                Downloaded::Fixed { target, .. } => match target.fabric_mode() {
                    Some(mode) => {
                        // Asked for first: without it, nothing in the folder is touched.
                        let fabric = self.fixed_loader(&lock, vanilla, &version).await?;
                        let orbit = match &newest {
                            Some(newest) => newest.jar.clone(),
                            None => self.orbit_jar(&self.fabric.minecraft),
                        };
                        let dir = instance.dir().to_owned();
                        let wanted = self.base_mods_with(*target, orbit);
                        let (id, minecraft, loader) =
                            (target.id(), version.clone(), self.fabric.loader.clone());
                        let data_dir = vanilla.data_dir.clone();
                        let (plan, returned) = tokio::task::spawn_blocking(move || {
                            carry_over(&data_dir, &id).map_err(|error| GameError::Instance {
                                message: error.to_string(),
                            })?;
                            let identity = Identity {
                                id: &id,
                                minecraft: &minecraft,
                                mode,
                                loader: &loader,
                            };
                            let plan = mods::plan(&dir, identity, &wanted)?;
                            plan.begin()?;
                            Ok::<_, GameError>((plan, lock))
                        })
                        .await
                        .map_err(task_failed)??;
                        lock = returned;
                        extra.extend(plan.downloads.iter().cloned());
                        mod_plan = Some(plan);
                        Some(fabric)
                    }
                    None => None,
                },
                Downloaded::Pack { pack, record } => {
                    // Read again under the lock, which removing a pack takes too: a launch must
                    // not bring back a folder that has just gone.
                    if self.pack_record(pack)? != **record {
                        return Err(GameError::ModpackUnavailable {
                            problem: RecordError::Missing,
                        });
                    }
                    Some(
                        self.loader_for(&lock, vanilla, &record.minecraft, &record.loader_version)
                            .await?,
                    )
                }
            };
            if let Some(loader) = &loader {
                extra.extend(loader.libraries.iter().cloned());
            }
            let installed = vanilla
                .installer
                .install_locked(&lock, &version, extra, &|progress| {
                    self.supervisor.progress(&progress)
                })
                .await?;
            if let Some(plan) = mod_plan {
                lock = tokio::task::spawn_blocking(move || plan.commit().map(|()| lock))
                    .await
                    .map_err(task_failed)??;
            }
            // Its jar is in place now: from here on it is what a launch without network plays.
            if let Some(newest) = newest {
                let (data_dir, minecraft) =
                    (vanilla.data_dir.clone(), self.fabric.minecraft.clone());
                self.keep_release(data_dir, minecraft, newest.manifest)
                    .await;
            }
            Ok::<_, GameError>((java, installed, loader, lock))
        };
        let outcome = tokio::select! {
            outcome = installing => outcome,
            // Dropping the other branch aborts its downloads.
            Ok(()) = cancelled => Err(GameError::InstallCancelled),
        };
        let (java, installed, loader, lock) = outcome?;
        // What was picked came from the version's number; its own metadata has the last word.
        let wanted = installed.meta.java_version.major_version;
        let java = if java::runs(java.major, wanted) {
            java
        } else {
            let this = Arc::clone(self);
            tokio::task::spawn_blocking(move || this.require_java(wanted))
                .await
                .map_err(task_failed)??
        };
        // Before the session, so a launch that cannot be isolated stops without holding a token.
        let (data_dir, dir) = (vanilla.data_dir.clone(), instance.dir().to_owned());
        let (container, java) = tokio::task::spawn_blocking(move || {
            contain::container_for(isolation, &data_dir, &dir, java)
        })
        .await
        .map_err(task_failed)??;
        // Not interrupted by a cancel: it can be renewing the account's saved login.
        let session = fetch_session().await?;

        let command = tokio::task::spawn_blocking(move || -> Result<_, GameError> {
            let prepared = instance.prepare_vanilla()?;
            natives::extract(&installed.natives, &prepared.natives_dir)?;
            let fabric = loader.as_ref().map(|loader| FabricLaunch {
                main_class: &loader.main_class,
                jvm_args: &loader.jvm_args,
                libraries: loader.libraries.iter().map(|l| l.dest.clone()).collect(),
            });
            vanilla_command::build(VanillaInputs {
                fabric,
                java: &java,
                installed: &installed,
                instance_dir: instance.dir(),
                natives_dir: &prepared.natives_dir,
                log4j_config: &prepared.log4j_config,
                jvm_args: jvm_args::fit_to_java(jvm_args, java.major),
                session: &session,
            })
            .map(|command| LaunchCommand {
                container,
                ..command
            })
        })
        .await
        .map_err(task_failed)??;
        Ok((command, lock))
    }
}

fn task_failed(error: tokio::task::JoinError) -> GameError {
    GameError::Instance {
        message: error.to_string(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::game::jvm_args::GcPreset;
    use crate::game::log::LogLine;

    /// Counts the status changes the window would be told about.
    #[derive(Default)]
    struct Silent(Mutex<usize>);

    impl EventSink for Silent {
        fn status(&self, _status: &GameStatus) {
            *self.0.lock().unwrap() += 1;
        }
        fn logs(&self, _lines: &[LogLine]) {}
    }

    fn service() -> Arc<GameService> {
        service_telling(Arc::new(Silent::default()))
    }

    pub(super) fn service_with(
        change: impl FnOnce(GameService) -> GameService,
    ) -> Arc<GameService> {
        Arc::new(change(GameService::new(
            Arc::new(Silent::default()),
            Instance::new(PathBuf::from("game")),
            LocalLayout::from_environment(PathBuf::from("project")),
            JavaSearch::from_environment(),
        )))
    }

    fn service_telling(sink: Arc<Silent>) -> Arc<GameService> {
        Arc::new(GameService::new(
            sink,
            Instance::new(PathBuf::from("game")),
            LocalLayout::from_environment(PathBuf::from("project")),
            JavaSearch::from_environment(),
        ))
    }

    fn jvm() -> JvmSettings {
        JvmSettings {
            memory_gb: 4,
            gc: GcPreset::Default,
            always_pre_touch: false,
            disable_explicit_gc: false,
            big_code_cache: false,
            extra_args: String::new(),
        }
    }

    #[test]
    fn hands_the_game_folder_to_the_work_while_no_game_runs() {
        let service = service();

        let folder = service.change_folder(|dir| dir.to_path_buf());

        assert_eq!(folder, Ok(PathBuf::from("game")));
    }

    #[test]
    fn the_folder_cannot_be_changed_while_a_game_is_starting() {
        let service = service();
        let _reservation = service.supervisor.begin().unwrap();

        assert_eq!(service.change_folder(|_| ()), Err(FolderBusy::GameRunning));
    }

    #[test]
    fn only_one_change_at_a_time() {
        let service = service();

        let nested = service.change_folder(|_| service.change_folder(|_| ()));

        assert_eq!(nested, Ok(Err(FolderBusy::AlreadyChanging)));
        assert_eq!(service.change_folder(|_| ()), Ok(()));
    }

    #[test]
    fn no_launch_starts_while_the_folder_changes() {
        let sink = Arc::new(Silent::default());
        let service = service_telling(Arc::clone(&sink));
        let runtime = tokio::runtime::Builder::new_current_thread()
            .build()
            .unwrap();

        let launched = service.change_folder(|_| {
            runtime.block_on(service.launch(jvm(), || async { panic!("no session is asked for") }))
        });

        assert_eq!(launched, Ok(Err(GameError::ImportInProgress)));
        assert_eq!(service.status(), GameStatus::Idle);
        // A launch that never started leaves the last game's status and output in the window.
        assert_eq!(*sink.0.lock().unwrap(), 0);
    }
}
