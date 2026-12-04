//! The Fabric loader of a modpack, which may need any version of it. Fabric's profile is asked for
//! once, checked, and kept in `shared/loaders/` with the size and hash of every library, so playing
//! looks nothing up. The profile decides what runs, so only what Fabric really publishes passes,
//! also when it is read back.

use std::collections::HashSet;
use std::path::{Path, PathBuf};

use serde::{Deserialize, Serialize};

use super::pack::PackLibrary;
use crate::game::modpack::index::is_loader_version;
use crate::game::mojang::fetch::{Checksum, Fetcher, file_matches, sha1_hex, sha512_hex, storage};
use crate::game::mojang::install::{InstallError, safe_name, safe_relative};

const META_URL: &str = "https://meta.fabricmc.net";
const MAVEN_URL: &str = "https://maven.fabricmc.net";
const MAIN_CLASS: &str = "net.fabricmc.loader.impl.launch.knot.KnotClient";
/// Loaders before 0.12, which modpacks for old versions still pin, start from here.
const OLD_MAIN_CLASS: &str = "net.fabricmc.loader.launch.knot.KnotClient";
const FIRST_NEW_LOADER_MINOR: u32 = 12;
/// Every JVM argument Fabric's profiles carry.
const JVM_ARGS: &[&str] = &[
    "-DFabricMcEmu= net.minecraft.client.main.Main ",
    "-XX:+UnlockDiagnosticVMOptions",
    "-XX:-UseBASE64Intrinsics",
];
const SCHEMA: u64 = 1;
const MAX_PROFILE_BYTES: u64 = 256 * 1024;
const MAX_HASH_BYTES: u64 = 1024;
const MAX_LIBRARY_BYTES: u64 = 32 * 1024 * 1024;
const MAX_LIBRARIES: usize = 64;

#[derive(Debug, Clone)]
pub struct FabricEndpoints {
    /// The only place this address is used is here: nothing else may download from it.
    pub meta_url: String,
    pub maven_url: String,
}

impl FabricEndpoints {
    pub fn production() -> Self {
        Self {
            meta_url: META_URL.to_owned(),
            maven_url: MAVEN_URL.to_owned(),
        }
    }

    fn fetcher(&self) -> Result<Fetcher, InstallError> {
        let origins = [&self.meta_url, &self.maven_url]
            .into_iter()
            .map(|address| {
                reqwest::Url::parse(address)
                    .map(|url| url.origin().ascii_serialization())
                    .map_err(|error| bad(error.to_string()))
            })
            .collect::<Result<_, _>>()?;
        Fetcher::new(origins)
    }

    /// Fabric's own list of Minecraft versions, as it answers it.
    pub(crate) async fn game_listing(&self, max_bytes: u64) -> Result<Vec<u8>, InstallError> {
        let url = format!("{}/v2/versions/game", self.meta_url);
        self.fetcher()?.bytes(&url, max_bytes).await
    }

    fn library_url(&self, path: &str) -> String {
        format!("{}/{path}", self.maven_url)
    }
}

/// A checked profile, as it is saved.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LoaderProfile {
    schema: u64,
    pub minecraft: String,
    pub loader: String,
    pub main_class: String,
    pub jvm_args: Vec<String>,
    pub libraries: Vec<PackLibrary>,
}

/// A profile just asked for, with the jars that had to be downloaded to learn their size. Nothing
/// is on disk until [`Resolved::save`].
#[derive(Debug)]
pub struct Resolved {
    pub profile: LoaderProfile,
    /// Each with its place in the profile.
    jars: Vec<(usize, Vec<u8>)>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Published {
    inherits_from: String,
    main_class: String,
    arguments: Arguments,
    libraries: Vec<PublishedLibrary>,
}

#[derive(Deserialize)]
struct Arguments {
    #[serde(default)]
    game: Vec<serde_json::Value>,
    jvm: Vec<String>,
}

#[derive(Deserialize)]
struct PublishedLibrary {
    /// `group:artifact:version`.
    name: String,
    url: String,
    sha1: Option<String>,
    size: Option<u64>,
}

fn bad(message: impl Into<String>) -> InstallError {
    InstallError::Metadata {
        message: message.into(),
    }
}

fn is_hex(hash: &str, length: usize) -> bool {
    hash.len() == length && hash.bytes().all(|b| b.is_ascii_hexdigit())
}

/// Where a library goes, in Maven's layout.
fn maven_path(name: &str) -> Result<String, InstallError> {
    let unusable = || bad(format!("unusable library name {name:?}"));
    let parts: Vec<&str> = name.split(':').collect();
    let [group, artifact, version] = parts.as_slice() else {
        return Err(unusable());
    };
    if !safe_name(artifact) || !safe_name(version) {
        return Err(unusable());
    }
    let group = group.replace('.', "/");
    let path = format!("{group}/{artifact}/{version}/{artifact}-{version}.jar");
    safe_relative(&path)?;
    Ok(path)
}

fn loader_path(loader: &str) -> String {
    format!("net/fabricmc/fabric-loader/{loader}/fabric-loader-{loader}.jar")
}

fn check_names(minecraft: &str, loader: &str) -> Result<(), InstallError> {
    if safe_name(minecraft) && is_loader_version(loader) {
        Ok(())
    } else {
        Err(bad("unusable version names"))
    }
}

fn is_old_loader(loader: &str) -> bool {
    let mut parts = loader.split('.');
    parts.next() == Some("0")
        && parts
            .next()
            .and_then(|minor| minor.parse::<u32>().ok())
            .is_some_and(|minor| minor < FIRST_NEW_LOADER_MINOR)
}

/// What must hold of a profile, whether it has just been put together or read from disk.
fn check(
    profile: &LoaderProfile,
    endpoints: &FabricEndpoints,
    minecraft: &str,
    loader: &str,
) -> Result<(), InstallError> {
    if profile.schema != SCHEMA || profile.minecraft != minecraft || profile.loader != loader {
        return Err(bad("the profile is for something else"));
    }
    let main_class = if is_old_loader(loader) {
        OLD_MAIN_CLASS
    } else {
        MAIN_CLASS
    };
    if profile.main_class != main_class {
        return Err(bad("an unexpected main class"));
    }
    if !profile
        .jvm_args
        .iter()
        .all(|arg| JVM_ARGS.contains(&arg.as_str()))
    {
        return Err(bad("an unexpected JVM argument"));
    }
    if profile.libraries.len() > MAX_LIBRARIES {
        return Err(bad("too many libraries"));
    }
    let mut paths = HashSet::new();
    for library in &profile.libraries {
        safe_relative(&library.path)?;
        let is_usable = library.url == endpoints.library_url(&library.path)
            && is_hex(&library.sha1, 40)
            && (1..=MAX_LIBRARY_BYTES).contains(&library.size)
            && paths.insert(library.path.to_ascii_lowercase());
        if !is_usable {
            return Err(bad(format!("unusable library {:?}", library.path)));
        }
    }
    if !paths.contains(&loader_path(loader)) {
        return Err(bad("a profile without the loader"));
    }
    Ok(())
}

/// A jar the profile says nothing about, checked against the hash Maven publishes beside it.
/// Some libraries of the old loaders have no SHA-512 there, only a SHA-1.
async fn unsized_jar(
    fetcher: &Fetcher,
    url: &str,
    may_use_sha1: bool,
) -> Result<Vec<u8>, InstallError> {
    let sha512_url = format!("{url}.sha512");
    let sha512 = if may_use_sha1 {
        fetcher
            .bytes_if_published(&sha512_url, MAX_HASH_BYTES)
            .await?
    } else {
        Some(fetcher.bytes(&sha512_url, MAX_HASH_BYTES).await?)
    };
    let (published, length, hash_of): (_, _, fn(&[u8]) -> String) = match sha512 {
        Some(published) => (published, 128, sha512_hex),
        None => {
            let published = fetcher
                .bytes(&format!("{url}.sha1"), MAX_HASH_BYTES)
                .await?;
            (published, 40, sha1_hex)
        }
    };
    let published = String::from_utf8_lossy(&published).trim().to_owned();
    if !is_hex(&published, length) {
        return Err(bad(format!("no usable hash beside {url}")));
    }
    let jar = fetcher.bytes(url, MAX_LIBRARY_BYTES).await?;
    if !hash_of(&jar).eq_ignore_ascii_case(&published) {
        return Err(InstallError::Integrity {
            file: url.to_owned(),
        });
    }
    Ok(jar)
}

pub async fn resolve(
    endpoints: &FabricEndpoints,
    minecraft: &str,
    loader: &str,
) -> Result<Resolved, InstallError> {
    check_names(minecraft, loader)?;
    let fetcher = endpoints.fetcher()?;
    let url = format!(
        "{}/v2/versions/loader/{minecraft}/{loader}/profile/json",
        endpoints.meta_url
    );
    let body = fetcher.bytes(&url, MAX_PROFILE_BYTES).await?;
    let published: Published =
        serde_json::from_slice(&body).map_err(|error| bad(error.to_string()))?;
    if published.inherits_from != minecraft || !published.arguments.game.is_empty() {
        return Err(bad("a profile that is not only a loader for this version"));
    }
    if published.libraries.len() > MAX_LIBRARIES {
        return Err(bad("too many libraries"));
    }

    // Everything the profile says is checked before any jar is downloaded: the ones still to be
    // measured stand in with a size and a hash that pass.
    let maven = format!("{}/", endpoints.maven_url);
    let mut libraries = Vec::new();
    let mut unmeasured = Vec::new();
    for library in published.libraries {
        if library.url != maven {
            return Err(bad(format!("{} comes from somewhere else", library.name)));
        }
        let path = maven_path(&library.name)?;
        let (sha1, size) = match (library.sha1, library.size) {
            (Some(sha1), Some(size)) => (sha1, size),
            _ => {
                unmeasured.push(libraries.len());
                ("0".repeat(40), 1)
            }
        };
        libraries.push(PackLibrary {
            url: endpoints.library_url(&path),
            path,
            sha1,
            size,
        });
    }
    let mut profile = LoaderProfile {
        schema: SCHEMA,
        minecraft: minecraft.to_owned(),
        loader: loader.to_owned(),
        main_class: published.main_class,
        jvm_args: published.arguments.jvm,
        libraries,
    };
    check(&profile, endpoints, minecraft, loader)?;

    let mut jars = Vec::new();
    for at in unmeasured {
        let url = &profile.libraries[at].url;
        let jar = unsized_jar(&fetcher, url, is_old_loader(loader)).await?;
        profile.libraries[at].sha1 = sha1_hex(&jar);
        profile.libraries[at].size = jar.len() as u64;
        jars.push((at, jar));
    }
    check(&profile, endpoints, minecraft, loader)?;
    Ok(Resolved { profile, jars })
}

fn profile_file(shared: &Path, minecraft: &str, loader: &str) -> PathBuf {
    shared
        .join("loaders")
        .join("fabric")
        .join(minecraft)
        .join(format!("{loader}.json"))
}

/// The saved profile, if there is one and it still passes every check.
pub fn load(
    shared: &Path,
    endpoints: &FabricEndpoints,
    minecraft: &str,
    loader: &str,
) -> Option<LoaderProfile> {
    check_names(minecraft, loader).ok()?;
    let file = profile_file(shared, minecraft, loader);
    if std::fs::metadata(&file).ok()?.len() > MAX_PROFILE_BYTES {
        return None;
    }
    let profile: LoaderProfile = serde_json::from_slice(&std::fs::read(file).ok()?).ok()?;
    check(&profile, endpoints, minecraft, loader).ok()?;
    Some(profile)
}

impl Resolved {
    /// Keeps the profile and the jars it took to measure. The caller holds the install lock.
    pub fn save(&self, shared: &Path) -> Result<(), InstallError> {
        for (at, jar) in &self.jars {
            let library = &self.profile.libraries[*at];
            let dest = shared.join("libraries").join(safe_relative(&library.path)?);
            // One that is right stays: a running game may have it open.
            if !file_matches(&dest, &Checksum::Sha1(library.sha1.clone()), library.size) {
                crate::atomic_file::replace(&dest, jar).map_err(storage)?;
            }
        }
        let json = serde_json::to_vec_pretty(&self.profile).map_err(|e| bad(e.to_string()))?;
        let file = profile_file(shared, &self.profile.minecraft, &self.profile.loader);
        crate::atomic_file::replace(&file, &json).map_err(storage)
    }
}

#[cfg(test)]
#[path = "profile_tests.rs"]
mod tests;
