//! Starting the game inside its AppContainer with `CreateProcessW`, which `std` cannot do on stable
//! Rust, and waiting for it. The game and everything it starts share one job, so stopping it stops
//! them all, and nothing it started outlives it.

use std::ffi::{OsStr, c_void};
use std::fs::File;
use std::io;
use std::mem::{size_of, size_of_val, zeroed};
use std::os::windows::io::{AsRawHandle, FromRawHandle, OwnedHandle};
use std::os::windows::process::ExitStatusExt;
use std::path::Path;
use std::process::ExitStatus;
use std::ptr::{null, null_mut};
use std::sync::Arc;

use tokio::sync::oneshot;
use windows_sys::Win32::Foundation::{
    GENERIC_READ, HANDLE, HANDLE_FLAG_INHERIT, INVALID_HANDLE_VALUE, SetHandleInformation,
    WAIT_OBJECT_0,
};
use windows_sys::Win32::Security::{SECURITY_CAPABILITIES, SID_AND_ATTRIBUTES};
use windows_sys::Win32::Storage::FileSystem::{
    CreateFileW, FILE_SHARE_READ, FILE_SHARE_WRITE, OPEN_EXISTING,
};
use windows_sys::Win32::System::JobObjects::{CreateJobObjectW, TerminateJobObject};
use windows_sys::Win32::System::Pipes::CreatePipe;
use windows_sys::Win32::System::Threading::{
    CREATE_NO_WINDOW, CREATE_UNICODE_ENVIRONMENT, CreateProcessW, DeleteProcThreadAttributeList,
    EXTENDED_STARTUPINFO_PRESENT, GetExitCodeProcess, INFINITE, InitializeProcThreadAttributeList,
    LPPROC_THREAD_ATTRIBUTE_LIST, PROC_THREAD_ATTRIBUTE_HANDLE_LIST,
    PROC_THREAD_ATTRIBUTE_JOB_LIST, PROC_THREAD_ATTRIBUTE_SECURITY_CAPABILITIES,
    PROCESS_INFORMATION, STARTF_USESTDHANDLES, STARTUPINFOEXW, UpdateProcThreadAttribute,
    WaitForSingleObject,
};

use super::acl::wide;
use super::cmdline::{GAME_ENVIRONMENT, command_line, environment_block};
use super::win::Prepared;

/// The exit code of a game ended from the launcher, as `std` uses for `Child::kill`.
const KILLED_EXIT_CODE: u32 = 1;
/// The exit code given to what the game left running when it ended.
const LEFT_BEHIND_EXIT_CODE: u32 = 1;
// From `winnt.h`; windows-sys has it only in its very large `SystemServices` module.
const SE_GROUP_ENABLED: u32 = 4;

/// A process attribute list, deleted when dropped.
struct AttributeList {
    /// `usize`s for the pointer alignment the list needs.
    buffer: Vec<usize>,
}

impl AttributeList {
    fn new(count: u32) -> io::Result<Self> {
        let mut size = 0usize;
        // SAFETY: a null list asks for the size; this call fails by design.
        unsafe { InitializeProcThreadAttributeList(null_mut(), count, 0, &mut size) };
        let mut buffer = vec![0usize; size.div_ceil(size_of::<usize>())];
        // SAFETY: `buffer` holds `size` bytes.
        let ok = unsafe {
            InitializeProcThreadAttributeList(buffer.as_mut_ptr().cast(), count, 0, &mut size)
        };
        if ok == 0 {
            return Err(io::Error::last_os_error());
        }
        Ok(Self { buffer })
    }

    fn as_ptr(&mut self) -> LPPROC_THREAD_ATTRIBUTE_LIST {
        self.buffer.as_mut_ptr().cast()
    }

    /// # Safety
    /// `value` must stay valid, unmoved, until the process is created.
    unsafe fn set(&mut self, attribute: u32, value: *const c_void, size: usize) -> io::Result<()> {
        // SAFETY: the list is initialised; the caller keeps `value` alive.
        let ok = unsafe {
            UpdateProcThreadAttribute(
                self.as_ptr(),
                0,
                attribute as usize,
                value,
                size,
                null_mut(),
                null(),
            )
        };
        if ok == 0 {
            return Err(io::Error::last_os_error());
        }
        Ok(())
    }
}

impl Drop for AttributeList {
    fn drop(&mut self) {
        // SAFETY: initialised in `new`, deleted once.
        unsafe { DeleteProcThreadAttributeList(self.as_ptr()) };
    }
}

fn owned(handle: HANDLE) -> io::Result<OwnedHandle> {
    if handle.is_null() || handle == INVALID_HANDLE_VALUE {
        return Err(io::Error::last_os_error());
    }
    // SAFETY: a fresh, valid handle nobody else owns.
    Ok(unsafe { OwnedHandle::from_raw_handle(handle) })
}

/// A pipe whose write end the child inherits. Another process spawned at the same moment with
/// inheritance on could pick up the write end too; the supervisor's grace period after exit covers
/// a pipe held open that way.
fn pipe() -> io::Result<(OwnedHandle, OwnedHandle)> {
    let (mut read, mut write): (HANDLE, HANDLE) = (null_mut(), null_mut());
    // SAFETY: valid out-pointers; default attributes make both ends non-inheritable.
    if unsafe { CreatePipe(&mut read, &mut write, null(), 0) } == 0 {
        return Err(io::Error::last_os_error());
    }
    let (read, write) = (owned(read)?, owned(write)?);
    inheritable(&write)?;
    Ok((read, write))
}

fn inheritable(handle: &OwnedHandle) -> io::Result<()> {
    // SAFETY: a valid handle this side owns.
    let ok = unsafe {
        SetHandleInformation(
            handle.as_raw_handle(),
            HANDLE_FLAG_INHERIT,
            HANDLE_FLAG_INHERIT,
        )
    };
    if ok == 0 {
        return Err(io::Error::last_os_error());
    }
    Ok(())
}

/// A job with no limits: what is in it is ended together, by the launcher.
fn new_job() -> io::Result<OwnedHandle> {
    // SAFETY: default security, no name.
    owned(unsafe { CreateJobObjectW(null(), null()) })
}

fn null_input() -> io::Result<OwnedHandle> {
    let nul = wide(OsStr::new("NUL"));
    // SAFETY: `nul` is NUL-terminated; default security attributes.
    let handle = unsafe {
        CreateFileW(
            nul.as_ptr(),
            GENERIC_READ,
            FILE_SHARE_READ | FILE_SHARE_WRITE,
            null(),
            OPEN_EXISTING,
            0,
            null_mut(),
        )
    };
    let handle = owned(handle)?;
    inheritable(&handle)?;
    Ok(handle)
}

/// The game started in its container.
pub struct Child {
    pid: u32,
    process: Arc<OwnedHandle>,
    /// The game's job, with everything it started.
    job: Arc<OwnedHandle>,
    exited: oneshot::Receiver<io::Result<ExitStatus>>,
    /// The exit, once it has been seen, as text when it was an error.
    outcome: Option<Result<ExitStatus, String>>,
    pub stdout: Option<File>,
    pub stderr: Option<File>,
}

/// Starts `program` inside the container `prepared` describes, in a job of its own.
pub fn spawn(
    prepared: &Prepared,
    program: &Path,
    args: &[String],
    working_dir: &Path,
    scrubbed_env: &[&str],
) -> io::Result<Child> {
    let (stdout_read, stdout_write) = pipe()?;
    let (stderr_read, stderr_write) = pipe()?;
    let stdin = null_input()?;

    let mut capabilities: Vec<SID_AND_ATTRIBUTES> = prepared
        .capabilities
        .iter()
        .map(|sid| SID_AND_ATTRIBUTES {
            Sid: sid.as_psid(),
            Attributes: SE_GROUP_ENABLED,
        })
        .collect();
    let security = SECURITY_CAPABILITIES {
        AppContainerSid: prepared.container.as_psid(),
        Capabilities: capabilities.as_mut_ptr(),
        CapabilityCount: capabilities.len() as u32,
        Reserved: 0,
    };
    // Only these three reach the game, whatever else this process has open.
    let inherited: [HANDLE; 3] = [
        stdin.as_raw_handle(),
        stdout_write.as_raw_handle(),
        stderr_write.as_raw_handle(),
    ];
    let job = Arc::new(new_job()?);
    let jobs: [HANDLE; 1] = [job.as_raw_handle()];
    let mut attributes = AttributeList::new(3)?;
    // SAFETY: `security`, `capabilities`, `inherited` and `jobs` live until after `CreateProcessW`.
    unsafe {
        attributes.set(
            PROC_THREAD_ATTRIBUTE_JOB_LIST,
            jobs.as_ptr().cast(),
            size_of_val(&jobs),
        )?;
        attributes.set(
            PROC_THREAD_ATTRIBUTE_SECURITY_CAPABILITIES,
            (&raw const security).cast(),
            size_of::<SECURITY_CAPABILITIES>(),
        )?;
        attributes.set(
            PROC_THREAD_ATTRIBUTE_HANDLE_LIST,
            inherited.as_ptr().cast(),
            size_of_val(&inherited),
        )?;
    }

    // SAFETY: zeroed is a valid value for these plain structs.
    let mut startup: STARTUPINFOEXW = unsafe { zeroed() };
    startup.StartupInfo.cb = size_of::<STARTUPINFOEXW>() as u32;
    startup.StartupInfo.dwFlags = STARTF_USESTDHANDLES;
    startup.StartupInfo.hStdInput = inherited[0];
    startup.StartupInfo.hStdOutput = inherited[1];
    startup.StartupInfo.hStdError = inherited[2];
    startup.lpAttributeList = attributes.as_ptr();

    // Only what Windows and Java need: the launcher's own variables can hold tokens and keys.
    // Windows gives the container its own temporary folder whatever TEMP says.
    let environment = environment_block(std::env::vars_os(), GAME_ENVIRONMENT, scrubbed_env);
    let application = wide(program.as_os_str());
    let mut line = command_line(program.as_os_str(), args);
    let directory = wide(working_dir.as_os_str());
    // SAFETY: zeroed is a valid value for this plain struct.
    let mut info: PROCESS_INFORMATION = unsafe { zeroed() };
    // SAFETY: every string is NUL-terminated and the command line is writable, as the call needs;
    // the startup info and its attribute list are valid; `info` receives the handles.
    let ok = unsafe {
        CreateProcessW(
            application.as_ptr(),
            line.as_mut_ptr(),
            null(),
            null(),
            1,
            EXTENDED_STARTUPINFO_PRESENT | CREATE_UNICODE_ENVIRONMENT | CREATE_NO_WINDOW,
            environment.as_ptr().cast(),
            directory.as_ptr(),
            &startup.StartupInfo,
            &mut info,
        )
    };
    // The command line holds the session token: wiped as soon as Windows has copied it.
    line.fill(0);
    if ok == 0 {
        return Err(io::Error::last_os_error());
    }
    drop(owned(info.hThread)?);
    let process = Arc::new(owned(info.hProcess)?);
    // The child has its own copies; the pipes end when it does only once these are closed.
    drop((stdin, stdout_write, stderr_write));

    let (sender, exited) = oneshot::channel();
    let (waited, left_behind) = (Arc::clone(&process), Arc::clone(&job));
    let waiting = std::thread::Builder::new()
        .name("game-wait".to_owned())
        .spawn(move || {
            let outcome = wait_for(&waited);
            // Whatever the game started goes with it. A job that is already empty cannot fail
            // in a way worth telling, and the game's own exit is what is reported.
            // SAFETY: a valid job handle.
            unsafe { TerminateJobObject(left_behind.as_raw_handle(), LEFT_BEHIND_EXIT_CODE) };
            // The receiver is gone only when nobody waits any more; then there is nobody to tell.
            let _ = sender.send(outcome);
        });
    if let Err(error) = waiting {
        // Nothing would see it end: it is not left running unwatched.
        // SAFETY: a valid job handle.
        unsafe { TerminateJobObject(job.as_raw_handle(), KILLED_EXIT_CODE) };
        return Err(error);
    }
    Ok(Child {
        pid: info.dwProcessId,
        process,
        job,
        exited,
        outcome: None,
        stdout: Some(File::from(stdout_read)),
        stderr: Some(File::from(stderr_read)),
    })
}

fn wait_for(process: &OwnedHandle) -> io::Result<ExitStatus> {
    // SAFETY: a valid process handle.
    if unsafe { WaitForSingleObject(process.as_raw_handle(), INFINITE) } != WAIT_OBJECT_0 {
        return Err(io::Error::last_os_error());
    }
    let mut code = 0u32;
    // SAFETY: a valid process handle and out-pointer.
    if unsafe { GetExitCodeProcess(process.as_raw_handle(), &mut code) } == 0 {
        return Err(io::Error::last_os_error());
    }
    Ok(ExitStatus::from_raw(code))
}

impl Child {
    pub fn id(&self) -> u32 {
        self.pid
    }

    pub async fn wait(&mut self) -> io::Result<ExitStatus> {
        if self.outcome.is_none() {
            let result = match (&mut self.exited).await {
                Ok(result) => result,
                Err(_) => Err(io::Error::other("the wait for the game ended")),
            };
            self.outcome = Some(result.map_err(|error| error.to_string()));
        }
        match &self.outcome {
            Some(Ok(status)) => Ok(*status),
            Some(Err(message)) => Err(io::Error::other(message.clone())),
            None => Err(io::Error::other("the wait for the game ended")),
        }
    }

    /// Ends the game and everything it started.
    pub fn kill(&mut self) -> io::Result<()> {
        // SAFETY: a valid job handle.
        if unsafe { TerminateJobObject(self.job.as_raw_handle(), KILLED_EXIT_CODE) } != 0 {
            return Ok(());
        }
        let error = io::Error::last_os_error();
        let handle = self.process.as_raw_handle();
        // A process that has already ended refuses to be terminated; that is not a failure.
        // SAFETY: a valid process handle; a zero timeout only polls.
        if unsafe { WaitForSingleObject(handle, 0) } == WAIT_OBJECT_0 {
            return Ok(());
        }
        Err(error)
    }
}
