//! The Java a sandboxed game runs on. Its home is granted to every container, read only, so it has
//! to be a real Java home and an absolute path: `CreateProcessW` does not search `PATH`, and a
//! `java.exe` lying in some other folder would open that whole folder to the game.

use std::ffi::OsStr;
use std::path::{Component, Path, PathBuf, Prefix};

use super::SandboxError;

const STEP: &str = "java";
/// Files only a Java home has, one per kind of runtime: Java 9 and later, any runtime that ships its
/// `release` file, and Java 8.
const HOME_MARKERS: [&str; 3] = ["lib/modules", "release", "lib/rt.jar"];

/// The Java to start inside the container, and the folder granted for it.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ContainedJava {
    /// Absolute, with links resolved.
    pub executable: PathBuf,
    /// The folder above `bin`.
    pub home: PathBuf,
}

/// Finds where `java` really is: on `PATH` when it is a bare name, then through any link (the
/// `javapath` folder some installers put on `PATH` is made of links).
pub fn locate(java: &Path) -> Result<ContainedJava, SandboxError> {
    let failed = |message: String| SandboxError {
        step: STEP,
        message,
    };
    let found = if java.is_absolute() {
        java.to_owned()
    } else {
        on_path(java).ok_or_else(|| failed(format!("{} is not on PATH", java.display())))?
    };
    let real = std::fs::canonicalize(&found)
        .map(without_verbatim_prefix)
        .map_err(|error| failed(format!("{}: {error}", found.display())))?;
    let home = home_of(&real).ok_or_else(|| {
        failed(format!(
            "{} is not inside the bin folder of a Java installation",
            real.display()
        ))
    })?;
    Ok(ContainedJava {
        executable: real,
        home,
    })
}

/// A bare program name, looked up in `PATH` as a shell would.
fn on_path(name: &Path) -> Option<PathBuf> {
    if name.components().count() != 1 {
        return None;
    }
    std::env::split_paths(&std::env::var_os("PATH")?)
        .map(|folder| folder.join(name))
        .find(|candidate| candidate.is_absolute() && candidate.is_file())
}

/// `\\?\C:\x` → `C:\x`, the form Java and every other tool expect. Other verbatim paths, such as
/// network ones, are kept as they are.
fn without_verbatim_prefix(path: PathBuf) -> PathBuf {
    let is_verbatim_drive = matches!(
        path.components().next(),
        Some(Component::Prefix(prefix)) if matches!(prefix.kind(), Prefix::VerbatimDisk(_))
    );
    if !is_verbatim_drive {
        return path;
    }
    let text = path.as_os_str().to_string_lossy();
    text.strip_prefix(r"\\?\")
        .map(PathBuf::from)
        .unwrap_or(path)
}

/// `…/bin/java.exe` → `…`, when that folder is a Java home.
fn home_of(executable: &Path) -> Option<PathBuf> {
    let bin = executable.parent()?;
    if !bin
        .file_name()
        .is_some_and(|name| name.eq_ignore_ascii_case(OsStr::new("bin")))
    {
        return None;
    }
    let home = bin.parent()?;
    HOME_MARKERS
        .iter()
        .any(|marker| home.join(marker).is_file())
        .then(|| home.to_owned())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn java_home(markers: &[&str]) -> tempfile::TempDir {
        let home = tempfile::TempDir::new().expect("temp");
        std::fs::create_dir_all(home.path().join("bin")).expect("bin");
        std::fs::create_dir_all(home.path().join("lib")).expect("lib");
        std::fs::write(home.path().join("bin").join("java.exe"), b"").expect("java");
        for marker in markers {
            std::fs::write(home.path().join(marker), b"").expect("marker");
        }
        home
    }

    #[test]
    fn a_java_home_is_the_folder_above_bin() {
        let home = java_home(&["lib/modules"]);

        let java = locate(&home.path().join("bin").join("java.exe")).expect("locates");

        let real_home = std::fs::canonicalize(home.path()).map(without_verbatim_prefix);
        assert_eq!(java.home, real_home.expect("canonical"));
        assert!(java.executable.ends_with("bin/java.exe"));
        assert!(!java.executable.to_string_lossy().starts_with(r"\\?\"));
    }

    #[test]
    fn a_java_outside_a_java_home_is_refused() {
        let loose = tempfile::TempDir::new().expect("temp");
        let java = loose.path().join("java.exe");
        std::fs::write(&java, b"").expect("java");
        let bin_only = java_home(&[]);

        let refused = [java, bin_only.path().join("bin").join("java.exe")];

        for java in refused {
            let error = locate(&java).expect_err("refused");
            assert_eq!(error.step, STEP, "{}", java.display());
        }
    }

    #[test]
    fn a_bare_name_that_is_not_on_path_is_refused() {
        let error = locate(Path::new("no-such-java-here.exe")).expect_err("refused");

        assert!(error.message.contains("PATH"), "{}", error.message);
    }

    #[test]
    fn only_verbatim_drive_paths_lose_their_prefix() {
        assert_eq!(
            without_verbatim_prefix(PathBuf::from(r"\\?\C:\jdk\bin\java.exe")),
            PathBuf::from(r"C:\jdk\bin\java.exe")
        );
        assert_eq!(
            without_verbatim_prefix(PathBuf::from(r"\\?\UNC\server\jdk")),
            PathBuf::from(r"\\?\UNC\server\jdk")
        );
    }
}
