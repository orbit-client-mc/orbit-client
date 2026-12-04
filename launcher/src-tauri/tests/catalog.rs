//! The list of versions the window offers: what Fabric calls stable and Mojang publishes, kept for
//! when there is no network.

mod game_support;

use std::path::Path;
use std::sync::Arc;
use std::time::{Duration, Instant};

use game_support::Recorder;
use launcher_lib::game::fabric::profile::FabricEndpoints;
use launcher_lib::game::instance::Instance;
use launcher_lib::game::java::JavaSearch;
use launcher_lib::game::mojang::fetch::Endpoints;
use launcher_lib::game::service::GameService;
use launcher_lib::game::sources::LocalLayout;
use launcher_lib::game::supervisor::EventSink;
use serde_json::json;
use wiremock::matchers::{method, path};
use wiremock::{Mock, MockServer, ResponseTemplate};

fn service(root: &Path, server: &str) -> Arc<GameService> {
    let data = root.join("data");
    Arc::new(
        GameService::new(
            Recorder::new() as Arc<dyn EventSink>,
            Instance::new(data.join("instances/default")),
            LocalLayout {
                project_root: root.join("no-project"),
                gradle_home: root.join("no-gradle"),
            },
            JavaSearch::default(),
        )
        .with_fabric_endpoints(FabricEndpoints {
            meta_url: server.to_owned(),
            maven_url: format!("{server}/maven"),
        })
        .with_vanilla(
            data,
            Endpoints {
                manifest_url: format!("{server}/manifest.json"),
                assets_url: format!("{server}/objects"),
                origins: vec![server.to_owned()],
            },
        ),
    )
}

async fn serve(server: &MockServer, at: &str, body: serde_json::Value) {
    Mock::given(method("GET"))
        .and(path(at))
        .respond_with(ResponseTemplate::new(200).set_body_json(body))
        .mount(server)
        .await;
}

async fn publish(server: &MockServer) {
    let game = |version: &str, stable: bool| json!({"version": version, "stable": stable});
    serve(
        server,
        "/v2/versions/game",
        json!([
            game("26.4-snapshot-1", false),
            game("26.3", true),
            game("26.1.2", true),
            game("1.99", true),
            game("../1.20", true),
            game("1.14", true),
            game("1.13.2", true),
        ]),
    )
    .await;
    let listed: Vec<_> = [
        "26.4-snapshot-1",
        "26.3",
        "26.1.2",
        "../1.20",
        "1.14",
        "1.13.2",
    ]
    .iter()
    .map(|id| json!({"id": id, "url": "u", "sha1": "00"}))
    .collect();
    serve(server, "/manifest.json", json!({"versions": listed})).await;
}

#[tokio::test]
async fn offers_the_stable_fabric_versions_mojang_publishes_from_1_14_on() {
    let root = tempfile::tempdir().unwrap();
    let server = MockServer::start().await;
    publish(&server).await;

    let found = service(root.path(), &server.uri()).game_versions().await;

    assert_eq!(found.versions, ["26.3", "26.1.2", "1.14"]);
    assert!(found.is_complete);
}

#[tokio::test]
async fn without_a_network_offers_the_list_it_saved() {
    let root = tempfile::tempdir().unwrap();
    let server = MockServer::start().await;
    publish(&server).await;
    service(root.path(), &server.uri()).game_versions().await;
    server.reset().await;

    let found = service(root.path(), &server.uri()).game_versions().await;

    assert_eq!(found.versions, ["26.3", "26.1.2", "1.14"]);
    assert!(found.is_complete);
}

#[tokio::test]
async fn what_was_saved_is_checked_again_when_it_is_read() {
    let root = tempfile::tempdir().unwrap();
    let server = MockServer::start().await;
    let shared = root.path().join("data/shared");
    std::fs::create_dir_all(&shared).unwrap();
    std::fs::write(
        shared.join("versions.json"),
        br#"{"schema":1,"versions":["../x","1.20.1","1.8.9"]}"#,
    )
    .unwrap();

    let found = service(root.path(), &server.uri()).game_versions().await;

    assert_eq!(found.versions, ["1.20.1"]);
}

#[tokio::test]
async fn without_a_network_or_a_saved_list_offers_a_few_and_says_there_are_more() {
    let root = tempfile::tempdir().unwrap();
    let server = MockServer::start().await;

    let found = service(root.path(), &server.uri()).game_versions().await;

    assert_eq!(found.versions, ["26.1.2", "1.21.11"]);
    assert!(!found.is_complete);
}

#[tokio::test]
async fn a_network_that_hangs_gives_way_to_the_saved_list() {
    let root = tempfile::tempdir().unwrap();
    let server = MockServer::start().await;
    publish(&server).await;
    service(root.path(), &server.uri()).game_versions().await;
    server.reset().await;
    Mock::given(method("GET"))
        .respond_with(ResponseTemplate::new(200).set_delay(Duration::from_secs(25)))
        .mount(&server)
        .await;
    let asked = Instant::now();

    let found = service(root.path(), &server.uri()).game_versions().await;

    assert_eq!(found.versions, ["26.3", "26.1.2", "1.14"]);
    assert!(
        asked.elapsed() < Duration::from_secs(15),
        "{:?}",
        asked.elapsed()
    );
}
