// Prevents additional console window on Windows in release, DO NOT REMOVE!!
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

fn main() {
    // Started again as administrator by the game isolation setup: it does only that and ends.
    #[cfg(windows)]
    if std::env::args_os()
        .nth(1)
        .is_some_and(|arg| arg == launcher_lib::game::sandbox::ELEVATED_SETUP_FLAG)
    {
        std::process::exit(launcher_lib::game::sandbox::run_elevated_setup());
    }
    // Started as administrator by the uninstaller, to take back what isolation granted.
    #[cfg(windows)]
    if std::env::args_os()
        .nth(1)
        .is_some_and(|arg| arg == launcher_lib::game::sandbox::ELEVATED_CLEANUP_FLAG)
    {
        std::process::exit(launcher_lib::game::sandbox::run_elevated_cleanup(
            launcher_lib::DATA_DIR_NAME,
        ));
    }
    launcher_lib::run()
}
