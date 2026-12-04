//! The part of Modrinth's API the launcher uses. Every answer is untrusted: ids, file names, hashes,
//! sizes and addresses are checked here, before anything acts on them. Requests carry the
//! launcher's generic User-Agent and nothing about the player.

use reqwest::Url;
use serde::de::DeserializeOwned;
use serde::{Deserialize, Serialize};

use crate::game::modpack::path::is_file_name;
use crate::game::modpack::record::ICON_ORIGIN;
use crate::game::mojang::fetch::Fetcher;
use crate::game::mojang::install::InstallError;
use crate::game::version::GameVersion;

const LOADER: &str = "fabric";
const MAX_ANSWER_BYTES: u64 = 4 * 1024 * 1024;
/// A project's whole version list names every file of every version: some modpacks pass 6 MiB.
const MAX_VERSIONS_BYTES: u64 = 32 * 1024 * 1024;
/// Far above any mod; keeps an absurd answer from filling the disk.
const MOD_FILE: FileKind = FileKind {
    extension: ".jar",
    max_bytes: 512 * 1024 * 1024,
};
/// A `.mrpack` holds an index and the pack's own files; the mods are downloaded apart.
const PACK_FILE: FileKind = FileKind {
    extension: ".mrpack",
    max_bytes: 256 * 1024 * 1024,
};
pub const PAGE_SIZE: u32 = 20;
const MAX_QUERY_CHARS: usize = 100;
const MAX_OFFSET: u32 = 10_000;
const MAX_ID_CHARS: usize = 64;
/// Longer than Modrinth lets an author write; bounds what the window has to lay out.
const MAX_BODY_CHARS: usize = 100_000;

/// What the file of a version has to be.
#[derive(Debug, Clone, Copy)]
struct FileKind {
    extension: &'static str,
    max_bytes: u64,
}

/// What is shown of a modpack besides its versions.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PackProject {
    pub title: String,
    /// Only when the window's content policy lets it be shown.
    pub icon_url: Option<String>,
}

/// Where the API and its files are. Tests point both at a local server.
#[derive(Debug, Clone)]
pub struct ModrinthEndpoints {
    /// With the version segment, without a trailing slash.
    pub api_url: String,
    /// `scheme://host[:port]` that files and icons must come from.
    pub files_origin: String,
}

impl ModrinthEndpoints {
    pub fn production() -> Self {
        Self {
            api_url: "https://api.modrinth.com/v2".to_owned(),
            files_origin: "https://cdn.modrinth.com".to_owned(),
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct ModHit {
    pub project_id: String,
    pub slug: String,
    pub title: String,
    pub author: String,
    /// Plain text, whatever it contains.
    pub description: String,
    pub downloads: u64,
    /// Only when it is on Modrinth's file server.
    pub icon_url: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct SearchPage {
    pub hits: Vec<ModHit>,
    pub total: u64,
    pub offset: u32,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
#[serde(rename_all = "lowercase")]
pub enum ProjectKind {
    Mod,
    Modpack,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct GalleryImage {
    /// A small copy; like `full_url`, only on Modrinth's file server.
    pub url: String,
    pub full_url: String,
    pub title: Option<String>,
    pub description: Option<String>,
}

/// A project's page. The texts are the author's: `body` is Markdown and HTML that the window has to
/// filter before showing it, and everything else is plain text.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct ProjectPage {
    pub project_id: String,
    pub kind: ProjectKind,
    pub title: String,
    pub description: String,
    pub body: String,
    /// Only when it is on Modrinth's file server.
    pub icon_url: Option<String>,
    pub downloads: u64,
    pub followers: u64,
    pub categories: Vec<String>,
    pub license: Option<String>,
    /// ISO 8601, as Modrinth writes it.
    pub published: String,
    pub updated: String,
    pub gallery: Vec<GalleryImage>,
}

/// One version as the list to choose from shows it. Its file is checked when it is installed.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct VersionSummary {
    pub id: String,
    pub number: String,
    pub name: String,
    pub channel: Channel,
    /// Only the ones that were asked for.
    pub minecraft: Vec<String>,
    pub published: String,
    pub downloads: u64,
}

#[derive(Debug, Deserialize)]
struct RawPage {
    id: String,
    project_type: String,
    title: String,
    #[serde(default)]
    description: String,
    #[serde(default)]
    body: String,
    icon_url: Option<String>,
    #[serde(default)]
    downloads: u64,
    #[serde(default)]
    followers: u64,
    #[serde(default)]
    categories: Vec<String>,
    license: Option<RawLicense>,
    #[serde(default)]
    published: String,
    #[serde(default)]
    updated: String,
    #[serde(default)]
    gallery: Vec<RawImage>,
}

#[derive(Debug, Deserialize)]
struct RawLicense {
    #[serde(default)]
    id: String,
    #[serde(default)]
    name: String,
}

#[derive(Debug, Deserialize)]
struct RawImage {
    url: String,
    raw_url: Option<String>,
    title: Option<String>,
    description: Option<String>,
    #[serde(default)]
    ordering: i64,
}

#[derive(Debug, Deserialize)]
struct RawListed {
    id: String,
    project_id: String,
    #[serde(default)]
    name: String,
    #[serde(default)]
    version_number: String,
    version_type: Channel,
    game_versions: Vec<String>,
    loaders: Vec<String>,
    #[serde(default)]
    date_published: String,
    #[serde(default)]
    downloads: u64,
}

/// The licence's name, or else its id without the prefix SPDX puts on ids of one's own making.
fn license_name(license: RawLicense) -> Option<String> {
    let id = license
        .id
        .strip_prefix("LicenseRef-")
        .unwrap_or(&license.id);
    [license.name.as_str(), id]
        .into_iter()
        .find(|text| !text.trim().is_empty())
        .map(str::to_owned)
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum Channel {
    Release,
    Beta,
    Alpha,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum DependencyKind {
    Required,
    Optional,
    Incompatible,
    Embedded,
}

#[derive(Debug, Clone, Deserialize)]
pub struct Dependency {
    #[serde(rename = "dependency_type")]
    pub kind: DependencyKind,
    pub project_id: Option<String>,
    pub version_id: Option<String>,
}

/// A version whose file has passed every check.
#[derive(Debug, Clone)]
pub struct ModVersion {
    pub id: String,
    /// The author's own version number; may be empty.
    pub number: String,
    pub project_id: String,
    pub channel: Channel,
    pub dependencies: Vec<Dependency>,
    pub file: String,
    pub url: String,
    pub sha512: String,
    pub size: u64,
    /// The file also serves a loader other than Fabric, so its requirements may be for that one.
    pub serves_other_loaders: bool,
}

#[derive(Debug, Deserialize)]
struct RawVersion {
    id: String,
    project_id: String,
    #[serde(default)]
    version_number: String,
    version_type: Channel,
    game_versions: Vec<String>,
    loaders: Vec<String>,
    #[serde(default)]
    dependencies: Vec<Dependency>,
    files: Vec<RawFile>,
}

#[derive(Debug, Deserialize)]
struct RawFile {
    #[serde(default)]
    primary: bool,
    filename: String,
    url: String,
    size: u64,
    hashes: RawHashes,
}

#[derive(Debug, Deserialize)]
struct RawHashes {
    sha512: String,
}

#[derive(Debug, Deserialize)]
struct RawSearch {
    hits: Vec<RawHit>,
    total_hits: u64,
}

#[derive(Debug, Deserialize)]
struct RawHit {
    project_id: String,
    slug: String,
    title: String,
    author: String,
    description: String,
    downloads: u64,
    icon_url: Option<String>,
}

#[derive(Debug, Deserialize)]
struct RawProject {
    title: String,
    #[serde(default)]
    loaders: Vec<String>,
    icon_url: Option<String>,
}

fn bad(message: impl Into<String>) -> InstallError {
    InstallError::Metadata {
        message: message.into(),
    }
}

/// Modrinth's ids are short and alphanumeric; anything else must not reach an address.
pub fn is_id(id: &str) -> bool {
    !id.is_empty() && id.len() <= MAX_ID_CHARS && id.bytes().all(|b| b.is_ascii_alphanumeric())
}

#[derive(Debug, Clone)]
pub struct Modrinth {
    endpoints: ModrinthEndpoints,
}

impl Modrinth {
    pub fn new(endpoints: ModrinthEndpoints) -> Self {
        Self { endpoints }
    }

    pub fn files_origin(&self) -> &str {
        &self.endpoints.files_origin
    }

    /// For downloading the files: only from the file server.
    pub fn file_fetcher(&self) -> Result<Fetcher, InstallError> {
        Fetcher::new(vec![self.endpoints.files_origin.clone()])
    }

    fn on_file_server(&self, url: &str) -> bool {
        Url::parse(url).is_ok_and(|parsed| {
            parsed.origin().ascii_serialization() == self.endpoints.files_origin
        })
    }

    async fn get<T: DeserializeOwned>(
        &self,
        segments: &[&str],
        query: &[(&str, &str)],
    ) -> Result<T, InstallError> {
        self.get_up_to(MAX_ANSWER_BYTES, segments, query).await
    }

    async fn get_up_to<T: DeserializeOwned>(
        &self,
        limit: u64,
        segments: &[&str],
        query: &[(&str, &str)],
    ) -> Result<T, InstallError> {
        let mut url = Url::parse(&self.endpoints.api_url).map_err(|e| bad(e.to_string()))?;
        url.path_segments_mut()
            .map_err(|()| bad("the API address cannot take a path"))?
            .extend(segments);
        if !query.is_empty() {
            url.query_pairs_mut().extend_pairs(query);
        }
        let origin = url.origin().ascii_serialization();
        let body = Fetcher::new(vec![origin])?
            .bytes(url.as_str(), limit)
            .await?;
        serde_json::from_slice(&body).map_err(|error| bad(error.to_string()))
    }

    /// Fabric mods for `minecraft` that run on a client. An empty query lists the most downloaded.
    pub async fn search(
        &self,
        minecraft: &str,
        query: &str,
        offset: u32,
    ) -> Result<SearchPage, InstallError> {
        self.search_kind("mod", minecraft, query, offset).await
    }

    /// The same for modpacks.
    pub async fn search_packs(
        &self,
        minecraft: &str,
        query: &str,
        offset: u32,
    ) -> Result<SearchPage, InstallError> {
        self.search_kind("modpack", minecraft, query, offset).await
    }

    async fn search_kind(
        &self,
        kind: &str,
        minecraft: &str,
        query: &str,
        offset: u32,
    ) -> Result<SearchPage, InstallError> {
        let query: String = query.trim().chars().take(MAX_QUERY_CHARS).collect();
        let facets = serde_json::json!([
            [format!("project_type:{kind}")],
            [format!("categories:{LOADER}")],
            [format!("versions:{minecraft}")],
            ["client_side:required", "client_side:optional"],
        ])
        .to_string();
        let offset = offset.min(MAX_OFFSET);
        let index = if query.is_empty() {
            "downloads"
        } else {
            "relevance"
        };
        let raw: RawSearch = self
            .get(
                &["search"],
                &[
                    ("query", &query),
                    ("facets", &facets),
                    ("index", index),
                    ("offset", &offset.to_string()),
                    ("limit", &PAGE_SIZE.to_string()),
                ],
            )
            .await?;
        let hits = raw
            .hits
            .into_iter()
            .filter(|hit| is_id(&hit.project_id))
            .map(|hit| ModHit {
                icon_url: hit.icon_url.filter(|url| self.on_file_server(url)),
                project_id: hit.project_id,
                slug: hit.slug,
                title: hit.title,
                author: hit.author,
                description: hit.description,
                downloads: hit.downloads,
            })
            .collect();
        Ok(SearchPage {
            hits,
            total: raw.total_hits,
            offset,
        })
    }

    /// The version of `project` to install: its newest release for `minecraft`, or without one the
    /// newest of any kind. `None` when it has nothing for Fabric on that version.
    pub async fn best_version(
        &self,
        project: &str,
        minecraft: &str,
    ) -> Result<Option<ModVersion>, InstallError> {
        self.newest(project, minecraft, MOD_FILE).await
    }

    /// The same for a modpack, whose file is a `.mrpack`.
    pub async fn best_pack_version(
        &self,
        project: &str,
        minecraft: &str,
    ) -> Result<Option<ModVersion>, InstallError> {
        self.newest(project, minecraft, PACK_FILE).await
    }

    pub async fn pack_project(&self, project: &str) -> Result<PackProject, InstallError> {
        if !is_id(project) {
            return Err(bad("malformed project id"));
        }
        let raw: RawProject = self.get(&["project", project], &[]).await?;
        Ok(PackProject {
            title: raw.title,
            icon_url: raw.icon_url.filter(|url| url.starts_with(ICON_ORIGIN)),
        })
    }

    /// The page of a mod or a modpack.
    pub async fn page(&self, project: &str) -> Result<ProjectPage, InstallError> {
        if !is_id(project) {
            return Err(bad("malformed project id"));
        }
        let raw: RawPage = self.get(&["project", project], &[]).await?;
        if raw.id != project {
            return Err(bad("the page of another project"));
        }
        let kind = match raw.project_type.as_str() {
            "mod" => ProjectKind::Mod,
            "modpack" => ProjectKind::Modpack,
            other => return Err(bad(format!("a project of type {other:?}"))),
        };
        let mut images = raw.gallery;
        images.sort_by_key(|image| image.ordering);
        let gallery = images
            .into_iter()
            .filter(|image| self.on_file_server(&image.url))
            .map(|image| GalleryImage {
                full_url: image
                    .raw_url
                    .filter(|url| self.on_file_server(url))
                    .unwrap_or_else(|| image.url.clone()),
                url: image.url,
                title: image.title,
                description: image.description,
            })
            .collect();
        Ok(ProjectPage {
            project_id: raw.id,
            kind,
            title: raw.title,
            description: raw.description,
            body: raw.body.chars().take(MAX_BODY_CHARS).collect(),
            icon_url: raw.icon_url.filter(|url| self.on_file_server(url)),
            downloads: raw.downloads,
            followers: raw.followers,
            categories: raw.categories,
            license: raw.license.and_then(license_name),
            published: raw.published,
            updated: raw.updated,
            gallery,
        })
    }

    /// The Fabric versions of `project` for any Minecraft the launcher can play, newest first.
    pub async fn versions(&self, project: &str) -> Result<Vec<VersionSummary>, InstallError> {
        if !is_id(project) {
            return Err(bad("malformed project id"));
        }
        let raw: Vec<RawListed> = self
            .get_up_to(
                MAX_VERSIONS_BYTES,
                &["project", project, "version"],
                &[
                    ("loaders", &serde_json::json!([LOADER]).to_string()),
                    ("include_changelog", "false"),
                ],
            )
            .await?;
        Ok(raw
            .into_iter()
            .filter(|v| is_id(&v.id) && v.project_id == project)
            .filter(|v| v.loaders.iter().any(|l| l == LOADER))
            .filter_map(|v| {
                let played: Vec<String> = v
                    .game_versions
                    .into_iter()
                    .filter(|version| GameVersion::parse(version).is_some())
                    .collect();
                (!played.is_empty()).then_some(VersionSummary {
                    id: v.id,
                    number: v.version_number,
                    name: v.name,
                    channel: v.version_type,
                    minecraft: played,
                    published: v.date_published,
                    downloads: v.downloads,
                })
            })
            .collect())
    }

    async fn newest(
        &self,
        project: &str,
        minecraft: &str,
        kind: FileKind,
    ) -> Result<Option<ModVersion>, InstallError> {
        if !is_id(project) {
            return Err(bad("malformed project id"));
        }
        // The API answers newest first.
        let mut found: Vec<RawVersion> = self
            .get(
                &["project", project, "version"],
                &[
                    ("loaders", &serde_json::json!([LOADER]).to_string()),
                    ("game_versions", &serde_json::json!([minecraft]).to_string()),
                    ("include_changelog", "false"),
                ],
            )
            .await?;
        if found.is_empty() {
            return Ok(None);
        }
        let release = found
            .iter()
            .position(|v| v.version_type == Channel::Release)
            .unwrap_or(0);
        let version = self.check(found.swap_remove(release), minecraft, kind)?;
        if version.project_id != project {
            return Err(bad("a version of another project"));
        }
        Ok(Some(version))
    }

    /// One version by id, which must still be for Fabric on `minecraft`.
    pub async fn version(&self, id: &str, minecraft: &str) -> Result<ModVersion, InstallError> {
        self.by_id(id, minecraft, MOD_FILE).await
    }

    /// The same for the version of a modpack the player chose, which must be of `project`.
    pub async fn pack_version(
        &self,
        project: &str,
        id: &str,
        minecraft: &str,
    ) -> Result<ModVersion, InstallError> {
        let version = self.by_id(id, minecraft, PACK_FILE).await?;
        if version.project_id != project {
            return Err(bad("a version of another project"));
        }
        Ok(version)
    }

    async fn by_id(
        &self,
        id: &str,
        minecraft: &str,
        kind: FileKind,
    ) -> Result<ModVersion, InstallError> {
        if !is_id(id) {
            return Err(bad("malformed version id"));
        }
        let raw: RawVersion = self.get(&["version", id], &[]).await?;
        if raw.id != id {
            return Err(bad("another version than the one asked for"));
        }
        self.check(raw, minecraft, kind)
    }

    /// The name people know a project by, for messages.
    pub async fn title(&self, project: &str) -> Option<String> {
        self.project(project).await.map(|project| project.title)
    }

    /// Whether `project` is known to publish for other loaders and never for Fabric. `false` when
    /// it cannot be told.
    pub async fn never_supports_fabric(&self, project: &str) -> bool {
        self.project(project).await.is_some_and(|project| {
            !project.loaders.is_empty() && !project.loaders.iter().any(|l| l == LOADER)
        })
    }

    async fn project(&self, project: &str) -> Option<RawProject> {
        if !is_id(project) {
            return None;
        }
        self.get(&["project", project], &[]).await.ok()
    }

    fn check(
        &self,
        raw: RawVersion,
        minecraft: &str,
        kind: FileKind,
    ) -> Result<ModVersion, InstallError> {
        if !is_id(&raw.id) || !is_id(&raw.project_id) {
            return Err(bad("malformed id"));
        }
        if !raw.game_versions.iter().any(|v| v == minecraft)
            || !raw.loaders.iter().any(|l| l == LOADER)
        {
            return Err(bad(format!(
                "version {} is not for Fabric {minecraft}",
                raw.id
            )));
        }
        let position = raw.files.iter().position(|file| file.primary).unwrap_or(0);
        let file = raw
            .files
            .into_iter()
            .nth(position)
            .ok_or_else(|| bad("a version without files"))?;
        let is_right_kind = file.filename.to_ascii_lowercase().ends_with(kind.extension);
        if !is_file_name(&file.filename) || !is_right_kind {
            return Err(bad(format!("unusable file name {:?}", file.filename)));
        }
        let hash = &file.hashes.sha512;
        if hash.len() != 128 || !hash.bytes().all(|b| b.is_ascii_hexdigit()) {
            return Err(bad("malformed hash"));
        }
        if file.size == 0 || file.size > kind.max_bytes {
            return Err(bad("unusable file size"));
        }
        if !self.on_file_server(&file.url) {
            return Err(bad("a file outside Modrinth's file server"));
        }
        Ok(ModVersion {
            serves_other_loaders: raw.loaders.iter().any(|l| l != LOADER),
            id: raw.id,
            number: raw.version_number,
            project_id: raw.project_id,
            channel: raw.version_type,
            dependencies: raw.dependencies,
            file: file.filename,
            url: file.url,
            sha512: file.hashes.sha512,
            size: file.size,
        })
    }
}
