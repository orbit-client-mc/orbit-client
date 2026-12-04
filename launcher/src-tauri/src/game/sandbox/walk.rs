//! The folders above the game's ones. Java (`toRealPath`, which Java 24+ and Fabric Loader use)
//! resolves a path by listing every folder on the way to it, starting at `C:\`, and a container may
//! list none of them by default. Each one gets a list-only entry for the game files capability,
//! on that folder alone: the game can see the names in it, never what the files hold.
//!
//! The player's own folders are changed by the launcher. `C:\` and the profiles folder
//! (`C:\Users`) belong to the system: those two are changed once, by the launcher started again
//! as administrator with [`ELEVATED_SETUP_FLAG`] and nothing else, which only ever touches them.

use std::ffi::OsStr;
use std::io;
use std::mem::{size_of, zeroed};
use std::path::{Path, PathBuf};

use windows_sys::Win32::Foundation::{
    CloseHandle, ERROR_ACCESS_DENIED, ERROR_CANCELLED, WAIT_OBJECT_0,
};
use windows_sys::Win32::Security::WinBuiltinAnyPackageSid;
use windows_sys::Win32::System::Threading::{GetExitCodeProcess, INFINITE, WaitForSingleObject};
use windows_sys::Win32::UI::Shell::{
    GetProfilesDirectoryW, SEE_MASK_NOASYNC, SEE_MASK_NOCLOSEPROCESS, SHELLEXECUTEINFOW,
    ShellExecuteExW,
};

use super::acl::{self, OwnedSid, wide};
use super::{SandboxError, parent_folders, win};

/// The only argument of the elevated setup. It takes no value: what it changes is fixed.
pub const ELEVATED_SETUP_FLAG: &str = "--orbit-isolation-setup";
/// `SW_HIDE`: the elevated setup has no window of its own.
const HIDDEN: i32 = 0;
/// The longest profiles folder path asked for.
const MAX_PROFILES_DIR: usize = 1024;

fn denied(error: &io::Error) -> bool {
    error.raw_os_error() == Some(ERROR_ACCESS_DENIED as i32)
}

/// Lets the containers list every folder above `folders`. The system folders it cannot change are
/// reported as needing the administrator setup.
pub fn open_parents(capability: &OwnedSid, folders: &[&Path]) -> Result<(), SandboxError> {
    let failed = |error: io::Error| SandboxError {
        step: "parent folders",
        message: error.to_string(),
    };
    let any_package = OwnedSid::well_known(WinBuiltinAnyPackageSid).map_err(failed)?;
    let mut needs_admin = Vec::new();
    for parent in parent_folders(folders) {
        if acl::can_list(&parent, &[capability, &any_package]).map_err(failed)? {
            continue;
        }
        match acl::grant_here_only(&parent, capability) {
            Ok(()) => {}
            Err(error) if denied(&error) => needs_admin.push(parent),
            Err(error) => return Err(failed(error)),
        }
    }
    if needs_admin.is_empty() {
        return Ok(());
    }
    // Only the system folders are what the administrator setup changes; any other folder the
    // player cannot change, such as one on another drive, the setup would not fix.
    let system = system_folders().map_err(failed)?;
    let step = if needs_admin.iter().all(|folder| system.contains(folder)) {
        super::NEEDS_ADMIN_STEP
    } else {
        "parent folders"
    };
    let folders: Vec<String> = needs_admin
        .iter()
        .map(|p| p.display().to_string())
        .collect();
    Err(SandboxError {
        step,
        message: format!("cannot open {} to the game", folders.join(", ")),
    })
}

/// `C:\Users` and the root of its drive: the folders only the administrator setup changes.
pub(super) fn system_folders() -> io::Result<Vec<PathBuf>> {
    let mut buffer = vec![0u16; MAX_PROFILES_DIR];
    let mut size = MAX_PROFILES_DIR as u32;
    // SAFETY: `buffer` holds `size` UTF-16 units.
    if unsafe { GetProfilesDirectoryW(buffer.as_mut_ptr(), &mut size) } == 0 {
        return Err(io::Error::last_os_error());
    }
    let length = buffer
        .iter()
        .position(|&unit| unit == 0)
        .unwrap_or(buffer.len());
    let profiles = PathBuf::from(String::from_utf16_lossy(&buffer[..length]));
    let root = profiles
        .ancestors()
        .last()
        .map(Path::to_owned)
        .ok_or_else(|| io::Error::other("the profiles folder has no drive"))?;
    Ok(vec![root, profiles])
}

/// Whether the administrator setup is still to be done on this PC.
pub fn needs_admin_setup() -> io::Result<bool> {
    let capability = win::game_files_capability()?;
    let any_package = OwnedSid::well_known(WinBuiltinAnyPackageSid)?;
    for folder in system_folders()? {
        if !acl::can_list(&folder, &[&capability, &any_package])? {
            return Ok(true);
        }
    }
    Ok(false)
}

/// What the launcher does when started with [`ELEVATED_SETUP_FLAG`], as administrator. Returns the
/// process exit code.
pub fn run_elevated_setup() -> i32 {
    let outcome = win::game_files_capability().and_then(|capability| {
        system_folders()?
            .iter()
            .try_for_each(|folder| acl::grant_here_only(folder, &capability))
    });
    match outcome {
        Ok(()) => 0,
        Err(error) => {
            eprintln!("isolation setup failed: {error}");
            1
        }
    }
}

/// Why the administrator setup did not happen.
#[derive(Debug)]
pub enum SetupError {
    /// The player said no to Windows' prompt.
    Declined,
    Failed(io::Error),
}

/// Starts this launcher again as administrator, which Windows asks the player about, to do the
/// setup; waits for it.
pub fn request_admin_setup() -> Result<(), SetupError> {
    let exe = std::env::current_exe().map_err(SetupError::Failed)?;
    let file = wide(exe.as_os_str());
    let verb = wide(OsStr::new("runas"));
    let parameters = wide(OsStr::new(ELEVATED_SETUP_FLAG));
    // SAFETY: zeroed is a valid value for this plain struct.
    let mut info: SHELLEXECUTEINFOW = unsafe { zeroed() };
    info.cbSize = size_of::<SHELLEXECUTEINFOW>() as u32;
    info.fMask = SEE_MASK_NOCLOSEPROCESS | SEE_MASK_NOASYNC;
    info.lpVerb = verb.as_ptr();
    info.lpFile = file.as_ptr();
    info.lpParameters = parameters.as_ptr();
    info.nShow = HIDDEN;
    // SAFETY: every string is NUL-terminated and outlives the call.
    if unsafe { ShellExecuteExW(&mut info) } == 0 {
        let error = io::Error::last_os_error();
        if error.raw_os_error() == Some(ERROR_CANCELLED as i32) {
            return Err(SetupError::Declined);
        }
        return Err(SetupError::Failed(error));
    }
    let process = info.hProcess;
    if process.is_null() {
        return Err(SetupError::Failed(io::Error::other(
            "no process was started",
        )));
    }
    let mut code = 1u32;
    // SAFETY: a process handle this side owns, closed once below.
    let waited = unsafe {
        WaitForSingleObject(process, INFINITE) == WAIT_OBJECT_0
            && GetExitCodeProcess(process, &mut code) != 0
    };
    // SAFETY: the handle from `ShellExecuteExW`, closed once.
    unsafe { CloseHandle(process) };
    match (waited, code) {
        (true, 0) => Ok(()),
        (true, code) => Err(SetupError::Failed(io::Error::other(format!(
            "the setup ended with code {code}"
        )))),
        (false, _) => Err(SetupError::Failed(io::Error::last_os_error())),
    }
}
