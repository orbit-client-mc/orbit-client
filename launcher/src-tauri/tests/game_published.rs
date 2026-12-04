//! The published 1.8.9 client from end to end in a made-up world: a local server stands in for
//! Mojang, the Maven repositories and GitHub, and the `fake_java` example poses as Java 21. There is
//! no local build: the service has no project folder, as on a player's PC.

mod game_support;

use std::path::PathBuf;
use std::sync::Arc;
use std::time::Duration;

use game_support::{Recorder, fake_java, is_exited};
use launcher_lib::auth::{AuthError, MinecraftSession, Secret};
use launcher_lib::game::GameError;
use launcher_lib::game::fabric::pack::PackLibrary;
use launcher_lib::game::instance::Instance;
use launcher_lib::game::java::JavaSearch;
use launcher_lib::game::jvm_args::{GcPreset, JvmSettings};
use launcher_lib::game::mojang::fetch::{Endpoints, sha1_hex, sha512_hex};
use launcher_lib::game::mojang::meta::AssetIndexRef;
use launcher_lib::game::release::ReleaseSource;
use launcher_lib::game::service::GameService;
use launcher_lib::game::sources::LocalLayout;
use launcher_lib::game::sources::published::{LegacyPack, PinnedJar};
use launcher_lib::game::supervisor::{EventSink, GameStatus};
use launcher_lib::game::target::LaunchTarget;
use serde_json::json;
use wiremock::matchers::{method, path};
use wiremock::{Mock, MockServer, ResponseTemplate};

const RELEASED: &str = "/releases/latest/download/manifest.json";
const CLIENT: &[u8] = b"vanilla 1.8.9";
const LIBRARY: &[u8] = b"a library";
const LOADER: &[u8] = b"fabric loader";
const OSL: &[u8] = b"ornithe standard library";
const ASSET: &[u8] = b"a sound";
const MAPPINGS: &[u8] = b"tiny\t2\t0\tofficial\tintermediary\n";
const ORBIT_A: &[u8] = b"orbit 0.2.0 for 1.8.9";
const ORBIT_B: &[u8] = b"orbit 0.3.0 for 1.8.9";
const TOKEN: &str = "eyJhbGciOiJIUzI1NiJ9.eyJ4Ijoie30.c2lnbmF0dXJl";
/// The pack the test releases say their jars were built with, and the launcher's own.
const TEST_PACK: &str = "test-pack";
const WAIT: Duration = Duration::from_secs(30);

struct World {
    root: tempfile::TempDir,
    server: MockServer,
    pack: LegacyPack,
}

impl World {
    fn data(&self) -> PathBuf {
        self.root.path().join("data")
    }

    fn mods_dir(&self) -> PathBuf {
        self.data().join("instances/default/mods")
    }

    /// A service with no project folder, whose only Java is the fake one saying it is 21.
    fn service(&self, recorder: &Arc<Recorder>) -> Arc<GameService> {
        let java = self.root.path().join(fake_java().file_name().unwrap());
        std::fs::copy(fake_java(), &java).unwrap();
        let mut sidecar = java.clone().into_os_string();
        sidecar.push(".version");
        std::fs::write(sidecar, "21.0.5").unwrap();
        let service = GameService::new(
            Arc::clone(recorder) as Arc<dyn EventSink>,
            Instance::default_in(&self.data()),
            None::<LocalLayout>,
            JavaSearch {
                explicit: Some(java),
                ..JavaSearch::default()
            },
        )
        .with_legacy_pack(self.pack.clone())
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
            packs: vec![("1.8.9".to_owned(), TEST_PACK.to_owned())],
        });
        Arc::new(service)
    }

    /// Publishes a release whose 1.8.9 jar is `jar`; with `times`, its manifest is only served that
    /// many times and wins over the ones published after it until then.
    async fn publish(&self, version: &str, jar: &[u8], times: Option<u64>) {
        self.publish_built_with(version, jar, times, TEST_PACK)
            .await;
    }

    /// The same, saying the jar was built with the pinned files `pack` names.
    async fn publish_built_with(&self, version: &str, jar: &[u8], times: Option<u64>, pack: &str) {
        let at = format!("/releases/download/v{version}/orbit-client-mc1.8.9.jar");
        serve(&self.server, &at, jar.to_vec()).await;
        let manifest = serde_json::to_vec(&json!({
            "schema": 1, "version": version, "commit": "abc",
            "files": [{
                "kind": "client", "minecraft": "1.8.9", "name": "orbit-client-mc1.8.9.jar",
                "url": format!("{}{at}", self.server.uri()), "size": jar.len(),
                "sha256": "x", "sha512": sha512_hex(jar), "pack": pack,
            }],
        }))
        .unwrap();
        let mock = Mock::given(method("GET"))
            .and(path(RELEASED))
            .respond_with(ResponseTemplate::new(200).set_body_bytes(manifest));
        match times {
            Some(times) => mock.up_to_n_times(times).with_priority(1),
            None => mock,
        }
        .mount(&self.server)
        .await;
    }

    /// Publishes a release that lists only a 26.1.2 jar.
    async fn publish_without_1_8_9(&self, version: &str) {
        let manifest = serde_json::to_vec(&json!({
            "schema": 1, "version": version, "commit": "abc",
            "files": [{
                "kind": "client", "minecraft": "26.1.2", "name": "orbit-client-mc26.1.2.jar",
                "url": format!("{}/releases/download/v{version}/orbit-client-mc26.1.2.jar", self.server.uri()),
                "size": 1, "sha256": "x", "sha512": "a".repeat(128),
            }],
        }))
        .unwrap();
        Mock::given(method("GET"))
            .and(path(RELEASED))
            .respond_with(ResponseTemplate::new(200).set_body_bytes(manifest))
            .mount(&self.server)
            .await;
    }

    fn mods(&self) -> Vec<String> {
        let mut names: Vec<String> = std::fs::read_dir(self.mods_dir())
            .unwrap()
            .map(|entry| entry.unwrap().file_name().to_string_lossy().into_owned())
            .collect();
        names.sort();
        names
    }
}

async fn serve(server: &MockServer, at: &str, body: Vec<u8>) {
    Mock::given(method("GET"))
        .and(path(at))
        .respond_with(ResponseTemplate::new(200).set_body_bytes(body))
        .mount(server)
        .await;
}

fn mappings_jar() -> Vec<u8> {
    use std::io::Write;
    let mut zip = zip::ZipWriter::new(std::io::Cursor::new(Vec::new()));
    zip.start_file(
        "mappings/mappings.tiny",
        zip::write::SimpleFileOptions::default(),
    )
    .unwrap();
    zip.write_all(MAPPINGS).unwrap();
    zip.finish().unwrap().into_inner()
}

fn library(server: &MockServer, path: &str, body: &[u8]) -> PackLibrary {
    PackLibrary {
        path: path.to_owned(),
        url: format!("{}/maven/{path}", server.uri()),
        sha1: sha1_hex(body),
        size: body.len() as u64,
    }
}

/// The world, with `library_served` as what the server sends for the one plain library.
async fn world_serving(library_served: &[u8]) -> World {
    let server = MockServer::start().await;
    let asset_hash = sha1_hex(ASSET);
    let index = serde_json::to_vec(
        &json!({"objects": {"sounds/a.ogg": {"hash": asset_hash, "size": ASSET.len()}}}),
    )
    .unwrap();
    let mappings = mappings_jar();
    let pack = LegacyPack {
        minecraft: "1.8.9".to_owned(),
        client: PinnedJar {
            url: format!("{}/client.jar", server.uri()),
            sha1: sha1_hex(CLIENT),
            size: CLIENT.len() as u64,
        },
        asset_index: AssetIndexRef {
            id: "1.8".to_owned(),
            sha1: sha1_hex(&index),
            size: index.len() as u64,
            url: format!("{}/1.8.json", server.uri()),
        },
        intermediary: library(&server, "n/calamus/1/calamus-1-v2.jar", &mappings),
        libraries: vec![library(&server, "c/gson/2/gson-2.jar", LIBRARY)],
        loader_libraries: vec![library(
            &server,
            "n/fabric-loader/1/fabric-loader-1.jar",
            LOADER,
        )],
        mods: vec![library(&server, "n/osl/core/1/core-1.jar", OSL)],
    };
    serve(&server, "/client.jar", CLIENT.to_vec()).await;
    serve(&server, "/1.8.json", index).await;
    serve(
        &server,
        &format!("/objects/{}/{asset_hash}", &asset_hash[..2]),
        ASSET.to_vec(),
    )
    .await;
    for (library, body) in [
        (&pack.intermediary, mappings.as_slice()),
        (&pack.libraries[0], library_served),
        (&pack.loader_libraries[0], LOADER),
        (&pack.mods[0], OSL),
    ] {
        serve(&server, &format!("/maven/{}", library.path), body.to_vec()).await;
    }
    World {
        root: tempfile::tempdir().unwrap(),
        server,
        pack,
    }
}

async fn world() -> World {
    world_serving(LIBRARY).await
}

fn settings() -> JvmSettings {
    JvmSettings {
        memory_gb: 1,
        gc: GcPreset::Default,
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

/// Launches the 1.8.9 client, waits for the fake to exit and gives back the arguments it got.
async fn run(service: &Arc<GameService>, recorder: &Arc<Recorder>) -> String {
    service
        .launch_target(LaunchTarget::Orbit189, settings(), session)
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
async fn without_a_local_build_the_published_client_is_downloaded_and_started() {
    let world = world().await;
    world.publish("0.2.0", ORBIT_A, None).await;
    let recorder = Recorder::new();
    let service = world.service(&recorder);

    let before = service.readiness_for(LaunchTarget::Orbit189).await;
    assert_eq!(before.problems, []);
    assert_eq!(before.minecraft.as_deref(), Some("1.8.9"));
    assert_eq!(before.installed, Some(false));
    assert_eq!(before.jar, None);

    let args = run(&service, &recorder).await;

    assert!(
        args.contains("net.fabricmc.loader.impl.launch.knot.KnotClient"),
        "{args}"
    );
    assert!(args.contains("--assetIndex 1.8"), "{args}");
    let shared = world.data().join("shared");
    let slashes = |text: &str| text.replace('\\', "/");
    for on_the_classpath in [
        "libraries/c/gson/2/gson-2.jar",
        "libraries/n/fabric-loader/1/fabric-loader-1.jar",
        "versions/1.8.9-orbit/1.8.9.jar",
    ] {
        let file = slashes(&shared.join(on_the_classpath).to_string_lossy());
        assert!(slashes(&args).contains(&file), "{args}");
    }
    assert_eq!(
        world.mods(),
        ["core-1.jar", "orbit-client-0.2.0+mc1.8.9.jar"]
    );
    assert_eq!(
        std::fs::read(world.mods_dir().join("orbit-client-0.2.0+mc1.8.9.jar")).unwrap(),
        ORBIT_A
    );
    let mappings = world
        .data()
        .join("instances/default/.pvpclient/intermediary/mappings/mappings.tiny");
    assert_eq!(std::fs::read(mappings).unwrap(), MAPPINGS);
    let asset = sha1_hex(ASSET);
    assert!(
        shared
            .join("assets/objects")
            .join(&asset[..2])
            .join(&asset)
            .is_file()
    );
    let after = service.readiness_for(LaunchTarget::Orbit189).await;
    assert_eq!(after.installed, Some(true));
}

#[tokio::test]
async fn a_newer_release_replaces_the_jar_and_the_old_one_goes() {
    let world = world().await;
    world.publish("0.2.0", ORBIT_A, Some(1)).await;
    world.publish("0.3.0", ORBIT_B, None).await;
    let first = Recorder::new();
    run(&world.service(&first), &first).await;

    let second = Recorder::new();
    run(&world.service(&second), &second).await;

    assert_eq!(
        world.mods(),
        ["core-1.jar", "orbit-client-0.3.0+mc1.8.9.jar"]
    );
    let kept: Vec<_> = std::fs::read_dir(world.data().join("shared/orbit"))
        .unwrap()
        .map(|entry| entry.unwrap().file_name())
        .collect();
    assert_eq!(kept, ["orbit-client-0.3.0+mc1.8.9.jar"]);
}

#[tokio::test]
async fn without_network_the_kept_jar_is_played_and_the_log_says_why() {
    let world = world().await;
    world.publish("0.2.0", ORBIT_A, Some(1)).await;
    let first = Recorder::new();
    run(&world.service(&first), &first).await;

    // The manifest is not served any more: GitHub cannot be reached.
    let second = Recorder::new();
    let service = world.service(&second);
    run(&service, &second).await;

    assert_eq!(
        world.mods(),
        ["core-1.jar", "orbit-client-0.2.0+mc1.8.9.jar"]
    );
    assert!(service.logs().iter().any(|line| {
        line.text
            .contains("could not check for a newer Orbit client")
            && line.text.contains("starting 0.2.0")
    }));
}

#[tokio::test]
async fn with_no_release_and_none_kept_nothing_starts() {
    let world = world().await;
    let recorder = Recorder::new();
    let service = world.service(&recorder);

    let error = service
        .launch_target(LaunchTarget::Orbit189, settings(), session)
        .await
        .unwrap_err();

    let GameError::ClientUnavailable { message } = &error else {
        panic!("{error:?}");
    };
    assert!(message.contains("none was downloaded before"), "{message}");
    assert!(!matches!(service.status(), GameStatus::Running { .. }));
}

#[tokio::test]
async fn a_copy_of_the_local_build_left_in_mods_is_taken_out() {
    let world = world().await;
    world.publish("0.2.0", ORBIT_A, None).await;
    std::fs::create_dir_all(world.mods_dir()).unwrap();
    std::fs::write(world.mods_dir().join("pvpclient-0.1.0+mc1.8.9.jar"), b"dev").unwrap();
    std::fs::write(world.mods_dir().join("players-own.jar"), b"own").unwrap();
    let recorder = Recorder::new();

    run(&world.service(&recorder), &recorder).await;

    assert_eq!(
        world.mods(),
        [
            "core-1.jar",
            "orbit-client-0.2.0+mc1.8.9.jar",
            "players-own.jar"
        ]
    );
}

#[tokio::test]
async fn a_pinned_file_that_does_not_match_its_hash_stops_the_launch() {
    let world = world_serving(b"something else").await;
    world.publish("0.2.0", ORBIT_A, None).await;
    let recorder = Recorder::new();
    let service = world.service(&recorder);

    let error = service
        .launch_target(LaunchTarget::Orbit189, settings(), session)
        .await
        .unwrap_err();

    assert!(
        matches!(error, GameError::DownloadCorrupt { .. }),
        "{error:?}"
    );
    assert!(
        !world
            .mods_dir()
            .join("orbit-client-0.2.0+mc1.8.9.jar")
            .exists()
    );
}

#[tokio::test]
async fn a_release_without_a_1_8_9_jar_leaves_the_kept_one_playing() {
    let world = world().await;
    world.publish("0.2.0", ORBIT_A, Some(1)).await;
    let first = Recorder::new();
    run(&world.service(&first), &first).await;

    world.publish_without_1_8_9("0.3.0").await;
    let second = Recorder::new();
    let service = world.service(&second);
    run(&service, &second).await;

    assert_eq!(
        world.mods(),
        ["core-1.jar", "orbit-client-0.2.0+mc1.8.9.jar"]
    );
    assert!(service.logs().iter().any(|line| {
        line.text.contains("has no jar for Minecraft 1.8.9") && line.text.contains("starting 0.2.0")
    }));
    // Still kept: the next launch without network plays it too.
    assert!(
        world
            .data()
            .join("shared/orbit/orbit-client-0.2.0+mc1.8.9.jar")
            .is_file()
    );
    let kept = std::fs::read_to_string(world.data().join("orbit-release-1.8.9.json")).unwrap();
    assert!(kept.contains("\"0.2.0\""), "{kept}");
}

#[tokio::test]
async fn with_no_release_for_1_8_9_and_none_kept_the_error_says_so() {
    let world = world().await;
    world.publish_without_1_8_9("0.3.0").await;
    let recorder = Recorder::new();

    let error = world
        .service(&recorder)
        .launch_target(LaunchTarget::Orbit189, settings(), session)
        .await
        .unwrap_err();

    let GameError::ClientUnavailable { message } = &error else {
        panic!("{error:?}");
    };
    assert!(
        message.contains("has no jar for Minecraft 1.8.9"),
        "{message}"
    );
}

#[tokio::test]
async fn a_jar_built_with_other_files_waits_for_a_newer_launcher() {
    let world = world().await;
    world.publish("0.2.0", ORBIT_A, Some(1)).await;
    let first = Recorder::new();
    run(&world.service(&first), &first).await;

    world
        .publish_built_with("0.3.0", ORBIT_B, None, "a-newer-launchers-pack")
        .await;
    let second = Recorder::new();
    let service = world.service(&second);
    run(&service, &second).await;

    assert_eq!(
        world.mods(),
        ["core-1.jar", "orbit-client-0.2.0+mc1.8.9.jar"]
    );
    assert!(service.logs().iter().any(|line| {
        line.text.contains("a newer launcher plays it") && line.text.contains("starting 0.2.0")
    }));
    assert_eq!(
        world
            .server
            .received_requests()
            .await
            .unwrap()
            .iter()
            .filter(|request| request.url.path().contains("v0.3.0"))
            .count(),
        0,
        "the other jar is never downloaded"
    );
}
