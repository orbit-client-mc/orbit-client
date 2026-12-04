//! Brings a version into `shared/`: its JSON, client jar, libraries and assets. Everything is kept
//! once for every instance, and a second run downloads only what is missing.

use std::collections::HashMap;
use std::fs::{File, TryLockError};
use std::path::{Path, PathBuf};
use std::sync::Arc;
use std::sync::atomic::{AtomicI64, Ordering};
use std::time::Duration;

use serde::Serialize;
use thiserror::Error;
use tokio::task::JoinSet;

use super::fetch::{Checksum, Download, Endpoints, Fetcher, file_matches, sha1_hex, storage};
use super::meta::{Artifact, AssetIndex, AssetIndexRef, VersionManifest, VersionMeta};
use super::natives::NativeJar;
use super::rules::{self, Platform};
use crate::game::modpack::path::is_device;

const PARALLEL_DOWNLOADS: usize = 8;
const MAX_DOCUMENT_BYTES: u64 = 20 * 1024 * 1024;
/// Room left over after the download, so a nearly full disk is refused before it fills up.
pub const FREE_SPACE_MARGIN: u64 = 512 * 1024 * 1024;
const PROGRESS_EVERY: Duration = Duration::from_millis(200);
const MARKER: &str = "installed";
const LOCK_FILE: &str = ".lock";
const LOCK_RETRY: Duration = Duration::from_millis(100);

#[derive(Debug, Clone, PartialEq, Eq, Error)]
pub enum InstallError {
    #[error("could not download {url}: {message}")]
    Network { url: String, message: String },
    #[error("{file} does not match its published size or hash")]
    Integrity { file: String },
    #[error("refused to download from {url}")]
    Untrusted { url: String },
    #[error("unexpected version metadata: {message}")]
    Metadata { message: String },
    #[error("not enough disk space: {needed} bytes needed, {free} free")]
    DiskSpace { needed: u64, free: u64 },
    #[error("could not write the game files: {message}")]
    Storage { message: String },
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct InstallProgress {
    pub done_bytes: u64,
    pub total_bytes: u64,
}

/// A version that is ready to start.
#[derive(Debug, Clone)]
pub struct Installed {
    pub meta: VersionMeta,
    pub client_jar: PathBuf,
    pub libraries: Vec<PathBuf>,
    pub assets_dir: PathBuf,
    /// Jars of native libraries to take out before the game starts.
    pub natives: Vec<NativeJar>,
}

/// Everything of a version except its assets.
struct VersionFiles {
    files: Vec<Download>,
    client_jar: PathBuf,
    libraries: Vec<PathBuf>,
    natives: Vec<NativeJar>,
}

/// Released when dropped.
#[derive(Debug)]
pub struct InstallLock(#[allow(dead_code, reason = "held for its lock")] File);

#[derive(Debug, Clone)]
pub struct Installer {
    shared: PathBuf,
    endpoints: Endpoints,
    platform: Platform,
}

fn bad(message: impl Into<String>) -> InstallError {
    InstallError::Metadata {
        message: message.into(),
    }
}

/// One path component made of the characters Mojang's names use. Nothing that can climb out of a
/// folder, name a drive, reach an alternate stream or open a Windows device.
pub(crate) fn safe_name(name: &str) -> bool {
    !name.is_empty()
        && !name.starts_with('.')
        && !name.ends_with('.')
        && !is_device(name)
        && name
            .bytes()
            .all(|b| b.is_ascii_alphanumeric() || matches!(b, b'.' | b'-' | b'_' | b'+'))
}

pub(crate) fn safe_relative(path: &str) -> Result<PathBuf, InstallError> {
    if !path.split('/').all(safe_name) {
        return Err(bad(format!("unsafe path {path:?}")));
    }
    Ok(path.split('/').collect())
}

fn is_sha1(hash: &str) -> bool {
    hash.len() == 40 && hash.bytes().all(|b| b.is_ascii_hexdigit())
}

impl Installer {
    pub fn new(shared: PathBuf, endpoints: Endpoints) -> Self {
        Self {
            shared,
            endpoints,
            platform: Platform::current(),
        }
    }

    pub(crate) fn endpoints(&self) -> &Endpoints {
        &self.endpoints
    }

    fn version_dir(&self, id: &str) -> PathBuf {
        self.shared.join("versions").join(id)
    }

    /// Whether an earlier run finished. Cheap; [`Installer::install`] still checks every file.
    pub fn is_installed(&self, id: &str) -> bool {
        self.version_dir(id).join(MARKER).is_file()
    }

    pub async fn install(
        &self,
        id: &str,
        progress: &(dyn Fn(InstallProgress) + Send + Sync),
    ) -> Result<Installed, InstallError> {
        let lock = self.lock().await?;
        self.install_locked(&lock, id, Vec::new(), progress).await
    }

    /// Also puts `extra` in place. Those are code too, so they are hashed on every launch. The
    /// caller holds [`Installer::lock`] for as long as it works on what `extra` is part of.
    pub async fn install_locked(
        &self,
        _lock: &InstallLock,
        id: &str,
        extra: Vec<Download>,
        progress: &(dyn Fn(InstallProgress) + Send + Sync),
    ) -> Result<Installed, InstallError> {
        if !safe_name(id) {
            return Err(bad(format!("unsafe version id {id:?}")));
        }
        let fetcher = Fetcher::new(self.endpoints.origins.clone())?;
        let meta = self.version_meta(&fetcher, id).await?;
        let VersionFiles {
            mut files,
            client_jar,
            libraries,
            natives,
        } = self.files(&meta)?;
        files.extend(extra);
        let assets_dir = self
            .put_in_place(&fetcher, id, files, &meta.asset_index, progress)
            .await?;
        Ok(Installed {
            meta,
            client_jar,
            libraries,
            assets_dir,
            natives,
        })
    }

    /// Puts in place a version the launcher pins file by file, with no metadata of Mojang's to read:
    /// `files` and the assets `index` lists, checked as [`Self::install_locked`] checks its own.
    /// Downloads may also come from `origins`. Returns the assets folder.
    pub async fn install_pinned(
        &self,
        _lock: &InstallLock,
        id: &str,
        files: Vec<Download>,
        index: &AssetIndexRef,
        origins: &[String],
        progress: &(dyn Fn(InstallProgress) + Send + Sync),
    ) -> Result<PathBuf, InstallError> {
        if !safe_name(id) {
            return Err(bad(format!("unsafe version id {id:?}")));
        }
        let mut allowed = self.endpoints.origins.clone();
        allowed.extend(origins.iter().cloned());
        let fetcher = Fetcher::new(allowed)?;
        std::fs::create_dir_all(self.version_dir(id)).map_err(storage)?;
        self.put_in_place(&fetcher, id, files, index, progress)
            .await
    }

    /// Downloads what is missing of `files` and of the assets, then marks `id` installed.
    async fn put_in_place(
        &self,
        fetcher: &Fetcher,
        id: &str,
        files: Vec<Download>,
        index: &AssetIndexRef,
        progress: &(dyn Fn(InstallProgress) + Send + Sync),
    ) -> Result<PathBuf, InstallError> {
        let assets_dir = self.shared.join("assets");
        let index = self.asset_index(fetcher, index, &assets_dir).await?;
        let files = one_per_destination(files)?;
        let objects = self.asset_files(&index, &assets_dir)?;

        let pending = tokio::task::spawn_blocking(move || missing(files, objects))
            .await
            .map_err(|error| InstallError::Storage {
                message: error.to_string(),
            })?;
        if !pending.is_empty() {
            self.check_space(&pending)?;
            download_all(fetcher, pending, progress).await?;
        }
        std::fs::write(self.version_dir(id).join(MARKER), b"").map_err(storage)?;
        Ok(assets_dir)
    }

    /// Waits for the shared folder: two launchers writing the same temporary files could leave a
    /// corrupt one behind. Waiting is a sleep, so it can be cancelled like a download.
    pub async fn lock(&self) -> Result<InstallLock, InstallError> {
        let file = self.lock_file()?;
        loop {
            match file.try_lock() {
                Ok(()) => return Ok(InstallLock(file)),
                Err(TryLockError::WouldBlock) => tokio::time::sleep(LOCK_RETRY).await,
                Err(TryLockError::Error(error)) => return Err(storage(error)),
            }
        }
    }

    /// [`Self::lock`] without waiting: `None` while someone else holds it.
    pub fn try_lock(&self) -> Result<Option<InstallLock>, InstallError> {
        let file = self.lock_file()?;
        match file.try_lock() {
            Ok(()) => Ok(Some(InstallLock(file))),
            Err(TryLockError::WouldBlock) => Ok(None),
            Err(TryLockError::Error(error)) => Err(storage(error)),
        }
    }

    fn lock_file(&self) -> Result<File, InstallError> {
        std::fs::create_dir_all(&self.shared).map_err(storage)?;
        File::options()
            .create(true)
            .truncate(false)
            .write(true)
            .open(self.shared.join(LOCK_FILE))
            .map_err(storage)
    }

    /// The cached JSON, or the one the manifest points to, verified against the manifest's hash.
    /// With the cache, an installed version starts without a network.
    async fn version_meta(&self, fetcher: &Fetcher, id: &str) -> Result<VersionMeta, InstallError> {
        let path = self.version_dir(id).join(format!("{id}.json"));
        if let Some(meta) = std::fs::read(&path)
            .ok()
            .and_then(|bytes| serde_json::from_slice::<VersionMeta>(&bytes).ok())
            .filter(|meta| meta.id == id)
        {
            return Ok(meta);
        }
        let manifest = fetcher
            .bytes(&self.endpoints.manifest_url, MAX_DOCUMENT_BYTES)
            .await?;
        let manifest: VersionManifest =
            serde_json::from_slice(&manifest).map_err(|error| bad(error.to_string()))?;
        let entry = manifest
            .versions
            .into_iter()
            .find(|entry| entry.id == id)
            .ok_or_else(|| bad(format!("the manifest does not list {id}")))?;
        let bytes = fetcher.bytes(&entry.url, MAX_DOCUMENT_BYTES).await?;
        if !sha1_hex(&bytes).eq_ignore_ascii_case(&entry.sha1) {
            return Err(InstallError::Integrity { file: entry.url });
        }
        let meta: VersionMeta =
            serde_json::from_slice(&bytes).map_err(|error| bad(error.to_string()))?;
        if meta.id != id {
            return Err(bad("the version JSON is for another version"));
        }
        std::fs::create_dir_all(self.version_dir(id)).map_err(storage)?;
        crate::atomic_file::replace(&path, &bytes).map_err(storage)?;
        Ok(meta)
    }

    async fn asset_index(
        &self,
        fetcher: &Fetcher,
        reference: &AssetIndexRef,
        assets_dir: &Path,
    ) -> Result<AssetIndex, InstallError> {
        if !safe_name(&reference.id) {
            return Err(bad("unsafe asset index id"));
        }
        let dest = assets_dir
            .join("indexes")
            .join(format!("{}.json", reference.id));
        let checksum = Checksum::Sha1(reference.sha1.clone());
        if !file_matches(&dest, &checksum, reference.size) {
            let download = Download {
                url: reference.url.clone(),
                dest: dest.clone(),
                checksum,
                size: reference.size,
            };
            fetcher.file(&download, &|_| {}).await?;
        }
        let bytes = std::fs::read(&dest).map_err(storage)?;
        serde_json::from_slice(&bytes).map_err(|error| bad(error.to_string()))
    }

    /// The client jar, the libraries this system needs in the order the JSON lists them, and the
    /// jars of its native libraries.
    fn files(&self, meta: &VersionMeta) -> Result<VersionFiles, InstallError> {
        let client_jar = self.version_dir(&meta.id).join(format!("{}.jar", meta.id));
        let client = &meta.downloads.client;
        let mut files = vec![Download {
            url: client.url.clone(),
            dest: client_jar.clone(),
            checksum: Checksum::Sha1(client.sha1.clone()),
            size: client.size,
        }];
        let mut libraries = Vec::new();
        let mut natives: Vec<NativeJar> = Vec::new();
        for library in &meta.libraries {
            if !rules::allows(&library.rules, self.platform) {
                continue;
            }
            if let Some(classifier) = library.natives.get(self.platform.os) {
                let classifier = classifier.replace("${arch}", self.platform.bits());
                let artifact = library
                    .downloads
                    .classifiers
                    .get(&classifier)
                    .ok_or_else(|| bad(format!("{} has no {classifier}", library.name)))?;
                let download = self.library_file(&library.name, artifact)?;
                if natives.iter().all(|jar| jar.path != download.dest) {
                    natives.push(NativeJar {
                        path: download.dest.clone(),
                        exclude: library.extract.exclude.clone(),
                    });
                    files.push(download);
                }
            }
            let Some(artifact) = &library.downloads.artifact else {
                // A library that is only native libraries puts nothing on the classpath.
                if library.natives.is_empty() {
                    return Err(bad(format!("{} has no download", library.name)));
                }
                continue;
            };
            let download = self.library_file(&library.name, artifact)?;
            if libraries.contains(&download.dest) {
                continue;
            }
            libraries.push(download.dest.clone());
            files.push(download);
        }
        Ok(VersionFiles {
            files,
            client_jar,
            libraries,
            natives,
        })
    }

    fn library_file(&self, name: &str, artifact: &Artifact) -> Result<Download, InstallError> {
        let path = artifact
            .path
            .as_deref()
            .ok_or_else(|| bad(format!("{name} has no path")))?;
        Ok(Download {
            url: artifact.url.clone(),
            dest: self.shared.join("libraries").join(safe_relative(path)?),
            checksum: Checksum::Sha1(artifact.sha1.clone()),
            size: artifact.size,
        })
    }

    /// One download per distinct object: many asset names share their content.
    fn asset_files(
        &self,
        index: &AssetIndex,
        assets_dir: &Path,
    ) -> Result<Vec<Download>, InstallError> {
        let mut by_hash = HashMap::new();
        for object in index.objects.values() {
            if !is_sha1(&object.hash) {
                return Err(bad("an asset has a malformed hash"));
            }
            let hash = object.hash.to_ascii_lowercase();
            let folder = hash[..2].to_owned();
            by_hash.entry(hash.clone()).or_insert_with(|| Download {
                url: format!("{}/{folder}/{hash}", self.endpoints.assets_url),
                dest: assets_dir.join("objects").join(&folder).join(&hash),
                checksum: Checksum::Sha1(hash.clone()),
                size: object.size,
            });
        }
        Ok(by_hash.into_values().collect())
    }

    fn check_space(&self, pending: &[Download]) -> Result<(), InstallError> {
        let total: u64 = pending.iter().map(|file| file.size).sum();
        std::fs::create_dir_all(&self.shared).map_err(storage)?;
        let free = fs4::available_space(&self.shared).map_err(storage)?;
        require_space(total, free)
    }
}

/// Two downloads at once into one file would leave whichever ends last, checked by neither.
/// Windows ignores case, so the destinations do too.
fn one_per_destination(files: Vec<Download>) -> Result<Vec<Download>, InstallError> {
    let mut seen: HashMap<String, (String, u64)> = HashMap::new();
    let mut kept = Vec::with_capacity(files.len());
    for file in files {
        let dest = file
            .dest
            .to_string_lossy()
            .replace('\\', "/")
            .to_lowercase();
        let (Checksum::Sha1(hash) | Checksum::Sha512(hash)) = &file.checksum;
        let content = (hash.to_ascii_lowercase(), file.size);
        match seen.get(&dest) {
            None => {
                seen.insert(dest, content);
                kept.push(file);
            }
            Some(first) if *first == content => {}
            Some(_) => {
                return Err(bad(format!(
                    "two different files for {}",
                    file.dest.display()
                )));
            }
        }
    }
    Ok(kept)
}

/// What still has to be downloaded. Jars are code that will run, so they are hashed on every launch.
/// There are thousands of assets: each was hashed when downloaded, and afterwards only its size is
/// checked.
fn missing(jars: Vec<Download>, assets: Vec<Download>) -> Vec<Download> {
    let mut pending: Vec<Download> = jars
        .into_iter()
        .filter(|file| !file_matches(&file.dest, &file.checksum, file.size))
        .collect();
    pending.extend(
        assets.into_iter().filter(|file| {
            !std::fs::metadata(&file.dest).is_ok_and(|meta| meta.len() == file.size)
        }),
    );
    pending
}

pub(crate) fn require_space(download: u64, free: u64) -> Result<(), InstallError> {
    let needed = download.saturating_add(FREE_SPACE_MARGIN);
    if free < needed {
        return Err(InstallError::DiskSpace { needed, free });
    }
    Ok(())
}

/// Several at a time; the first failure stops the rest. Dropping this future cancels them all.
pub(crate) async fn download_all(
    fetcher: &Fetcher,
    pending: Vec<Download>,
    progress: &(dyn Fn(InstallProgress) + Send + Sync),
) -> Result<(), InstallError> {
    let total_bytes = pending.iter().map(|file| file.size).sum();
    let done = Arc::new(AtomicI64::new(0));
    let report = || {
        progress(InstallProgress {
            done_bytes: done.load(Ordering::Relaxed).max(0) as u64,
            total_bytes,
        });
    };
    let mut queue = pending.into_iter();
    let mut running = JoinSet::new();
    // The first tick is immediate, so the UI hears the total right away.
    let mut ticker = tokio::time::interval(PROGRESS_EVERY);
    loop {
        while running.len() < PARALLEL_DOWNLOADS {
            let Some(download) = queue.next() else {
                break;
            };
            let fetcher = fetcher.clone();
            let done = Arc::clone(&done);
            running.spawn(async move {
                let count = move |bytes| {
                    done.fetch_add(bytes, Ordering::Relaxed);
                };
                fetcher.file(&download, &count).await
            });
        }
        tokio::select! {
            finished = running.join_next() => {
                let Some(finished) = finished else { break };
                finished.map_err(|error| InstallError::Storage { message: error.to_string() })??;
            }
            _ = ticker.tick() => report(),
        }
    }
    report();
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;
    use std::sync::Mutex;
    use wiremock::matchers::{method, path};
    use wiremock::{Mock, MockServer, ResponseTemplate};

    const CLIENT: &[u8] = b"client jar";
    const LIBRARY: &[u8] = b"a library";
    const ASSET: &[u8] = b"an asset";

    async fn serve(server: &MockServer, at: &str, body: &[u8], times: Option<u64>) {
        let mock = Mock::given(method("GET"))
            .and(path(at))
            .respond_with(ResponseTemplate::new(200).set_body_bytes(body.to_vec()));
        match times {
            Some(times) => mock.expect(times).mount(server).await,
            None => mock.mount(server).await,
        }
    }

    /// A tiny version published the way Mojang publishes one. `library_body` is what the server
    /// really sends, so a test can make it differ from the published hash.
    async fn publish(library_path: &str, library_body: &[u8], times: Option<u64>) -> MockServer {
        let server = MockServer::start().await;
        let url = |at: &str| format!("{}{at}", server.uri());
        let asset_hash = sha1_hex(ASSET);
        let index = serde_json::to_vec(&json!({"objects": {
            "a.ogg": {"hash": asset_hash, "size": ASSET.len()},
            "same-content.ogg": {"hash": asset_hash, "size": ASSET.len()},
        }}))
        .unwrap();
        let file = |at: &str, body: &[u8]| json!({"sha1": sha1_hex(body), "size": body.len(), "url": url(at)});
        let mut artifact = file("/lib.jar", LIBRARY);
        artifact["path"] = json!(library_path);
        let mut asset_index = file("/index.json", &index);
        asset_index["id"] = json!("30");
        let version = serde_json::to_vec(&json!({
            "id": "26.1.2", "type": "release", "mainClass": "Main",
            "javaVersion": {"majorVersion": 25},
            "assetIndex": asset_index,
            "downloads": {"client": file("/client.jar", CLIENT)},
            "libraries": [
                {"name": "a:b:1", "downloads": {"artifact": artifact}},
                {"name": "a:other:1", "downloads": {"artifact": null},
                 "rules": [{"action": "allow", "os": {"name": "nowhere"}}]},
            ],
            "arguments": {"jvm": [], "game": []},
        }))
        .unwrap();
        let manifest = serde_json::to_vec(&json!({"versions": [
            {"id": "26.1.2", "url": url("/version.json"), "sha1": sha1_hex(&version)},
        ]}))
        .unwrap();
        serve(&server, "/manifest.json", &manifest, times).await;
        serve(&server, "/version.json", &version, times).await;
        serve(&server, "/index.json", &index, times).await;
        serve(&server, "/client.jar", CLIENT, times).await;
        serve(&server, "/lib.jar", library_body, times).await;
        let object = format!("/objects/{}/{asset_hash}", &asset_hash[..2]);
        serve(&server, &object, ASSET, times).await;
        server
    }

    fn installer(shared: &Path, server: &MockServer) -> Installer {
        Installer::new(
            shared.to_owned(),
            Endpoints {
                manifest_url: format!("{}/manifest.json", server.uri()),
                assets_url: format!("{}/objects", server.uri()),
                origins: vec![server.uri()],
            },
        )
    }

    #[tokio::test]
    async fn installs_into_the_shared_folder_and_reports_progress() {
        let server = publish("a/b/1/b-1.jar", LIBRARY, Some(1)).await;
        let shared = tempfile::tempdir().unwrap();
        let installer = installer(shared.path(), &server);
        let seen = Mutex::new(Vec::new());
        assert!(!installer.is_installed("26.1.2"));

        let installed = installer
            .install("26.1.2", &|p| seen.lock().unwrap().push(p))
            .await
            .unwrap();

        assert_eq!(std::fs::read(&installed.client_jar).unwrap(), CLIENT);
        assert_eq!(installed.libraries.len(), 1);
        assert_eq!(std::fs::read(&installed.libraries[0]).unwrap(), LIBRARY);
        let hash = sha1_hex(ASSET);
        let object = installed
            .assets_dir
            .join("objects")
            .join(&hash[..2])
            .join(&hash);
        assert_eq!(std::fs::read(object).unwrap(), ASSET);
        let total = (CLIENT.len() + LIBRARY.len() + ASSET.len()) as u64;
        assert_eq!(
            seen.lock().unwrap().last(),
            Some(&InstallProgress {
                done_bytes: total,
                total_bytes: total
            })
        );
        assert!(installer.is_installed("26.1.2"));
    }

    #[tokio::test]
    async fn a_second_install_asks_the_network_for_nothing() {
        // Every route expects exactly one request; the server checks that when dropped.
        let server = publish("a/b/1/b-1.jar", LIBRARY, Some(1)).await;
        let shared = tempfile::tempdir().unwrap();
        let installer = installer(shared.path(), &server);
        installer.install("26.1.2", &|_| {}).await.unwrap();

        installer.install("26.1.2", &|_| {}).await.unwrap();
    }

    #[tokio::test]
    async fn a_jar_changed_on_disk_is_downloaded_again() {
        let server = publish("a/b/1/b-1.jar", LIBRARY, None).await;
        let shared = tempfile::tempdir().unwrap();
        let installer = installer(shared.path(), &server);
        let first = installer.install("26.1.2", &|_| {}).await.unwrap();
        // Same length, so only the hash can tell.
        std::fs::write(&first.libraries[0], b"tampered!").unwrap();

        installer.install("26.1.2", &|_| {}).await.unwrap();

        assert_eq!(std::fs::read(&first.libraries[0]).unwrap(), LIBRARY);
    }

    #[tokio::test]
    async fn content_that_does_not_match_its_hash_is_never_kept() {
        let server = publish("a/b/1/b-1.jar", b"b library", None).await;
        let shared = tempfile::tempdir().unwrap();
        let installer = installer(shared.path(), &server);

        let error = installer.install("26.1.2", &|_| {}).await.unwrap_err();

        assert!(matches!(error, InstallError::Integrity { .. }), "{error:?}");
        let folder = shared.path().join("libraries/a/b/1");
        assert!(!folder.join("b-1.jar").exists());
        assert!(!folder.join("b-1.jar.part").exists());
        assert!(!installer.is_installed("26.1.2"));
    }

    #[tokio::test]
    async fn a_library_path_that_leaves_the_folder_is_refused() {
        for bad_path in [
            "../../evil.jar",
            "a/../../evil.jar",
            "C:/evil.jar",
            "/evil.jar",
            "a\\..\\evil.jar",
            "a/b.jar:stream",
        ] {
            let server = publish(bad_path, LIBRARY, None).await;
            let shared = tempfile::tempdir().unwrap();

            let error = installer(shared.path(), &server)
                .install("26.1.2", &|_| {})
                .await
                .unwrap_err();

            assert!(
                matches!(error, InstallError::Metadata { .. }),
                "{bad_path}: {error:?}"
            );
        }
    }

    #[tokio::test]
    async fn two_different_files_for_one_destination_are_refused() {
        let server = publish("a/b/1/b-1.jar", LIBRARY, None).await;
        let shared = tempfile::tempdir().unwrap();
        let installer = installer(shared.path(), &server);
        let extra = |path: &str, body: &[u8]| Download {
            url: format!("{}/lib.jar", server.uri()),
            dest: shared.path().join("libraries").join(path),
            checksum: Checksum::Sha1(sha1_hex(body)),
            size: body.len() as u64,
        };
        let lock = installer.lock().await.unwrap();

        // NTFS sees one file under both names.
        let other = extra("a/b/1/B-1.jar", b"b library");
        let error = installer
            .install_locked(&lock, "26.1.2", vec![other], &|_| {})
            .await
            .unwrap_err();
        assert!(matches!(error, InstallError::Metadata { .. }), "{error:?}");
        assert!(!shared.path().join("libraries/a/b/1/b-1.jar").exists());

        // The same file listed twice is fetched once.
        let same = extra("a/b/1/b-1.jar", LIBRARY);
        installer
            .install_locked(&lock, "26.1.2", vec![same], &|_| {})
            .await
            .unwrap();
    }

    #[tokio::test]
    async fn nothing_is_asked_of_a_server_that_is_not_on_the_list() {
        let server = publish("a/b/1/b-1.jar", LIBRARY, Some(0)).await;
        let shared = tempfile::tempdir().unwrap();
        let mut installer = installer(shared.path(), &server);
        installer.endpoints.origins = Endpoints::mojang().origins;

        let error = installer.install("26.1.2", &|_| {}).await.unwrap_err();

        assert!(matches!(error, InstallError::Untrusted { .. }), "{error:?}");
    }

    #[tokio::test]
    async fn waits_while_another_launcher_is_installing() {
        let server = publish("a/b/1/b-1.jar", LIBRARY, None).await;
        let shared = tempfile::tempdir().unwrap();
        let installer = installer(shared.path(), &server);
        let other = std::fs::File::create(shared.path().join(LOCK_FILE)).unwrap();
        other.try_lock().unwrap();
        let install = tokio::spawn(async move { installer.install("26.1.2", &|_| {}).await });

        tokio::time::sleep(Duration::from_millis(300)).await;
        assert!(server.received_requests().await.unwrap().is_empty());
        drop(other);

        tokio::time::timeout(Duration::from_secs(10), install)
            .await
            .expect("it never took the free lock")
            .unwrap()
            .unwrap();
    }

    #[test]
    fn a_download_must_leave_free_space() {
        assert!(require_space(100, FREE_SPACE_MARGIN + 100).is_ok());
        assert_eq!(
            require_space(100, FREE_SPACE_MARGIN),
            Err(InstallError::DiskSpace {
                needed: FREE_SPACE_MARGIN + 100,
                free: FREE_SPACE_MARGIN
            })
        );
    }
}
