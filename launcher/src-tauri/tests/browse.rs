//! A project's page and its versions, against a local server standing in for Modrinth.

mod game_support;

use std::sync::Arc;

use game_support::Recorder;
use launcher_lib::game::fabric::manage::ModsOpError;
use launcher_lib::game::instance::Instance;
use launcher_lib::game::java::JavaSearch;
use launcher_lib::game::service::GameService;
use launcher_lib::game::sources::LocalLayout;
use launcher_lib::game::supervisor::EventSink;
use launcher_lib::modrinth::{Channel, ModrinthEndpoints, ProjectKind};
use serde_json::{Value, json};
use wiremock::matchers::{method, path, query_param, query_param_is_missing};
use wiremock::{Mock, MockServer, ResponseTemplate};

struct World {
    _root: tempfile::TempDir,
    server: MockServer,
    service: Arc<GameService>,
}

impl World {
    async fn answer(&self, at: &str, body: &Value) {
        Mock::given(method("GET"))
            .and(path(at))
            .respond_with(ResponseTemplate::new(200).set_body_json(body))
            .mount(&self.server)
            .await;
    }

    fn file(&self, name: &str) -> String {
        format!("{}/data/AAA/images/{name}", self.server.uri())
    }

    fn page(&self, kind: &str) -> Value {
        json!({
            "id": "AAA", "project_type": kind, "title": "A Mod", "description": "short",
            "body": "# Title\n<center>long</center>", "downloads": 12, "followers": 3,
            "categories": ["optimization"], "published": "2021-01-03T00:53:34Z",
            "updated": "2026-11-25T00:08:28Z",
            "license": {"id": "LicenseRef-Polyform-Shield-1.0.0", "name": ""},
            "icon_url": "https://elsewhere.example/icon.png",
            "gallery": [
                {"url": self.file("b_350.webp"), "raw_url": self.file("b.png"), "ordering": 2,
                 "title": "Second", "description": null},
                {"url": "https://elsewhere.example/x.png", "raw_url": self.file("x.png"),
                 "ordering": 0},
                {"url": self.file("a_350.webp"), "raw_url": "https://elsewhere.example/a.png",
                 "ordering": 1, "title": "First", "description": "of two"},
            ],
        })
    }
}

async fn world() -> World {
    let server = MockServer::start().await;
    let root = tempfile::tempdir().unwrap();
    let service = GameService::new(
        Recorder::new() as Arc<dyn EventSink>,
        Instance::new(root.path().join("data/instances/default")),
        LocalLayout {
            project_root: root.path().join("no-project"),
            gradle_home: root.path().join("no-gradle"),
        },
        JavaSearch::default(),
    )
    .with_modrinth(ModrinthEndpoints {
        api_url: format!("{}/v2", server.uri()),
        files_origin: server.uri(),
    });
    World {
        _root: root,
        server,
        service: Arc::new(service),
    }
}

#[tokio::test]
async fn a_page_keeps_only_pictures_on_the_file_server_in_the_authors_order() {
    let world = world().await;
    world.answer("/v2/project/AAA", &world.page("mod")).await;

    let page = world.service.project_page("AAA").await.unwrap();

    assert_eq!(
        (page.kind, page.title.as_str()),
        (ProjectKind::Mod, "A Mod")
    );
    assert_eq!(page.body, "# Title\n<center>long</center>");
    assert_eq!(page.icon_url, None);
    assert_eq!(page.license.as_deref(), Some("Polyform-Shield-1.0.0"));
    let shown: Vec<(Option<&str>, &str, &str)> = page
        .gallery
        .iter()
        .map(|i| (i.title.as_deref(), i.url.as_str(), i.full_url.as_str()))
        .collect();
    // A full picture elsewhere falls back to the small one; a small one elsewhere drops it.
    assert_eq!(
        shown,
        [
            (
                Some("First"),
                world.file("a_350.webp").as_str(),
                world.file("a_350.webp").as_str()
            ),
            (
                Some("Second"),
                world.file("b_350.webp").as_str(),
                world.file("b.png").as_str()
            ),
        ]
    );
}

#[tokio::test]
async fn an_endless_body_is_cut() {
    let world = world().await;
    let mut page = world.page("modpack");
    page["body"] = json!("á".repeat(200_000));
    world.answer("/v2/project/AAA", &page).await;

    let page = world.service.project_page("AAA").await.unwrap();

    assert_eq!(page.kind, ProjectKind::Modpack);
    assert_eq!(page.body.chars().count(), 100_000);
}

#[tokio::test]
async fn a_page_of_another_project_or_kind_is_refused() {
    for (project, kind) in [("BBB", "mod"), ("AAA", "resourcepack")] {
        let world = world().await;
        let mut page = world.page(kind);
        page["id"] = json!(project);
        world.answer("/v2/project/AAA", &page).await;

        let outcome = world.service.project_page("AAA").await;

        assert!(
            matches!(outcome, Err(ModsOpError::InvalidResponse { .. })),
            "{project} {kind}: {outcome:?}"
        );
    }
}

#[tokio::test]
async fn a_malformed_id_is_never_asked_for() {
    let world = world().await;

    let page = world.service.project_page("../version").await;
    let versions = world.service.project_versions("a b").await;

    assert!(matches!(page, Err(ModsOpError::InvalidResponse { .. })));
    assert!(matches!(versions, Err(ModsOpError::InvalidResponse { .. })));
    assert!(world.server.received_requests().await.unwrap().is_empty());
}

fn listed(id: &str, project: &str, channel: &str, minecraft: Value, loaders: Value) -> Value {
    json!({
        "id": id, "project_id": project, "name": format!("Name {id}"), "version_number": "1.0",
        "version_type": channel, "game_versions": minecraft, "loaders": loaders,
        "date_published": "2026-11-25T00:08:28Z", "downloads": 5, "files": [],
    })
}

#[tokio::test]
async fn lists_the_fabric_versions_for_the_minecraft_the_launcher_plays() {
    let world = world().await;
    let versions = json!([
        listed(
            "NEW",
            "AAA",
            "beta",
            json!(["26.2", "26.1.2"]),
            json!(["fabric"])
        ),
        listed(
            "OLD",
            "AAA",
            "release",
            json!(["1.21.11"]),
            json!(["quilt", "fabric"])
        ),
        listed(
            "OTHER",
            "BBB",
            "release",
            json!(["26.1.2"]),
            json!(["fabric"])
        ),
        listed(
            "FORGE",
            "AAA",
            "release",
            json!(["26.1.2"]),
            json!(["forge"])
        ),
        listed(
            "ANCIENT",
            "AAA",
            "release",
            json!(["1.20.1", "23w31a"]),
            json!(["fabric"])
        ),
        listed(
            "UNPLAYABLE",
            "AAA",
            "release",
            json!(["1.12.2", "24w14a"]),
            json!(["fabric"])
        ),
        listed(
            "bad id",
            "AAA",
            "release",
            json!(["26.1.2"]),
            json!(["fabric"])
        ),
    ]);
    Mock::given(method("GET"))
        .and(path("/v2/project/AAA/version"))
        .and(query_param("loaders", r#"["fabric"]"#))
        .and(query_param_is_missing("game_versions"))
        .and(query_param("include_changelog", "false"))
        .respond_with(ResponseTemplate::new(200).set_body_json(&versions))
        .mount(&world.server)
        .await;

    let found = world.service.project_versions("AAA").await.unwrap();

    let ids: Vec<&str> = found.iter().map(|v| v.id.as_str()).collect();
    assert_eq!(ids, ["NEW", "OLD", "ANCIENT"]);
    assert_eq!(found[0].channel, Channel::Beta);
    // Only the versions the launcher can play, of those each file says it is for.
    assert_eq!(found[0].minecraft, ["26.2", "26.1.2"]);
    assert_eq!(found[1].minecraft, ["1.21.11"]);
    assert_eq!(found[2].minecraft, ["1.20.1"]);
    assert_eq!(
        (found[0].name.as_str(), found[0].downloads),
        ("Name NEW", 5)
    );
}

#[tokio::test]
async fn a_version_list_heavier_than_other_answers_is_still_read() {
    let world = world().await;
    let mut heavy = listed(
        "NEW",
        "AAA",
        "release",
        json!(["1.20.1"]),
        json!(["fabric"]),
    );
    // The biggest real modpack answers with about 6 MiB, changelogs left out.
    heavy["files"] = json!([{ "ignored": "x".repeat(7 * 1024 * 1024) }]);
    world
        .answer("/v2/project/AAA/version", &json!([heavy]))
        .await;

    let found = world.service.project_versions("AAA").await.unwrap();

    assert_eq!(found.len(), 1);
}
