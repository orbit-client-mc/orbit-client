//! SIDs and the ACL entries that let a container reach its folders.
//!
//! Two kinds of grant:
//! - [`grant_inherited`]: on a folder and, through inheritance, everything under it. Written with
//!   `SetNamedSecurityInfoW`, which walks the tree once.
//! - [`grant_here_only`]: on one folder and nothing under it, for the folders above the game's
//!   ones. Written with `SetFileSecurityW`, which never walks: on `C:\` the other would rewrite the
//!   whole drive.

use std::ffi::{OsStr, c_void};
use std::io;
use std::mem::{size_of, zeroed};
use std::os::windows::ffi::OsStrExt;
use std::path::Path;
use std::ptr::{null, null_mut};

use windows_sys::Win32::Foundation::{
    ERROR_INSUFFICIENT_BUFFER, ERROR_SUCCESS, GetLastError, LocalFree,
};
use windows_sys::Win32::Security::Authorization::{
    ACCESS_MODE, EXPLICIT_ACCESS_W, GRANT_ACCESS, GetNamedSecurityInfoW, NO_MULTIPLE_TRUSTEE,
    REVOKE_ACCESS, SE_FILE_OBJECT, SET_ACCESS, SetEntriesInAclW, SetNamedSecurityInfoW,
    TRUSTEE_IS_SID, TRUSTEE_IS_UNKNOWN, TRUSTEE_W,
};
use windows_sys::Win32::Security::{
    ACCESS_ALLOWED_ACE, ACE_FLAGS, ACE_HEADER, ACL, ACL_SIZE_INFORMATION, AclSizeInformation,
    CONTAINER_INHERIT_ACE, CopySid, CreateWellKnownSid, DACL_SECURITY_INFORMATION, EqualSid,
    GetAce, GetAclInformation, GetFileSecurityW, GetLengthSid, GetSecurityDescriptorControl,
    GetSecurityDescriptorDacl, INHERIT_ONLY_ACE, InitializeSecurityDescriptor, NO_INHERITANCE,
    OBJECT_INHERIT_ACE, PSECURITY_DESCRIPTOR, PSID, SE_DACL_AUTO_INHERITED, SE_DACL_PROTECTED,
    SECURITY_DESCRIPTOR, SECURITY_MAX_SID_SIZE, SUB_CONTAINERS_AND_OBJECTS_INHERIT,
    SetFileSecurityW, SetSecurityDescriptorControl, SetSecurityDescriptorDacl, WELL_KNOWN_SID_TYPE,
};
use windows_sys::Win32::Storage::FileSystem::{
    FILE_LIST_DIRECTORY, FILE_READ_ATTRIBUTES, FILE_TRAVERSE, SYNCHRONIZE,
};

// From `winnt.h`; windows-sys has them only in its very large `SystemServices` module.
const ACCESS_ALLOWED_ACE_TYPE: u32 = 0;
const SECURITY_DESCRIPTOR_REVISION: u32 = 1;

/// What resolving a path through a folder needs: its names and their attributes, and nothing of
/// what the files hold.
pub const LIST_ONLY: u32 = FILE_LIST_DIRECTORY | FILE_READ_ATTRIBUTES | FILE_TRAVERSE | SYNCHRONIZE;

pub fn wide(text: &OsStr) -> Vec<u16> {
    text.encode_wide().chain(std::iter::once(0)).collect()
}

/// A SID copied into memory this side owns. Stored as `u32`s for the alignment a SID needs.
pub struct OwnedSid(Vec<u32>);

impl OwnedSid {
    /// # Safety
    /// `sid` must point to a valid SID.
    pub unsafe fn copy_of(sid: PSID) -> io::Result<Self> {
        // SAFETY: the caller guarantees `sid` is a valid SID.
        let length = unsafe { GetLengthSid(sid) };
        let mut buffer = vec![0u32; (length as usize).div_ceil(size_of::<u32>())];
        // SAFETY: `buffer` holds at least `length` bytes and `sid` is valid.
        if unsafe { CopySid(length, buffer.as_mut_ptr().cast(), sid) } == 0 {
            return Err(io::Error::last_os_error());
        }
        Ok(Self(buffer))
    }

    pub fn well_known(kind: WELL_KNOWN_SID_TYPE) -> io::Result<Self> {
        let mut buffer = vec![0u32; (SECURITY_MAX_SID_SIZE as usize).div_ceil(size_of::<u32>())];
        let mut size = SECURITY_MAX_SID_SIZE;
        // SAFETY: `buffer` holds `size` bytes.
        let ok =
            unsafe { CreateWellKnownSid(kind, null_mut(), buffer.as_mut_ptr().cast(), &mut size) };
        if ok == 0 {
            return Err(io::Error::last_os_error());
        }
        Ok(Self(buffer))
    }

    pub fn as_psid(&self) -> PSID {
        // The Win32 functions take a mutable pointer but only read through it.
        self.0.as_ptr().cast_mut().cast()
    }
}

/// Frees memory the security functions allocate with `LocalAlloc`.
pub struct LocalMemory(pub *mut c_void);

impl Drop for LocalMemory {
    fn drop(&mut self) {
        if !self.0.is_null() {
            // SAFETY: the pointer came from a function that documents `LocalFree`, once.
            unsafe { LocalFree(self.0) };
        }
    }
}

/// Which allow entries count.
#[derive(Clone, Copy)]
enum Reach {
    /// The folder and everything under it.
    Inherited,
    /// The folder itself, inherited or not.
    Here,
}

/// How an entry's rights must compare with the ones asked for.
#[derive(Clone, Copy)]
enum Fit {
    /// At least those rights.
    AtLeast,
    /// Those rights and no others, so an older, wider grant is replaced.
    Exactly,
}

/// Whether `dacl` allows `sid` `mask`, compared as `fit` says, as far as `reach` asks.
///
/// # Safety
/// `dacl` must be a valid ACL or null.
unsafe fn allows(dacl: *const ACL, sid: &OwnedSid, mask: u32, reach: Reach, fit: Fit) -> bool {
    if dacl.is_null() {
        // No DACL at all lets everyone in.
        return true;
    }
    // SAFETY: zeroed is a valid value for this plain struct.
    let mut info: ACL_SIZE_INFORMATION = unsafe { zeroed() };
    // SAFETY: `dacl` is valid and `info` has the size passed.
    let ok = unsafe {
        GetAclInformation(
            dacl,
            (&raw mut info).cast(),
            size_of::<ACL_SIZE_INFORMATION>() as u32,
            AclSizeInformation,
        )
    };
    if ok == 0 {
        return false;
    }
    let inherits = OBJECT_INHERIT_ACE | CONTAINER_INHERIT_ACE;
    (0..info.AceCount).any(|index| {
        let mut ace: *mut c_void = null_mut();
        // SAFETY: `index` is below the ACL's count.
        if unsafe { GetAce(dacl, index, &mut ace) } == 0 {
            return false;
        }
        // SAFETY: every ACE starts with an ACE_HEADER.
        let header = unsafe { &*ace.cast::<ACE_HEADER>() };
        if u32::from(header.AceType) != ACCESS_ALLOWED_ACE_TYPE {
            return false;
        }
        // SAFETY: the type says it is an allowed ACE, which has this layout.
        let allowed = unsafe { &*ace.cast::<ACCESS_ALLOWED_ACE>() };
        let flags: ACE_FLAGS = u32::from(header.AceFlags);
        let reaches = match reach {
            Reach::Inherited => flags & inherits == inherits,
            Reach::Here => true,
        };
        let fits = match fit {
            Fit::AtLeast => allowed.Mask & mask == mask,
            Fit::Exactly => allowed.Mask == mask,
        };
        reaches
            && flags & INHERIT_ONLY_ACE == 0
            && fits
            // SAFETY: the SID of an allowed ACE starts at `SidStart`.
            && unsafe { EqualSid((&raw const allowed.SidStart).cast_mut().cast(), sid.as_psid()) }
                != 0
    })
}

fn explicit_access(
    sid: &OwnedSid,
    mask: u32,
    mode: ACCESS_MODE,
    inheritance: ACE_FLAGS,
) -> EXPLICIT_ACCESS_W {
    EXPLICIT_ACCESS_W {
        grfAccessPermissions: mask,
        grfAccessMode: mode,
        grfInheritance: inheritance,
        Trustee: TRUSTEE_W {
            pMultipleTrustee: null_mut(),
            MultipleTrusteeOperation: NO_MULTIPLE_TRUSTEE,
            TrusteeForm: TRUSTEE_IS_SID,
            TrusteeType: TRUSTEE_IS_UNKNOWN,
            ptstrName: sid.as_psid().cast(),
        },
    }
}

fn win32(error: u32) -> io::Result<()> {
    if error == ERROR_SUCCESS {
        Ok(())
    } else {
        Err(io::Error::from_raw_os_error(error as i32))
    }
}

/// The folder's DACL, read through `GetNamedSecurityInfoW`, and what frees it.
fn named_dacl(path_w: &[u16]) -> io::Result<(*mut ACL, LocalMemory)> {
    let mut dacl: *mut ACL = null_mut();
    let mut descriptor: PSECURITY_DESCRIPTOR = null_mut();
    // SAFETY: `path_w` is NUL-terminated; the out-pointers are valid.
    win32(unsafe {
        GetNamedSecurityInfoW(
            path_w.as_ptr(),
            SE_FILE_OBJECT,
            DACL_SECURITY_INFORMATION,
            null_mut(),
            null_mut(),
            &mut dacl,
            null_mut(),
            &mut descriptor,
        )
    })?;
    // `dacl` points into `descriptor`, freed when that goes.
    Ok((dacl, LocalMemory(descriptor)))
}

/// Gives `sid` exactly `mask` on `path` and, through inheritance, on everything under it, replacing
/// what it had there. Does nothing when that grant is already there, so only the first launch pays
/// for walking the folder.
pub fn grant_inherited(path: &Path, sid: &OwnedSid, mask: u32) -> io::Result<()> {
    let path_w = wide(path.as_os_str());
    let (dacl, _descriptor) = named_dacl(&path_w)?;
    // SAFETY: `dacl` came from `named_dacl` and lives as long as `_descriptor`.
    if unsafe { allows(dacl, sid, mask, Reach::Inherited, Fit::Exactly) } {
        return Ok(());
    }
    let entry = explicit_access(sid, mask, SET_ACCESS, SUB_CONTAINERS_AND_OBJECTS_INHERIT);
    set_named_dacl(&path_w, dacl, &entry)
}

/// Takes every entry for `sid` off `path` and, through inheritance, off everything under it. A
/// folder without one is left untouched, not rewritten.
pub fn revoke_inherited(path: &Path, sid: &OwnedSid) -> io::Result<()> {
    let path_w = wide(path.as_os_str());
    let (dacl, _descriptor) = named_dacl(&path_w)?;
    // SAFETY: `dacl` came from `named_dacl` and lives as long as `_descriptor`.
    if !unsafe { allows(dacl, sid, 0, Reach::Here, Fit::AtLeast) } {
        return Ok(());
    }
    let entry = explicit_access(sid, 0, REVOKE_ACCESS, NO_INHERITANCE);
    set_named_dacl(&path_w, dacl, &entry)
}

/// Whether `path` passes something on to `sid` through inheritance.
pub fn grants_inherited(path: &Path, sid: &OwnedSid) -> io::Result<bool> {
    let (dacl, _descriptor) = named_dacl(&wide(path.as_os_str()))?;
    // SAFETY: `dacl` came from `named_dacl` and lives as long as `_descriptor`.
    Ok(unsafe { allows(dacl, sid, 0, Reach::Inherited, Fit::AtLeast) })
}

/// Writes `dacl` changed by `entry` back to the folder, which walks the folders under it.
fn set_named_dacl(path_w: &[u16], dacl: *mut ACL, entry: &EXPLICIT_ACCESS_W) -> io::Result<()> {
    let mut updated: *mut ACL = null_mut();
    // SAFETY: one valid entry; `dacl` is the object's current DACL.
    win32(unsafe { SetEntriesInAclW(1, entry, dacl, &mut updated) })?;
    let _updated = LocalMemory(updated.cast());
    // SAFETY: `path_w` is NUL-terminated and `updated` is a valid ACL.
    win32(unsafe {
        SetNamedSecurityInfoW(
            path_w.as_ptr(),
            SE_FILE_OBJECT,
            DACL_SECURITY_INFORMATION,
            null_mut(),
            null_mut(),
            updated,
            null(),
        )
    })
}

/// A folder's security descriptor, as `GetFileSecurityW` gives it (self-relative).
struct Descriptor(Vec<u64>);

impl Descriptor {
    fn read(path_w: &[u16]) -> io::Result<Self> {
        let mut needed = 0u32;
        // SAFETY: a null buffer of size 0 asks for the size.
        let ok = unsafe {
            GetFileSecurityW(
                path_w.as_ptr(),
                DACL_SECURITY_INFORMATION,
                null_mut(),
                0,
                &mut needed,
            )
        };
        // SAFETY: reads the calling thread's last error.
        if ok == 0 && unsafe { GetLastError() } != ERROR_INSUFFICIENT_BUFFER {
            return Err(io::Error::last_os_error());
        }
        let mut buffer = vec![0u64; (needed as usize).div_ceil(size_of::<u64>())];
        // SAFETY: `buffer` holds `needed` bytes.
        let ok = unsafe {
            GetFileSecurityW(
                path_w.as_ptr(),
                DACL_SECURITY_INFORMATION,
                buffer.as_mut_ptr().cast(),
                needed,
                &mut needed,
            )
        };
        if ok == 0 {
            return Err(io::Error::last_os_error());
        }
        Ok(Self(buffer))
    }

    fn as_ptr(&self) -> PSECURITY_DESCRIPTOR {
        self.0.as_ptr().cast_mut().cast()
    }

    /// The DACL, which points into this descriptor, and the control bits that say how it inherits.
    fn dacl(&self) -> io::Result<(*mut ACL, u16)> {
        let (mut present, mut defaulted) = (0, 0);
        let mut dacl: *mut ACL = null_mut();
        // SAFETY: a valid descriptor; valid out-pointers.
        if unsafe {
            GetSecurityDescriptorDacl(self.as_ptr(), &mut present, &mut dacl, &mut defaulted)
        } == 0
        {
            return Err(io::Error::last_os_error());
        }
        let (mut control, mut revision) = (0u16, 0u32);
        // SAFETY: a valid descriptor; valid out-pointers.
        if unsafe { GetSecurityDescriptorControl(self.as_ptr(), &mut control, &mut revision) } == 0
        {
            return Err(io::Error::last_os_error());
        }
        Ok((if present == 0 { null_mut() } else { dacl }, control))
    }
}

/// Whether `sid` can already list `path` itself.
pub fn can_list(path: &Path, sids: &[&OwnedSid]) -> io::Result<bool> {
    let descriptor = Descriptor::read(&wide(path.as_os_str()))?;
    let (dacl, _) = descriptor.dacl()?;
    // SAFETY: `dacl` is the descriptor's own, valid while `descriptor` lives.
    Ok(sids
        .iter()
        .any(|sid| unsafe { allows(dacl, sid, LIST_ONLY, Reach::Here, Fit::AtLeast) }))
}

/// Lets `sid` list `path` itself, and nothing under it. Leaves everything else in its ACL as it was.
pub fn grant_here_only(path: &Path, sid: &OwnedSid) -> io::Result<()> {
    let path_w = wide(path.as_os_str());
    let descriptor = Descriptor::read(&path_w)?;
    let (dacl, control) = descriptor.dacl()?;
    // SAFETY: `dacl` is the descriptor's own.
    if unsafe { allows(dacl, sid, LIST_ONLY, Reach::Here, Fit::AtLeast) } {
        return Ok(());
    }
    let entry = explicit_access(sid, LIST_ONLY, GRANT_ACCESS, NO_INHERITANCE);
    set_here_only(&path_w, dacl, control, &entry)
}

/// Takes `sid`'s entries off `path` itself, without touching what is under it. A folder without
/// one is left untouched.
pub fn revoke_here_only(path: &Path, sid: &OwnedSid) -> io::Result<()> {
    let path_w = wide(path.as_os_str());
    let descriptor = Descriptor::read(&path_w)?;
    let (dacl, control) = descriptor.dacl()?;
    // SAFETY: `dacl` is the descriptor's own.
    if !unsafe { allows(dacl, sid, 0, Reach::Here, Fit::AtLeast) } {
        return Ok(());
    }
    let entry = explicit_access(sid, 0, REVOKE_ACCESS, NO_INHERITANCE);
    set_here_only(&path_w, dacl, control, &entry)
}

/// Writes `dacl` changed by `entry` to the folder alone, with `SetFileSecurityW`, which never walks
/// the folders under it: on `C:\` the other way would rewrite the whole drive.
fn set_here_only(
    path_w: &[u16],
    dacl: *mut ACL,
    control: u16,
    entry: &EXPLICIT_ACCESS_W,
) -> io::Result<()> {
    let mut updated: *mut ACL = null_mut();
    // SAFETY: one valid entry; `dacl` is the folder's current DACL, which keeps its order.
    win32(unsafe { SetEntriesInAclW(1, entry, dacl, &mut updated) })?;
    let _updated = LocalMemory(updated.cast());

    // SAFETY: zeroed is a valid value before `InitializeSecurityDescriptor`.
    let mut next: SECURITY_DESCRIPTOR = unsafe { zeroed() };
    let next_ptr: PSECURITY_DESCRIPTOR = (&raw mut next).cast();
    // The folder keeps how it inherits: protected or not, auto-inherited or not.
    let kept = SE_DACL_PROTECTED | SE_DACL_AUTO_INHERITED;
    // SAFETY: `next` is a local absolute descriptor; `updated` outlives the write below.
    let ok = unsafe {
        InitializeSecurityDescriptor(next_ptr, SECURITY_DESCRIPTOR_REVISION) != 0
            && SetSecurityDescriptorDacl(next_ptr, 1, updated, 0) != 0
            && SetSecurityDescriptorControl(next_ptr, kept, control & kept) != 0
    };
    if !ok {
        return Err(io::Error::last_os_error());
    }
    // SAFETY: `path_w` is NUL-terminated and `next` is a valid descriptor. This call never touches
    // what is under the folder.
    if unsafe { SetFileSecurityW(path_w.as_ptr(), DACL_SECURITY_INFORMATION, next_ptr) } == 0 {
        return Err(io::Error::last_os_error());
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use windows_sys::Win32::Security::WinBuiltinAnyPackageSid;

    use super::*;

    /// How many entries the folder's DACL has, and its control bits.
    fn shape(path: &Path) -> (u32, u16) {
        let descriptor = Descriptor::read(&wide(path.as_os_str())).expect("reads");
        let (dacl, control) = descriptor.dacl().expect("dacl");
        // SAFETY: zeroed is a valid value for this plain struct.
        let mut info: ACL_SIZE_INFORMATION = unsafe { zeroed() };
        // SAFETY: `dacl` is the descriptor's own and `info` has the size passed.
        let ok = unsafe {
            GetAclInformation(
                dacl,
                (&raw mut info).cast(),
                size_of::<ACL_SIZE_INFORMATION>() as u32,
                AclSizeInformation,
            )
        };
        assert_ne!(ok, 0);
        (info.AceCount, control)
    }

    /// The rights `sid` gets on `path` through entries meant to be inherited.
    fn inherited_masks(path: &Path, sid: &OwnedSid) -> Vec<u32> {
        let descriptor = Descriptor::read(&wide(path.as_os_str())).expect("reads");
        let (dacl, _) = descriptor.dacl().expect("dacl");
        let (count, _) = shape(path);
        (0..count)
            .filter_map(|index| {
                let mut ace: *mut c_void = null_mut();
                // SAFETY: `index` is below the ACL's count.
                if unsafe { GetAce(dacl, index, &mut ace) } == 0 {
                    return None;
                }
                // SAFETY: the test only grants allowed entries to this SID.
                let allowed = unsafe { &*ace.cast::<ACCESS_ALLOWED_ACE>() };
                let sid_here = (&raw const allowed.SidStart).cast_mut().cast();
                // SAFETY: the SID of an allowed ACE starts at `SidStart`.
                let is_sid = unsafe { EqualSid(sid_here, sid.as_psid()) } != 0;
                let inherits = u32::from(allowed.Header.AceFlags) & CONTAINER_INHERIT_ACE != 0;
                (is_sid && inherits).then_some(allowed.Mask)
            })
            .collect()
    }

    #[test]
    fn a_new_grant_replaces_a_wider_one_and_a_revoke_takes_it_off_everything() {
        const WIDE: u32 = 0x001F_01FF;
        const NARROW: u32 = 0x0012_00A9;
        let folder = tempfile::TempDir::new().expect("temp");
        let child = folder.path().join("child");
        std::fs::create_dir(&child).expect("child");
        let sid = OwnedSid::well_known(WinBuiltinAnyPackageSid).expect("sid");
        assert!(!grants_inherited(folder.path(), &sid).expect("checks"));

        grant_inherited(folder.path(), &sid, WIDE).expect("grants wide");
        grant_inherited(folder.path(), &sid, NARROW).expect("grants narrow");

        assert_eq!(inherited_masks(folder.path(), &sid), [NARROW]);
        assert!(grants_inherited(folder.path(), &sid).expect("checks"));
        assert!(grants_inherited(&child, &sid).expect("checks the child"));

        revoke_inherited(folder.path(), &sid).expect("revokes");

        assert!(inherited_masks(folder.path(), &sid).is_empty());
        assert!(!grants_inherited(folder.path(), &sid).expect("checks"));
        assert!(!grants_inherited(&child, &sid).expect("checks the child"));
    }

    #[test]
    fn a_list_only_grant_adds_one_entry_and_keeps_how_the_folder_inherits() {
        let folder = tempfile::TempDir::new().expect("temp");
        let child = folder.path().join("child");
        std::fs::create_dir(&child).expect("child");
        let sid = OwnedSid::well_known(WinBuiltinAnyPackageSid).expect("sid");
        let (aces, control) = shape(folder.path());
        let child_before = shape(&child);
        assert!(!can_list(folder.path(), &[&sid]).expect("checks"));

        grant_here_only(folder.path(), &sid).expect("grants");
        grant_here_only(folder.path(), &sid).expect("grants again");

        assert_eq!(shape(folder.path()), (aces + 1, control));
        assert!(can_list(folder.path(), &[&sid]).expect("checks"));
        // Nothing under the folder changes.
        assert_eq!(shape(&child), child_before);
        assert!(!can_list(&child, &[&sid]).expect("checks"));
    }
}
