//! A vanilla launch from end to end in a made-up world: a local server standing in for Mojang and
//! the `fake_java` example posing as Java 25. Nothing real is downloaded and Minecraft never starts.

mod game_support;

use std::path::PathBuf;
use std::sync::Arc;
use std::time::Duration;

use game_support::{Recorder, fake_java, is_exited};
use launcher_lib::auth::{AuthError, MinecraftSession, Secret};
use launcher_lib::game::GameError;
use launcher_lib::game::fabric::pack::{FabricPack, PackLibrary, PackMod};
use launcher_lib::game::fabric::profile::FabricEndpoints;
use launcher_lib::game::instance::Instance;
use launcher_lib::game::java::JavaSearch;
use launcher_lib::game::jvm_args::{GcPreset, JvmSettings};
use launcher_lib::game::modpack::record::{self, PackRecord, RecordError};
use launcher_lib::game::mojang::fetch::{Endpoints, sha1_hex, sha512_hex};
use launcher_lib::game::release::ReleaseSource;
use launcher_lib::game::service::GameService;
use launcher_lib::game::sources::LocalLayout;
use launcher_lib::game::supervisor::{EventSink, GameStatus};
use launcher_lib::game::target::{LaunchTarget, PackId, PlayTarget};
use serde_json::json;
use wiremock::matchers::{method, path};
use wiremock::{Mock, MockServer, ResponseTemplate};

const TARGET: LaunchTarget = LaunchTarget::VANILLA_263;
const LOADER: &[u8] = b"the loader";
const BASE_MOD: &[u8] = b"a base mod";
/// Where the local server publishes the newest release's manifest.
const RELEASED: &str = "/releases/latest/download/manifest.json";
const ORBIT_A: &[u8] = b"orbit 0.2.0";
const ORBIT_B: &[u8] = b"orbit 0.3.0";
const TOKEN: &str = "eyJhbGciOiJIUzI1NiJ9.eyJ4Ijoie30.c2lnbmF0dXJl";
/// The pack the test releases say their jars were built with, and the launcher's own.
const TEST_PACK: &str = "test-pack";
const WAIT: Duration = Duration::from_secs(30);

struct World {
    root: tempfile::TempDir,
    server: MockServer,
}

impl World {
    fn data(&self) -> PathBuf {
        self.root.path().join("data")
    }

    /// A service whose only Java is a copy of the fake one that says it is `java_version`.
    fn service(&self, recorder: &Arc<Recorder>, java_version: &str) -> Arc<GameService> {
        let java = self.root.path().join(fake_java().file_name().unwrap());
        std::fs::copy(fake_java(), &java).unwrap();
        let mut sidecar = java.clone().into_os_string();
        sidecar.push(".version");
        std::fs::write(sidecar, java_version).unwrap();
        let service = GameService::new(
            Arc::clone(recorder) as Arc<dyn EventSink>,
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
        .with_fabric_pack(self.pack())
        .with_fabric_endpoints(FabricEndpoints {
            meta_url: self.server.uri(),
            maven_url: format!("{}/maven", self.server.uri()),
        })
        .with_vanilla(
            self.data(),
            Endpoints {
                manifest_url: format!("{}/manifest.json", self.server.uri()),
                assets_url: format!("{}/objects", self.server.uri()),
                origins: vec![self.server.uri()],
            },
        )
        .with_orbit_release(ReleaseSource {
            manifest_url: format!("{}{RELEASED}", self.server.uri()),
            download_prefix: format!("{}/releases/download/", self.server.uri()),
            origins: vec![self.server.uri()],
            packs: vec![("26.3".to_owned(), TEST_PACK.to_owned())],
        });
        Arc::new(service)
    }

    /// A release manifest listing Orbit's 26.3 jar at `url`.
    fn release_manifest(version: &str, jar: &[u8], url: &str) -> Vec<u8> {
        serde_json::to_vec(&json!({
            "schema": 1, "version": version, "commit": "abc",
            "files": [{
                "kind": "client", "minecraft": "26.3", "name": "orbit-client-mc26.3.jar",
                "url": url, "size": jar.len(), "sha256": "x", "sha512": sha512_hex(jar),
                "pack": TEST_PACK,
            }],
        }))
        .unwrap()
    }

    /// Publishes a release with `jar`; with `times`, its manifest is only served that many times
    /// and wins over the ones published after it until then.
    async fn publish(&self, version: &str, jar: &[u8], times: Option<u64>) {
        let at = format!("/releases/download/v{version}/orbit-client-mc26.3.jar");
        serve(&self.server, &at, jar.to_vec()).await;
        let url = format!("{}{at}", self.server.uri());
        let manifest = Mock::given(method("GET")).and(path(RELEASED)).respond_with(
            ResponseTemplate::new(200).set_body_bytes(Self::release_manifest(version, jar, &url)),
        );
        match times {
            Some(times) => manifest.up_to_n_times(times).with_priority(1),
            None => manifest,
        }
        .mount(&self.server)
        .await;
    }

    /// The file names in the Orbit mode's mods folder, sorted.
    fn orbit_mods(&self) -> Vec<String> {
        let mut names: Vec<String> =
            std::fs::read_dir(self.data().join("instances/26.3-orbit/mods"))
                .unwrap()
                .map(|entry| entry.unwrap().file_name().to_string_lossy().into_owned())
                .collect();
        names.sort();
        names
    }

    fn orbit_mod(&self, name: &str) -> Vec<u8> {
        std::fs::read(self.data().join("instances/26.3-orbit/mods").join(name)).unwrap()
    }
}

impl World {
    fn pack(&self) -> FabricPack {
        let url = |at: &str| format!("{}{at}", self.server.uri());
        FabricPack {
            minecraft: "26.3".to_owned(),
            loader: "0.20.1".to_owned(),
            main_class: "net.fabricmc.loader.impl.launch.knot.KnotClient".to_owned(),
            jvm_args: vec!["-DFabricMcEmu= net.minecraft.client.main.Main ".to_owned()],
            libraries: vec![PackLibrary {
                path: "net/fabricmc/fabric-loader/0.20.1/fabric-loader-0.20.1.jar".to_owned(),
                url: url("/loader.jar"),
                sha1: sha1_hex(LOADER),
                size: LOADER.len() as u64,
            }],
            mods: vec![PackMod {
                file: "base-1.jar".to_owned(),
                project_id: "BASE".to_owned(),
                version_id: "v1".to_owned(),
                url: url("/base.jar"),
                sha512: sha512_hex(BASE_MOD),
                size: BASE_MOD.len() as u64,
                dependency: false,
            }],
        }
    }
}

async fn serve(server: &MockServer, at: &str, body: Vec<u8>) {
    Mock::given(method("GET"))
        .and(path(at))
        .respond_with(ResponseTemplate::new(200).set_body_bytes(body))
        .mount(server)
        .await;
}

/// A version besides 26.3: what it asks of Java, and its libraries.
fn version_json(
    server: &MockServer,
    id: &str,
    java: u32,
    libraries: serde_json::Value,
    index: &[u8],
    client: &[u8],
) -> Vec<u8> {
    let url = |at: &str| format!("{}{at}", server.uri());
    serde_json::to_vec(&json!({
        "id": id, "type": "release", "mainClass": "net.minecraft.client.main.Main",
        "javaVersion": {"majorVersion": java},
        "assetIndex": {"id": "30", "sha1": sha1_hex(index), "size": index.len(), "url": url("/index.json")},
        "downloads": {"client": {"sha1": sha1_hex(client), "size": client.len(), "url": url("/client.jar")}},
        "libraries": libraries,
        "arguments": {
            "jvm": ["-Djava.library.path=${natives_directory}", "-cp", "${classpath}"],
            "game": ["--username", "${auth_player_name}", "--gameDir", "${game_directory}",
                     "--accessToken", "${auth_access_token}"],
        },
    }))
    .unwrap()
}

/// A jar of native libraries, with the folder every jar has and no game wants extracted.
fn natives_jar(entries: &[(&str, &[u8])]) -> Vec<u8> {
    use std::io::Write;
    let mut zip = zip::ZipWriter::new(std::io::Cursor::new(Vec::new()));
    let options = zip::write::SimpleFileOptions::default();
    for (name, content) in [("META-INF/MANIFEST.MF", b"manifest".as_slice())]
        .iter()
        .chain(entries)
    {
        zip.start_file(*name, options).unwrap();
        zip.write_all(content).unwrap();
    }
    zip.finish().unwrap().into_inner()
}

/// 1.16.5's libraries, in both shapes Mojang used: natives beside a jar, and natives alone.
async fn libraries_with_natives(server: &MockServer) -> serde_json::Value {
    let jar = b"lwjgl classes".to_vec();
    let first = natives_jar(&[("orbit.dll", b"first dll")]);
    let second = natives_jar(&[("second.dll", b"second dll")]);
    let entry = |path: &str, bytes: &[u8]| {
        json!({"path": path, "sha1": sha1_hex(bytes), "size": bytes.len(),
               "url": format!("{}/lib/{path}", server.uri())})
    };
    for (path, bytes) in [
        ("o/lwjgl/3/lwjgl-3.jar", &jar),
        ("o/lwjgl/3/lwjgl-3-natives-windows.jar", &first),
        ("o/old/1/old-1-natives-windows-64.jar", &second),
    ] {
        serve(server, &format!("/lib/{path}"), bytes.clone()).await;
    }
    json!([
        {
            "name": "org.lwjgl:lwjgl:3",
            "downloads": {
                "artifact": entry("o/lwjgl/3/lwjgl-3.jar", &jar),
                "classifiers": {"natives-windows": entry("o/lwjgl/3/lwjgl-3-natives-windows.jar", &first)},
            },
            "natives": {"windows": "natives-windows", "linux": "natives-linux"},
            "extract": {"exclude": ["META-INF/"]},
        },
        {
            "name": "org.old:old:1",
            "downloads": {
                "classifiers": {"natives-windows-64": entry("o/old/1/old-1-natives-windows-64.jar", &second)},
            },
            "natives": {"windows": "natives-windows-${arch}"},
            "extract": {"exclude": ["META-INF/"]},
        },
    ])
}

async fn world() -> World {
    let server = MockServer::start().await;
    let url = |at: &str| format!("{}{at}", server.uri());
    let index = br#"{"objects":{}}"#.to_vec();
    let client = b"client".to_vec();
    let version = serde_json::to_vec(&json!({
        "id": "26.3", "type": "release", "mainClass": "net.minecraft.client.main.Main",
        "javaVersion": {"majorVersion": 25},
        "assetIndex": {"id": "30", "sha1": sha1_hex(&index), "size": index.len(), "url": url("/index.json")},
        "downloads": {"client": {"sha1": sha1_hex(&client), "size": client.len(), "url": url("/client.jar")}},
        "libraries": [],
        "arguments": {
            "jvm": ["-cp", "${classpath}"],
            "game": ["--username", "${auth_player_name}", "--gameDir", "${game_directory}",
                     "--accessToken", "${auth_access_token}"],
        },
    }))
    .unwrap();
    let mut listed =
        vec![json!({"id": "26.3", "url": url("/version.json"), "sha1": sha1_hex(&version)})];
    let natives = libraries_with_natives(&server).await;
    for (id, java, libraries) in [
        ("1.16.5", 8, natives),
        ("1.17.1", 16, json!([])),
        ("1.20.1", 17, json!([])),
    ] {
        let body = version_json(&server, id, java, libraries, &index, &client);
        let at = format!("/{id}.json");
        listed.push(json!({"id": id, "url": url(&at), "sha1": sha1_hex(&body)}));
        serve(&server, &at, body).await;
    }
    let manifest = serde_json::to_vec(&json!({"versions": listed})).unwrap();
    serve(&server, "/manifest.json", manifest).await;
    serve(&server, "/version.json", version).await;
    serve(&server, "/index.json", index).await;
    serve(&server, "/client.jar", client).await;
    serve(&server, "/loader.jar", LOADER.to_vec()).await;
    serve(&server, "/base.jar", BASE_MOD.to_vec()).await;
    World {
        root: tempfile::tempdir().unwrap(),
        server,
    }
}

fn settings() -> JvmSettings {
    JvmSettings {
        memory_gb: 1,
        gc: GcPreset::Zgc,
        always_pre_touch: false,
        disable_explicit_gc: false,
        big_code_cache: false,
        extra_args: String::new(),
    }
}

async fn session() -> Result<MinecraftSession, AuthError> {
    Ok(MinecraftSession::new(
        "EnzoL_".to_owned(),
        "148f1abc635241fa9c91f666c3b04082".to_owned(),
        Secret::new(TOKEN),
    ))
}

const PACK_LOADER: &[u8] = b"the pack's loader";
const PROFILE_PATH: &str = "/v2/versions/loader/26.3/0.19.2/profile/json";

impl World {
    /// A modpack's folder as an install leaves it.
    fn install_pack(&self, minecraft: &str) -> PlayTarget {
        let pack = PackId::new("PACKID").unwrap();
        let folder = pack.instance_dir(&self.data());
        std::fs::create_dir_all(folder.join("mods")).unwrap();
        std::fs::write(folder.join("mods/packed.jar"), b"packed").unwrap();
        let record = PackRecord {
            schema: record::SCHEMA,
            id: pack.folder_name(),
            name: "A Pack".to_owned(),
            project_id: pack.project_id().to_owned(),
            version_id: "VER1".to_owned(),
            version_number: "1.0".to_owned(),
            minecraft: minecraft.to_owned(),
            loader_version: "0.19.2".to_owned(),
            mrpack_sha512: "a".repeat(128),
            installed_at: 0,
            icon_url: None,
            files: Vec::new(),
        };
        record::save(&folder, &record).unwrap();
        PlayTarget::Pack(pack)
    }

    /// Fabric's profile for the pack's loader, whose jar it gives no size for.
    async fn publish_loader(&self) {
        self.publish_profile("26.3", "0.19.2").await;
    }

    async fn publish_profile(&self, minecraft: &str, loader: &str) {
        let profile = json!({
            "inheritsFrom": minecraft,
            "mainClass": "net.fabricmc.loader.impl.launch.knot.KnotClient",
            "arguments": {"game": [], "jvm": ["-DFabricMcEmu= net.minecraft.client.main.Main "]},
            "libraries": [{
                "name": format!("net.fabricmc:fabric-loader:{loader}"),
                "url": format!("{}/maven/", self.server.uri()),
            }],
        });
        let jar = format!("/maven/net/fabricmc/fabric-loader/{loader}/fabric-loader-{loader}.jar");
        let at = format!("/v2/versions/loader/{minecraft}/{loader}/profile/json");
        serve(&self.server, &at, profile.to_string().into_bytes()).await;
        serve(&self.server, &jar, PACK_LOADER.to_vec()).await;
        serve(
            &self.server,
            &format!("{jar}.sha512"),
            sha512_hex(PACK_LOADER).into_bytes(),
        )
        .await;
    }

    async fn requests_for(&self, at: &str) -> usize {
        let requests = self.server.received_requests().await.unwrap();
        requests.iter().filter(|r| r.url.path() == at).count()
    }
}

#[tokio::test]
async fn a_modpack_starts_with_its_own_loader_in_its_own_folder() {
    let world = world().await;
    world.publish_loader().await;
    let pack = world.install_pack("26.3");
    let recorder = Recorder::new();
    let service = world.service(&recorder, "25.0.1");
    let readiness = service.readiness_for(pack.clone()).await;
    assert_eq!(
        (readiness.java_major, readiness.installed),
        (25, Some(false))
    );
    assert_eq!(readiness.problems, []);

    service
        .launch_target(pack.clone(), settings(), session)
        .await
        .unwrap();
    recorder.wait_for_status(WAIT, is_exited).await;

    let lines = service.logs();
    let args = &lines
        .iter()
        .find(|line| line.text.contains("(fake) args:"))
        .expect("the fake echoed its arguments")
        .text;
    assert!(args.contains("KnotClient"), "{args}");
    assert!(args.contains("fabric-loader-0.19.2.jar"), "{args}");
    assert!(args.contains("pack-PACKID"), "{args}");
    let folder = world.data().join("instances/pack-PACKID");
    // The pack's mods are neither added to nor touched.
    let mods: Vec<_> = std::fs::read_dir(folder.join("mods"))
        .unwrap()
        .map(|entry| entry.unwrap().file_name())
        .collect();
    assert_eq!(mods, ["packed.jar"]);
    assert_eq!(service.readiness_for(pack).await.installed, Some(true));
}

#[tokio::test]
async fn a_saved_loader_is_not_asked_for_again() {
    let world = world().await;
    world.publish_loader().await;
    let pack = world.install_pack("26.3");

    for _ in 0..2 {
        let recorder = Recorder::new();
        let service = world.service(&recorder, "25.0.1");
        service
            .launch_target(pack.clone(), settings(), session)
            .await
            .unwrap();
        recorder.wait_for_status(WAIT, is_exited).await;
    }

    assert_eq!(world.requests_for(PROFILE_PATH).await, 1);
}

#[tokio::test]
async fn a_modpack_that_is_not_there_does_not_start_or_leave_a_folder() {
    let world = world().await;
    let recorder = Recorder::new();
    let service = world.service(&recorder, "25.0.1");
    let pack = PlayTarget::parse("pack:GONE").unwrap();
    let missing = GameError::ModpackUnavailable {
        problem: RecordError::Missing,
    };

    let readiness = service.readiness_for(pack.clone()).await;
    let outcome = service
        .launch_target(pack, settings(), || async {
            panic!("no session is asked for")
        })
        .await;

    assert_eq!(readiness.problems, std::slice::from_ref(&missing));
    assert_eq!(readiness.installed, None);
    assert_eq!(outcome, Err(missing));
    assert!(!world.data().join("instances/pack-GONE").exists());
    assert_eq!(service.status(), GameStatus::Idle);
    // A launch that never starts leaves the last game's status and output in the window.
    assert_eq!(recorder.statuses(), []);
}

#[tokio::test]
async fn a_modpack_for_1_21_11_runs_on_java_21() {
    let world = world().await;
    let pack = world.install_pack("1.21.11");
    let service = world.service(&Recorder::new(), "25.0.1");

    let readiness = service.readiness_for(pack.clone()).await;
    let outcome = service
        .launch_target(pack, settings(), || async {
            panic!("no session is asked for")
        })
        .await;

    assert_eq!(readiness.java_major, 21);
    assert_eq!(readiness.minecraft.as_deref(), Some("1.21.11"));
    assert_eq!(outcome, Err(GameError::JavaNotFound { major: 21 }));
    assert!(world.server.received_requests().await.unwrap().is_empty());
}

#[tokio::test]
async fn a_version_that_is_not_downloaded_yet_is_not_a_problem() {
    let world = world().await;
    let service = world.service(&Recorder::new(), "25.0.1");

    let readiness = service.readiness_for(TARGET).await;

    assert_eq!(readiness.problems, []);
    assert_eq!(readiness.installed, Some(false));
    assert_eq!(readiness.jar, None);
    assert!(readiness.instance_dir.ends_with("26.3-vanilla"));
}

#[tokio::test]
async fn installs_then_launches_in_its_own_folder_without_leaking_the_token() {
    let world = world().await;
    let recorder = Recorder::new();
    let service = world.service(&recorder, "25.0.1");

    service
        .launch_target(TARGET, settings(), session)
        .await
        .unwrap();
    recorder.wait_for_status(WAIT, is_exited).await;

    let lines = service.logs();
    let args = lines
        .iter()
        .find(|line| line.text.contains("(fake) args:"))
        .expect("the fake echoed its arguments");
    assert!(args.text.contains("--username EnzoL_"), "{}", args.text);
    assert!(args.text.contains("26.3-vanilla"), "{}", args.text);
    assert!(args.text.contains("-XX:+UseZGC"));
    // Java 25 no longer has the switch.
    assert!(!args.text.contains("ZGenerational"), "{}", args.text);
    assert!(!lines.iter().any(|line| line.text.contains(TOKEN)));
    assert_eq!(service.readiness_for(TARGET).await.installed, Some(true));
    // Vanilla gets no mods, and the 1.8.9 folder is not touched.
    assert!(!world.data().join("instances/26.3-vanilla/mods").exists());
    assert!(!world.data().join("instances/default").exists());
}

async fn run(service: &Arc<GameService>, recorder: &Arc<Recorder>, target: LaunchTarget) -> String {
    service
        .launch_target(target, settings(), session)
        .await
        .unwrap();
    recorder.wait_for_status(WAIT, is_exited).await;
    service
        .logs()
        .iter()
        .find(|line| line.text.contains("(fake) args:"))
        .expect("the fake echoed its arguments")
        .text
        .clone()
}

#[tokio::test]
async fn orbit_starts_fabric_with_the_base_mods_in_its_own_folder() {
    let world = world().await;
    let recorder = Recorder::new();
    let service = world.service(&recorder, "25.0.1");

    let args = run(&service, &recorder, LaunchTarget::Orbit263).await;

    let main = args
        .find("net.fabricmc.loader.impl.launch.knot.KnotClient")
        .expect("Fabric's main class");
    assert!(args.find("-DFabricMcEmu=").unwrap() < main, "{args}");
    assert!(
        !args.contains("net.minecraft.client.main.Main --"),
        "{args}"
    );
    assert!(args.contains("fabric-loader-0.20.1.jar"), "{args}");
    let folder = world.data().join("instances/26.3-orbit");
    assert_eq!(
        std::fs::read(folder.join("mods/base-1.jar")).unwrap(),
        BASE_MOD
    );
    assert!(folder.join("instance.json").is_file());
    let readiness = service.readiness_for(LaunchTarget::Orbit263).await;
    assert_eq!(readiness.installed, Some(true));
}

#[tokio::test]
async fn orbit_first_launch_brings_over_the_settings_of_the_previous_version() {
    let world = world().await;
    let previous = world.data().join("instances/26.1.2-orbit");
    std::fs::create_dir_all(previous.join("mods")).unwrap();
    std::fs::write(previous.join("options.txt"), "fov:1.0").unwrap();
    std::fs::write(previous.join("mods/old.jar"), "old").unwrap();
    let recorder = Recorder::new();
    let service = world.service(&recorder, "25.0.1");

    run(&service, &recorder, LaunchTarget::Orbit263).await;

    let folder = world.data().join("instances/26.3-orbit");
    let options = std::fs::read_to_string(folder.join("options.txt"));
    assert_eq!(options.unwrap(), "fov:1.0");
    assert!(folder.join("mods/base-1.jar").is_file());
    assert!(!folder.join("mods/old.jar").exists());
}

#[tokio::test]
async fn orbit_plays_the_jar_of_the_newest_release() {
    let world = world().await;
    world.publish("0.2.0", ORBIT_A, None).await;
    let recorder = Recorder::new();
    let service = world.service(&recorder, "25.0.1");

    run(&service, &recorder, LaunchTarget::Orbit263).await;

    assert_eq!(
        world.orbit_mods(),
        ["base-1.jar", "orbit-client-0.2.0+mc26.3.jar"]
    );
    assert_eq!(world.orbit_mod("orbit-client-0.2.0+mc26.3.jar"), ORBIT_A);
    let readiness = service.readiness_for(LaunchTarget::Orbit263).await;
    assert_eq!(readiness.installed, Some(true));
}

#[tokio::test]
async fn a_newer_release_replaces_the_jar_on_the_next_launch() {
    let world = world().await;
    world.publish("0.2.0", ORBIT_A, Some(1)).await;
    world.publish("0.3.0", ORBIT_B, None).await;
    let first = Recorder::new();
    run(
        &world.service(&first, "25.0.1"),
        &first,
        LaunchTarget::Orbit263,
    )
    .await;

    let second = Recorder::new();
    run(
        &world.service(&second, "25.0.1"),
        &second,
        LaunchTarget::Orbit263,
    )
    .await;

    assert_eq!(
        world.orbit_mods(),
        ["base-1.jar", "orbit-client-0.3.0+mc26.3.jar"]
    );
    assert_eq!(world.orbit_mod("orbit-client-0.3.0+mc26.3.jar"), ORBIT_B);
}

#[tokio::test]
async fn without_the_newest_release_the_kept_jar_is_played_and_the_log_says_why() {
    let world = world().await;
    world.publish("0.2.0", ORBIT_A, Some(1)).await;
    Mock::given(method("GET"))
        .and(path(RELEASED))
        .respond_with(ResponseTemplate::new(500))
        .mount(&world.server)
        .await;
    let first = Recorder::new();
    run(
        &world.service(&first, "25.0.1"),
        &first,
        LaunchTarget::Orbit263,
    )
    .await;

    let second = Recorder::new();
    let service = world.service(&second, "25.0.1");
    run(&service, &second, LaunchTarget::Orbit263).await;

    assert_eq!(
        world.orbit_mods(),
        ["base-1.jar", "orbit-client-0.2.0+mc26.3.jar"]
    );
    let logs = service.logs();
    assert!(
        logs.iter().any(|line| line
            .text
            .contains("could not check for a newer Orbit client")
            && line.text.contains("starting 0.2.0")),
        "{logs:?}"
    );
}

#[tokio::test]
async fn a_release_whose_jar_never_arrived_does_not_replace_the_one_kept() {
    let world = world().await;
    world.publish("0.2.0", ORBIT_A, Some(1)).await;
    // 0.3.0's manifest is out, its jar is not.
    let missing = format!(
        "{}/releases/download/v0.3.0/orbit-client-mc26.3.jar",
        world.server.uri()
    );
    Mock::given(method("GET"))
        .and(path(RELEASED))
        .respond_with(
            ResponseTemplate::new(200)
                .set_body_bytes(World::release_manifest("0.3.0", ORBIT_B, &missing)),
        )
        .up_to_n_times(1)
        .with_priority(2)
        .mount(&world.server)
        .await;
    Mock::given(method("GET"))
        .and(path(RELEASED))
        .respond_with(ResponseTemplate::new(500))
        .mount(&world.server)
        .await;
    let first = Recorder::new();
    run(
        &world.service(&first, "25.0.1"),
        &first,
        LaunchTarget::Orbit263,
    )
    .await;
    let second = Recorder::new();
    let failed = world
        .service(&second, "25.0.1")
        .launch_target(LaunchTarget::Orbit263, settings(), session)
        .await;
    assert!(failed.is_err(), "the jar could not be downloaded");

    let third = Recorder::new();
    let service = world.service(&third, "25.0.1");
    run(&service, &third, LaunchTarget::Orbit263).await;

    assert_eq!(
        world.orbit_mods(),
        ["base-1.jar", "orbit-client-0.2.0+mc26.3.jar"]
    );
    let logs = service.logs();
    assert!(
        logs.iter().any(|line| line.text.contains("starting 0.2.0")),
        "{logs:?}"
    );
}

#[tokio::test]
async fn a_release_listing_a_file_elsewhere_downloads_nothing_from_there() {
    let world = world().await;
    let elsewhere = MockServer::start().await;
    serve(&elsewhere, "/orbit.jar", ORBIT_A.to_vec()).await;
    let url = format!("{}/orbit.jar", elsewhere.uri());
    serve(
        &world.server,
        RELEASED,
        World::release_manifest("0.2.0", ORBIT_A, &url),
    )
    .await;
    let recorder = Recorder::new();
    let service = world.service(&recorder, "25.0.1");

    run(&service, &recorder, LaunchTarget::Orbit263).await;

    assert_eq!(world.orbit_mods(), ["base-1.jar"]);
    assert!(elsewhere.received_requests().await.unwrap().is_empty());
    let logs = service.logs();
    assert!(
        logs.iter()
            .any(|line| line.text.contains("starting without it")),
        "{logs:?}"
    );
}

#[tokio::test]
async fn plain_fabric_adds_no_mods_and_keeps_the_players() {
    let world = world().await;
    let recorder = Recorder::new();
    let service = world.service(&recorder, "25.0.1");
    let mods = world.data().join("instances/26.3-fabric/mods");
    std::fs::create_dir_all(&mods).unwrap();
    std::fs::write(mods.join("mine.jar"), b"mine").unwrap();

    let args = run(&service, &recorder, LaunchTarget::FABRIC_263).await;

    assert!(args.contains("KnotClient"), "{args}");
    let names: Vec<_> = std::fs::read_dir(mods)
        .unwrap()
        .map(|entry| entry.unwrap().file_name())
        .collect();
    assert_eq!(names, ["mine.jar"]);
}

#[tokio::test]
async fn a_fabric_mode_is_not_installed_just_because_vanilla_is() {
    let world = world().await;
    let recorder = Recorder::new();
    let service = world.service(&recorder, "25.0.1");

    run(&service, &recorder, TARGET).await;

    for target in [LaunchTarget::Orbit263, LaunchTarget::FABRIC_263] {
        assert_eq!(service.readiness_for(target).await.installed, Some(false));
    }
}

#[tokio::test]
async fn without_the_right_java_nothing_is_downloaded() {
    let world = world().await;
    let service = world.service(&Recorder::new(), "21.0.2");

    let error = service
        .launch_target(TARGET, settings(), || async {
            panic!("no session is asked for")
        })
        .await
        .unwrap_err();

    assert_eq!(error, GameError::JavaNotFound { major: 25 });
    assert!(world.server.received_requests().await.unwrap().is_empty());
    assert_eq!(service.status(), GameStatus::Idle);
}

#[tokio::test]
async fn a_cancel_that_arrives_after_the_download_still_stops_the_launch() {
    let world = world().await;
    let service = world.service(&Recorder::new(), "25.0.1");
    let stopper = Arc::clone(&service);

    let outcome = service
        .launch_target(TARGET, settings(), || async move {
            assert!(stopper.stop(), "there is a launch to cancel");
            session().await
        })
        .await;

    assert_eq!(outcome, Err(GameError::InstallCancelled));
    assert_eq!(service.status(), GameStatus::Idle);
}

#[tokio::test]
async fn stopping_during_the_download_cancels_the_launch() {
    let world = world().await;
    world.server.reset().await;
    Mock::given(method("GET"))
        .respond_with(ResponseTemplate::new(200).set_delay(Duration::from_secs(60)))
        .mount(&world.server)
        .await;
    let service = world.service(&Recorder::new(), "25.0.1");
    let launch = tokio::spawn({
        let service = Arc::clone(&service);
        async move {
            service
                .launch_target(TARGET, settings(), || async {
                    panic!("no session is asked for")
                })
                .await
        }
    });
    // The request reaching the server means the download is under way.
    tokio::time::timeout(WAIT, async {
        while world.server.received_requests().await.unwrap().is_empty() {
            tokio::time::sleep(Duration::from_millis(20)).await;
        }
    })
    .await
    .expect("the download never started");

    assert!(service.stop());

    let outcome = tokio::time::timeout(WAIT, launch).await.unwrap().unwrap();
    assert_eq!(outcome, Err(GameError::InstallCancelled));
    assert_eq!(service.status(), GameStatus::Idle);
    assert!(!service.stop(), "nothing is left to stop");
}

fn chosen(id: &str) -> PlayTarget {
    PlayTarget::parse(id).unwrap_or_else(|| panic!("{id} can be chosen"))
}

async fn start(service: &Arc<GameService>, recorder: &Arc<Recorder>, target: PlayTarget) -> String {
    service
        .launch_target(target, settings(), session)
        .await
        .unwrap();
    recorder.wait_for_status(WAIT, is_exited).await;
    service
        .logs()
        .iter()
        .find(|line| line.text.contains("(fake) args:"))
        .expect("the fake echoed its arguments")
        .text
        .clone()
}

#[cfg(windows)]
#[tokio::test]
async fn an_old_version_starts_on_java_8_with_its_natives_taken_out_of_their_jars() {
    let world = world().await;
    let recorder = Recorder::new();
    let service = world.service(&recorder, "1.8.0_402");
    let target = chosen("1.16.5-vanilla");
    assert_eq!(service.readiness_for(target.clone()).await.java_major, 8);

    let args = start(&service, &recorder, target.clone()).await;

    let natives = world
        .data()
        .join("instances/1.16.5-vanilla/.pvpclient/natives");
    assert_eq!(
        std::fs::read(natives.join("orbit.dll")).unwrap(),
        b"first dll"
    );
    assert_eq!(
        std::fs::read(natives.join("second.dll")).unwrap(),
        b"second dll"
    );
    assert!(!natives.join("META-INF").exists());
    // The jar with the classes is on the classpath; the ones that only carry natives are not.
    assert!(args.contains("lwjgl-3.jar"), "{args}");
    assert!(!args.contains("natives-windows"), "{args}");
    assert!(args.contains("-XX:+UseG1GC"), "{args}");
    assert!(!args.contains("ZGC"), "{args}");
    assert!(!args.contains("--add-exports"), "{args}");
    assert_eq!(service.readiness_for(target).await.installed, Some(true));
}

#[tokio::test]
async fn a_version_that_asks_for_java_16_runs_on_17() {
    let world = world().await;
    let recorder = Recorder::new();
    let service = world.service(&recorder, "17.0.10");

    start(&service, &recorder, chosen("1.17.1-vanilla")).await;
}

#[tokio::test]
async fn without_java_16_or_17_it_asks_for_17_and_downloads_nothing() {
    let world = world().await;
    let service = world.service(&Recorder::new(), "21.0.2");

    let error = service
        .launch_target(chosen("1.17.1-vanilla"), settings(), || async {
            panic!("no session is asked for")
        })
        .await
        .unwrap_err();

    assert_eq!(error, GameError::JavaNotFound { major: 17 });
    assert!(world.server.received_requests().await.unwrap().is_empty());
}

#[tokio::test]
async fn fabric_on_another_version_asks_for_its_loader_once_and_adds_no_mods() {
    let world = world().await;
    world.publish_profile("1.20.1", "0.20.1").await;
    let recorder = Recorder::new();
    let service = world.service(&recorder, "17.0.10");
    let target = chosen("1.20.1-fabric");
    assert_eq!(
        service.readiness_for(target.clone()).await.installed,
        Some(false)
    );

    let args = start(&service, &recorder, target.clone()).await;
    let again = Recorder::new();
    let reopened = world.service(&again, "17.0.10");
    start(&reopened, &again, target.clone()).await;

    assert!(args.contains("KnotClient"), "{args}");
    assert!(args.contains("fabric-loader-0.20.1.jar"), "{args}");
    assert!(args.contains("1.20.1-fabric"), "{args}");
    let profile = "/v2/versions/loader/1.20.1/0.20.1/profile/json";
    assert_eq!(world.requests_for(profile).await, 1);
    assert_eq!(reopened.readiness_for(target).await.installed, Some(true));
    let mods = world.data().join("instances/1.20.1-fabric/mods");
    assert_eq!(std::fs::read_dir(mods).map_or(0, Iterator::count), 0);
}

#[tokio::test]
async fn a_1_17_modpack_without_java_asks_for_17_too() {
    let world = world().await;
    let service = world.service(&Recorder::new(), "21.0.2");
    let target = world.install_pack("1.17.1");

    let readiness = service.readiness_for(target).await;

    assert_eq!(readiness.problems, [GameError::JavaNotFound { major: 17 }]);
}
