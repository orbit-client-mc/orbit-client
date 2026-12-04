//! Downloads that are only kept once proven right: HTTPS from a fixed list of origins, redirects
//! only to another of them, size and hash checked while writing to a temporary file that is then
//! renamed.

use std::io::{self, Read};
use std::path::{Path, PathBuf};
use std::time::Duration;

use reqwest::{Client, Url, redirect};
use sha1::{Digest, Sha1};
use sha2::Sha512;
use tokio::io::AsyncWriteExt;

use super::install::InstallError;

pub const MANIFEST_URL: &str = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
pub const ASSETS_URL: &str = "https://resources.download.minecraft.net";
/// Fabric's Maven and Modrinth's file server are only asked for the files pinned in the launcher.
const ORIGINS: &[&str] = &[
    "https://maven.fabricmc.net",
    "https://cdn.modrinth.com",
    "https://piston-meta.mojang.com",
    "https://piston-data.mojang.com",
    "https://libraries.minecraft.net",
    ASSETS_URL,
];
/// GitHub's release downloads take two: the address, then a signed one on its file server.
const MAX_REDIRECTS: usize = 3;
/// Generic on purpose: it must say nothing about the player.
const USER_AGENT: &str = concat!("orbit-launcher/", env!("CARGO_PKG_VERSION"));
const CONNECT_TIMEOUT: Duration = Duration::from_secs(15);
const STALL_TIMEOUT: Duration = Duration::from_secs(30);
const HASH_BUFFER: usize = 64 * 1024;
const ATTEMPTS: u32 = 3;
const RETRY_PAUSE: Duration = Duration::from_millis(500);

/// Where the files come from. Tests point it at a local server.
#[derive(Debug, Clone)]
pub struct Endpoints {
    pub manifest_url: String,
    pub assets_url: String,
    /// `scheme://host[:port]` of every server a download may come from.
    pub origins: Vec<String>,
}

impl Endpoints {
    pub fn mojang() -> Self {
        Self {
            manifest_url: MANIFEST_URL.to_owned(),
            assets_url: ASSETS_URL.to_owned(),
            // Orbit's own jar comes from the repository's releases.
            origins: ORIGINS
                .iter()
                .chain(crate::game::release::ORIGINS)
                .map(|o| (*o).to_owned())
                .collect(),
        }
    }
}

/// The published hash of a file: Mojang and Fabric give SHA-1, Modrinth SHA-512.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Checksum {
    Sha1(String),
    Sha512(String),
}

impl Checksum {
    fn hasher(&self) -> Hasher {
        match self {
            Self::Sha1(_) => Hasher::Sha1(Sha1::new()),
            Self::Sha512(_) => Hasher::Sha512(Sha512::new()),
        }
    }

    fn is(&self, found: &str) -> bool {
        let (Self::Sha1(expected) | Self::Sha512(expected)) = self;
        found.eq_ignore_ascii_case(expected)
    }
}

enum Hasher {
    Sha1(Sha1),
    Sha512(Sha512),
}

impl Hasher {
    fn update(&mut self, bytes: &[u8]) {
        match self {
            Self::Sha1(hasher) => hasher.update(bytes),
            Self::Sha512(hasher) => hasher.update(bytes),
        }
    }

    fn finish(self) -> String {
        match self {
            Self::Sha1(hasher) => hex(&hasher.finalize()),
            Self::Sha512(hasher) => hex(&hasher.finalize()),
        }
    }
}

/// One file to have on disk.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Download {
    pub url: String,
    pub dest: PathBuf,
    pub checksum: Checksum,
    pub size: u64,
}

#[derive(Debug, Clone)]
pub struct Fetcher {
    client: Client,
    origins: Vec<String>,
}

pub fn sha1_hex(bytes: &[u8]) -> String {
    hex(&Sha1::digest(bytes))
}

pub fn sha512_hex(bytes: &[u8]) -> String {
    hex(&Sha512::digest(bytes))
}

fn hex(bytes: &[u8]) -> String {
    bytes.iter().map(|byte| format!("{byte:02x}")).collect()
}

/// Whether the file on disk has exactly this content. Blocking.
/// Whether every file is there at its size. Cheap: nothing is hashed, so it only says what a launch
/// would find, never that the content is right.
pub fn all_have_their_size(downloads: &[Download]) -> bool {
    downloads
        .iter()
        .all(|file| std::fs::metadata(&file.dest).is_ok_and(|meta| meta.len() == file.size))
}

pub fn file_matches(path: &Path, checksum: &Checksum, size: u64) -> bool {
    std::fs::metadata(path).is_ok_and(|meta| meta.is_file() && meta.len() == size)
        && has_checksum(path, checksum)
}

/// The same without knowing the size. Blocking.
pub fn has_checksum(path: &Path, checksum: &Checksum) -> bool {
    let Ok(mut file) = std::fs::File::open(path) else {
        return false;
    };
    let mut hasher = checksum.hasher();
    let mut buffer = vec![0; HASH_BUFFER];
    loop {
        match file.read(&mut buffer) {
            Ok(0) => return checksum.is(&hasher.finish()),
            Ok(read) => hasher.update(&buffer[..read]),
            Err(error) if error.kind() == io::ErrorKind::Interrupted => {}
            Err(_) => return false,
        }
    }
}

pub fn storage(error: io::Error) -> InstallError {
    InstallError::Storage {
        message: error.to_string(),
    }
}

fn network(url: &str, error: &reqwest::Error) -> InstallError {
    InstallError::Network {
        url: url.to_owned(),
        message: error.to_string(),
    }
}

fn part_of(dest: &Path) -> PathBuf {
    let mut name = dest.as_os_str().to_owned();
    name.push(".part");
    PathBuf::from(name)
}

fn succeeded(url: &str, response: reqwest::Response) -> Result<reqwest::Response, InstallError> {
    if response.status().is_success() {
        return Ok(response);
    }
    Err(InstallError::Network {
        url: url.to_owned(),
        message: format!("HTTP {}", response.status().as_u16()),
    })
}

async fn read(
    url: &str,
    mut response: reqwest::Response,
    limit: u64,
) -> Result<Vec<u8>, InstallError> {
    let mut body = Vec::new();
    while let Some(chunk) = response.chunk().await.map_err(|e| network(url, &e))? {
        if body.len() as u64 + chunk.len() as u64 > limit {
            return Err(InstallError::Integrity {
                file: url.to_owned(),
            });
        }
        body.extend_from_slice(&chunk);
    }
    Ok(body)
}

impl Fetcher {
    pub fn new(origins: Vec<String>) -> Result<Self, InstallError> {
        let allowed = origins.clone();
        let policy = redirect::Policy::custom(move |attempt| {
            let origin = attempt.url().origin().ascii_serialization();
            // `previous` holds the first address too.
            if attempt.previous().len() > MAX_REDIRECTS {
                attempt.error("too many redirects")
            } else if allowed.contains(&origin) {
                attempt.follow()
            } else {
                attempt.error(format!("a redirect to {origin}, which is not trusted"))
            }
        });
        let client = Client::builder()
            .user_agent(USER_AGENT)
            .redirect(policy)
            .connect_timeout(CONNECT_TIMEOUT)
            .read_timeout(STALL_TIMEOUT)
            .build()
            .map_err(|error| network("", &error))?;
        Ok(Self { client, origins })
    }

    fn trusted(&self, url: &str) -> Result<Url, InstallError> {
        let untrusted = || InstallError::Untrusted {
            url: url.to_owned(),
        };
        let parsed = Url::parse(url).map_err(|_| untrusted())?;
        let origin = parsed.origin().ascii_serialization();
        if !self.origins.contains(&origin) {
            return Err(untrusted());
        }
        Ok(parsed)
    }

    async fn send(&self, url: &str) -> Result<reqwest::Response, InstallError> {
        self.client
            .get(self.trusted(url)?)
            .send()
            .await
            .map_err(|error| {
                // Refused by the redirect policy: no attempt would go anywhere else.
                if error.is_redirect() {
                    InstallError::Untrusted {
                        url: url.to_owned(),
                    }
                } else {
                    network(url, &error)
                }
            })
    }

    async fn get(&self, url: &str) -> Result<reqwest::Response, InstallError> {
        succeeded(url, self.send(url).await?)
    }

    /// A whole document in memory, refused past `limit` bytes.
    pub async fn bytes(&self, url: &str, limit: u64) -> Result<Vec<u8>, InstallError> {
        read(url, self.get(url).await?, limit).await
    }

    /// Like [`Fetcher::bytes`], but `None` when the server says there is no such document.
    pub async fn bytes_if_published(
        &self,
        url: &str,
        limit: u64,
    ) -> Result<Option<Vec<u8>>, InstallError> {
        let response = self.send(url).await?;
        if response.status() == reqwest::StatusCode::NOT_FOUND {
            return Ok(None);
        }
        read(url, succeeded(url, response)?, limit).await.map(Some)
    }

    /// Puts the file in place, trying again after a network or integrity failure. `received` is told
    /// about each accepted chunk, and takes it back (negative) when an attempt is thrown away.
    pub async fn file(
        &self,
        download: &Download,
        received: &(dyn Fn(i64) + Send + Sync),
    ) -> Result<(), InstallError> {
        let mut attempt = 1;
        loop {
            let mut counted = 0;
            let result = self.attempt(download, &mut counted, received).await;
            let Err(error) = result else {
                return Ok(());
            };
            received(-(counted as i64));
            // Best effort: a leftover temporary file is overwritten by the next attempt.
            let _ = tokio::fs::remove_file(part_of(&download.dest)).await;
            let is_final = matches!(
                error,
                InstallError::Untrusted { .. } | InstallError::Storage { .. }
            );
            if is_final || attempt == ATTEMPTS {
                return Err(error);
            }
            tokio::time::sleep(RETRY_PAUSE * attempt).await;
            attempt += 1;
        }
    }

    async fn attempt(
        &self,
        download: &Download,
        counted: &mut u64,
        received: &(dyn Fn(i64) + Send + Sync),
    ) -> Result<(), InstallError> {
        let wrong = || InstallError::Integrity {
            file: download.url.clone(),
        };
        let mut response = self.get(&download.url).await?;
        if let Some(parent) = download.dest.parent() {
            tokio::fs::create_dir_all(parent).await.map_err(storage)?;
        }
        let part = part_of(&download.dest);
        let mut file = tokio::fs::File::create(&part).await.map_err(storage)?;
        let mut hasher = download.checksum.hasher();
        while let Some(chunk) = response
            .chunk()
            .await
            .map_err(|e| network(&download.url, &e))?
        {
            if *counted + chunk.len() as u64 > download.size {
                return Err(wrong());
            }
            hasher.update(&chunk);
            file.write_all(&chunk).await.map_err(storage)?;
            *counted += chunk.len() as u64;
            received(chunk.len() as i64);
        }
        file.flush().await.map_err(storage)?;
        // On disk before it gets its final name: assets are only checked by size afterwards.
        file.sync_all().await.map_err(storage)?;
        drop(file);
        if *counted != download.size || !download.checksum.is(&hasher.finish()) {
            return Err(wrong());
        }
        tokio::fs::rename(&part, &download.dest)
            .await
            .map_err(storage)
    }
}
