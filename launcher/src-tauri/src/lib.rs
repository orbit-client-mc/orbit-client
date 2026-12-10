mod atomic_file;

/// The launcher's folder in the roaming application data folder.
pub const DATA_DIR_NAME: &str = "PvPClient";
pub mod auth;
mod commands;
pub mod game;
pub mod import;
mod isolation;
pub mod modrinth;
mod modrinth_link;
pub mod settings;
pub mod update;

use tauri::Manager;

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_opener::init())
        .setup(|app| {
            app.manage(commands::AuthState::init(app.handle()));
            app.manage(commands::GameState::init(app.handle()));
            app.manage(commands::SettingsState::init(app.handle()));
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            commands::auth_accounts,
            commands::auth_login_begin,
            commands::auth_login_cancel,
            commands::auth_select,
            commands::auth_remove,
            commands::auth_verify,
            commands::game_readiness,
            commands::game_status,
            commands::game_versions,
            commands::game_logs,
            commands::game_launch,
            commands::game_stop,
            commands::import_scan,
            commands::import_run,
            commands::settings_load,
            commands::settings_save_jvm,
            commands::settings_save_target,
            commands::isolation_status,
            commands::isolation_set,
            commands::project_page,
            commands::project_versions,
            commands::open_modrinth_page,
            commands::mods_search,
            commands::mods_list,
            commands::mods_install,
            commands::mods_set_enabled,
            commands::mods_remove,
            commands::packs_search,
            commands::packs_list,
            commands::packs_install,
            commands::packs_install_cancel,
            commands::packs_remove,
            commands::packs_open_kept,
            commands::launcher_update,
            commands::launcher_update_install,
            commands::open_launcher_download,
        ])
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}
