//! A made-up Modrinth and Fabric on a local server, with the packs made here, for the modpack
//! tests.
#![allow(dead_code)]

use std::io::{Cursor, Write};
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

use crate::game_support::{Recorder, fake_java};
use launcher_lib::game::fabric::profile::FabricEndpoints;
use launcher_lib::game::instance::Instance;
use launcher_lib::game::java::JavaSearch;
use launcher_lib::game::modpack::error::PackError;
use launcher_lib::game::modpack::install::PackProgress;
use launcher_lib::game::mojang::fetch::{Endpoints, sha512_hex};
use launcher_lib::game::service::GameService;
use launcher_lib::game::sources::LocalLayout;
use launcher_lib::game::supervisor::EventSink;
use launcher_lib::modrinth::ModrinthEndpoints;
use serde_json::{Value, json};
use wiremock::matchers::{method, path, query_param};
use wiremock::{Mock, MockServer, ResponseTemplate};
use zip::ZipWriter;
use zip::write::SimpleFileOptions;

pub const ID: &str = "PACKID";
pub const MINECRAFT: &str = "1.21.11";
pub const LOADER: &str = "0.19.2";
pub const LOADER_JAR: &[u8] = b"the pack's loader";
pub const ICON: &str = "https://cdn.modrinth.com/data/PACKID/icon.png";
pub const WAIT: Duration = Duration::from_secs(30);
/// Long enough that only a cancel or the end of the test stops it.
pub const STALLED: Duration = Duration::from_secs(120);

pub struct Shop {
    pub root: tempfile::TempDir,
    pub server: MockServer,
}

pub type Seen = Arc<Mutex<Vec<PackProgress>>>;

impl Shop {
    pub async fn open() -> Self {
        let shop = Self {
            root: tempfile::tempdir().unwrap(),
            server: MockServer::start().await,
        };
        shop.publish_loader().await;
        shop
    }

    pub fn data(&self) -> PathBuf {
        self.root.path().join("data")
    }

    pub fn pack_dir(&self) -> PathBuf {
        self.data().join("instances").join("pack-PACKID")
    }

    pub fn staging(&self) -> PathBuf {
        self.data().join("instances/.staging-PACKID")
    }

    pub fn service(&self, java_version: &str) -> Arc<GameService> {
        let java = self.root.path().join(fake_java().file_name().unwrap());
        if !java.exists() {
            std::fs::copy(fake_java(), &java).unwrap();
        }
        let mut sidecar = java.clone().into_os_string();
        sidecar.push(".version");
        std::fs::write(sidecar, java_version).unwrap();
        let uri = self.server.uri();
        let service = GameService::new(
            Recorder::new() as Arc<dyn EventSink>,
            Instance::new(self.data().join("instances/default")),
            LocalLayout {
                project_root: self.root.path().join("no-project"),
                gradle_home: self.root.path().join("no-gradle"),
            },
            JavaSearch {
                explicit: Some(java),
                ..JavaSearch::default()
            },
        )
        .with_fabric_endpoints(FabricEndpoints {
            meta_url: uri.clone(),
            maven_url: format!("{uri}/maven"),
        })
        .with_modrinth(ModrinthEndpoints {
            api_url: format!("{uri}/v2"),
            files_origin: uri.clone(),
        })
        .with_vanilla(
            self.data(),
            Endpoints {
                manifest_url: format!("{uri}/manifest.json"),
                assets_url: format!("{uri}/objects"),
                origins: vec![uri],
            },
        );
        Arc::new(service)
    }

    pub async fn serve(&self, at: &str, body: Vec<u8>) {
        self.serve_after(at, body, Duration::ZERO).await;
    }

    pub async fn serve_after(&self, at: &str, body: Vec<u8>, delay: Duration) {
        Mock::given(method("GET"))
            .and(path(at))
            .respond_with(
                ResponseTemplate::new(200)
                    .set_body_bytes(body)
                    .set_delay(delay),
            )
            .mount(&self.server)
            .await;
    }

    pub async fn publish_loader(&self) {
        let uri = self.server.uri();
        let profile = json!({
            "inheritsFrom": MINECRAFT,
            "mainClass": "net.fabricmc.loader.impl.launch.knot.KnotClient",
            "arguments": {"game": [], "jvm": ["-DFabricMcEmu= net.minecraft.client.main.Main "]},
            "libraries": [{
                "name": format!("net.fabricmc:fabric-loader:{LOADER}"),
                "url": format!("{uri}/maven/"),
            }],
        });
        let jar = format!("/maven/net/fabricmc/fabric-loader/{LOADER}/fabric-loader-{LOADER}.jar");
        self.serve(
            &format!("/v2/versions/loader/{MINECRAFT}/{LOADER}/profile/json"),
            profile.to_string().into_bytes(),
        )
        .await;
        self.serve(&jar, LOADER_JAR.to_vec()).await;
        self.serve(
            &format!("{jar}.sha512"),
            sha512_hex(LOADER_JAR).into_bytes(),
        )
        .await;
    }

    /// An entry of a pack's index, whose content the server has.
    pub async fn indexed(&self, file: &str, project: &str, body: &[u8], client: &str) -> Value {
        self.indexed_after(file, project, body, client, Duration::ZERO)
            .await
    }

    pub async fn indexed_after(
        &self,
        file: &str,
        project: &str,
        body: &[u8],
        client: &str,
        delay: Duration,
    ) -> Value {
        let name = sha512_hex(file.as_bytes())[..12].to_owned();
        let at = format!("/data/{project}/versions/{project}v1/{name}");
        self.serve_after(&at, body.to_vec(), delay).await;
        json!({
            "path": file,
            "hashes": {"sha512": sha512_hex(body)},
            "env": {"client": client, "server": "required"},
            "downloads": [format!("{}{at}", self.server.uri())],
            "fileSize": body.len(),
        })
    }

    /// Makes `mrpack` the newest version of `project`.
    pub async fn publish(&self, project: &str, mrpack: Vec<u8>) {
        let at = format!("/data/{project}/versions/V2/{project}.mrpack");
        let version = json!({
            "id": "VER2", "project_id": project, "version_number": "2.0",
            "version_type": "release", "game_versions": [MINECRAFT], "loaders": ["fabric"],
            "dependencies": [],
            "files": [{
                "primary": true, "filename": format!("A Pack [{project}].mrpack"),
                "size": mrpack.len(), "url": format!("{}{at}", self.server.uri()),
                "hashes": {"sha512": sha512_hex(&mrpack)},
            }],
        });
        self.serve(&at, mrpack).await;
        self.publish_versions(project, json!([version])).await;
    }

    pub async fn publish_versions(&self, project: &str, versions: Value) {
        Mock::given(method("GET"))
            .and(path(format!("/v2/project/{project}/version")))
            .and(query_param("loaders", r#"["fabric"]"#))
            .and(query_param("game_versions", format!(r#"["{MINECRAFT}"]"#)))
            .respond_with(ResponseTemplate::new(200).set_body_json(versions))
            .mount(&self.server)
            .await;
        let about = json!({"id": project, "title": "A Fine Pack", "icon_url": ICON});
        self.serve(
            &format!("/v2/project/{project}"),
            about.to_string().into_bytes(),
        )
        .await;
    }

    /// A pack with one mod and nothing else.
    pub async fn publish_small(&self, project: &str) {
        let one = self
            .indexed("mods/one.jar", "AAAA", b"one", "required")
            .await;
        self.publish(project, mrpack(&[one], &[])).await;
    }

    pub async fn paths_asked(&self) -> Vec<String> {
        let requests = self.server.received_requests().await.unwrap();
        requests.iter().map(|r| r.url.path().to_owned()).collect()
    }

    pub async fn wait_for_request(&self, prefix: &str) {
        let deadline = Instant::now() + WAIT;
        while !self
            .paths_asked()
            .await
            .iter()
            .any(|p| p.starts_with(prefix))
        {
            assert!(Instant::now() < deadline, "nobody asked for {prefix}");
            tokio::time::sleep(Duration::from_millis(20)).await;
        }
    }
}

pub fn mrpack(files: &[Value], entries: &[(&str, &[u8])]) -> Vec<u8> {
    let index = json!({
        "formatVersion": 1, "game": "minecraft", "versionId": "2.0", "name": "name in the index",
        "files": files,
        "dependencies": {"minecraft": MINECRAFT, "fabric-loader": LOADER},
    })
    .to_string();
    let mut writer = ZipWriter::new(Cursor::new(Vec::new()));
    let options = SimpleFileOptions::default();
    writer.start_file("modrinth.index.json", options).unwrap();
    writer.write_all(index.as_bytes()).unwrap();
    for (name, content) in entries {
        writer.start_file(*name, options).unwrap();
        writer.write_all(content).unwrap();
    }
    writer.finish().unwrap().into_inner()
}

pub fn collect() -> (Seen, impl Fn(PackProgress) + Send + Sync) {
    let seen: Seen = Seen::default();
    let into = Arc::clone(&seen);
    (seen, move |progress| into.lock().unwrap().push(progress))
}

pub fn quiet(_: PackProgress) {}

pub fn read(dir: &Path, file: &str) -> String {
    std::fs::read_to_string(dir.join(file)).unwrap_or_else(|error| panic!("{file}: {error}"))
}

pub fn lock_shared(data: &Path) -> std::fs::File {
    std::fs::create_dir_all(data.join("shared")).unwrap();
    open_locked(&data.join("shared/.lock"))
}

pub fn open_locked(path: &Path) -> std::fs::File {
    std::fs::create_dir_all(path.parent().unwrap()).unwrap();
    let file = std::fs::File::options()
        .create(true)
        .truncate(false)
        .write(true)
        .open(path)
        .unwrap();
    file.try_lock().unwrap();
    file
}

pub async fn wait_until(what: &str, done: impl Fn() -> bool) {
    let deadline = Instant::now() + WAIT;
    while !done() {
        assert!(Instant::now() < deadline, "timed out waiting until {what}");
        tokio::time::sleep(Duration::from_millis(20)).await;
    }
}

pub fn start(
    service: &Arc<GameService>,
    project: &'static str,
) -> tokio::task::JoinHandle<Result<(), PackError>> {
    let service = Arc::clone(service);
    tokio::spawn(async move {
        service
            .packs_install(project, MINECRAFT, &quiet)
            .await
            .map(|_| ())
    })
}

pub fn nothing_was_installed(shop: &Shop) {
    assert!(!shop.pack_dir().exists(), "a pack folder was left");
    assert!(!shop.staging().exists(), "a staging folder was left");
}
