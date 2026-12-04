//! Runs the game inside a Windows AppContainer, the sandbox Edge and Chrome use, so that a malicious
//! mod cannot read the player's files, browser data or other programs' tokens, nor make itself start
//! with Windows.
//!
//! What the sandboxed game may touch is granted on disk, with inheritable ACL entries:
//! - its own instance folder, read and write, to that instance's AppContainer only, so one modpack
//!   cannot change another's mods;
//! - `shared/` (libraries, assets, client jars) and the Java it runs on, read only, to a capability
//!   every instance holds.
//!
//! Nothing else of the launcher's data folder is granted: `launcher.json`, `settings.json` and the
//! other instances stay out of reach. The network is limited to the internet: servers on the local
//! network or on `localhost` cannot be joined while the game is isolated.
//!
//! The account's session token is necessarily inside the game; isolation protects the PC, not it.

#[cfg(windows)]
mod acl;
#[cfg(windows)]
mod cleanup;
#[cfg(windows)]
mod cmdline;
mod java;
pub mod ledger;
#[cfg(windows)]
mod process;
#[cfg(windows)]
mod walk;
#[cfg(windows)]
mod win;

pub use java::{ContainedJava, locate as locate_java};

#[cfg(windows)]
pub use cleanup::{ELEVATED_CLEANUP_FLAG, run_elevated_cleanup};
#[cfg(windows)]
pub use walk::{
    ELEVATED_SETUP_FLAG, SetupError, needs_admin_setup, request_admin_setup, run_elevated_setup,
};

use std::fmt;
use std::path::{Path, PathBuf};

use sha2::{Digest, Sha256};

/// Prefix of every AppContainer the launcher creates.
const NAME_PREFIX: &str = "pvpclient.game.";
/// The longest name Windows accepts for an AppContainer.
const MAX_NAME_CHARS: usize = 64;
/// Hex digits of the hash that keeps a shortened name unique.
const NAME_HASH_CHARS: usize = 8;

/// The step of a [`SandboxError`] that the administrator setup fixes.
pub const NEEDS_ADMIN_STEP: &str = "admin";
/// The step of a [`SandboxError`] for a folder that would open too much to the game.
const TOO_BROAD_STEP: &str = "game files";

/// Every folder above `folders`, without repeats, the drive root first. The folders themselves are
/// left out: they are granted whole.
pub fn parent_folders(folders: &[&Path]) -> Vec<PathBuf> {
    let mut parents: Vec<PathBuf> = Vec::new();
    for folder in folders {
        for parent in folder.ancestors().skip(1) {
            if !parents.iter().any(|known| known == parent) {
                parents.push(parent.to_owned());
            }
        }
    }
    parents.sort_by_key(|path| path.components().count());
    parents
}

/// Whether a launch runs isolated.
#[derive(Debug, Clone, Copy, Default, PartialEq, Eq)]
pub enum Isolation {
    /// The player turned isolation off.
    #[default]
    Off,
    AppContainer,
    /// No choice is known: never made, or lost with an unreadable `settings.json`. Runs without
    /// isolation, unless the instance already ran isolated: then what its mods may have changed
    /// must not run outside the container without the player deciding so.
    Unchosen,
}

/// What a sandboxed launch may reach, decided where the paths are known.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Containment {
    /// The AppContainer's name, one per instance.
    pub name: String,
    /// The instance folder: read and write.
    pub instance_dir: PathBuf,
    /// Read only: the shared game files and the Java home.
    pub readable: Vec<PathBuf>,
    /// Where every grant is recorded before it is made, for the uninstaller to take back.
    pub ledger: PathBuf,
}

impl Containment {
    /// For the game in `instance_dir`, playing the files in `data_dir`'s `shared` with the Java in
    /// `java_home`. Refuses a readable folder that holds the instance, the player's own folder or a
    /// whole drive: granting it would open everything under it to every container.
    pub fn for_instance(
        data_dir: &Path,
        instance_dir: &Path,
        java_home: &Path,
    ) -> Result<Self, SandboxError> {
        let profile = std::env::var_os("USERPROFILE").map(PathBuf::from);
        let readable = vec![data_dir.join("shared"), java_home.to_owned()];
        for folder in &readable {
            let holds = |inner: &Path| inner.starts_with(folder);
            if folder.parent().is_none()
                || holds(instance_dir)
                || profile.as_deref().is_some_and(holds)
            {
                return Err(SandboxError {
                    step: TOO_BROAD_STEP,
                    message: format!("{} holds too much to open to the game", folder.display()),
                });
            }
        }
        Ok(Self {
            name: name_for(instance_dir),
            instance_dir: instance_dir.to_owned(),
            readable,
            ledger: data_dir.join(ledger::LEDGER_FILE),
        })
    }
}

/// The AppContainer of the instance in `instance_dir`.
pub fn name_for(instance_dir: &Path) -> String {
    let folder = instance_dir
        .file_name()
        .map(|name| name.to_string_lossy().into_owned())
        .unwrap_or_default();
    container_name(&folder)
}

/// A name Windows accepts (letters, digits, `.` and `-`, at most 64), the same for the same folder.
pub fn container_name(folder: &str) -> String {
    let cleaned: String = folder
        .chars()
        .map(|c| {
            if c.is_ascii_alphanumeric() || c == '.' || c == '-' {
                c.to_ascii_lowercase()
            } else {
                '-'
            }
        })
        .collect();
    let name = format!("{NAME_PREFIX}{cleaned}");
    if name.len() <= MAX_NAME_CHARS && cleaned == folder.to_ascii_lowercase() {
        return name;
    }
    // Shortened or changed: the hash of the original keeps two folders from sharing a container.
    let hash = Sha256::digest(folder.as_bytes());
    let suffix: String = hash
        .iter()
        .flat_map(|byte| [byte >> 4, byte & 0xf])
        .take(NAME_HASH_CHARS)
        .map(|nibble| char::from_digit(u32::from(nibble), 16).unwrap_or('0'))
        .collect();
    let room = MAX_NAME_CHARS - NAME_PREFIX.len() - NAME_HASH_CHARS - 1;
    let kept: String = cleaned.chars().take(room).collect();
    format!("{NAME_PREFIX}{kept}-{suffix}")
}

/// Why a sandboxed launch could not be set up. Never falls back to an unsandboxed one.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct SandboxError {
    pub step: &'static str,
    pub message: String,
}

impl fmt::Display for SandboxError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(f, "{}: {}", self.step, self.message)
    }
}

/// A prepared AppContainer: its identity, its capabilities and the folders granted to it.
pub struct Container {
    #[cfg(windows)]
    inner: win::Prepared,
    #[cfg(not(windows))]
    never: std::convert::Infallible,
}

impl fmt::Debug for Container {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.write_str("Container")
    }
}

/// Creates the AppContainer, or finds the one made on an earlier launch, and grants it its folders.
/// Slow the first time: the grants are written to every file under the folders.
pub fn prepare(containment: &Containment) -> Result<Container, SandboxError> {
    #[cfg(windows)]
    {
        win::prepare(containment).map(|inner| Container { inner })
    }
    #[cfg(not(windows))]
    {
        let _ = containment;
        Err(SandboxError {
            step: "isolation",
            message: "only available on Windows".to_owned(),
        })
    }
}

/// Whether the instance in `instance_dir` has run isolated: its folder is still granted to its
/// container. The container cannot take that grant off itself.
pub fn was_contained(instance_dir: &Path) -> std::io::Result<bool> {
    #[cfg(windows)]
    {
        win::was_contained(&name_for(instance_dir), instance_dir)
    }
    #[cfg(not(windows))]
    {
        let _ = instance_dir;
        Ok(false)
    }
}

/// Takes the instance in `instance_dir` out of its container for good: the folder's grant and the
/// AppContainer profile.
pub fn release(instance_dir: &Path) -> std::io::Result<()> {
    #[cfg(windows)]
    {
        win::release(&name_for(instance_dir), instance_dir)
    }
    #[cfg(not(windows))]
    {
        let _ = instance_dir;
        Ok(())
    }
}

/// Removes the AppContainer called `name`, for an instance that is gone.
pub fn delete(name: &str) -> std::io::Result<()> {
    #[cfg(windows)]
    {
        win::delete_profile(name)
    }
    #[cfg(not(windows))]
    {
        let _ = name;
        Ok(())
    }
}

/// The game started inside its container.
pub struct ContainedChild {
    #[cfg(windows)]
    inner: process::Child,
    #[cfg(not(windows))]
    never: std::convert::Infallible,
}

/// Starts `program` with `args` inside `container`, in `working_dir`. It gets only the variables
/// Windows and Java need, less the ones in `scrubbed_env`. stdin is empty; stdout and stderr are
/// pipes. `program` must be absolute: it is not looked up on `PATH`.
pub fn spawn(
    container: &Container,
    program: &Path,
    args: &[String],
    working_dir: &Path,
    scrubbed_env: &[&str],
) -> std::io::Result<ContainedChild> {
    #[cfg(windows)]
    {
        process::spawn(&container.inner, program, args, working_dir, scrubbed_env)
            .map(|inner| ContainedChild { inner })
    }
    #[cfg(not(windows))]
    {
        let _ = (program, args, working_dir, scrubbed_env);
        match container.never {}
    }
}

impl ContainedChild {
    pub fn id(&self) -> u32 {
        #[cfg(windows)]
        {
            self.inner.id()
        }
        #[cfg(not(windows))]
        match self.never {}
    }

    pub fn take_stdout(&mut self) -> Option<tokio::fs::File> {
        #[cfg(windows)]
        {
            self.inner.stdout.take().map(tokio::fs::File::from_std)
        }
        #[cfg(not(windows))]
        match self.never {}
    }

    pub fn take_stderr(&mut self) -> Option<tokio::fs::File> {
        #[cfg(windows)]
        {
            self.inner.stderr.take().map(tokio::fs::File::from_std)
        }
        #[cfg(not(windows))]
        match self.never {}
    }

    /// Cancel safe: dropping the future and calling again keeps waiting for the same exit.
    pub async fn wait(&mut self) -> std::io::Result<std::process::ExitStatus> {
        #[cfg(windows)]
        {
            self.inner.wait().await
        }
        #[cfg(not(windows))]
        match self.never {}
    }

    /// Ends the process and everything it started. A process that already ended is not an error.
    pub fn start_kill(&mut self) -> std::io::Result<()> {
        #[cfg(windows)]
        {
            self.inner.kill()
        }
        #[cfg(not(windows))]
        match self.never {}
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_plain_folder_name_is_kept_readable() {
        assert_eq!(container_name("pack-AbC123"), "pvpclient.game.pack-abc123");
        assert_eq!(
            container_name("1.20.1-fabric"),
            "pvpclient.game.1.20.1-fabric"
        );
    }

    #[test]
    fn names_with_other_characters_stay_valid_and_distinct() {
        let spaced = container_name("my pack");
        let underscored = container_name("my_pack");

        assert_ne!(spaced, underscored);
        for name in [&spaced, &underscored] {
            assert!(name.len() <= MAX_NAME_CHARS, "{name}");
            assert!(
                name.chars()
                    .all(|c| c.is_ascii_alphanumeric() || c == '.' || c == '-'),
                "{name}"
            );
        }
    }

    #[test]
    fn a_long_folder_name_is_shortened_to_what_windows_accepts() {
        let long = "x".repeat(200);
        let other = format!("{}y", "x".repeat(199));

        assert!(container_name(&long).len() <= MAX_NAME_CHARS);
        assert_ne!(container_name(&long), container_name(&other));
    }

    fn containment(java_home: &str) -> Result<Containment, SandboxError> {
        Containment::for_instance(
            Path::new("C:/data"),
            Path::new("C:/data/instances/pack-a"),
            Path::new(java_home),
        )
    }

    #[test]
    fn the_shared_files_and_the_java_home_are_readable() {
        let containment = containment("C:/jdks/temurin-21").expect("contains");

        assert_eq!(
            containment.readable,
            vec![
                PathBuf::from("C:/data/shared"),
                PathBuf::from("C:/jdks/temurin-21")
            ]
        );
        assert_eq!(containment.name, "pvpclient.game.pack-a");
        assert_eq!(
            containment.ledger,
            PathBuf::from("C:/data").join(ledger::LEDGER_FILE)
        );
    }

    #[test]
    fn a_java_home_that_holds_the_instance_or_a_drive_is_refused() {
        for home in [
            "C:/",
            "C:/data",
            "C:/data/instances",
            "C:/data/instances/pack-a",
        ] {
            let error = containment(home).expect_err(home);

            assert_eq!(error.step, TOO_BROAD_STEP, "{home}");
        }
    }

    #[test]
    fn a_java_home_that_holds_the_players_folder_is_refused() {
        let Some(profile) = std::env::var_os("USERPROFILE").map(PathBuf::from) else {
            return;
        };
        let above = profile.parent().expect("a profile has a parent");

        for home in [profile.as_path(), above] {
            let error = Containment::for_instance(
                Path::new("C:/data"),
                Path::new("C:/data/instances/pack-a"),
                home,
            )
            .expect_err("refused");

            assert_eq!(error.step, TOO_BROAD_STEP, "{}", home.display());
        }
    }

    #[test]
    fn the_parents_of_every_folder_are_listed_once_from_the_root_down() {
        let parents = parent_folders(&[
            Path::new("C:/data/instances/pack-a"),
            Path::new("C:/data/shared"),
            Path::new("C:/jdks/temurin-21"),
        ]);

        assert_eq!(
            parents,
            vec![
                PathBuf::from("C:/"),
                PathBuf::from("C:/data"),
                PathBuf::from("C:/jdks"),
                PathBuf::from("C:/data/instances"),
            ]
        );
    }

    #[test]
    fn nothing_above_the_instance_is_writable() {
        let containment = containment("C:/jdks/temurin-21").expect("contains");

        assert!(
            !containment
                .readable
                .iter()
                .any(|path| path == Path::new("C:/data") || path == Path::new("C:/data/instances"))
        );
    }
}
