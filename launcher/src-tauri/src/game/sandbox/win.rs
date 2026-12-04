//! The Win32 side of the sandbox: the AppContainer profile, its capabilities and the folders it is
//! given. The ACL grants are in [`super::acl`], starting the process in [`super::process`].

use std::ffi::OsStr;
use std::io;
use std::path::{Path, PathBuf};
use std::ptr::{null, null_mut};

use windows_sys::Win32::Foundation::{ERROR_ACCESS_DENIED, ERROR_ALREADY_EXISTS, LocalFree};
use windows_sys::Win32::Security::Isolation::{
    CreateAppContainerProfile, DeleteAppContainerProfile, DeriveAppContainerSidFromAppContainerName,
};
use windows_sys::Win32::Security::{
    DeriveCapabilitySidsFromName, FreeSid, PSID, WinCapabilityInternetClientSid,
};
use windows_sys::Win32::Storage::FileSystem::{
    DELETE, FILE_DELETE_CHILD, FILE_GENERIC_EXECUTE, FILE_GENERIC_READ, FILE_GENERIC_WRITE,
};

use super::acl::{self, OwnedSid, grant_inherited, wide};
use super::ledger::{self, Grant};
use super::{Containment, SandboxError, parent_folders, walk};

/// The capability every instance holds, and the only one `shared/` and the Java home are granted
/// to: read once, it is the same for every instance.
const GAME_FILES_CAPABILITY: &str = "pvpclientGameFiles";
const DISPLAY_NAME: &str = "Orbit: game";
const DESCRIPTION: &str =
    "Minecraft as the Orbit launcher runs it, isolated from the rest of the PC";
/// `HRESULT_FROM_WIN32(ERROR_ALREADY_EXISTS)`: the profile was made on an earlier launch.
const PROFILE_EXISTS: i32 = (0x8007_0000_u32 | ERROR_ALREADY_EXISTS) as i32;
const READ_AND_RUN: u32 = FILE_GENERIC_READ | FILE_GENERIC_EXECUTE;
/// Everything in its own folder but changing who may use it (`WRITE_DAC`, `WRITE_OWNER`): the game
/// cannot open its folder to other containers, nor take its own grant off to have it rewritten.
const MODIFY: u32 =
    FILE_GENERIC_READ | FILE_GENERIC_WRITE | FILE_GENERIC_EXECUTE | DELETE | FILE_DELETE_CHILD;

fn failed(step: &'static str, error: &io::Error) -> SandboxError {
    SandboxError {
        step,
        message: error.to_string(),
    }
}

fn hresult_error(hresult: i32) -> io::Error {
    io::Error::other(format!("HRESULT 0x{:08X}", hresult as u32))
}

/// Writes down every grant `prepare` is about to make, for the uninstaller.
fn record(containment: &Containment) -> io::Result<()> {
    let readable = containment.readable.iter().map(PathBuf::as_path);
    let granted: Vec<&Path> = std::iter::once(containment.instance_dir.as_path())
        .chain(readable)
        .collect();
    let grants = std::iter::once(Grant::Container {
        name: containment.name.clone(),
        path: containment.instance_dir.clone(),
    })
    .chain(containment.readable.iter().cloned().map(Grant::GameFiles))
    .chain(parent_folders(&granted).into_iter().map(Grant::ListOnly));
    ledger::record(&containment.ledger, grants)
}

/// The SID of the AppContainer called `name`, whether or not its profile exists.
pub(super) fn derived_sid(name: &str) -> io::Result<OwnedSid> {
    let name = wide(OsStr::new(name));
    let mut sid: PSID = null_mut();
    // SAFETY: `name` is NUL-terminated; `sid` receives a SID to free with `FreeSid`.
    let result = unsafe { DeriveAppContainerSidFromAppContainerName(name.as_ptr(), &mut sid) };
    if result < 0 {
        return Err(hresult_error(result));
    }
    // SAFETY: the call succeeded, so `sid` is valid until freed below.
    let copied = unsafe { OwnedSid::copy_of(sid) };
    // SAFETY: the function documents `FreeSid` for the SID it returns.
    unsafe { FreeSid(sid) };
    copied
}

/// Whether the container called `name` was ever given `instance_dir`.
pub fn was_contained(name: &str, instance_dir: &Path) -> io::Result<bool> {
    if !instance_dir.exists() {
        return Ok(false);
    }
    acl::grants_inherited(instance_dir, &derived_sid(name)?)
}

/// Takes the grant of `instance_dir` away from the container called `name`, and its profile.
pub fn release(name: &str, instance_dir: &Path) -> io::Result<()> {
    if instance_dir.exists() {
        acl::revoke_inherited(instance_dir, &derived_sid(name)?)?;
    }
    delete_profile(name)
}

/// The SID of the AppContainer called `name`, creating its profile the first time.
fn container_sid(name: &str) -> io::Result<OwnedSid> {
    let name = wide(OsStr::new(name));
    let display = wide(OsStr::new(DISPLAY_NAME));
    let description = wide(OsStr::new(DESCRIPTION));
    let mut sid: PSID = null_mut();
    // SAFETY: the strings are NUL-terminated and outlive the call; no capabilities are passed.
    let mut result = unsafe {
        CreateAppContainerProfile(
            name.as_ptr(),
            display.as_ptr(),
            description.as_ptr(),
            null(),
            0,
            &mut sid,
        )
    };
    if result == PROFILE_EXISTS {
        // SAFETY: `name` is NUL-terminated; `sid` receives a SID to free with `FreeSid`.
        result = unsafe { DeriveAppContainerSidFromAppContainerName(name.as_ptr(), &mut sid) };
    }
    if result < 0 {
        return Err(hresult_error(result));
    }
    // SAFETY: the call succeeded, so `sid` is valid until freed below.
    let copied = unsafe { OwnedSid::copy_of(sid) };
    // SAFETY: both functions document `FreeSid` for the SID they return.
    unsafe { FreeSid(sid) };
    copied
}

/// Removes the AppContainer profile called `name`. The grants made to it stay in the folders' ACLs
/// but name a SID nothing runs as any more.
pub fn delete_profile(name: &str) -> io::Result<()> {
    let name = wide(OsStr::new(name));
    // SAFETY: `name` is NUL-terminated.
    let result = unsafe { DeleteAppContainerProfile(name.as_ptr()) };
    if result < 0 {
        return Err(hresult_error(result));
    }
    Ok(())
}

/// The SID of the capability called `name`, as `DeriveCapabilitySidsFromName` makes it.
fn named_capability(name: &str) -> io::Result<OwnedSid> {
    let name = wide(OsStr::new(name));
    let (mut groups, mut group_count): (*mut PSID, u32) = (null_mut(), 0);
    let (mut capabilities, mut capability_count): (*mut PSID, u32) = (null_mut(), 0);
    // SAFETY: `name` is NUL-terminated; the four out-pointers are valid.
    let ok = unsafe {
        DeriveCapabilitySidsFromName(
            name.as_ptr(),
            &mut groups,
            &mut group_count,
            &mut capabilities,
            &mut capability_count,
        )
    };
    if ok == 0 {
        return Err(io::Error::last_os_error());
    }
    let copied = if capability_count == 0 {
        Err(io::Error::other("Windows derived no capability SID"))
    } else {
        // SAFETY: `capabilities` holds `capability_count` valid SIDs.
        unsafe { OwnedSid::copy_of(*capabilities) }
    };
    // SAFETY: each SID and both arrays come from the call above, which documents `LocalFree`.
    unsafe {
        for (array, count) in [(groups, group_count), (capabilities, capability_count)] {
            for index in 0..count as usize {
                LocalFree(*array.add(index));
            }
            LocalFree(array.cast());
        }
    }
    copied
}

/// The capability `shared/`, the Java home and the folders above them are granted to.
pub fn game_files_capability() -> io::Result<OwnedSid> {
    named_capability(GAME_FILES_CAPABILITY)
}

/// Everything a sandboxed launch needs, ready to start the process.
pub struct Prepared {
    pub container: OwnedSid,
    pub capabilities: Vec<OwnedSid>,
}

pub fn prepare(containment: &Containment) -> Result<Prepared, SandboxError> {
    let container = container_sid(&containment.name).map_err(|e| failed("AppContainer", &e))?;
    let game_files = game_files_capability().map_err(|e| failed("capability", &e))?;
    let internet = OwnedSid::well_known(WinCapabilityInternetClientSid)
        .map_err(|e| failed("capability", &e))?;

    record(containment).map_err(|e| failed("record", &e))?;
    // A version played for the first time has no folder yet, and a grant needs one.
    std::fs::create_dir_all(&containment.instance_dir)
        .and_then(|()| grant_inherited(&containment.instance_dir, &container, MODIFY))
        .map_err(|e| failed("instance folder", &e))?;
    for folder in &containment.readable {
        match grant_inherited(folder, &game_files, READ_AND_RUN) {
            Ok(()) => {}
            // A folder the player cannot change, such as a Java under Program Files, which every
            // AppContainer can already read. If it cannot, the launch says so.
            Err(error) if error.raw_os_error() == Some(ERROR_ACCESS_DENIED as i32) => {}
            Err(error) => return Err(failed("game files", &error)),
        }
    }
    let granted: Vec<&Path> = std::iter::once(containment.instance_dir.as_path())
        .chain(containment.readable.iter().map(PathBuf::as_path))
        .collect();
    walk::open_parents(&game_files, &granted)?;
    Ok(Prepared {
        container,
        capabilities: vec![game_files, internet],
    })
}
