//! Whether a newer launcher has been released, and installing it. The version comes from the same
//! manifest the jars come from. The installer is downloaded from the address the manifest must give
//! it, checked against its SHA-512, and started by Windows, which asks the player for administrator
//! rights. It closes this launcher if it is still open, installs, and starts the new one.

use std::fs::File;
use std::io::{self, Read};
use std::path::{Path, PathBuf};

use thiserror::Error;

use crate::game::mojang::fetch::{Checksum, Download, Fetcher, sha512_hex};
use crate::game::mojang::install::InstallError;
use crate::game::release::{self, RefreshError, ReleaseError, ReleaseSource};

/// Where a player downloads the newest installer. Fixed: nothing read from the network is opened.
pub const RELEASE_PAGE: &str = "https://github.com/orbit-client-mc/orbit-client/releases/latest";

/// What Tauri's NSIS installer is told: only a progress bar (`/P`), start the launcher once
/// installed (`/R`), and an update (`/UPDATE`), so the old uninstaller leaves game isolation as it is.
const INSTALLER_ARGS: &str = "/P /R /UPDATE";

#[derive(Debug, Error)]
pub enum UpdateError {
    #[error("{0}")]
    Refresh(#[from] RefreshError),
    #[error("{0}")]
    Release(#[from] ReleaseError),
    #[error("{0}")]
    Download(#[from] InstallError),
    #[error("the newest release is not newer than this launcher")]
    NotNewer,
    #[error("the newest release has no installer")]
    NoInstaller,
    #[error("the installer on disk is not the one the release lists")]
    Changed,
    #[error("could not prepare the folder for the installer: {0}")]
    Storage(io::Error),
    /// The player said no to Windows' administrator prompt.
    #[error("the installer was not allowed to run")]
    Declined,
    #[error("could not start the installer: {0}")]
    Start(io::Error),
}

/// The newest release's version when it is newer than `current`, this launcher's own version.
pub async fn newer_launcher(
    source: &ReleaseSource,
    current: &str,
) -> Result<Option<String>, RefreshError> {
    // The release only has a Windows installer to offer.
    if !cfg!(windows) {
        return Ok(None);
    }
    let manifest = release::latest_manifest(source).await?;
    let version = release::release_version(&manifest)?;
    Ok(is_newer(&version, current).then_some(version))
}

/// A downloaded installer, held open so that nothing can change it until it has been started.
#[derive(Debug)]
pub struct ReadyInstaller {
    pub path: PathBuf,
    /// Shared for reading only: the file cannot be written, renamed or deleted while it is open.
    _held: File,
}

/// Downloads the newest installer into `dir`, which keeps nothing else, when it is newer than
/// `current`. The file is checked against the size and SHA-512 the manifest gives it, once as it
/// arrives and again on disk, through the handle that then keeps it as it is.
pub async fn download_installer(
    source: &ReleaseSource,
    current: &str,
    dir: &Path,
) -> Result<ReadyInstaller, UpdateError> {
    let manifest = release::latest_manifest(source).await?;
    let installer =
        release::installer(&manifest, &source.download_prefix)?.ok_or(UpdateError::NoInstaller)?;
    if !is_newer(&installer.version, current) {
        return Err(UpdateError::NotNewer);
    }
    empty_folder(dir).map_err(UpdateError::Storage)?;
    // A plain `X.Y.Z`, as `is_newer` accepted it.
    let dest = dir.join(format!("Orbit-client-{}-setup.exe", installer.version));
    let download = Download {
        url: installer.url,
        dest: dest.clone(),
        checksum: Checksum::Sha512(installer.sha512.clone()),
        size: installer.size,
    };
    Fetcher::new(source.origins.clone())?
        .file(&download, &|_| {})
        .await?;
    let held = hold_checked(&dest, &installer.sha512, installer.size)?;
    Ok(ReadyInstaller {
        path: dest,
        _held: held,
    })
}

/// Opens `path` so that it can only be read while open, and checks what it holds.
fn hold_checked(path: &Path, sha512: &str, size: u64) -> Result<File, UpdateError> {
    let mut file = open_read_only_shared(path).map_err(UpdateError::Storage)?;
    let mut bytes = Vec::new();
    // One more byte than expected, so a longer file is told apart without reading it all.
    (&mut file)
        .take(size.saturating_add(1))
        .read_to_end(&mut bytes)
        .map_err(UpdateError::Storage)?;
    if bytes.len() as u64 != size || sha512_hex(&bytes) != sha512 {
        return Err(UpdateError::Changed);
    }
    Ok(file)
}

#[cfg(windows)]
fn open_read_only_shared(path: &Path) -> io::Result<File> {
    use std::os::windows::fs::OpenOptionsExt;
    use windows_sys::Win32::Storage::FileSystem::FILE_SHARE_READ;
    std::fs::OpenOptions::new()
        .read(true)
        .share_mode(FILE_SHARE_READ)
        .open(path)
}

#[cfg(not(windows))]
fn open_read_only_shared(path: &Path) -> io::Result<File> {
    File::open(path)
}

/// Installers of earlier updates go, so the folder holds one at most.
fn empty_folder(dir: &Path) -> io::Result<()> {
    match std::fs::remove_dir_all(dir) {
        Err(error) if error.kind() != io::ErrorKind::NotFound => return Err(error),
        _ => {}
    }
    std::fs::create_dir_all(dir)
}

/// Starts the installer; returns once Windows has started it, after the player allowed it. The
/// administrator prompt belongs to `window`, the launcher's own, so it comes up in front. Blocking.
#[cfg(windows)]
pub fn start_installer(
    installer: &ReadyInstaller,
    window: Option<*mut std::ffi::c_void>,
) -> Result<(), UpdateError> {
    use std::mem::{size_of, zeroed};
    use std::os::windows::ffi::OsStrExt;
    use windows_sys::Win32::Foundation::ERROR_CANCELLED;
    use windows_sys::Win32::System::Com::{
        COINIT_APARTMENTTHREADED, COINIT_DISABLE_OLE1DDE, CoInitializeEx, CoUninitialize,
    };
    use windows_sys::Win32::UI::Shell::{SEE_MASK_NOASYNC, SHELLEXECUTEINFOW, ShellExecuteExW};

    /// `SW_SHOWNORMAL`: the installer's progress bar is seen.
    const SHOWN: i32 = 1;
    fn wide(text: &std::ffi::OsStr) -> Vec<u16> {
        text.encode_wide().chain(Some(0)).collect()
    }

    let file = wide(installer.path.as_os_str());
    let parameters = wide(std::ffi::OsStr::new(INSTALLER_ARGS));
    // SAFETY: zeroed is a valid value for this plain struct.
    let mut info: SHELLEXECUTEINFOW = unsafe { zeroed() };
    info.cbSize = size_of::<SHELLEXECUTEINFOW>() as u32;
    info.fMask = SEE_MASK_NOASYNC;
    info.hwnd = window.unwrap_or(std::ptr::null_mut());
    info.lpFile = file.as_ptr();
    info.lpParameters = parameters.as_ptr();
    info.nShow = SHOWN;
    // ShellExecuteEx may hand the work to COM, which this thread has to have started: see its
    // documentation. A failure leaves COM as it was, and the call is tried anyway.
    // SAFETY: no reserved pointer; undone below only when it succeeded.
    let com = unsafe {
        CoInitializeEx(
            std::ptr::null(),
            (COINIT_APARTMENTTHREADED | COINIT_DISABLE_OLE1DDE) as u32,
        )
    };
    // SAFETY: every string is NUL-terminated and outlives the call; the window handle is the
    // launcher's own, or null. No process handle is asked for.
    let started = unsafe { ShellExecuteExW(&mut info) } != 0;
    let error = io::Error::last_os_error();
    if com >= 0 {
        // SAFETY: pairs the successful `CoInitializeEx` above, on the same thread.
        unsafe { CoUninitialize() };
    }
    if started {
        return Ok(());
    }
    if error.raw_os_error() == Some(ERROR_CANCELLED as i32) {
        return Err(UpdateError::Declined);
    }
    Err(UpdateError::Start(error))
}

/// Only Windows has an installer to start.
#[cfg(not(windows))]
pub fn start_installer(
    _installer: &ReadyInstaller,
    _window: Option<*mut std::ffi::c_void>,
) -> Result<(), UpdateError> {
    Err(UpdateError::Start(io::Error::from(
        io::ErrorKind::Unsupported,
    )))
}

/// `true` when `release` is a later `X.Y.Z` than `current`, both in plain digits. A version of
/// another shape is never newer, so an odd one cannot keep the notice on screen.
fn is_newer(release: &str, current: &str) -> bool {
    match (numbers(release), numbers(current)) {
        (Some(release), Some(current)) => release > current,
        _ => false,
    }
}

fn numbers(version: &str) -> Option<[u64; 3]> {
    let mut parts = version.split('.');
    let mut number = || {
        parts
            .next()
            .filter(|part| !part.is_empty() && part.bytes().all(|byte| byte.is_ascii_digit()))
            .and_then(|part| part.parse().ok())
    };
    let numbers = [number()?, number()?, number()?];
    parts.next().is_none().then_some(numbers)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_later_patch_minor_or_major_is_newer() {
        assert!(is_newer("0.1.2", "0.1.1"));
        assert!(is_newer("0.2.0", "0.1.9"));
        assert!(is_newer("1.0.0", "0.9.9"));
    }

    #[test]
    fn parts_compare_as_numbers_not_text() {
        assert!(is_newer("0.1.10", "0.1.9"));
        assert!(!is_newer("0.1.9", "0.1.10"));
    }

    #[test]
    fn the_same_or_an_older_version_is_not_newer() {
        assert!(!is_newer("0.1.1", "0.1.1"));
        assert!(!is_newer("0.1.0", "0.1.1"));
    }

    #[test]
    fn a_version_of_another_shape_is_never_newer() {
        assert!(!is_newer("0.2.0-beta", "0.1.1"));
        assert!(!is_newer("0.2.0", "dev"));
        assert!(!is_newer("", "0.1.1"));
        assert!(!is_newer("0.1.+3", "0.1.1"));
        assert!(!is_newer("0.1.1.0", "0.1.1"));
        assert!(!is_newer("0.2", "0.1.1"));
    }
}
