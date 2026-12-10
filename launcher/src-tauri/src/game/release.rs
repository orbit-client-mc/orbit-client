//! Orbit's own jar for each Minecraft version, from the newest GitHub release of the repository.
//!
//! The release workflow publishes `manifest.json` beside the files, with the size and SHA-512 of
//! each. A launch reads it, and the jar becomes one more base mod of the Orbit mode: downloaded and
//! checked like the others, and replaced when a newer release lists another. A manifest is kept per
//! Minecraft version once that version's jar is in place, so a launch without network plays the
//! jar it already has.
//!
//! The manifest is trusted as far as its address: a file it lists must be one of this repository's
//! release downloads, of the same version, and no larger than [`MAX_JAR_BYTES`].
//!
//! The launcher does not update itself, but the jar does, and a jar needs the loader and mods the
//! launcher pins for its version. So each jar in the manifest names the pinned files it was built
//! with ([`pack_id`]), and a launcher takes a new jar only when they are its own. Otherwise it goes
//! on playing the jar it has, until a newer launcher is installed.

use std::fs;
use std::io;
use std::path::{Path, PathBuf};

use serde::Deserialize;
use sha2::{Digest, Sha256};
use thiserror::Error;

use super::fabric::pack::PackMod;
use super::mojang::fetch::Fetcher;
use super::mojang::install::InstallError;

/// The newest release's manifest: GitHub sends `latest` to it.
pub const MANIFEST_URL: &str =
    "https://github.com/orbit-client-mc/orbit-client/releases/latest/download/manifest.json";
/// Every file the manifest may list starts with this, then `v<version>/<name>`.
pub const DOWNLOAD_PREFIX: &str =
    "https://github.com/orbit-client-mc/orbit-client/releases/download/";
/// Where those downloads are served from: GitHub answers with a redirect to its file servers.
pub const ORIGINS: &[&str] = &[
    "https://github.com",
    "https://release-assets.githubusercontent.com",
    "https://objects.githubusercontent.com",
];
/// The manifest kept from the last launch of a version that could read one, in the data folder:
/// `orbit-release-<minecraft>.json`. Each version keeps its own, because a launch of one puts in
/// place only that version's jar.
const KEPT_MANIFEST_PREFIX: &str = "orbit-release-";
/// What launchers before one manifest per version kept, and the only version they kept it for.
const OLD_KEPT_MANIFEST: (&str, &str) = ("orbit-release.json", "26.1.2");
/// The base-mod id of the jar, so a newer release replaces the file of an older one.
pub const PROJECT_ID: &str = "orbit-client";
/// The largest jar accepted. Today's is about half a MB.
pub const MAX_JAR_BYTES: u64 = 64 * 1024 * 1024;
/// The largest installer accepted. Today's is about 4 MB.
pub const MAX_INSTALLER_BYTES: u64 = 64 * 1024 * 1024;
const MAX_MANIFEST_BYTES: u64 = 64 * 1024;
const SCHEMA: u32 = 1;
const MAX_VERSION_CHARS: usize = 32;
const SHA512_HEX_CHARS: usize = 128;

/// Where the release is read from. Tests point it at a local server.
#[derive(Debug, Clone)]
pub struct ReleaseSource {
    pub manifest_url: String,
    pub download_prefix: String,
    /// `scheme://host[:port]` of every server the manifest may come from, redirects included.
    pub origins: Vec<String>,
    /// For each Minecraft version, the [`pack_id`] of the files this launcher pins for it. A jar
    /// built with other files is not taken.
    pub packs: Vec<(String, String)>,
}

impl ReleaseSource {
    pub fn github() -> Self {
        Self {
            manifest_url: MANIFEST_URL.to_owned(),
            download_prefix: DOWNLOAD_PREFIX.to_owned(),
            origins: ORIGINS.iter().map(|origin| (*origin).to_owned()).collect(),
            packs: crate::game::embedded_pack_ids(),
        }
    }

    fn pack_for(&self, minecraft: &str) -> Option<&str> {
        self.packs
            .iter()
            .find(|(version, _)| version == minecraft)
            .map(|(_, id)| id.as_str())
    }
}

/// Names a version's pinned files: the SHA-256 of its pack file, line ends as LF. The release
/// workflow writes the same, `tr -d '\r' < pack.json | sha256sum`, beside each jar it publishes.
pub fn pack_id(pack: &str) -> String {
    let digest = Sha256::digest(pack.replace("\r\n", "\n").as_bytes());
    digest.iter().map(|byte| format!("{byte:02x}")).collect()
}

#[derive(Debug, Error, PartialEq, Eq)]
pub enum ReleaseError {
    #[error("the manifest is not valid JSON of the expected shape: {0}")]
    Shape(String),
    #[error("the manifest is of schema {0}, this launcher reads {SCHEMA}")]
    Schema(u32),
    #[error("the manifest's version is not a plain version number")]
    Version,
    #[error("the manifest lists {0}, which is not one of this repository's release files")]
    Address(String),
    #[error("the manifest gives {0} a size or hash that cannot be right")]
    File(String),
    #[error(
        "{0} needs other loader or mod files than this launcher has; a newer launcher plays it"
    )]
    OtherPack(String),
}

#[derive(Deserialize)]
struct Manifest {
    schema: u32,
    version: String,
    files: Vec<Entry>,
}

#[derive(Deserialize)]
struct Entry {
    kind: String,
    #[serde(default)]
    minecraft: Option<String>,
    name: String,
    url: String,
    size: u64,
    sha512: String,
    /// The [`pack_id`] of the files the jar was built with.
    #[serde(default)]
    pack: Option<String>,
}

/// The jar the manifest lists for `minecraft`, as a base mod; `None` when it lists none.
pub fn client_jar(
    manifest: &[u8],
    minecraft: &str,
    download_prefix: &str,
) -> Result<Option<PackMod>, ReleaseError> {
    Ok(entry_for(manifest, minecraft, download_prefix)?.map(|(jar, _)| jar))
}

/// The same, when the jar was built with the files `pack` names: see [`pack_id`].
fn client_jar_for_pack(
    manifest: &[u8],
    minecraft: &str,
    download_prefix: &str,
    pack: &str,
) -> Result<Option<PackMod>, ReleaseError> {
    match entry_for(manifest, minecraft, download_prefix)? {
        Some((jar, built_with)) if built_with.as_deref() == Some(pack) => Ok(Some(jar)),
        Some((jar, _)) => Err(ReleaseError::OtherPack(format!(
            "Orbit {} for Minecraft {minecraft}",
            jar.version_id
        ))),
        None => Ok(None),
    }
}

/// The jar for `minecraft` and the pack it was built with.
fn entry_for(
    manifest: &[u8],
    minecraft: &str,
    download_prefix: &str,
) -> Result<Option<(PackMod, Option<String>)>, ReleaseError> {
    let manifest = parse(manifest)?;
    let version = manifest.version;
    let Some(entry) = manifest
        .files
        .into_iter()
        .find(|entry| entry.kind == "client" && entry.minecraft.as_deref() == Some(minecraft))
    else {
        return Ok(None);
    };
    check_file(&entry, &version, download_prefix, MAX_JAR_BYTES)?;
    let jar = PackMod {
        file: format!("orbit-client-{version}+mc{minecraft}.jar"),
        project_id: PROJECT_ID.to_owned(),
        version_id: version,
        url: entry.url,
        sha512: entry.sha512.to_ascii_lowercase(),
        size: entry.size,
        dependency: false,
    };
    Ok(Some((jar, entry.pack)))
}

/// The newest launcher's installer, as the manifest lists it.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Installer {
    pub version: String,
    pub url: String,
    /// Lowercase hex.
    pub sha512: String,
    pub size: u64,
}

/// The installer the manifest lists; `None` when it lists none.
pub fn installer(
    manifest: &[u8],
    download_prefix: &str,
) -> Result<Option<Installer>, ReleaseError> {
    let manifest = parse(manifest)?;
    let version = manifest.version;
    let Some(entry) = manifest
        .files
        .into_iter()
        .find(|entry| entry.kind == "installer")
    else {
        return Ok(None);
    };
    check_file(&entry, &version, download_prefix, MAX_INSTALLER_BYTES)?;
    Ok(Some(Installer {
        version,
        url: entry.url,
        sha512: entry.sha512.to_ascii_lowercase(),
        size: entry.size,
    }))
}

/// A listed file is one of this release's downloads, with a SHA-512 and a size up to `max_bytes`.
fn check_file(
    entry: &Entry,
    version: &str,
    download_prefix: &str,
    max_bytes: u64,
) -> Result<(), ReleaseError> {
    // The whole address is fixed by the version and the name: nothing else can be pointed at.
    let expected = format!("{download_prefix}v{version}/{}", entry.name);
    if entry.url != expected || !is_plain_name(&entry.name) {
        return Err(ReleaseError::Address(entry.url.clone()));
    }
    let is_hash = entry.sha512.len() == SHA512_HEX_CHARS
        && entry.sha512.bytes().all(|byte| byte.is_ascii_hexdigit());
    if !is_hash || entry.size == 0 || entry.size > max_bytes {
        return Err(ReleaseError::File(entry.name.clone()));
    }
    Ok(())
}

/// A manifest of the schema this launcher reads, with a plain version.
fn parse(manifest: &[u8]) -> Result<Manifest, ReleaseError> {
    let manifest: Manifest =
        serde_json::from_slice(manifest).map_err(|error| ReleaseError::Shape(error.to_string()))?;
    if manifest.schema != SCHEMA {
        return Err(ReleaseError::Schema(manifest.schema));
    }
    if !is_plain_version(&manifest.version) {
        return Err(ReleaseError::Version);
    }
    Ok(manifest)
}

fn is_plain_version(version: &str) -> bool {
    !version.is_empty()
        && version.len() <= MAX_VERSION_CHARS
        && version.starts_with(|c: char| c.is_ascii_digit())
        && version
            .bytes()
            .all(|byte| byte.is_ascii_alphanumeric() || b".+-".contains(&byte))
}

fn is_plain_name(name: &str) -> bool {
    !name.is_empty()
        && !name.starts_with('.')
        && name
            .bytes()
            .all(|byte| byte.is_ascii_alphanumeric() || b".+-_".contains(&byte))
}

/// What the last launch read, checked again for shape and address. It is a file of the player's own
/// data folder, so it is trusted as far as that folder is: its hash is not checked against anything.
pub fn kept_jar(data_dir: &Path, minecraft: &str, download_prefix: &str) -> Option<PackMod> {
    move_old_manifest(data_dir);
    let bytes = fs::read(kept_path(data_dir, minecraft)).ok()?;
    client_jar(&bytes, minecraft, download_prefix)
        .ok()
        .flatten()
}

/// Gives the manifest an older launcher kept the name of the version it was kept for. Done at most
/// once: afterwards there is no old file. A failure leaves it for the next read, which is no worse
/// than not having it.
fn move_old_manifest(data_dir: &Path) {
    let (name, minecraft) = OLD_KEPT_MANIFEST;
    let old = data_dir.join(name);
    if !old.is_file() {
        return;
    }
    let new = kept_path(data_dir, minecraft);
    // Ignored on purpose, see above.
    let _ = if new.exists() {
        fs::remove_file(&old)
    } else {
        fs::rename(&old, &new)
    };
}

/// `minecraft` is one of the launcher's own version constants, never input.
fn kept_path(data_dir: &Path, minecraft: &str) -> PathBuf {
    data_dir.join(format!("{KEPT_MANIFEST_PREFIX}{minecraft}.json"))
}

/// Why the newest release could not be read. The launch goes on with what was kept.
#[derive(Debug, Error)]
pub enum RefreshError {
    #[error("{0}")]
    Fetch(#[from] InstallError),
    #[error("{0}")]
    Release(#[from] ReleaseError),
}

/// The newest release, read and checked but not kept yet.
#[derive(Debug)]
pub struct Newest {
    pub manifest: Vec<u8>,
    /// Its jar for the version asked about, if it has one.
    pub jar: Option<PackMod>,
}

/// The newest release's manifest, as downloaded.
pub async fn latest_manifest(source: &ReleaseSource) -> Result<Vec<u8>, RefreshError> {
    let fetcher = Fetcher::new(source.origins.clone())?;
    Ok(fetcher
        .bytes(&source.manifest_url, MAX_MANIFEST_BYTES)
        .await?)
}

/// The version a manifest was released as.
pub fn release_version(manifest: &[u8]) -> Result<String, ReleaseError> {
    Ok(parse(manifest)?.version)
}

/// Reads the newest manifest. Nothing is kept: see [`keep`].
pub async fn newest(source: &ReleaseSource, minecraft: &str) -> Result<Newest, RefreshError> {
    let manifest = latest_manifest(source).await?;
    let pack = source
        .pack_for(minecraft)
        .ok_or_else(|| ReleaseError::OtherPack(format!("Minecraft {minecraft}")))?;
    let jar = client_jar_for_pack(&manifest, minecraft, &source.download_prefix, pack)?;
    Ok(Newest { manifest, jar })
}

/// Keeps `manifest` for the launches of `minecraft` that cannot read a newer one. Call it only once
/// that version's jar is in place, so what is kept always names a jar that is there. Blocking.
pub fn keep(data_dir: &Path, minecraft: &str, manifest: &[u8]) -> io::Result<()> {
    crate::atomic_file::replace(&kept_path(data_dir, minecraft), manifest)
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    const PREFIX: &str = "https://github.com/orbit-client-mc/orbit-client/releases/download/";
    const HASH: &str = "AB0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcd";

    fn manifest(version: &str, url: &str, size: u64, sha512: &str) -> Vec<u8> {
        serde_json::to_vec(&json!({
            "schema": 1,
            "version": version,
            "commit": "0123abc",
            "files": [
                {"kind": "installer", "name": "Orbit-client-setup.exe",
                 "url": format!("{PREFIX}v{version}/Orbit-client-setup.exe"),
                 "size": 10, "sha256": "x", "sha512": HASH},
                {"kind": "client", "minecraft": "1.8.9", "name": "orbit-client-mc1.8.9.jar",
                 "url": format!("{PREFIX}v{version}/orbit-client-mc1.8.9.jar"),
                 "size": 20, "sha256": "x", "sha512": HASH},
                {"kind": "client", "minecraft": "26.1.2", "name": "orbit-client-mc26.1.2.jar",
                 "url": url, "size": size, "sha256": "x", "sha512": sha512},
            ]
        }))
        .unwrap()
    }

    fn sound(version: &str) -> Vec<u8> {
        let url = format!("{PREFIX}v{version}/orbit-client-mc26.1.2.jar");
        manifest(version, &url, 553_064, HASH)
    }

    #[test]
    fn the_jar_for_the_version_becomes_a_base_mod_named_after_the_release() {
        let jar = client_jar(&sound("0.2.0"), "26.1.2", PREFIX)
            .unwrap()
            .unwrap();

        assert_eq!(jar.file, "orbit-client-0.2.0+mc26.1.2.jar");
        assert_eq!(jar.project_id, PROJECT_ID);
        assert_eq!(jar.version_id, "0.2.0");
        assert_eq!(jar.url, format!("{PREFIX}v0.2.0/orbit-client-mc26.1.2.jar"));
        assert_eq!(jar.sha512, HASH.to_ascii_lowercase());
        assert_eq!(jar.size, 553_064);
    }

    #[test]
    fn the_release_version_is_read_and_checked() {
        assert_eq!(release_version(&sound("0.3.1")).unwrap(), "0.3.1");
        let odd = serde_json::to_vec(&json!({"schema": 1, "version": "../x", "files": []}));
        assert_eq!(release_version(&odd.unwrap()), Err(ReleaseError::Version));
        let newer = serde_json::to_vec(&json!({"schema": 2, "version": "1.0.0", "files": []}));
        assert_eq!(
            release_version(&newer.unwrap()),
            Err(ReleaseError::Schema(2))
        );
    }

    #[test]
    fn the_installer_is_read_with_its_hash_lowercased() {
        let found = installer(&sound("0.3.1"), PREFIX).unwrap().unwrap();
        assert_eq!(found.version, "0.3.1");
        assert_eq!(found.url, format!("{PREFIX}v0.3.1/Orbit-client-setup.exe"));
        assert_eq!(found.sha512, HASH.to_ascii_lowercase());
        assert_eq!(found.size, 10);
    }

    #[test]
    fn an_installer_somewhere_else_or_without_a_hash_is_refused() {
        let elsewhere = json!({"schema": 1, "version": "0.3.1", "files": [
            {"kind": "installer", "name": "Orbit-client-setup.exe",
             "url": "https://example.com/v0.3.1/Orbit-client-setup.exe", "size": 10, "sha512": HASH}]});
        assert!(matches!(
            installer(&serde_json::to_vec(&elsewhere).unwrap(), PREFIX),
            Err(ReleaseError::Address(_))
        ));
        let no_hash = json!({"schema": 1, "version": "0.3.1", "files": [
            {"kind": "installer", "name": "Orbit-client-setup.exe",
             "url": format!("{PREFIX}v0.3.1/Orbit-client-setup.exe"), "size": 10, "sha512": "x"}]});
        assert!(matches!(
            installer(&serde_json::to_vec(&no_hash).unwrap(), PREFIX),
            Err(ReleaseError::File(_))
        ));
        let none = json!({"schema": 1, "version": "0.3.1", "files": []});
        assert_eq!(
            installer(&serde_json::to_vec(&none).unwrap(), PREFIX),
            Ok(None)
        );
    }

    #[test]
    fn a_version_the_manifest_has_no_jar_for_is_none() {
        assert_eq!(client_jar(&sound("0.2.0"), "1.21.1", PREFIX), Ok(None));
    }

    #[test]
    fn a_file_anywhere_but_this_releases_downloads_is_refused() {
        for url in [
            "https://evil.example/v0.2.0/orbit-client-mc26.1.2.jar".to_owned(),
            format!("{PREFIX}v0.1.0/orbit-client-mc26.1.2.jar"),
            format!("{PREFIX}v0.2.0/other.jar"),
            format!("{PREFIX}v0.2.0/orbit-client-mc26.1.2.jar?x=1"),
            "https://github.com/someone/else/releases/download/v0.2.0/orbit-client-mc26.1.2.jar"
                .to_owned(),
        ] {
            let bytes = manifest("0.2.0", &url, 10, HASH);
            assert!(
                matches!(
                    client_jar(&bytes, "26.1.2", PREFIX),
                    Err(ReleaseError::Address(_))
                ),
                "{url}"
            );
        }
    }

    #[test]
    fn a_size_or_hash_that_cannot_be_right_is_refused() {
        let url = format!("{PREFIX}v0.2.0/orbit-client-mc26.1.2.jar");
        for (size, sha512) in [
            (0, HASH),
            (MAX_JAR_BYTES + 1, HASH),
            (10, "abc"),
            (10, &"z".repeat(SHA512_HEX_CHARS)),
        ] {
            let bytes = manifest("0.2.0", &url, size, sha512);
            assert!(
                matches!(
                    client_jar(&bytes, "26.1.2", PREFIX),
                    Err(ReleaseError::File(_))
                ),
                "{size} {sha512}"
            );
        }
    }

    #[test]
    fn a_version_that_could_reach_outside_the_mods_folder_is_refused() {
        for version in [
            "",
            "../../x",
            "1/2",
            "v1",
            "1 2",
            &"1".repeat(MAX_VERSION_CHARS + 1),
        ] {
            let url = format!("{PREFIX}v{version}/orbit-client-mc26.1.2.jar");
            let bytes = manifest(version, &url, 10, HASH);
            assert_eq!(
                client_jar(&bytes, "26.1.2", PREFIX),
                Err(ReleaseError::Version),
                "{version}"
            );
        }
    }

    #[test]
    fn another_schema_or_shape_is_refused() {
        let newer = serde_json::to_vec(&json!({"schema": 2, "version": "1.0.0", "files": []}));
        assert_eq!(
            client_jar(&newer.unwrap(), "26.1.2", PREFIX),
            Err(ReleaseError::Schema(2))
        );
        assert!(matches!(
            client_jar(b"<html>", "26.1.2", PREFIX),
            Err(ReleaseError::Shape(_))
        ));
    }

    #[test]
    fn the_kept_manifest_counts_only_while_it_is_sound() {
        let dir = tempfile::TempDir::new().unwrap();
        assert_eq!(kept_jar(dir.path(), "26.1.2", PREFIX), None);

        fs::write(kept_path(dir.path(), "26.1.2"), sound("0.3.0")).unwrap();
        let kept = kept_jar(dir.path(), "26.1.2", PREFIX).unwrap();
        assert_eq!(kept.version_id, "0.3.0");

        fs::write(kept_path(dir.path(), "26.1.2"), b"{ edited").unwrap();
        assert_eq!(kept_jar(dir.path(), "26.1.2", PREFIX), None);
    }

    #[test]
    fn the_manifest_an_older_launcher_kept_still_counts_for_26_3() {
        let dir = tempfile::TempDir::new().unwrap();
        fs::write(dir.path().join("orbit-release.json"), sound("0.1.0")).unwrap();

        assert_eq!(kept_jar(dir.path(), "1.8.9", PREFIX), None);
        assert_eq!(
            kept_jar(dir.path(), "26.1.2", PREFIX).unwrap().version_id,
            "0.1.0"
        );
        assert!(!dir.path().join("orbit-release.json").exists());
    }

    fn with_pack(pack: Option<&str>) -> Vec<u8> {
        let mut entry = json!({"kind": "client", "minecraft": "1.8.9", "name": "orbit-client-mc1.8.9.jar",
            "url": format!("{PREFIX}v0.4.0/orbit-client-mc1.8.9.jar"), "size": 1, "sha512": HASH});
        if let Some(pack) = pack {
            entry["pack"] = json!(pack);
        }
        serde_json::to_vec(&json!({"schema": 1, "version": "0.4.0", "files": [entry]})).unwrap()
    }

    #[test]
    fn a_jar_is_taken_only_when_built_with_the_launchers_own_files() {
        let ours = with_pack(Some("abc"));
        let jar = client_jar_for_pack(&ours, "1.8.9", PREFIX, "abc")
            .unwrap()
            .unwrap();
        assert_eq!(jar.version_id, "0.4.0");

        for other in [with_pack(Some("def")), with_pack(None)] {
            assert_eq!(
                client_jar_for_pack(&other, "1.8.9", PREFIX, "abc"),
                Err(ReleaseError::OtherPack(
                    "Orbit 0.4.0 for Minecraft 1.8.9".to_owned()
                ))
            );
        }
    }

    #[test]
    fn a_pack_is_named_the_same_whatever_its_line_ends() {
        assert_eq!(
            pack_id("{\n  \"a\": 1\n}\n"),
            pack_id("{\r\n  \"a\": 1\r\n}\r\n")
        );
        // `printf '{\n}\n' | sha256sum`
        assert_eq!(
            pack_id("{\n}\n"),
            "d914176fd50bd7f565700006a31aa97b79d3ad17cee20c8e5ff2061d5cb74817"
        );
    }

    #[test]
    fn the_launcher_names_the_packs_of_both_its_versions() {
        let versions: Vec<String> = crate::game::embedded_pack_ids()
            .into_iter()
            .map(|(minecraft, _)| minecraft)
            .collect();
        assert_eq!(versions, ["26.3", "1.8.9"]);
    }

    #[test]
    fn a_manifest_kept_by_one_version_does_not_count_for_another() {
        let dir = tempfile::TempDir::new().unwrap();
        let both = json!({"schema": 1, "version": "0.3.0", "files": [
            {"kind": "client", "minecraft": "26.1.2", "name": "orbit-client-mc26.1.2.jar",
             "url": format!("{PREFIX}v0.3.0/orbit-client-mc26.1.2.jar"), "size": 1, "sha512": HASH},
            {"kind": "client", "minecraft": "1.8.9", "name": "orbit-client-mc1.8.9.jar",
             "url": format!("{PREFIX}v0.3.0/orbit-client-mc1.8.9.jar"), "size": 1, "sha512": HASH},
        ]});

        keep(dir.path(), "26.1.2", &serde_json::to_vec(&both).unwrap()).unwrap();

        // Only the 26.1.2 jar was put in place: the 1.8.9 one of the same release never was.
        assert!(kept_jar(dir.path(), "26.1.2", PREFIX).is_some());
        assert_eq!(kept_jar(dir.path(), "1.8.9", PREFIX), None);
    }
}
