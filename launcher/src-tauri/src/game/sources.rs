//! Where the 1.8.9 client's files come from when the launcher starts the local build: the libraries
//! and mods Loom already resolved for the dev run (`mod/legacy/.gradle/loom-cache/remapClasspath.txt`) and the
//! Gradle and Loom caches. Nothing is downloaded; a missing file is reported with what to run.
//!
//! Without a local build (a release build of the launcher, see `project::project_root`) the same
//! set is downloaded instead: see [`published`].

use std::fs;
use std::path::{Path, PathBuf};

pub mod published;

use serde::Serialize;
use thiserror::Error;

pub const MINECRAFT_VERSION: &str = "1.8.9";
/// Loom names Mojang's `1.8` asset index after the game version.
pub const ASSET_INDEX: &str = "1.8.9-1.8";
// The loader's own libraries, as Ornithe's launch profile for loader 0.20.1 lists them.
const ASM_VERSION: &str = "9.10.1";
const ASM_MODULES: &[&str] = &["asm", "asm-analysis", "asm-commons", "asm-tree", "asm-util"];
const MIXIN_VERSION: &str = "0.17.5+mixin.0.8.7";

const CLASSPATH_LIST: &[&str] = &[
    "mod",
    "legacy",
    ".gradle",
    "loom-cache",
    "remapClasspath.txt",
];

/// What Loom resolved, split by the job each file does in a real launch.
#[derive(Debug, Default, Clone, PartialEq, Eq)]
pub struct Classified {
    /// Mojang's and Ornithe's libraries, in Loom's order.
    pub libraries: Vec<PathBuf>,
    /// Fabric Loader itself.
    pub loader: Vec<PathBuf>,
    /// Jars for the instance's `mods` folder: OSL, `conditional-mixin` and `legacy-lwjgl3`.
    pub mods: Vec<PathBuf>,
}

/// Splits Loom's `;`-separated classpath into what a real launch needs. Dropped on purpose:
/// LWJGL 3 (bundled by `legacy-lwjgl3`), its compile-only API, annotations, the JSON library Loader
/// bundles, Celeritas (nested in the client jar) and Loom's remapped Minecraft jar (dev only).
pub fn classify(classpath: &str) -> Classified {
    let mut classified = Classified::default();
    for entry in classpath.split(';').filter(|entry| !entry.is_empty()) {
        let path = PathBuf::from(entry);
        match role_of(entry) {
            Role::Library => classified.libraries.push(path),
            Role::Loader => classified.loader.push(path),
            Role::Mod => classified.mods.push(path),
            Role::Skip => {}
        }
    }
    classified
}

#[derive(Debug, PartialEq, Eq)]
enum Role {
    Library,
    Loader,
    Mod,
    Skip,
}

fn role_of(entry: &str) -> Role {
    let segments: Vec<&str> = entry.split(['\\', '/']).collect();
    let file = segments.last().copied().unwrap_or_default();
    let has = |name: &str| segments.contains(&name);
    let in_order = |first: &str, second: &str| {
        segments
            .windows(2)
            .any(|pair| pair[0] == first && pair[1] == second)
    };
    if has("org.lwjgl")
        || has("io.github.moehreag.legacy-lwjgl3")
        || has("org.jetbrains")
        || has("org.quiltmc.parsers")
        || has("vendored")
        || file.starts_with("minecraft-merged-")
    {
        Role::Skip
    } else if has("net.ornithemc.osl-gen2")
        || in_order("net.ornithemc", "conditional-mixin")
        || in_order("io.github.moehreag", "legacy-lwjgl3")
    {
        Role::Mod
    } else if in_order("net.fabricmc", "fabric-loader") {
        Role::Loader
    } else {
        Role::Library
    }
}

/// Where the local files live.
#[derive(Debug, Clone)]
pub struct LocalLayout {
    pub project_root: PathBuf,
    pub gradle_home: PathBuf,
}

impl LocalLayout {
    pub fn from_environment(project_root: PathBuf) -> Self {
        let gradle_home = std::env::var_os("GRADLE_USER_HOME")
            .filter(|value| !value.is_empty())
            .map(PathBuf::from)
            .or_else(|| {
                std::env::var_os("USERPROFILE")
                    .or_else(|| std::env::var_os("HOME"))
                    .map(|home| PathBuf::from(home).join(".gradle"))
            })
            .unwrap_or_else(|| PathBuf::from(".gradle"));
        Self {
            project_root,
            gradle_home,
        }
    }

    fn loom(&self) -> PathBuf {
        self.gradle_home.join("caches").join("fabric-loom")
    }

    fn module_cache(&self) -> PathBuf {
        self.gradle_home
            .join("caches")
            .join("modules-2")
            .join("files-2.1")
    }
}

/// Every file a launch needs, found and checked to exist.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct GameFiles {
    pub libraries: Vec<PathBuf>,
    /// asm, Sponge Mixin and Fabric Loader: the classpath entries that start Fabric.
    pub loader: Vec<PathBuf>,
    pub mods: Vec<PathBuf>,
    pub client_jar: PathBuf,
    /// Loom's `official -> intermediary` mappings (`mappings/mappings.tiny` is made from it).
    pub intermediary_tiny: PathBuf,
    pub assets_dir: PathBuf,
    /// The asset index's name, as `assets/indexes/<name>.json` has it.
    pub asset_index: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Error, Serialize)]
#[serde(tag = "kind", rename_all = "camelCase")]
pub enum GameFilesError {
    #[error("Loom's classpath list does not exist: {path}")]
    ClasspathListMissing { path: String },
    #[error("{what} is missing: {path}")]
    FileMissing { what: String, path: String },
}

fn missing(what: &str, path: &Path) -> GameFilesError {
    GameFilesError::FileMissing {
        what: what.to_owned(),
        path: path.to_string_lossy().into_owned(),
    }
}

pub fn resolve(layout: &LocalLayout) -> Result<GameFiles, GameFilesError> {
    let list = CLASSPATH_LIST
        .iter()
        .fold(layout.project_root.clone(), |path, part| path.join(part));
    let text = fs::read_to_string(&list).map_err(|_| GameFilesError::ClasspathListMissing {
        path: list.to_string_lossy().into_owned(),
    })?;
    let classified = classify(&text);

    for path in classified
        .libraries
        .iter()
        .chain(&classified.loader)
        .chain(&classified.mods)
    {
        require_file("a library or mod Loom resolved", path)?;
    }
    if classified.loader.len() != 1 {
        return Err(missing("Fabric Loader in Loom's classpath list", &list));
    }

    let mut loader: Vec<PathBuf> = Vec::new();
    for module in ASM_MODULES {
        loader.push(module_jar(layout, "org.ow2.asm", module, ASM_VERSION)?);
    }
    loader.push(module_jar(
        layout,
        "net.fabricmc",
        "sponge-mixin",
        MIXIN_VERSION,
    )?);
    loader.extend(classified.loader);

    let loom = layout.loom();
    let version_dir = loom.join(MINECRAFT_VERSION);
    let client_jar = require_file(
        "the vanilla 1.8.9 client",
        &version_dir.join("minecraft-client.jar"),
    )?;
    let intermediary_tiny = require_file(
        "the 1.8.9 intermediary mappings",
        &version_dir.join("calamus-gen2-intermediary-v2.tiny"),
    )?;
    let assets_dir = loom.join("assets");
    require_file(
        "the 1.8.9 asset index",
        &assets_dir
            .join("indexes")
            .join(format!("{ASSET_INDEX}.json")),
    )?;
    if !assets_dir.join("objects").is_dir() {
        return Err(missing("the game assets", &assets_dir.join("objects")));
    }

    Ok(GameFiles {
        libraries: classified.libraries,
        loader,
        mods: classified.mods,
        client_jar,
        intermediary_tiny,
        assets_dir,
        asset_index: ASSET_INDEX.to_owned(),
    })
}

fn require_file(what: &str, path: &Path) -> Result<PathBuf, GameFilesError> {
    if path.is_file() {
        Ok(path.to_owned())
    } else {
        Err(missing(what, path))
    }
}

/// `<cache>/<group>/<artifact>/<version>/<hash>/<artifact>-<version>.jar`; the hash folder is
/// Gradle's, so it is looked up rather than guessed.
fn module_jar(
    layout: &LocalLayout,
    group: &str,
    artifact: &str,
    version: &str,
) -> Result<PathBuf, GameFilesError> {
    let folder = layout
        .module_cache()
        .join(group)
        .join(artifact)
        .join(version);
    let file = format!("{artifact}-{version}.jar");
    let found = fs::read_dir(&folder)
        .into_iter()
        .flatten()
        .filter_map(|entry| entry.ok())
        .map(|entry| entry.path().join(&file))
        .find(|candidate| candidate.is_file());
    found.ok_or_else(|| {
        missing(
            &format!("{group}:{artifact}:{version}"),
            &folder.join(&file),
        )
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    /// A copy of the real `remapClasspath.txt` (user name replaced), so the split is checked against
    /// what Loom actually produces and not against a guess.
    const REAL_CLASSPATH: &str = include_str!("../../tests/fixtures/remap-classpath.txt");

    fn names(paths: &[PathBuf]) -> Vec<String> {
        paths
            .iter()
            .map(|path| path.file_name().unwrap().to_string_lossy().into_owned())
            .collect()
    }

    #[test]
    fn splits_the_real_loom_classpath_into_32_libraries_23_mods_and_the_loader() {
        let classified = classify(REAL_CLASSPATH);

        assert_eq!(classified.libraries.len(), 32);
        assert_eq!(classified.mods.len(), 23);
        assert_eq!(names(&classified.loader), ["fabric-loader-0.20.1.jar"]);
    }

    #[test]
    fn libraries_keep_loom_order_and_start_with_logging() {
        let libraries = names(&classify(REAL_CLASSPATH).libraries);

        assert_eq!(libraries[0], "slf4j-api-2.0.17.jar");
        assert_eq!(libraries[31], "twitch-6.5.jar");
    }

    #[test]
    fn mods_are_osl_conditional_mixin_and_legacy_lwjgl3() {
        let mods = names(&classify(REAL_CLASSPATH).mods);

        assert!(mods.contains(&"legacy-lwjgl3-1.4.11.jar".to_owned()));
        assert!(mods.contains(&"conditional-mixin-1.0.0.jar".to_owned()));
        assert_eq!(mods.iter().filter(|name| name.contains("+mc")).count(), 21);
    }

    #[test]
    fn leaves_out_lwjgl3_compile_only_jars_celeritas_and_the_dev_minecraft_jar() {
        let classified = classify(REAL_CLASSPATH);
        let all: Vec<String> = names(&classified.libraries)
            .into_iter()
            .chain(names(&classified.loader))
            .chain(names(&classified.mods))
            .collect();

        for dropped in [
            "lwjgl-3.4.3.jar",
            "api-1.4.11.jar",
            "annotations-24.0.1.jar",
            "json-0.2.1.jar",
        ] {
            assert!(
                !all.contains(&dropped.to_owned()),
                "{dropped} should be dropped"
            );
        }
        assert!(!all.iter().any(|name| name.starts_with("celeritas")));
        assert!(!all.iter().any(|name| name.starts_with("minecraft-merged")));
        assert!(!all.iter().any(|name| name.contains("natives")));
    }

    #[test]
    fn a_dependency_from_an_unknown_group_is_treated_as_a_library() {
        let classified =
            classify(r"C:\g\caches\modules-2\files-2.1\org.example\thing\1.0\abc\thing-1.0.jar");

        assert_eq!(names(&classified.libraries), ["thing-1.0.jar"]);
    }

    #[test]
    fn reports_a_missing_classpath_list_with_its_path() {
        let layout = LocalLayout {
            project_root: tempfile::tempdir().unwrap().path().to_owned(),
            gradle_home: PathBuf::from("unused"),
        };

        let error = resolve(&layout).unwrap_err();

        assert!(
            matches!(error, GameFilesError::ClasspathListMissing { ref path } if path.contains("remapClasspath.txt"))
        );
    }

    #[test]
    fn reports_the_first_library_that_is_no_longer_on_disk() {
        let root = tempfile::tempdir().unwrap();
        let list = root
            .path()
            .join("mod/legacy/.gradle/loom-cache/remapClasspath.txt");
        fs::create_dir_all(list.parent().unwrap()).unwrap();
        fs::write(
            &list,
            r"C:\gone\caches\modules-2\files-2.1\org.example\thing\1.0\abc\thing-1.0.jar",
        )
        .unwrap();
        let layout = LocalLayout {
            project_root: root.path().to_owned(),
            gradle_home: PathBuf::from("unused"),
        };

        let error = resolve(&layout).unwrap_err();

        assert!(
            matches!(error, GameFilesError::FileMissing { ref path, .. } if path.contains("thing-1.0.jar"))
        );
    }
}
