//! The 1.8.9 client's files on a PC without this repository's build: the same set the local run
//! takes from Loom, pinned in the launcher by address, size and hash (`pack-1.8.9.json`, written by
//! `launcher/scripts/pin_1_8_9.py`), plus Orbit's own jar from the newest release.
//!
//! Everything lands in `shared/`, beside the downloaded versions, and is hashed there on every launch
//! like them; the mods are then copied into the game folder when their size or time differs.
//! Nothing here updates by itself except Orbit's jar.

use std::fs::{self, File};
use std::io::{self, Read};
use std::path::{Path, PathBuf};

use serde::Deserialize;

use super::GameFiles;
use crate::game::fabric::pack::{PackLibrary, PackMod, library_downloads};
use crate::game::mojang::fetch::{Checksum, Download};
use crate::game::mojang::install::{InstallError, safe_name};
use crate::game::mojang::meta::AssetIndexRef;
use crate::game::target::ORBIT_189_ID;

const PACK_1_8_9: &str = include_str!("pack-1.8.9.json");
/// Inside the intermediary jar, where Loader looks for it on the classpath.
const MAPPINGS_ENTRY: &str = "mappings/mappings.tiny";
/// Today's mappings are about 600 KB.
const MAX_MAPPINGS_BYTES: u64 = 32 * 1024 * 1024;
/// Under `shared/`: the Orbit jars of each Minecraft version.
const ORBIT_FOLDER: &str = "orbit";

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LegacyPack {
    pub minecraft: String,
    pub client: PinnedJar,
    pub asset_index: AssetIndexRef,
    /// The `official -> intermediary` mappings, in a jar.
    pub intermediary: PackLibrary,
    pub libraries: Vec<PackLibrary>,
    /// ASM, Sponge Mixin and Fabric Loader, in the order the classpath takes them.
    pub loader_libraries: Vec<PackLibrary>,
    /// Ornithe's standard library, conditional-mixin and legacy-lwjgl3: copied into `mods/`.
    pub mods: Vec<PackLibrary>,
}

#[derive(Debug, Clone, Deserialize)]
pub struct PinnedJar {
    pub url: String,
    pub sha1: String,
    pub size: u64,
}

impl LegacyPack {
    pub fn for_1_8_9() -> Self {
        serde_json::from_str(PACK_1_8_9).expect("the embedded pack is valid, a test parses it")
    }

    fn version_dir(shared: &Path) -> PathBuf {
        shared.join("versions").join(ORBIT_189_ID)
    }

    fn client_jar(&self, shared: &Path) -> PathBuf {
        Self::version_dir(shared).join(format!("{}.jar", self.minecraft))
    }

    fn mappings(shared: &Path) -> PathBuf {
        Self::version_dir(shared).join("intermediary.tiny")
    }

    /// Every jar of the pack, as downloads into `shared/`.
    pub fn downloads(&self, shared: &Path) -> Result<Vec<Download>, InstallError> {
        let mut files = vec![Download {
            url: self.client.url.clone(),
            dest: self.client_jar(shared),
            checksum: Checksum::Sha1(self.client.sha1.clone()),
            size: self.client.size,
        }];
        files.extend(library_downloads(self.all_libraries(), shared)?);
        Ok(files)
    }

    fn all_libraries(&self) -> impl Iterator<Item = &PackLibrary> {
        self.libraries
            .iter()
            .chain(&self.loader_libraries)
            .chain(&self.mods)
            .chain(std::iter::once(&self.intermediary))
    }

    /// `scheme://host[:port]` of every pinned address. Only these files are asked of them.
    pub fn origins(&self) -> Vec<String> {
        let urls = std::iter::once(&self.client.url)
            .chain(std::iter::once(&self.asset_index.url))
            .chain(self.all_libraries().map(|library| &library.url));
        let mut origins: Vec<String> = urls
            .filter_map(|url| reqwest::Url::parse(url).ok())
            .map(|url| url.origin().ascii_serialization())
            .collect();
        origins.sort();
        origins.dedup();
        origins
    }

    /// Takes the mappings out of their jar, once it is downloaded. Blocking.
    pub fn extract_mappings(&self, shared: &Path) -> io::Result<()> {
        let jar = library_downloads(std::iter::once(&self.intermediary), shared)
            .map_err(io::Error::other)?
            .remove(0)
            .dest;
        let mut archive = zip::ZipArchive::new(File::open(&jar)?).map_err(io::Error::other)?;
        let entry = archive.by_name(MAPPINGS_ENTRY).map_err(io::Error::other)?;
        let mut tiny = Vec::new();
        entry.take(MAX_MAPPINGS_BYTES + 1).read_to_end(&mut tiny)?;
        if tiny.len() as u64 > MAX_MAPPINGS_BYTES {
            return Err(io::Error::other("the intermediary mappings are too large"));
        }
        let dest = Self::mappings(shared);
        if fs::read(&dest).is_ok_and(|current| current == tiny) {
            return Ok(());
        }
        crate::atomic_file::replace(&dest, &tiny)
    }

    /// The launch's files, all under `shared/`. Call it once the pack is downloaded.
    pub fn files(&self, shared: &Path) -> Result<GameFiles, InstallError> {
        let paths = |libraries: &[PackLibrary]| -> Result<Vec<PathBuf>, InstallError> {
            Ok(library_downloads(libraries, shared)?
                .into_iter()
                .map(|download| download.dest)
                .collect())
        };
        Ok(GameFiles {
            libraries: paths(&self.libraries)?,
            loader: paths(&self.loader_libraries)?,
            mods: paths(&self.mods)?,
            client_jar: self.client_jar(shared),
            intermediary_tiny: Self::mappings(shared),
            assets_dir: shared.join("assets"),
            asset_index: self.asset_index.id.clone(),
        })
    }

    /// Whether every jar is there at its size and the mappings are out. Cheap: nothing is hashed.
    pub fn is_in_place(&self, shared: &Path) -> bool {
        self.downloads(shared).is_ok_and(|files| {
            files
                .iter()
                .all(|file| fs::metadata(&file.dest).is_ok_and(|meta| meta.len() == file.size))
        }) && Self::mappings(shared).is_file()
    }
}

/// Where Orbit's jar `jar` is kept in `shared/`, as a download.
pub fn orbit_download(shared: &Path, jar: &PackMod) -> Result<Download, InstallError> {
    if !safe_name(&jar.file) {
        return Err(InstallError::Metadata {
            message: format!("unsafe file name {:?}", jar.file),
        });
    }
    Ok(Download {
        url: jar.url.clone(),
        dest: shared.join(ORBIT_FOLDER).join(&jar.file),
        checksum: Checksum::Sha512(jar.sha512.clone()),
        size: jar.size,
    })
}

/// Removes the jars of older releases for `minecraft`, keeping `current`. Blocking.
pub fn remove_older_orbit_jars(shared: &Path, minecraft: &str, current: &str) -> io::Result<()> {
    let suffix = format!("+mc{minecraft}.jar");
    let Ok(entries) = fs::read_dir(shared.join(ORBIT_FOLDER)) else {
        return Ok(());
    };
    for entry in entries.filter_map(Result::ok) {
        let name = entry.file_name();
        let name = name.to_string_lossy();
        if name.starts_with("orbit-client-") && name.ends_with(&suffix) && name != current {
            fs::remove_file(entry.path())?;
        }
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::game::mojang::install::safe_relative;

    fn is_hex(hash: &str, length: usize) -> bool {
        hash.len() == length && hash.bytes().all(|b| b.is_ascii_hexdigit())
    }

    #[test]
    fn every_pinned_file_has_a_safe_place_a_hash_and_a_known_origin() {
        let pack = LegacyPack::for_1_8_9();
        assert_eq!(pack.minecraft, "1.8.9");
        assert!(is_hex(&pack.client.sha1, 40));
        assert!(is_hex(&pack.asset_index.sha1, 40));
        for library in pack.all_libraries() {
            assert!(safe_relative(&library.path).is_ok(), "{}", library.path);
            assert!(is_hex(&library.sha1, 40), "{}", library.path);
            assert!(library.size > 0, "{}", library.path);
        }
        let known = [
            "https://cdn.modrinth.com",
            "https://libraries.minecraft.net",
            "https://launcher.mojang.com",
            "https://launchermeta.mojang.com",
            "https://maven.fabricmc.net",
            "https://maven.ornithemc.net",
            "https://piston-data.mojang.com",
            "https://piston-meta.mojang.com",
        ];
        for origin in pack.origins() {
            assert!(known.contains(&origin.as_str()), "{origin}");
        }
    }

    #[test]
    fn the_loader_starts_with_asm_and_mixin_and_ends_with_fabric_loader() {
        let pack = LegacyPack::for_1_8_9();
        let names: Vec<&str> = pack
            .loader_libraries
            .iter()
            .map(|library| library.path.rsplit('/').next().unwrap())
            .collect();
        assert!(names[0].starts_with("asm-"), "{names:?}");
        assert!(names.iter().any(|name| name.starts_with("sponge-mixin-")));
        assert!(names.last().unwrap().starts_with("fabric-loader-"));
    }

    #[test]
    fn no_lwjgl_reaches_the_classpath_legacy_lwjgl3_brings_its_own() {
        let pack = LegacyPack::for_1_8_9();
        for library in pack.libraries.iter().chain(&pack.loader_libraries) {
            assert!(!library.path.starts_with("org/lwjgl/"), "{}", library.path);
        }
        assert!(pack.mods.iter().any(|m| m.path.contains("legacy-lwjgl3")));
    }

    #[test]
    fn the_launch_files_live_under_shared() {
        let shared = Path::new("C:/data/shared");
        let files = LegacyPack::for_1_8_9().files(shared).unwrap();

        assert_eq!(
            files.client_jar,
            shared
                .join("versions")
                .join("1.8.9-orbit")
                .join("1.8.9.jar")
        );
        assert_eq!(files.asset_index, "1.8");
        assert!(
            files
                .libraries
                .iter()
                .chain(&files.mods)
                .all(|p| p.starts_with(shared))
        );
    }

    #[test]
    fn mappings_come_out_of_their_jar_and_a_missing_entry_is_an_error() {
        let shared = tempfile::tempdir().unwrap();
        let pack = LegacyPack::for_1_8_9();
        let jar = library_downloads(std::iter::once(&pack.intermediary), shared.path())
            .unwrap()
            .remove(0)
            .dest;
        fs::create_dir_all(jar.parent().unwrap()).unwrap();
        write_zip(&jar, "something/else.txt", b"x");
        assert!(pack.extract_mappings(shared.path()).is_err());

        write_zip(
            &jar,
            MAPPINGS_ENTRY,
            b"tiny\t2\t0\tofficial\tintermediary\n",
        );
        pack.extract_mappings(shared.path()).unwrap();
        assert_eq!(
            fs::read(LegacyPack::mappings(shared.path())).unwrap(),
            b"tiny\t2\t0\tofficial\tintermediary\n"
        );
    }

    fn write_zip(path: &Path, entry: &str, body: &[u8]) {
        use std::io::Write;
        let mut zip = zip::ZipWriter::new(File::create(path).unwrap());
        zip.start_file(entry, zip::write::SimpleFileOptions::default())
            .unwrap();
        zip.write_all(body).unwrap();
        zip.finish().unwrap();
    }

    #[test]
    fn only_older_jars_of_the_same_version_are_removed() {
        let shared = tempfile::tempdir().unwrap();
        let folder = shared.path().join(ORBIT_FOLDER);
        fs::create_dir_all(&folder).unwrap();
        for name in [
            "orbit-client-0.1.0+mc1.8.9.jar",
            "orbit-client-0.2.0+mc1.8.9.jar",
            "orbit-client-0.1.0+mc26.1.2.jar",
            "notes.txt",
        ] {
            fs::write(folder.join(name), b"x").unwrap();
        }

        remove_older_orbit_jars(shared.path(), "1.8.9", "orbit-client-0.2.0+mc1.8.9.jar").unwrap();

        let mut left: Vec<String> = fs::read_dir(&folder)
            .unwrap()
            .map(|entry| entry.unwrap().file_name().to_string_lossy().into_owned())
            .collect();
        left.sort();
        assert_eq!(
            left,
            [
                "notes.txt",
                "orbit-client-0.1.0+mc26.1.2.jar",
                "orbit-client-0.2.0+mc1.8.9.jar"
            ]
        );
    }
}
