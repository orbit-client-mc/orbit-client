//! The client build this launcher starts: the jar `gradlew remapJar` leaves in `mod/legacy/build/libs`.
//!
//! The launcher never builds it. It only says when the jar is older than the code beside it, because
//! an old jar silently starts an old client (a module added since is simply missing).

use std::fs;
use std::path::{Component, Path, PathBuf};
use std::time::SystemTime;

use serde::Serialize;

/// Environment variable that points at the client's repository when the launcher is not run from
/// inside it.
pub const PROJECT_DIR_ENV: &str = "PVPCLIENT_PROJECT_DIR";

/// Folders (under the project) whose files, when newer than the jar, make it stale.
const SOURCE_ROOTS: &[&str] = &["mod/legacy/src", "mod/legacy/modules", "mod/common"];
const IGNORED_FOLDERS: &[&str] = &[
    "build",
    "bin",
    "logs",
    ".gradle",
    "node_modules",
    ".git",
    "run",
];
const NOT_THE_CLIENT: &[&str] = &["-sources.jar", "-dev.jar", "-javadoc.jar"];

/// The client repository the 1.8.9 client is started from: `PVPCLIENT_PROJECT_DIR`, or in a debug
/// build the folder two levels above this crate (`launcher/src-tauri` lives inside the repository).
///
/// `None` in a release build without the variable, which then plays the published client. The
/// folder the launcher was built in means nothing on a player's PC, and whoever could create it
/// there would choose the code the game runs with the player's session.
pub fn project_root() -> Option<PathBuf> {
    let root = std::env::var_os(PROJECT_DIR_ENV)
        .filter(|value| !value.is_empty())
        .map(PathBuf::from)
        .or_else(|| {
            cfg!(debug_assertions)
                .then(|| Path::new(env!("CARGO_MANIFEST_DIR")).join("..").join(".."))
        })?;
    Some(without_dot_segments(&root))
}

/// `a/b/../c` -> `a/c`, without touching the disk (so no `\\?\` prefix on Windows).
fn without_dot_segments(path: &Path) -> PathBuf {
    let mut clean = PathBuf::new();
    for part in path.components() {
        match part {
            Component::CurDir => {}
            Component::ParentDir => {
                if !clean.pop() {
                    clean.push("..");
                }
            }
            other => clean.push(other.as_os_str()),
        }
    }
    clean
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct ProjectJar {
    pub path: PathBuf,
    /// Seconds since the Unix epoch.
    pub built_at: u64,
    /// Source files newer than the jar. Zero means the jar is up to date.
    pub newer_sources: usize,
    /// The newest of them, relative to the project, for the message.
    pub newest_source: Option<String>,
}

impl ProjectJar {
    pub fn is_stale(&self) -> bool {
        self.newer_sources > 0
    }
}

/// Where the repository's 1.8.9 build leaves its jar.
pub fn libs_dir(root: &Path) -> PathBuf {
    root.join("mod").join("legacy").join("build").join("libs")
}

/// The newest client jar in [`libs_dir`], or `None` when there is none.
pub fn locate_jar(root: &Path) -> Option<ProjectJar> {
    let (path, built) = fs::read_dir(libs_dir(root))
        .ok()?
        .filter_map(|entry| entry.ok())
        .map(|entry| entry.path())
        .filter(|path| is_client_jar(path))
        .filter_map(|path| Some((path.clone(), modified(&path)?)))
        .max_by_key(|(_, built)| *built)?;

    let mut newer = Vec::new();
    for source_root in SOURCE_ROOTS {
        collect_newer(&root.join(source_root), built, &mut newer);
    }
    let newest = newer.iter().max_by_key(|(_, time)| *time);
    Some(ProjectJar {
        built_at: epoch_seconds(built),
        newer_sources: newer.len(),
        newest_source: newest.map(|(file, _)| relative(root, file)),
        path,
    })
}

fn is_client_jar(path: &Path) -> bool {
    let Some(name) = path.file_name().and_then(|name| name.to_str()) else {
        return false;
    };
    name.starts_with("pvpclient-")
        && name.ends_with(".jar")
        && !NOT_THE_CLIENT.iter().any(|suffix| name.ends_with(suffix))
}

fn collect_newer(folder: &Path, than: SystemTime, found: &mut Vec<(PathBuf, SystemTime)>) {
    let Ok(entries) = fs::read_dir(folder) else {
        return;
    };
    for entry in entries.filter_map(|entry| entry.ok()) {
        let path = entry.path();
        let Ok(kind) = entry.file_type() else {
            continue;
        };
        if kind.is_dir() {
            let ignored = path
                .file_name()
                .and_then(|name| name.to_str())
                .is_some_and(|name| IGNORED_FOLDERS.contains(&name));
            if !ignored {
                collect_newer(&path, than, found);
            }
        } else if let Some(time) = modified(&path).filter(|time| *time > than) {
            found.push((path, time));
        }
    }
}

fn modified(path: &Path) -> Option<SystemTime> {
    fs::metadata(path).ok()?.modified().ok()
}

fn epoch_seconds(time: SystemTime) -> u64 {
    time.duration_since(SystemTime::UNIX_EPOCH)
        .map_or(0, |elapsed| elapsed.as_secs())
}

fn relative(root: &Path, file: &Path) -> String {
    file.strip_prefix(root)
        .unwrap_or(file)
        .to_string_lossy()
        .replace('\\', "/")
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::fs::File;
    use std::time::Duration;

    fn touch(path: &Path, at: SystemTime) {
        fs::create_dir_all(path.parent().unwrap()).unwrap();
        let file = File::create(path).unwrap();
        file.set_modified(at).unwrap();
    }

    fn at(seconds_ago: u64) -> SystemTime {
        SystemTime::now() - Duration::from_secs(seconds_ago)
    }

    #[test]
    fn picks_the_newest_client_jar_and_ignores_sources_and_other_files() {
        let root = tempfile::tempdir().unwrap();
        let libs = root.path().join("mod/legacy/build/libs");
        touch(&libs.join("pvpclient-0.1.0.jar"), at(500));
        touch(&libs.join("pvpclient-0.2.0.jar"), at(100));
        touch(&libs.join("pvpclient-0.3.0-sources.jar"), at(10));
        touch(&libs.join("other-1.0.jar"), at(5));

        let jar = locate_jar(root.path()).unwrap();

        assert_eq!(jar.path.file_name().unwrap(), "pvpclient-0.2.0.jar");
    }

    #[test]
    fn the_project_root_has_no_dot_segments() {
        let root = project_root().expect("tests are debug builds");

        assert!(
            !root.components().any(|part| part == Component::ParentDir),
            "{root:?}"
        );
        assert!(
            root.join("mod/legacy/settings.gradle.kts").is_file(),
            "{root:?} is not the repository"
        );
    }

    #[test]
    fn removes_parent_segments_without_touching_the_disk() {
        let clean = without_dot_segments(Path::new("C:/a/b/../c/./d"));

        assert_eq!(clean, PathBuf::from("C:/a/c/d"));
        assert_eq!(
            without_dot_segments(Path::new("../x")),
            PathBuf::from("../x")
        );
    }

    #[test]
    fn there_is_no_jar_when_the_project_was_never_built() {
        let root = tempfile::tempdir().unwrap();

        assert_eq!(locate_jar(root.path()), None);
    }

    #[test]
    fn a_jar_newer_than_every_source_is_up_to_date() {
        let root = tempfile::tempdir().unwrap();
        touch(
            &root.path().join("mod/legacy/modules/pvp/src/Main.java"),
            at(1000),
        );
        touch(
            &root.path().join("mod/legacy/build/libs/pvpclient-1.jar"),
            at(10),
        );

        let jar = locate_jar(root.path()).unwrap();

        assert!(!jar.is_stale());
        assert_eq!(jar.newest_source, None);
    }

    #[test]
    fn sources_newer_than_the_jar_make_it_stale_and_name_the_newest() {
        let root = tempfile::tempdir().unwrap();
        touch(
            &root.path().join("mod/legacy/build/libs/pvpclient-1.jar"),
            at(1000),
        );
        touch(
            &root.path().join("mod/legacy/modules/pvp/src/A.java"),
            at(500),
        );
        touch(
            &root.path().join("mod/legacy/modules/visual/src/B.java"),
            at(50),
        );
        touch(&root.path().join("mod/legacy/src/main/C.java"), at(2000));

        let jar = locate_jar(root.path()).unwrap();

        assert!(jar.is_stale());
        assert_eq!(jar.newer_sources, 2);
        assert_eq!(
            jar.newest_source.as_deref(),
            Some("mod/legacy/modules/visual/src/B.java")
        );
    }

    #[test]
    fn shared_code_newer_than_the_jar_makes_it_stale() {
        let root = tempfile::tempdir().unwrap();
        touch(
            &root.path().join("mod/legacy/build/libs/pvpclient-1.jar"),
            at(1000),
        );
        touch(&root.path().join("mod/common/shaders/src/A.java"), at(10));

        let jar = locate_jar(root.path()).unwrap();

        assert_eq!(
            jar.newest_source.as_deref(),
            Some("mod/common/shaders/src/A.java")
        );
    }

    #[test]
    fn ide_output_and_test_logs_inside_the_sources_do_not_count() {
        let root = tempfile::tempdir().unwrap();
        touch(
            &root.path().join("mod/legacy/build/libs/pvpclient-1.jar"),
            at(1000),
        );
        touch(
            &root.path().join("mod/common/core/bin/main/A.class"),
            at(10),
        );
        touch(&root.path().join("mod/common/core/logs/latest.log"), at(10));

        assert!(!locate_jar(root.path()).unwrap().is_stale());
    }

    #[test]
    fn build_output_inside_the_sources_does_not_count() {
        let root = tempfile::tempdir().unwrap();
        touch(
            &root.path().join("mod/legacy/build/libs/pvpclient-1.jar"),
            at(1000),
        );
        touch(
            &root
                .path()
                .join("mod/legacy/modules/pvp/build/classes/A.class"),
            at(10),
        );

        assert!(!locate_jar(root.path()).unwrap().is_stale());
    }
}
