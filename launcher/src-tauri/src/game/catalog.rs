//! The versions the window offers: the ones Fabric calls stable that Mojang publishes, from 1.14
//! on. The list is kept in `shared/` for when there is no network.

use std::collections::HashSet;
use std::io::Read;
use std::path::Path;
use std::time::Duration;

use serde::{Deserialize, Serialize};

use super::fabric::profile::FabricEndpoints;
use super::mojang::fetch::{Endpoints, Fetcher};
use super::mojang::install::InstallError;
use super::mojang::meta::VersionManifest;
use super::version::GameVersion;

const FILE: &str = "versions.json";
const SCHEMA: u64 = 1;
const MAX_LIST_BYTES: u64 = 20 * 1024 * 1024;
const MAX_SAVED_BYTES: u64 = 64 * 1024;
/// How long the window waits for the network before the saved list does.
const WAIT: Duration = Duration::from_secs(8);
/// For a launcher that has never had a network.
const FALLBACK: &[&str] = &["26.1.2", "1.21.11"];

/// The versions, newest first.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct GameVersions {
    pub versions: Vec<String>,
    /// `false` when this is only the short list of a launcher that never got the real one.
    pub is_complete: bool,
}

impl GameVersions {
    pub(crate) fn fallback() -> Self {
        Self {
            versions: FALLBACK.iter().map(|v| (*v).to_owned()).collect(),
            is_complete: false,
        }
    }
}

#[derive(Debug, Deserialize)]
struct Listed {
    version: String,
    stable: bool,
}

#[derive(Debug, Serialize, Deserialize)]
struct Saved {
    schema: u64,
    versions: Vec<String>,
}

fn is_playable(version: &str) -> bool {
    GameVersion::parse(version).is_some()
}

fn bad(error: serde_json::Error) -> InstallError {
    InstallError::Metadata {
        message: error.to_string(),
    }
}

async fn ask(mojang: &Endpoints, fabric: &FabricEndpoints) -> Result<Vec<String>, InstallError> {
    let fetcher = Fetcher::new(mojang.origins.clone())?;
    let (listed, manifest) = tokio::try_join!(
        fabric.game_listing(MAX_LIST_BYTES),
        fetcher.bytes(&mojang.manifest_url, MAX_LIST_BYTES),
    )?;
    let listed: Vec<Listed> = serde_json::from_slice(&listed).map_err(bad)?;
    let manifest: VersionManifest = serde_json::from_slice(&manifest).map_err(bad)?;
    let published: HashSet<String> = manifest.versions.into_iter().map(|v| v.id).collect();
    Ok(listed
        .into_iter()
        .filter(|v| v.stable && is_playable(&v.version) && published.contains(&v.version))
        .map(|v| v.version)
        .collect())
}

/// The saved list, checked like one from the network: each version ends up in folder names.
fn saved(shared: &Path) -> Option<Vec<String>> {
    let mut bytes = Vec::new();
    std::fs::File::open(shared.join(FILE))
        .ok()?
        .take(MAX_SAVED_BYTES)
        .read_to_end(&mut bytes)
        .ok()?;
    let saved: Saved = serde_json::from_slice(&bytes).ok()?;
    let versions: Vec<String> = saved
        .versions
        .into_iter()
        .filter(|version| is_playable(version))
        .collect();
    (saved.schema == SCHEMA && !versions.is_empty()).then_some(versions)
}

fn save(shared: &Path, versions: &[String]) {
    let record = Saved {
        schema: SCHEMA,
        versions: versions.to_vec(),
    };
    // Only for the next time there is no network: failing to keep it is no reason to fail.
    if let Ok(content) = serde_json::to_vec(&record) {
        let _ = crate::atomic_file::replace(&shared.join(FILE), &content);
    }
}

/// The list from the network, or else the last one that came from it.
pub async fn load(shared: &Path, mojang: &Endpoints, fabric: &FabricEndpoints) -> GameVersions {
    let versions = match tokio::time::timeout(WAIT, ask(mojang, fabric)).await {
        Ok(Ok(versions)) if !versions.is_empty() => {
            save(shared, &versions);
            Some(versions)
        }
        _ => saved(shared),
    };
    versions.map_or_else(GameVersions::fallback, |versions| GameVersions {
        versions,
        is_complete: true,
    })
}
