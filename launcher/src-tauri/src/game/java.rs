//! Finding the Java runtime a version needs.
//!
//! Exactly the major asked for, never "the newest": each version is only tested on its own Java, and
//! the 1.8.9 client's ZGC preset uses `-XX:+ZGenerational`, which JDKs after 21 drop. The machine's
//! `JAVA_HOME` is often a newer JDK for the build, so it is only used when its major matches.

use std::collections::HashSet;
use std::ffi::OsString;
use std::io::Read;
use std::path::{Path, PathBuf};
use std::process::{Command, Stdio};
use std::time::{Duration, Instant};

use serde::Serialize;

pub const REQUIRED_MAJOR: u32 = 21;
const PROBE_TIMEOUT: Duration = Duration::from_secs(10);
const PROBE_POLL: Duration = Duration::from_millis(25);
/// Environment variable that points at a specific `java` executable.
pub const JAVA_OVERRIDE_ENV: &str = "PVPCLIENT_JAVA";

/// Variables through which the environment makes every JVM load options (including `-javaagent`).
/// Neither the version probe nor the game may inherit them.
pub const JVM_ENV_OPTIONS: [&str; 4] = [
    "JAVA_TOOL_OPTIONS",
    "_JAVA_OPTIONS",
    "JDK_JAVA_OPTIONS",
    "JAVA_OPTIONS",
];

#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct JavaRuntime {
    pub path: PathBuf,
    /// As Java reports it, for example `21.0.2`.
    pub version: String,
    pub major: u32,
    /// For example `Corretto` or `Temurin`, when the runtime says it.
    pub vendor: Option<String>,
}

/// Reads the `java -version` banner (printed on stderr):
///
/// ```text
/// openjdk version "21.0.2" 2024-01-16 LTS
/// OpenJDK Runtime Environment Corretto-21.0.2.13.1 (build 21.0.2+13-LTS)
/// ```
pub fn parse_version_banner(path: &Path, banner: &str) -> Option<JavaRuntime> {
    // A 32-bit Java says nothing about its bits; every other one does, in the line naming its VM.
    let is_32_bit = banner
        .lines()
        .any(|line| line.contains(" VM (") && !line.contains("64-Bit"));
    if is_32_bit {
        return None;
    }
    let version = banner.lines().find_map(|line| {
        let (_, rest) = line.split_once(" version \"")?;
        Some(rest.split('"').next()?.to_owned())
    })?;
    let major = major_of(&version)?;
    let vendor = banner.lines().find_map(|line| {
        let (_, rest) = line.split_once("Runtime Environment ")?;
        let name = rest.split_whitespace().next()?;
        let vendor = name.split('-').next()?;
        (!vendor.is_empty() && !vendor.starts_with(|c: char| c.is_ascii_digit()))
            .then(|| vendor.to_owned())
    });
    Some(JavaRuntime {
        path: path.to_owned(),
        version,
        major,
        vendor,
    })
}

/// `21.0.2` -> 21, `21` -> 21, `21-ea` -> 21, and the old `1.8.0_392` -> 8.
fn major_of(version: &str) -> Option<u32> {
    let mut parts = version.split(['.', '-', '+', '_']);
    let first: u32 = parts.next()?.parse().ok()?;
    if first == 1 {
        parts.next()?.parse().ok()
    } else {
        Some(first)
    }
}

/// Runs `<java> -version` without a console window and reads its banner. `None` when the program
/// does not start, does not finish in time or prints something that is not a Java banner.
pub fn probe(path: &Path) -> Option<JavaRuntime> {
    let mut child = probe_command(path).spawn().ok()?;
    let deadline = Instant::now() + PROBE_TIMEOUT;
    loop {
        match child.try_wait() {
            Ok(Some(_)) => break,
            Ok(None) if Instant::now() < deadline => std::thread::sleep(PROBE_POLL),
            _ => {
                // The probe hung or could not be polled; the process is of no use to anyone.
                let _ = child.kill();
                let _ = child.wait();
                return None;
            }
        }
    }
    let mut banner = String::new();
    child.stderr.take()?.read_to_string(&mut banner).ok()?;
    parse_version_banner(path, &banner)
}

/// `<java> -version` with no console window and none of the variables that make a JVM load options.
fn probe_command(path: &Path) -> Command {
    let mut command = Command::new(path);
    command
        .arg("-version")
        .stdin(Stdio::null())
        .stdout(Stdio::null())
        .stderr(Stdio::piped());
    for name in JVM_ENV_OPTIONS {
        command.env_remove(name);
    }
    hide_console(&mut command);
    command
}

#[cfg(windows)]
fn hide_console(command: &mut Command) {
    use std::os::windows::process::CommandExt;
    const CREATE_NO_WINDOW: u32 = 0x0800_0000;
    command.creation_flags(CREATE_NO_WINDOW);
}

#[cfg(not(windows))]
fn hide_console(_command: &mut Command) {}

/// Where to look, in priority order. Built from the environment by [`JavaSearch::from_environment`]
/// and written by hand in tests.
#[derive(Debug, Clone, Default)]
pub struct JavaSearch {
    /// An explicit `java` executable (`PVPCLIENT_JAVA`).
    pub explicit: Option<PathBuf>,
    /// The machine's `JAVA_HOME`.
    pub java_home: Option<PathBuf>,
    /// Folders that hold one JDK per subfolder, such as `~/.jdks` or `Program Files\Java`.
    pub jdk_folders: Vec<PathBuf>,
    /// Also try a bare `java`, which the operating system finds on the `PATH`.
    pub use_path: bool,
}

impl JavaSearch {
    pub fn from_environment() -> Self {
        let var = |name: &str| std::env::var_os(name).filter(|v| !v.is_empty());
        let mut jdk_folders = Vec::new();
        if let Some(home) = var("USERPROFILE").or_else(|| var("HOME")) {
            let home = PathBuf::from(home);
            jdk_folders.push(home.join(".jdks"));
            jdk_folders.push(home.join(".gradle").join("jdks"));
        }
        for program_files in ["ProgramFiles", "ProgramW6432"]
            .iter()
            .filter_map(|n| var(n))
        {
            let base = PathBuf::from(program_files);
            for vendor in [
                "Java",
                "Eclipse Adoptium",
                "Amazon Corretto",
                "Microsoft",
                "Zulu",
                "BellSoft",
                "Semeru",
            ] {
                jdk_folders.push(base.join(vendor));
            }
        }
        jdk_folders.push(PathBuf::from("/usr/lib/jvm"));
        Self {
            explicit: var(JAVA_OVERRIDE_ENV).map(PathBuf::from),
            java_home: var("JAVA_HOME").map(|home| executable_in(Path::new(&home))),
            jdk_folders,
            use_path: true,
        }
    }

    /// Every `java` executable worth probing, most specific first, without repeats.
    pub fn candidates(&self) -> Vec<PathBuf> {
        let mut found: Vec<PathBuf> = Vec::new();
        found.extend(self.explicit.clone());
        found.extend(self.java_home.clone());
        for folder in &self.jdk_folders {
            let Ok(entries) = std::fs::read_dir(folder) else {
                continue;
            };
            let mut homes: Vec<PathBuf> =
                entries.filter_map(|e| e.ok()).map(|e| e.path()).collect();
            // Highest version first, so jdk-21.0.13 is tried before jdk-21.0.2.
            homes.sort_by_cached_key(|home| std::cmp::Reverse(version_key(home)));
            found.extend(homes.iter().map(|home| executable_in(home)));
        }
        if self.use_path {
            found.push(PathBuf::from(executable_name()));
        }
        let mut seen = HashSet::<OsString>::new();
        found.retain(|path| seen.insert(path.as_os_str().to_ascii_lowercase()));
        found
    }
}

/// The numbers in a JDK folder name, so `jdk-21.0.13` sorts above `jdk-21.0.2` (text order would not).
fn version_key(home: &Path) -> (Vec<u64>, String) {
    let name = home
        .file_name()
        .map(|name| name.to_string_lossy().into_owned())
        .unwrap_or_default();
    let numbers = name
        .split(|c: char| !c.is_ascii_digit())
        .filter(|run| !run.is_empty())
        .filter_map(|run| run.parse().ok())
        .collect();
    (numbers, name)
}

fn executable_name() -> &'static str {
    if cfg!(windows) { "java.exe" } else { "java" }
}

fn executable_in(java_home: &Path) -> PathBuf {
    java_home.join("bin").join(executable_name())
}

/// The first candidate that starts and is exactly Java [`REQUIRED_MAJOR`].
pub fn find(
    search: &JavaSearch,
    probe: impl Fn(&Path) -> Option<JavaRuntime>,
) -> Option<JavaRuntime> {
    find_major(search, REQUIRED_MAJOR, probe)
}

/// Whether a Java of major `have` runs a version that asks for `wanted`. Hardly anyone still ships
/// 16, which 1.17 asks for, and 17 runs it.
pub fn runs(have: u32, wanted: u32) -> bool {
    have == wanted || (wanted == 16 && have == 17)
}

/// The Java to tell the player to install for a version that asks for `wanted`.
pub fn to_install(wanted: u32) -> u32 {
    if wanted == 16 { 17 } else { wanted }
}

/// The first candidate that starts and has exactly this major version.
pub fn find_major(
    search: &JavaSearch,
    major: u32,
    probe: impl Fn(&Path) -> Option<JavaRuntime>,
) -> Option<JavaRuntime> {
    search
        .candidates()
        .iter()
        .filter(|path| path.components().count() == 1 || path.is_file())
        .filter_map(|path| probe(path))
        .find(|runtime| runtime.major == major)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_version_probe_does_not_inherit_variables_that_inject_jvm_options() {
        let command = probe_command(Path::new("java"));

        let removed: Vec<_> = command
            .get_envs()
            .filter(|(_, value)| value.is_none())
            .map(|(name, _)| name.to_string_lossy().into_owned())
            .collect();

        for name in JVM_ENV_OPTIONS {
            assert!(
                removed.iter().any(|removed| removed == name),
                "{name} is inherited"
            );
        }
    }

    const CORRETTO_21: &str = "openjdk version \"21.0.2\" 2024-01-16 LTS\nOpenJDK Runtime Environment Corretto-21.0.2.13.1 (build 21.0.2+13-LTS)\nOpenJDK 64-Bit Server VM Corretto-21.0.2.13.1 (build 21.0.2+13-LTS, mixed mode, sharing)\n";

    fn runtime(path: &str, major: u32) -> JavaRuntime {
        JavaRuntime {
            path: PathBuf::from(path),
            version: format!("{major}.0.1"),
            major,
            vendor: None,
        }
    }

    #[test]
    fn reads_version_major_and_vendor_from_the_banner() {
        let runtime = parse_version_banner(Path::new("java"), CORRETTO_21).unwrap();

        assert_eq!(runtime.version, "21.0.2");
        assert_eq!(runtime.major, 21);
        assert_eq!(runtime.vendor.as_deref(), Some("Corretto"));
    }

    /// Java 8 is still shipped in 32 bits, which cannot hold the game's memory.
    #[test]
    fn a_32_bit_java_is_not_taken() {
        for vm in [
            "Java HotSpot(TM) Client VM (build 25.402-b06, mixed mode, sharing)",
            "OpenJDK Server VM (build 25.402-b06, mixed mode)",
        ] {
            let banner = format!(
                "java version \"1.8.0_402\"\nJava(TM) SE Runtime Environment (build 1.8.0_402-b06)\n{vm}\n"
            );

            assert_eq!(
                parse_version_banner(Path::new("java"), &banner),
                None,
                "{vm}"
            );
        }
    }

    #[test]
    fn reads_the_major_of_every_version_shape() {
        for (version, major) in [
            ("21.0.2", 21),
            ("21", 21),
            ("21-ea", 21),
            ("26.0.1", 26),
            ("17.0.14", 17),
            ("1.8.0_392", 8),
        ] {
            let banner = format!("openjdk version \"{version}\" 2024-01-16\n");

            let runtime = parse_version_banner(Path::new("java"), &banner).unwrap();

            assert_eq!(runtime.major, major, "version {version}");
        }
    }

    #[test]
    fn vendor_is_none_when_the_runtime_line_starts_with_a_version() {
        let banner =
            "openjdk version \"21.0.2\"\nOpenJDK Runtime Environment 21.0.2+13 (build 21.0.2+13)\n";

        assert_eq!(
            parse_version_banner(Path::new("java"), banner)
                .unwrap()
                .vendor,
            None
        );
    }

    #[test]
    fn rejects_text_that_is_not_a_java_banner() {
        assert_eq!(
            parse_version_banner(Path::new("x"), "command not found\n"),
            None
        );
        assert_eq!(
            parse_version_banner(Path::new("x"), "openjdk version \"abc\"\n"),
            None
        );
        assert_eq!(parse_version_banner(Path::new("x"), ""), None);
    }

    #[test]
    fn picks_a_21_even_when_a_newer_java_comes_first() {
        let dir = tempfile::tempdir().unwrap();
        for name in ["jdk-26", "jdk-21.0.2"] {
            let bin = dir.path().join(name).join("bin");
            std::fs::create_dir_all(&bin).unwrap();
            std::fs::write(bin.join(executable_name()), b"").unwrap();
        }
        let search = JavaSearch {
            java_home: Some(executable_in(&dir.path().join("jdk-26"))),
            jdk_folders: vec![dir.path().to_owned()],
            ..JavaSearch::default()
        };
        let majors = |path: &Path| {
            let major = if path.to_string_lossy().contains("jdk-26") {
                26
            } else {
                21
            };
            Some(runtime(&path.to_string_lossy(), major))
        };

        let found = find(&search, majors).unwrap();

        assert_eq!(found.major, 21);
        assert!(found.path.to_string_lossy().contains("jdk-21.0.2"));
    }

    #[test]
    fn returns_none_when_no_candidate_is_a_21() {
        let dir = tempfile::tempdir().unwrap();
        let bin = dir.path().join("jdk-26").join("bin");
        std::fs::create_dir_all(&bin).unwrap();
        std::fs::write(bin.join(executable_name()), b"").unwrap();
        let search = JavaSearch {
            jdk_folders: vec![dir.path().to_owned()],
            ..JavaSearch::default()
        };

        assert_eq!(
            find(&search, |path| Some(runtime(&path.to_string_lossy(), 26))),
            None
        );
    }

    #[test]
    fn the_explicit_override_is_tried_first_and_candidates_have_no_repeats() {
        let search = JavaSearch {
            explicit: Some(PathBuf::from("C:/x/bin/java.exe")),
            java_home: Some(PathBuf::from("c:/X/bin/JAVA.EXE")),
            jdk_folders: Vec::new(),
            use_path: true,
        };

        let candidates = search.candidates();

        assert_eq!(candidates[0], PathBuf::from("C:/x/bin/java.exe"));
        assert_eq!(candidates.len(), 2, "{candidates:?}"); // the override and `java` on the PATH
    }

    #[test]
    fn tries_the_highest_version_folder_first_by_number_not_by_text() {
        let dir = tempfile::tempdir().unwrap();
        for name in ["jdk-21.0.2", "jdk-21.0.13", "jdk-21.0.9"] {
            std::fs::create_dir_all(dir.path().join(name)).unwrap();
        }
        let search = JavaSearch {
            jdk_folders: vec![dir.path().to_owned()],
            ..JavaSearch::default()
        };

        let order: Vec<String> = search
            .candidates()
            .iter()
            .filter_map(|path| path.parent()?.parent()?.file_name())
            .map(|name| name.to_string_lossy().into_owned())
            .collect();

        assert_eq!(order[..3], ["jdk-21.0.13", "jdk-21.0.9", "jdk-21.0.2"]);
    }
}
