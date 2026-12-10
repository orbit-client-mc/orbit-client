//! The Tauri side of the launcher: builds the auth and game services once at startup and exposes
//! them to the UI. The UI only ever receives account names, UUIDs, login codes and the game's
//! (scrubbed) output, never a token, and it never supplies a command line: it sends structured
//! settings and the launcher builds and validates the arguments itself.

use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};
use std::time::{SystemTime, UNIX_EPOCH};

use tauri::{AppHandle, Emitter, Manager, State};
use tauri_plugin_opener::OpenerExt;

use crate::auth::{
    AccountList, AuthConfig, AuthError, AuthService, Endpoints, KeyringStore, LoginCoordinator,
    PendingLogin, TokioSleeper,
};
use crate::game::GameError;
use crate::game::catalog::GameVersions;
use crate::game::fabric::manage::{Added, InstalledMod, ModsOpError, Removed};
use crate::game::instance::Instance;
use crate::game::java::JavaSearch;
use crate::game::jvm_args::JvmSettings;
use crate::game::log::LogLine;
use crate::game::modpack::error::PackError;
use crate::game::modpack::install::PackProgress;
use crate::game::modpack::remove::PackRemoved;
use crate::game::mojang::fetch::Endpoints as MojangEndpoints;
use crate::game::mojang::install::InstallProgress;
use crate::game::project;
use crate::game::release::ReleaseSource;
use crate::game::sandbox::Isolation;
use crate::game::service::{FolderBusy, GameService, PackInstalled, PackSummary, Readiness};
use crate::game::sources::LocalLayout;
use crate::game::supervisor::{EventSink, GameStatus};
use crate::game::target::PlayTarget;
use crate::import::ImportError;
use crate::import::run::{self, ImportReport, Selection};
use crate::import::sources::{self, ImportRoots, Scan};
use crate::isolation::{self, IsolationError, IsolationStatus};
use crate::modrinth::{ProjectPage, SearchPage, VersionSummary};
use crate::modrinth_link;
use crate::settings::{SavedSettings, SettingsError, SettingsStore};
use crate::update;

/// Application (client) ID baked in by `build.rs`. `None` when the build had none.
const CLIENT_ID: Option<&str> = option_env!("PVPCLIENT_MSA_CLIENT_ID");
const KEYRING_SERVICE: &str = "PvPClient Launcher";
/// Emitted once when the login started by `auth_login_begin` ends, unless it was cancelled.
const LOGIN_EVENT: &str = "auth:login";
/// Emitted with a `GameStatus` on every change. A `starting` status means the previous launch's
/// lines are gone.
const GAME_STATE_EVENT: &str = "game:state";
/// Emitted with batches of `LogLine`s while the game runs.
const GAME_LOG_EVENT: &str = "game:log";
/// Emitted with an `InstallProgress` while a version downloads.
const GAME_PROGRESS_EVENT: &str = "game:progress";
/// Emitted with a `PackProgress` while a modpack installs.
const PACK_PROGRESS_EVENT: &str = "pack:progress";

/// `%APPDATA%/PvPClient`, where the launcher keeps everything it owns.
fn data_dir(app: &AppHandle) -> Result<PathBuf, String> {
    app.path()
        .data_dir()
        .map(|dir| dir.join(crate::DATA_DIR_NAME))
        .map_err(|error| error.to_string())
}

struct Auth {
    service: Arc<AuthService>,
    login: LoginCoordinator,
}

/// Holds the auth service, or why it could not start (for example a `launcher.json` written by a
/// newer launcher). The failure is reported to the UI by each command instead of ending the app.
pub struct AuthState(Result<Auth, AuthError>);

impl AuthState {
    pub fn init(app: &AppHandle) -> Self {
        Self(Self::start(app))
    }

    fn start(app: &AppHandle) -> Result<Auth, AuthError> {
        let data_dir = data_dir(app).map_err(|message| AuthError::Storage { message })?;
        let service = Arc::new(AuthService::new(AuthConfig {
            client_id: CLIENT_ID.map(str::to_owned),
            endpoints: Endpoints::production(),
            data_dir,
            store: Arc::new(KeyringStore::new(KEYRING_SERVICE)),
            sleeper: Arc::new(TokioSleeper),
        })?);
        Ok(Auth {
            login: LoginCoordinator::new(service.clone()),
            service,
        })
    }

    fn get(&self) -> Result<&Auth, AuthError> {
        self.0.as_ref().map_err(Clone::clone)
    }
}

#[tauri::command]
pub fn auth_accounts(state: State<'_, AuthState>) -> Result<AccountList, AuthError> {
    Ok(state.get()?.service.accounts())
}

/// Requests a login code. The wait for the player continues in the background and ends with an
/// `auth:login` event.
#[tauri::command]
pub async fn auth_login_begin(
    app: AppHandle,
    state: State<'_, AuthState>,
) -> Result<PendingLogin, AuthError> {
    state
        .get()?
        .login
        .begin(move |outcome| {
            if let Err(error) = app.emit(LOGIN_EVENT, outcome) {
                eprintln!("could not tell the UI how the login ended: {error}");
            }
        })
        .await
}

/// Returns whether a login was in progress.
#[tauri::command]
pub fn auth_login_cancel(state: State<'_, AuthState>) -> Result<bool, AuthError> {
    Ok(state.get()?.login.cancel())
}

#[tauri::command]
pub fn auth_select(uuid: String, state: State<'_, AuthState>) -> Result<AccountList, AuthError> {
    let auth = state.get()?;
    auth.service.select(&uuid)?;
    Ok(auth.service.accounts())
}

#[tauri::command]
pub fn auth_remove(uuid: String, state: State<'_, AuthState>) -> Result<AccountList, AuthError> {
    let auth = state.get()?;
    auth.service.remove(&uuid)?;
    Ok(auth.service.accounts())
}

/// Checks in the background that a saved account can still start a session, so the UI can ask for
/// a new sign-in before the player presses Play. A revoked login is not an error here: it shows up
/// as `needsSignIn` in the returned list. Anything else (no network, Microsoft down) is.
#[tauri::command]
pub async fn auth_verify(
    uuid: String,
    state: State<'_, AuthState>,
) -> Result<AccountList, AuthError> {
    let auth = state.get()?;
    match auth.service.minecraft_session(&uuid).await {
        Ok(_) | Err(AuthError::SignInRequired) => Ok(auth.service.accounts()),
        Err(error) => Err(error),
    }
}

/// Reports the game's status and output to the webview as events.
struct TauriSink(AppHandle);

impl EventSink for TauriSink {
    fn status(&self, status: &GameStatus) {
        if let Err(error) = self.0.emit(GAME_STATE_EVENT, status) {
            eprintln!("could not tell the UI the game status: {error}");
        }
    }

    fn logs(&self, lines: &[LogLine]) {
        if let Err(error) = self.0.emit(GAME_LOG_EVENT, lines) {
            eprintln!("could not send the game log to the UI: {error}");
        }
    }

    fn progress(&self, progress: &InstallProgress) {
        if let Err(error) = self.0.emit(GAME_PROGRESS_EVENT, progress) {
            eprintln!("could not send the download progress to the UI: {error}");
        }
    }
}

/// Holds the game service, or why it could not start. The failure is reported by each command.
pub struct GameState(Result<Arc<GameService>, GameError>);

impl GameState {
    pub fn init(app: &AppHandle) -> Self {
        Self(Self::start(app))
    }

    fn start(app: &AppHandle) -> Result<Arc<GameService>, GameError> {
        let data_dir = data_dir(app).map_err(|message| GameError::Instance { message })?;
        let service = GameService::new(
            Arc::new(TauriSink(app.clone())),
            Instance::default_in(&data_dir),
            project::project_root().map(LocalLayout::from_environment),
            JavaSearch::from_environment(),
        )
        .with_vanilla(data_dir, MojangEndpoints::mojang())
        .with_orbit_release(ReleaseSource::github());
        Ok(Arc::new(service))
    }

    fn get(&self) -> Result<&Arc<GameService>, GameError> {
        self.0.as_ref().map_err(Clone::clone)
    }
}

/// What launching `target` would find right now: Java, the files (for the 1.8.9 client, the jar and
/// whether it is stale) and every problem that would stop it.
#[tauri::command]
pub async fn game_readiness(
    target: PlayTarget,
    state: State<'_, GameState>,
) -> Result<Readiness, GameError> {
    Ok(state.get()?.readiness_for(target).await)
}

/// The Minecraft versions Vanilla and Fabric can be played on.
#[tauri::command]
pub async fn game_versions(state: State<'_, GameState>) -> Result<GameVersions, GameError> {
    Ok(state.get()?.game_versions().await)
}

#[tauri::command]
pub fn game_status(state: State<'_, GameState>) -> Result<GameStatus, GameError> {
    Ok(state.get()?.status())
}

/// The lines kept from the current or last launch, for a screen opened after they were printed.
#[tauri::command]
pub fn game_logs(state: State<'_, GameState>) -> Result<Vec<LogLine>, GameError> {
    Ok(state.get()?.logs())
}

/// Starts `target` with the given account and JVM settings. Returns once the process has started,
/// after downloading what was missing (reported as `game:progress` events); from then on progress
/// arrives as `game:state` and `game:log` events.
///
/// Whether the game runs isolated is read here from the saved settings, never taken from the UI.
#[tauri::command]
pub async fn game_launch(
    uuid: String,
    target: PlayTarget,
    jvm: JvmSettings,
    game: State<'_, GameState>,
    auth: State<'_, AuthState>,
    settings: State<'_, SettingsState>,
) -> Result<(), GameError> {
    let game = game.get()?;
    let service = Arc::clone(&auth.get()?.service);
    // Settings that cannot be read are no choice, not an "off": an instance that ran isolated
    // then does not start outside its container.
    let isolation = match settings.store().map(|store| store.saved().isolate_game) {
        Ok(Some(true)) => Isolation::AppContainer,
        Ok(Some(false)) => Isolation::Off,
        Ok(None) | Err(_) => Isolation::Unchosen,
    };
    game.launch_target_with(target, jvm, isolation, move || async move {
        service.minecraft_session(&uuid).await
    })
    .await
}

/// Returns whether there was a game to stop.
#[tauri::command]
pub fn game_stop(state: State<'_, GameState>) -> Result<bool, GameError> {
    Ok(state.get()?.stop())
}

fn mod_service<'a>(game: &'a State<'_, GameState>) -> Result<&'a Arc<GameService>, ModsOpError> {
    game.get().map_err(|error| ModsOpError::Storage {
        message: error.to_string(),
    })
}

/// Fabric mods on Modrinth that fit `target`.
#[tauri::command]
pub async fn mods_search(
    target: PlayTarget,
    query: String,
    offset: u32,
    game: State<'_, GameState>,
) -> Result<SearchPage, ModsOpError> {
    mod_service(&game)?
        .mods_search(target, &query, offset)
        .await
}

#[tauri::command]
pub async fn mods_list(
    target: PlayTarget,
    game: State<'_, GameState>,
) -> Result<Vec<InstalledMod>, ModsOpError> {
    mod_service(&game)?.mods_list(target).await
}

/// The page of a mod or a modpack. Its body is the author's: the window filters it.
#[tauri::command]
pub async fn project_page(
    project_id: String,
    game: State<'_, GameState>,
) -> Result<ProjectPage, ModsOpError> {
    mod_service(&game)?.project_page(&project_id).await
}

#[tauri::command]
pub async fn project_versions(
    project_id: String,
    game: State<'_, GameState>,
) -> Result<Vec<VersionSummary>, ModsOpError> {
    mod_service(&game)?.project_versions(&project_id).await
}

/// The window names a project and, if the player chose one, a version; which files that means, and
/// from where, is decided here.
#[tauri::command]
pub async fn mods_install(
    target: PlayTarget,
    project_id: String,
    version_id: Option<String>,
    game: State<'_, GameState>,
) -> Result<Added, ModsOpError> {
    mod_service(&game)?
        .mods_install_version(target, &project_id, version_id.as_deref())
        .await
}

#[tauri::command]
pub async fn mods_set_enabled(
    target: PlayTarget,
    file: String,
    enabled: bool,
    game: State<'_, GameState>,
) -> Result<(), ModsOpError> {
    mod_service(&game)?
        .mods_set_enabled(target, &file, enabled)
        .await
}

#[tauri::command]
pub async fn mods_remove(
    target: PlayTarget,
    file: String,
    game: State<'_, GameState>,
) -> Result<Removed, ModsOpError> {
    mod_service(&game)?.mods_remove(target, &file).await
}

fn pack_service<'a>(game: &'a State<'_, GameState>) -> Result<&'a Arc<GameService>, PackError> {
    game.get().map_err(|error| PackError::Storage {
        message: error.to_string(),
    })
}

/// Fabric modpacks on Modrinth for `minecraft`.
#[tauri::command]
pub async fn packs_search(
    minecraft: String,
    query: String,
    offset: u32,
    game: State<'_, GameState>,
) -> Result<SearchPage, PackError> {
    pack_service(&game)?
        .packs_search(&minecraft, &query, offset)
        .await
}

#[tauri::command]
pub async fn packs_list(game: State<'_, GameState>) -> Result<Vec<PackSummary>, PackError> {
    pack_service(&game)?.packs_list().await
}

/// The window names a project, a version of Minecraft and, if the player chose one, a version of
/// the pack; what is downloaded, from where and into which folder is decided here. Returns when it
/// is installed, reporting `pack:progress` events.
#[tauri::command]
pub async fn packs_install(
    project_id: String,
    minecraft: String,
    version_id: Option<String>,
    app: AppHandle,
    game: State<'_, GameState>,
) -> Result<PackInstalled, PackError> {
    pack_service(&game)?
        .packs_install_version(
            &project_id,
            &minecraft,
            version_id.as_deref(),
            &move |progress: PackProgress| {
                if let Err(error) = app.emit(PACK_PROGRESS_EVENT, progress) {
                    eprintln!("could not send the modpack progress to the UI: {error}");
                }
            },
        )
        .await
}

/// Removes the installed pack with that project id; its worlds and screenshots are kept.
#[tauri::command]
pub async fn packs_remove(
    id: String,
    game: State<'_, GameState>,
) -> Result<PackRemoved, PackError> {
    pack_service(&game)?.packs_remove(&id).await
}

/// Opens a page of modrinth.com in the player's browser. The link comes from an author's
/// description, so what is opened is rebuilt here, and the window has no permission to open it
/// by itself.
#[tauri::command]
pub fn open_modrinth_page(app: AppHandle, url: String) -> Result<(), String> {
    let page = modrinth_link::page_url(&url).ok_or("not a page of modrinth.com")?;
    app.opener()
        .open_url(page, None::<&str>)
        .map_err(|error| error.to_string())
}

/// The version of a newer launcher on GitHub; `None` when this one is the newest, or when the
/// release cannot be read, which only means there is nothing to offer.
#[tauri::command]
pub async fn launcher_update(app: AppHandle) -> Option<String> {
    let current = app.package_info().version.to_string();
    match update::newer_launcher(&ReleaseSource::github(), &current).await {
        Ok(newer) => newer,
        Err(error) => {
            eprintln!("could not check for a newer launcher: {error}");
            None
        }
    }
}

/// Why the launcher did not update itself. The window tells the player, and offers the page.
#[derive(Debug, serde::Serialize)]
#[serde(tag = "kind", rename_all = "camelCase")]
pub enum UpdateFailure {
    /// A game is open: closing the launcher now would take it down.
    GameOpen,
    /// The player said no to Windows' administrator prompt.
    Declined,
    /// Anything else. What went wrong is in the launcher's log, not sent to the window.
    Failed,
}

impl From<update::UpdateError> for UpdateFailure {
    fn from(error: update::UpdateError) -> Self {
        match error {
            update::UpdateError::Declined => Self::Declined,
            other => failed(other),
        }
    }
}

fn failed(error: impl std::fmt::Display) -> UpdateFailure {
    eprintln!("could not update the launcher: {error}");
    UpdateFailure::Failed
}

/// One update at a time: a second press starts nothing.
static UPDATING: AtomicBool = AtomicBool::new(false);

/// Lets the next update start once this one is over, however it ended.
struct UpdatingGuard;

impl UpdatingGuard {
    fn take() -> Option<Self> {
        let was = UPDATING.swap(true, Ordering::AcqRel);
        (!was).then_some(Self)
    }
}

impl Drop for UpdatingGuard {
    fn drop(&mut self) {
        UPDATING.store(false, Ordering::Release);
    }
}

fn is_game_open(state: &GameState) -> bool {
    state.get().is_ok_and(|game| {
        matches!(
            game.status(),
            GameStatus::Starting | GameStatus::Running { .. }
        )
    })
}

/// The launcher's window, for Windows' administrator prompt to belong to. As a number, which can
/// cross to the thread that starts the installer.
#[cfg(windows)]
fn main_window_handle(app: &AppHandle) -> Option<usize> {
    let handle = app.get_webview_window("main")?.hwnd().ok()?;
    Some(handle.0 as usize)
}

#[cfg(not(windows))]
fn main_window_handle(_app: &AppHandle) -> Option<usize> {
    None
}

/// Downloads the newer launcher's installer, starts it and closes this launcher; the installer
/// starts the new one when it is done. Returns only when that did not happen.
#[tauri::command]
pub async fn launcher_update_install(
    app: AppHandle,
    state: State<'_, GameState>,
) -> Result<(), UpdateFailure> {
    let Some(_updating) = UpdatingGuard::take() else {
        return Err(failed("an update is already under way"));
    };
    if is_game_open(&state) {
        return Err(UpdateFailure::GameOpen);
    }
    let dir = data_dir(&app).map_err(failed)?.join("updates");
    let current = app.package_info().version.to_string();
    let installer = update::download_installer(&ReleaseSource::github(), &current, &dir).await?;
    // Play stays usable during the download: look again just before the launcher goes.
    if is_game_open(&state) {
        return Err(UpdateFailure::GameOpen);
    }
    let window = main_window_handle(&app);
    tokio::task::spawn_blocking(move || {
        update::start_installer(&installer, window.map(|handle| handle as *mut _))
    })
    .await
    .map_err(failed)??;
    app.exit(0);
    Ok(())
}

/// Opens the newest release's page, where the installer is. The window sends no address.
#[tauri::command]
pub fn open_launcher_download(app: AppHandle) -> Result<(), String> {
    app.opener()
        .open_url(update::RELEASE_PAGE, None::<&str>)
        .map_err(|error| error.to_string())
}

/// Opens the folder that keeps the worlds and screenshots of removed modpacks. The window sends
/// no path.
#[tauri::command]
pub fn packs_open_kept(app: AppHandle) -> Result<(), PackError> {
    let kept = data_dir(&app)
        .map_err(|message| PackError::Storage { message })?
        .join("kept");
    if !kept.is_dir() {
        return Err(PackError::Storage {
            message: "nothing has been kept yet".to_owned(),
        });
    }
    app.opener()
        .open_path(kept.to_string_lossy(), None::<&str>)
        .map_err(|error| PackError::Storage {
            message: error.to_string(),
        })
}

/// Returns whether there was an install to stop.
#[tauri::command]
pub fn packs_install_cancel(game: State<'_, GameState>) -> Result<bool, PackError> {
    Ok(pack_service(&game)?.packs_install_cancel())
}

fn import_task_failed(error: tauri::Error) -> ImportError {
    ImportError::Io {
        message: error.to_string(),
    }
}

fn import_service(game: &State<'_, GameState>) -> Result<Arc<GameService>, ImportError> {
    game.get().map(Arc::clone).map_err(|error| ImportError::Io {
        message: error.to_string(),
    })
}

/// The other launchers installed here and what each one has to import.
#[tauri::command]
pub async fn import_scan(game: State<'_, GameState>) -> Result<Scan, ImportError> {
    let service = import_service(&game)?;
    tauri::async_runtime::spawn_blocking(move || {
        sources::scan(&ImportRoots::from_environment(), Some(service.game_dir()))
    })
    .await
    .map_err(import_task_failed)
}

/// Imports from the source with that id into the game folder. The UI sends no path.
#[tauri::command]
pub async fn import_run(
    source_id: String,
    selection: Selection,
    game: State<'_, GameState>,
) -> Result<ImportReport, ImportError> {
    let service = import_service(&game)?;
    tauri::async_runtime::spawn_blocking(move || {
        let source = run::find_source(&ImportRoots::from_environment(), &source_id)?;
        let stamp = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map_or(0, |elapsed| elapsed.as_millis());
        service
            .change_folder(|dir| run::run(&source, &selection, dir, stamp))
            .map_err(|busy| match busy {
                FolderBusy::GameRunning => ImportError::GameRunning,
                FolderBusy::AlreadyChanging => ImportError::Busy,
            })?
    })
    .await
    .map_err(import_task_failed)?
}

/// Holds the saved settings, or why they could not be read (for example a `settings.json` written by
/// a newer launcher, which is then left alone). The failure is reported by each command.
pub struct SettingsState(Result<Mutex<SettingsStore>, SettingsError>);

impl SettingsState {
    pub fn init(app: &AppHandle) -> Self {
        Self(
            data_dir(app)
                .map_err(|message| SettingsError::Storage { message })
                .and_then(|dir| SettingsStore::load(&dir))
                .map(Mutex::new),
        )
    }

    fn store(&self) -> Result<MutexGuard<'_, SettingsStore>, SettingsError> {
        let store = self.0.as_ref().map_err(Clone::clone)?;
        // A change is adopted only once written, so a panic elsewhere leaves nothing half done.
        Ok(store.lock().unwrap_or_else(PoisonError::into_inner))
    }
}

/// A saved choice of a modpack that is no longer there is answered as no choice, so the default
/// is shown. The file is left as it is.
#[tauri::command]
pub async fn settings_load(
    state: State<'_, SettingsState>,
    game: State<'_, GameState>,
) -> Result<SavedSettings, SettingsError> {
    let saved = state.store()?.saved().clone();
    Ok(match game.get() {
        Ok(service) => service.usable_settings(saved).await,
        Err(_) => saved,
    })
}

#[tauri::command]
pub fn settings_save_jvm(
    jvm: JvmSettings,
    state: State<'_, SettingsState>,
) -> Result<(), SettingsError> {
    state.store()?.save_jvm(jvm)
}

/// Whether isolating the game is possible here, and whether turning it on asks for the administrator.
#[tauri::command]
pub async fn isolation_status() -> Result<IsolationStatus, IsolationError> {
    tauri::async_runtime::spawn_blocking(isolation::status)
        .await
        .map_err(|error| IsolationError::Failed {
            message: error.to_string(),
        })?
}

/// Turns isolating the game on or off. Turning it on runs the administrator setup first when it is
/// still to be done, and saves the setting only once it is.
#[tauri::command]
pub async fn isolation_set(
    enabled: bool,
    state: State<'_, SettingsState>,
) -> Result<(), IsolationError> {
    // Found out before Windows asks for the administrator, for a choice that could not be kept.
    state
        .store()
        .map(drop)
        .map_err(|error| IsolationError::Settings { error })?;
    if enabled {
        tauri::async_runtime::spawn_blocking(isolation::prepare_to_enable)
            .await
            .map_err(|error| IsolationError::Failed {
                message: error.to_string(),
            })??;
    }
    state
        .store()
        .and_then(|mut store| store.save_isolation(enabled))
        .map_err(|error| IsolationError::Settings { error })
}

#[tauri::command]
pub fn settings_save_target(
    target: PlayTarget,
    state: State<'_, SettingsState>,
) -> Result<(), SettingsError> {
    state.store()?.save_target(target)
}
