//! The Fabric loader and the base mods of a version, pinned in the launcher: every file with its
//! address, size and hash. Nothing is looked up when playing, and nothing updates by itself; the
//! one exception is Orbit's own jar, which follows the repository's releases (see `game::release`).
//!
//! `pack-26.1.2.json` comes from Fabric's profile JSON and Modrinth's version records. The loader
//! jar has no published size or hash in the profile; its SHA-1 was checked against Maven's `.sha1`.

use std::path::Path;

use serde::{Deserialize, Serialize};

use crate::game::mojang::fetch::{Checksum, Download};
use crate::game::mojang::install::{InstallError, safe_relative};

pub(crate) const PACK_26_1_2: &str = include_str!("pack-26.1.2.json");

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct FabricPack {
    pub minecraft: String,
    pub loader: String,
    pub main_class: String,
    pub jvm_args: Vec<String>,
    pub libraries: Vec<PackLibrary>,
    /// What the Orbit mode adds; the plain Fabric mode takes none of them.
    pub mods: Vec<PackMod>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct PackLibrary {
    /// Maven layout, under `shared/libraries/`.
    pub path: String,
    pub url: String,
    pub sha1: String,
    pub size: u64,
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PackMod {
    pub file: String,
    pub project_id: String,
    pub version_id: String,
    pub url: String,
    pub sha512: String,
    pub size: u64,
    /// Only there because another mod needs it.
    pub dependency: bool,
}

impl FabricPack {
    pub fn for_26_1_2() -> Self {
        serde_json::from_str(PACK_26_1_2).expect("the embedded pack is valid, a test parses it")
    }
}

/// Each library as a download into `shared/libraries/`, at its Maven path.
pub(crate) fn library_downloads<'a>(
    libraries: impl IntoIterator<Item = &'a PackLibrary>,
    shared: &Path,
) -> Result<Vec<Download>, InstallError> {
    let folder = shared.join("libraries");
    libraries
        .into_iter()
        .map(|library| {
            Ok(Download {
                url: library.url.clone(),
                dest: folder.join(safe_relative(&library.path)?),
                checksum: Checksum::Sha1(library.sha1.clone()),
                size: library.size,
            })
        })
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::game::mojang::fetch::Endpoints;
    use crate::game::mojang::install::{safe_name, safe_relative};

    fn is_hex(hash: &str, length: usize) -> bool {
        hash.len() == length && hash.bytes().all(|b| b.is_ascii_hexdigit())
    }

    #[test]
    fn every_pinned_file_has_a_safe_place_a_hash_and_an_allowed_origin() {
        let pack = FabricPack::for_26_1_2();
        let origins = Endpoints::mojang().origins;
        let allowed = |url: &str| origins.iter().any(|o| url.starts_with(&format!("{o}/")));

        assert_eq!(pack.minecraft, "26.1.2");
        assert!(!pack.libraries.is_empty() && !pack.mods.is_empty());
        for library in &pack.libraries {
            assert!(safe_relative(&library.path).is_ok(), "{}", library.path);
            assert!(is_hex(&library.sha1, 40) && library.size > 0);
            assert!(allowed(&library.url), "{}", library.url);
        }
        for pinned in &pack.mods {
            assert!(safe_name(&pinned.file), "{}", pinned.file);
            assert!(pinned.file.ends_with(".jar"));
            assert!(is_hex(&pinned.sha512, 128) && pinned.size > 0);
            assert!(allowed(&pinned.url), "{}", pinned.url);
        }
    }

    #[test]
    fn iris_comes_with_the_sodium_version_it_asks_for() {
        let pack = FabricPack::for_26_1_2();
        let version_of = |project: &str| {
            pack.mods
                .iter()
                .find(|m| m.project_id == project)
                .map(|m| m.version_id.as_str())
        };

        assert!(version_of("YL57xq9U").is_some(), "Iris is in the pack");
        assert_eq!(version_of("AANobbMI"), Some("tZQ3jqnf"));
    }
}
