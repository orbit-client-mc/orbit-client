//! Finding the other launchers and the game folders they play in.
//!
//! Where a launcher records each instance's game version (Prism, MultiMC, PolyMC, CurseForge), only
//! 1.8 instances are offered. `.minecraft` is shared by every version a player has run, so there the
//! format of each file decides what can be taken. Modrinth keeps versions in a database, so its
//! profiles are only offered when their settings are in the 1.8 format.
//!
//! Lunar Client and Feather say in their own settings which folder the game uses, usually
//! `.minecraft`; Badlion leaves its files in it. Such a folder is listed once, with who uses it.

use std::fs;
use std::io::Read;
use std::path::{Component, Path, PathBuf, Prefix};

use serde::Serialize;

use super::{packs, servers, settings};

pub const MAX_SETTINGS_BYTES: u64 = 1024 * 1024;
const MAX_METADATA_BYTES: u64 = 32 * 1024 * 1024;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub enum LauncherKind {
    Vanilla,
    Prism,
    MultiMc,
    PolyMc,
    CurseForge,
    Modrinth,
    Lunar,
    Feather,
    Badlion,
}

/// The system folders launchers install under.
#[derive(Debug, Clone, Default)]
pub struct ImportRoots {
    pub app_data: Option<PathBuf>,
    pub user_profile: Option<PathBuf>,
}

impl ImportRoots {
    pub fn from_environment() -> Self {
        let folder = |name: &str| std::env::var_os(name).map(PathBuf::from);
        Self {
            app_data: folder("APPDATA"),
            user_profile: folder("USERPROFILE"),
        }
    }
}

/// A folder with something to import. The UI picks one by `id` and never sends a path.
#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct ImportSource {
    pub id: String,
    pub kind: LauncherKind,
    pub name: String,
    /// For the player to recognize it.
    pub folder: String,
    /// Other clients that play with this folder.
    pub used_by: Vec<LauncherKind>,
    pub has_settings: bool,
    pub servers: usize,
    pub resource_packs: Vec<PackInfo>,
    #[serde(skip)]
    pub(super) dir: PathBuf,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct PackInfo {
    pub name: String,
    pub bytes: u64,
    /// The game folder already has one with this name.
    pub installed: bool,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Scan {
    pub sources: Vec<ImportSource>,
    /// Installed, but with nothing a 1.8 game can take.
    pub without_files: Vec<LauncherKind>,
}

/// Reads a file of at most `limit` bytes; `None` when it is missing, unreadable or larger.
pub(super) fn read_bounded(path: &Path, limit: u64) -> Option<Vec<u8>> {
    let mut bytes = Vec::new();
    fs::File::open(path)
        .ok()?
        .take(limit + 1)
        .read_to_end(&mut bytes)
        .ok()?;
    (bytes.len() as u64 <= limit).then_some(bytes)
}

/// The text of the folder's `options.txt`, if a 1.8 game wrote it.
pub(super) fn settings_of(dir: &Path) -> Option<String> {
    let bytes = read_bounded(&dir.join("options.txt"), MAX_SETTINGS_BYTES)?;
    Some(settings::decode(&bytes)).filter(|text| settings::is_1_8_format(text))
}

fn describe(id: &str, kind: LauncherKind, name: &str, dir: PathBuf) -> Option<ImportSource> {
    let has_settings = settings_of(&dir).is_some();
    let server_count = read_bounded(&dir.join("servers.dat"), servers::MAX_FILE_BYTES)
        .and_then(|bytes| servers::count(&bytes).ok())
        .unwrap_or(0);
    let mut found: Vec<PackInfo> = packs::list(&dir.join("resourcepacks"))
        .iter()
        .map(|pack| PackInfo {
            name: pack.display_name(),
            bytes: pack.bytes,
            installed: false,
        })
        .collect();
    found.sort_by_key(|pack| pack.name.to_lowercase());
    if !has_settings && server_count == 0 && found.is_empty() {
        return None;
    }
    Some(ImportSource {
        id: id.to_owned(),
        kind,
        name: name.to_owned(),
        folder: dir.to_string_lossy().into_owned(),
        used_by: Vec::new(),
        has_settings,
        servers: server_count,
        resource_packs: found,
        dir,
    })
}

/// The subfolders of `dir`, with their names, in a stable order.
fn subfolders(dir: &Path) -> Vec<(String, PathBuf)> {
    let Ok(entries) = fs::read_dir(dir) else {
        return Vec::new();
    };
    let mut found: Vec<_> = entries
        .filter_map(Result::ok)
        .filter(|entry| entry.path().is_dir())
        .map(|entry| {
            (
                entry.file_name().to_string_lossy().into_owned(),
                entry.path(),
            )
        })
        .collect();
    found.sort();
    found
}

fn json(path: &Path) -> Option<serde_json::Value> {
    serde_json::from_slice(&read_bounded(path, MAX_METADATA_BYTES)?).ok()
}

fn is_1_8_version(version: &str) -> bool {
    version == "1.8" || version.starts_with("1.8.")
}

/// Finds the game folder of an instance, only when it is a 1.8 one.
type GameDirOf = fn(&Path) -> Option<PathBuf>;

/// Prism and its relatives list an instance's components in `mmc-pack.json`.
fn mmc_game_dir(instance: &Path) -> Option<PathBuf> {
    let pack = json(&instance.join("mmc-pack.json"))?;
    let is_1_8 = pack.get("components")?.as_array()?.iter().any(|component| {
        component["uid"] == "net.minecraft"
            && component["version"].as_str().is_some_and(is_1_8_version)
    });
    if !is_1_8 {
        return None;
    }
    [".minecraft", "minecraft"]
        .into_iter()
        .map(|name| instance.join(name))
        .find(|dir| dir.is_dir())
}

fn curse_forge_game_dir(instance: &Path) -> Option<PathBuf> {
    let metadata = json(&instance.join("minecraftinstance.json"))?;
    let is_1_8 = metadata["gameVersion"].as_str().is_some_and(is_1_8_version);
    is_1_8.then(|| instance.to_path_buf())
}

fn modrinth_game_dir(profile: &Path) -> Option<PathBuf> {
    settings_of(profile).map(|_| profile.to_path_buf())
}

/// The first string stored under `key`, at any depth.
fn find_string<'a>(value: &'a serde_json::Value, key: &str) -> Option<&'a str> {
    match value {
        serde_json::Value::Object(map) => map
            .get(key)
            .and_then(serde_json::Value::as_str)
            .or_else(|| map.values().find_map(|child| find_string(child, key))),
        serde_json::Value::Array(items) => items.iter().find_map(|child| find_string(child, key)),
        _ => None,
    }
}

/// Only an absolute folder on a drive. Merely looking at a network path named in a config file
/// could send the player's Windows credentials to that host.
fn is_local_folder(path: &Path) -> bool {
    let on_a_drive = match path.components().next() {
        Some(Component::Prefix(prefix)) => {
            matches!(prefix.kind(), Prefix::Disk(_) | Prefix::VerbatimDisk(_))
        }
        // Elsewhere than Windows there are no prefixes.
        _ => !cfg!(windows),
    };
    on_a_drive && path.is_absolute()
}

/// Only the one value is taken from the client's settings.
fn configured_game_dir(settings_file: &Path, key: &str) -> Option<PathBuf> {
    let settings = json(settings_file)?;
    find_string(&settings, key)
        .map(PathBuf::from)
        .filter(|dir| is_local_folder(dir))
}

fn is_same_folder(first: &Path, second: &Path) -> bool {
    match (fs::canonicalize(first), fs::canonicalize(second)) {
        (Ok(first), Ok(second)) => first == second,
        _ => false,
    }
}

/// A client that plays in a folder its own settings name.
struct Client {
    kind: LauncherKind,
    id: &'static str,
    name: &'static str,
    home: Option<PathBuf>,
    settings_file: &'static str,
    game_dir_key: &'static str,
}

fn clients(roots: &ImportRoots) -> [Client; 2] {
    [
        Client {
            kind: LauncherKind::Lunar,
            id: "lunar",
            name: "Lunar Client",
            home: roots
                .user_profile
                .as_ref()
                .map(|dir| dir.join(".lunarclient")),
            settings_file: "settings/launcher.json",
            game_dir_key: "gameDirectory",
        },
        Client {
            kind: LauncherKind::Feather,
            id: "feather",
            name: "Feather",
            home: roots.app_data.as_ref().map(|dir| dir.join(".feather")),
            settings_file: "settings.json",
            game_dir_key: "mcPath",
        },
    ]
}

/// `.minecraft` and the clients that play in a folder of their choosing.
fn add_shared_sources(roots: &ImportRoots, scan: &mut Scan) {
    let minecraft = roots.app_data.as_ref().map(|dir| dir.join(".minecraft"));
    let mut vanilla = minecraft
        .clone()
        .and_then(|dir| describe("vanilla", LauncherKind::Vanilla, ".minecraft", dir));
    let uses_badlion = minecraft
        .as_ref()
        .is_some_and(|dir| dir.join("badlion_settings.json").is_file());
    if let Some(source) = vanilla.as_mut()
        && uses_badlion
    {
        source.used_by.push(LauncherKind::Badlion);
    }

    let mut own = Vec::new();
    for client in clients(roots) {
        let Some(home) = client.home.filter(|home| home.is_dir()) else {
            continue;
        };
        let game_dir = configured_game_dir(&home.join(client.settings_file), client.game_dir_key);
        let shares_minecraft = game_dir
            .as_deref()
            .zip(minecraft.as_deref())
            .is_some_and(|(first, second)| is_same_folder(first, second));
        match vanilla.as_mut() {
            Some(source) if shares_minecraft => source.used_by.push(client.kind),
            _ => {
                match game_dir.and_then(|dir| describe(client.id, client.kind, client.name, dir)) {
                    Some(source) => own.push(source),
                    None => scan.without_files.push(client.kind),
                }
            }
        }
    }
    scan.sources.extend(vanilla);
    scan.sources.extend(own);
}

/// The launchers that keep one folder per instance.
fn add_instance_sources(roots: &ImportRoots, scan: &mut Scan) {
    use LauncherKind::{CurseForge, Modrinth, MultiMc, PolyMc, Prism};
    let app_data = roots.app_data.as_deref();
    let user_profile = roots.user_profile.as_deref();
    let launchers: [(LauncherKind, &str, Option<&Path>, &str, GameDirOf); 6] = [
        (
            Prism,
            "prism",
            app_data,
            "PrismLauncher/instances",
            mmc_game_dir,
        ),
        (
            MultiMc,
            "multimc",
            app_data,
            "MultiMC/instances",
            mmc_game_dir,
        ),
        (PolyMc, "polymc", app_data, "PolyMC/instances", mmc_game_dir),
        (
            Modrinth,
            "modrinth",
            app_data,
            "ModrinthApp/profiles",
            modrinth_game_dir,
        ),
        (
            Modrinth,
            "theseus",
            app_data,
            "com.modrinth.theseus/profiles",
            modrinth_game_dir,
        ),
        (
            CurseForge,
            "curseforge",
            user_profile,
            "curseforge/minecraft/Instances",
            curse_forge_game_dir,
        ),
    ];
    let mut installed = Vec::new();
    for (kind, prefix, base, path, game_dir_of) in launchers {
        let Some(folder) = base.map(|base| base.join(path)).filter(|dir| dir.is_dir()) else {
            continue;
        };
        installed.push(kind);
        for (name, instance) in subfolders(&folder) {
            if let Some(dir) = game_dir_of(&instance) {
                let id = format!("{prefix}:{name}");
                scan.sources.extend(describe(&id, kind, &name, dir));
            }
        }
    }
    installed.dedup();
    installed.retain(|kind| !scan.sources.iter().any(|source| source.kind == *kind));
    scan.without_files.extend(installed);
}

/// Looks for the other launchers. With `game_dir`, also says which packs it already has.
pub fn scan(roots: &ImportRoots, game_dir: Option<&Path>) -> Scan {
    let mut scan = Scan {
        sources: Vec::new(),
        without_files: Vec::new(),
    };
    add_shared_sources(roots, &mut scan);
    add_instance_sources(roots, &mut scan);
    if let Some(game_dir) = game_dir {
        let packs_dir = game_dir.join("resourcepacks");
        for pack in scan
            .sources
            .iter_mut()
            .flat_map(|source| source.resource_packs.iter_mut())
        {
            pack.installed = packs_dir.join(&pack.name).exists();
        }
    }
    scan
}

#[cfg(test)]
mod tests {
    use super::*;

    const OLD_SETTINGS: &str = "key_key.attack:-100\n";
    const NEW_SETTINGS: &str = "version:3955\nkey_key.attack:key.mouse.left\n";

    fn write(path: &Path, content: &[u8]) {
        fs::create_dir_all(path.parent().unwrap()).unwrap();
        fs::write(path, content).unwrap();
    }

    fn roots(root: &Path) -> ImportRoots {
        ImportRoots {
            app_data: Some(root.join("appdata")),
            user_profile: Some(root.join("user")),
        }
    }

    fn found(root: &Path) -> Scan {
        scan(&roots(root), None)
    }

    fn ids(scan: &Scan) -> Vec<&str> {
        scan.sources
            .iter()
            .map(|source| source.id.as_str())
            .collect()
    }

    #[test]
    fn finds_nothing_on_a_clean_machine() {
        let root = tempfile::tempdir().unwrap();

        let scan = found(root.path());

        assert!(scan.sources.is_empty());
        assert!(scan.without_files.is_empty());
    }

    #[test]
    fn a_shared_minecraft_folder_written_by_a_newer_game_only_offers_the_other_files() {
        let root = tempfile::tempdir().unwrap();
        let dir = root.path().join("appdata").join(".minecraft");
        write(&dir.join("options.txt"), NEW_SETTINGS.as_bytes());
        write(
            &dir.join("servers.dat"),
            &servers::tests::list_of(&["a.net"]),
        );
        write(&dir.join("resourcepacks").join("a.zip"), b"1234");

        let scan = found(root.path());

        assert_eq!(ids(&scan), ["vanilla"]);
        let source = &scan.sources[0];
        assert!(!source.has_settings);
        assert_eq!(source.servers, 1);
        assert_eq!(source.resource_packs.len(), 1);
        assert_eq!(source.resource_packs[0].bytes, 4);
    }

    #[test]
    fn offers_only_the_1_8_instances_of_prism() {
        let root = tempfile::tempdir().unwrap();
        let instances = root.path().join("appdata/PrismLauncher/instances");
        for (name, version) in [("old", "1.8.9"), ("new", "1.21.1"), ("eighteen", "1.18.2")] {
            let pack =
                format!(r#"{{"components":[{{"uid":"net.minecraft","version":"{version}"}}]}}"#);
            write(&instances.join(name).join("mmc-pack.json"), pack.as_bytes());
            write(
                &instances.join(name).join(".minecraft/options.txt"),
                OLD_SETTINGS.as_bytes(),
            );
        }

        assert_eq!(ids(&found(root.path())), ["prism:old"]);
    }

    #[test]
    fn offers_only_the_1_8_instances_of_curse_forge() {
        let root = tempfile::tempdir().unwrap();
        let instances = root.path().join("user/curseforge/minecraft/Instances");
        for (name, version) in [("pvp", "1.8.9"), ("modpack", "1.20.1")] {
            let metadata = format!(r#"{{"gameVersion":"{version}"}}"#);
            write(
                &instances.join(name).join("minecraftinstance.json"),
                metadata.as_bytes(),
            );
            write(
                &instances.join(name).join("options.txt"),
                OLD_SETTINGS.as_bytes(),
            );
        }

        assert_eq!(ids(&found(root.path())), ["curseforge:pvp"]);
    }

    #[test]
    fn offers_a_modrinth_profile_only_with_1_8_settings() {
        let root = tempfile::tempdir().unwrap();
        let profiles = root.path().join("appdata/ModrinthApp/profiles");
        write(&profiles.join("old/options.txt"), OLD_SETTINGS.as_bytes());
        write(&profiles.join("new/options.txt"), NEW_SETTINGS.as_bytes());
        write(&profiles.join("new/resourcepacks/a.zip"), b"1");

        assert_eq!(ids(&found(root.path())), ["modrinth:old"]);
    }

    #[test]
    fn clients_that_play_in_minecraft_are_listed_on_that_folder() {
        let root = tempfile::tempdir().unwrap();
        let minecraft = root.path().join("appdata").join(".minecraft");
        write(&minecraft.join("options.txt"), OLD_SETTINGS.as_bytes());
        write(&minecraft.join("badlion_settings.json"), b"{}");
        let lunar = serde_json::json!({ "settings": { "gameDirectory": minecraft } });
        write(
            &root.path().join("user/.lunarclient/settings/launcher.json"),
            lunar.to_string().as_bytes(),
        );
        let feather = serde_json::json!({ "mcPath": minecraft });
        write(
            &root.path().join("appdata/.feather/settings.json"),
            feather.to_string().as_bytes(),
        );

        let scan = found(root.path());

        assert_eq!(ids(&scan), ["vanilla"]);
        assert_eq!(
            scan.sources[0].used_by,
            [
                LauncherKind::Badlion,
                LauncherKind::Lunar,
                LauncherKind::Feather
            ]
        );
        assert!(scan.without_files.is_empty());
    }

    #[test]
    fn a_client_with_its_own_game_folder_is_a_source() {
        let root = tempfile::tempdir().unwrap();
        let own = root.path().join("lunar-game");
        write(&own.join("options.txt"), OLD_SETTINGS.as_bytes());
        let settings = serde_json::json!({ "settings": { "gameDirectory": own } });
        write(
            &root.path().join("user/.lunarclient/settings/launcher.json"),
            settings.to_string().as_bytes(),
        );

        assert_eq!(ids(&found(root.path())), ["lunar"]);
    }

    #[test]
    fn an_installed_launcher_with_nothing_for_1_8_is_still_reported() {
        let root = tempfile::tempdir().unwrap();
        fs::create_dir_all(root.path().join("user/.lunarclient")).unwrap();
        write(
            &root
                .path()
                .join("appdata/ModrinthApp/profiles/new/options.txt"),
            NEW_SETTINGS.as_bytes(),
        );

        let scan = found(root.path());

        assert!(scan.sources.is_empty());
        assert_eq!(
            scan.without_files,
            [LauncherKind::Lunar, LauncherKind::Modrinth]
        );
    }

    #[test]
    fn marks_the_packs_the_game_folder_already_has() {
        let root = tempfile::tempdir().unwrap();
        let packs = root.path().join("appdata/.minecraft/resourcepacks");
        write(&packs.join("a.zip"), b"1");
        write(&packs.join("b.zip"), b"1");
        write(&root.path().join("game/resourcepacks/b.zip"), b"1");

        let scan = scan(&roots(root.path()), Some(&root.path().join("game")));

        let installed: Vec<_> = scan.sources[0]
            .resource_packs
            .iter()
            .map(|pack| (pack.name.as_str(), pack.installed))
            .collect();
        assert_eq!(installed, [("a.zip", false), ("b.zip", true)]);
    }

    #[test]
    fn only_a_folder_on_a_local_drive_is_taken_from_a_clients_settings() {
        for refused in [
            "",
            "relative/folder",
            r"\\host\share",
            r"\\?\UNC\host\share",
            r"\\.\pipe\x",
            "//host/share",
        ] {
            assert!(!is_local_folder(Path::new(refused)), "{refused}");
        }
        for accepted in [r"C:\games\.minecraft", "D:/games", r"\\?\C:\games"] {
            assert!(is_local_folder(Path::new(accepted)), "{accepted}");
        }
    }

    #[test]
    fn a_file_over_the_limit_is_not_read() {
        let root = tempfile::tempdir().unwrap();
        let path = root.path().join("big");
        write(&path, b"12345");

        assert!(read_bounded(&path, 4).is_none());
        assert!(read_bounded(&path, 5).is_some());
    }
}
