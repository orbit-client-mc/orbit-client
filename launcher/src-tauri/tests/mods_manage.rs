//! Searching, adding, disabling and removing mods, against a local server standing in for Modrinth.

mod game_support;

use std::path::PathBuf;
use std::sync::Arc;

use game_support::Recorder;
use launcher_lib::game::fabric::manage::{ModFolder, ModSource, ModsOpError};
use launcher_lib::game::fabric::mods::Identity;
use launcher_lib::game::fabric::pack::{FabricPack, PackMod};
use launcher_lib::game::instance::Instance;
use launcher_lib::game::java::JavaSearch;
use launcher_lib::game::mojang::fetch::{Endpoints, sha512_hex};
use launcher_lib::game::service::GameService;
use launcher_lib::game::sources::LocalLayout;
use launcher_lib::game::supervisor::EventSink;
use launcher_lib::game::target::{LaunchTarget, PlayTarget};
use launcher_lib::modrinth::{Modrinth, ModrinthEndpoints};
use serde_json::{Value, json};
use wiremock::matchers::{method, path, query_param};
use wiremock::{Mock, MockServer, ResponseTemplate};

const ORBIT: LaunchTarget = LaunchTarget::Orbit263;
const FABRIC: LaunchTarget = LaunchTarget::FABRIC_263;

struct World {
    root: tempfile::TempDir,
    server: MockServer,
    service: Arc<GameService>,
}

impl World {
    fn dir(&self, target: LaunchTarget) -> PathBuf {
        target.instance_dir(&self.root.path().join("data"))
    }

    fn files(&self, target: LaunchTarget) -> Vec<String> {
        let mut names: Vec<String> = std::fs::read_dir(self.dir(target).join("mods"))
            .map(|entries| {
                entries
                    .map(|entry| entry.unwrap().file_name().to_string_lossy().into_owned())
                    .collect()
            })
            .unwrap_or_default();
        names.sort();
        names
    }

    async fn answer(&self, at: &str, body: &Value) {
        Mock::given(method("GET"))
            .and(path(at))
            .respond_with(ResponseTemplate::new(200).set_body_json(body))
            .mount(&self.server)
            .await;
    }

    /// A version of `project` whose only file is `file`, with `body` served as its content.
    async fn version(&self, project: &str, id: &str, file: &str, deps: Value) -> Value {
        let body = format!("jar of {id}").into_bytes();
        Mock::given(method("GET"))
            .and(path(format!("/cdn/{id}/{file}")))
            .respond_with(ResponseTemplate::new(200).set_body_bytes(body.clone()))
            .mount(&self.server)
            .await;
        json!({
            "id": id, "project_id": project, "version_number": "1.0", "version_type": "release",
            "game_versions": ["26.3"], "loaders": ["fabric"], "dependencies": deps,
            "files": [{
                "primary": true, "filename": file, "size": body.len(),
                "url": format!("{}/cdn/{id}/{file}", self.server.uri()),
                "hashes": {"sha512": sha512_hex(&body)},
            }],
        })
    }

    /// Publishes `versions` as what `project` has for Fabric on 26.3, newest first.
    async fn publish(&self, project: &str, versions: &[Value]) {
        Mock::given(method("GET"))
            .and(path(format!("/v2/project/{project}/version")))
            .and(query_param("loaders", r#"["fabric"]"#))
            .and(query_param("game_versions", r#"["26.3"]"#))
            .respond_with(ResponseTemplate::new(200).set_body_json(versions))
            .mount(&self.server)
            .await;
        for version in versions {
            let id = version["id"].as_str().unwrap();
            self.answer(&format!("/v2/version/{id}"), version).await;
        }
        self.answer(
            &format!("/v2/project/{project}"),
            &json!({"id": project, "title": format!("Title of {project}")}),
        )
        .await;
    }

    /// A project with one version and the given dependencies.
    async fn simple(&self, project: &str, deps: Value) {
        let version = self
            .version(
                project,
                &format!("{project}v1"),
                &format!("{project}.jar"),
                deps,
            )
            .await;
        self.publish(project, &[version]).await;
    }
}

fn required(project: &str) -> Value {
    json!({"dependency_type": "required", "project_id": project, "version_id": null})
}

async fn world() -> World {
    let server = MockServer::start().await;
    let root = tempfile::tempdir().unwrap();
    let data = root.path().join("data");
    let pack = FabricPack {
        minecraft: "26.3".to_owned(),
        loader: "0.20.1".to_owned(),
        main_class: "Knot".to_owned(),
        jvm_args: Vec::new(),
        libraries: Vec::new(),
        mods: vec![PackMod {
            file: "base.jar".to_owned(),
            project_id: "BASE".to_owned(),
            version_id: "basev1".to_owned(),
            url: format!("{}/cdn/base.jar", server.uri()),
            sha512: sha512_hex(b"base"),
            size: 4,
            dependency: false,
        }],
    };
    let service = GameService::new(
        Recorder::new() as Arc<dyn EventSink>,
        Instance::new(data.join("instances/default")),
        LocalLayout {
            project_root: root.path().join("no-project"),
            gradle_home: root.path().join("no-gradle"),
        },
        JavaSearch::default(),
    )
    .with_fabric_pack(pack)
    .with_modrinth(ModrinthEndpoints {
        api_url: format!("{}/v2", server.uri()),
        files_origin: server.uri(),
    })
    .with_vanilla(
        data,
        Endpoints {
            manifest_url: format!("{}/manifest.json", server.uri()),
            assets_url: format!("{}/objects", server.uri()),
            origins: vec![server.uri()],
        },
    );
    World {
        root,
        server,
        service: Arc::new(service),
    }
}

#[tokio::test]
async fn adds_a_mod_with_what_it_requires_and_records_both() {
    let world = world().await;
    world.simple("AAA", json!([required("LIB")])).await;
    world.simple("LIB", json!([])).await;

    let added = world.service.mods_install(FABRIC, "AAA").await.unwrap();

    assert_eq!(added.files, ["AAA.jar", "LIB.jar"]);
    assert_eq!(world.files(FABRIC), ["AAA.jar", "LIB.jar"]);
    let record: Value =
        serde_json::from_slice(&std::fs::read(world.dir(FABRIC).join("instance.json")).unwrap())
            .unwrap();
    assert_eq!(record["id"], "26.3-fabric");
    assert_eq!(record["mods"][0]["source"], "modrinth");
    assert_eq!(record["mods"][0]["dependency"], false);
    assert_eq!(record["mods"][1]["dependency"], true);
}

#[tokio::test]
async fn orbit_does_not_add_what_it_already_brings() {
    let world = world().await;
    // BASE is not published at all: asking Modrinth for it would fail.
    world.simple("AAA", json!([required("BASE")])).await;

    world.service.mods_install(ORBIT, "AAA").await.unwrap();

    assert_eq!(world.files(ORBIT), ["AAA.jar"]);
    assert_eq!(
        world.service.mods_install(ORBIT, "BASE").await,
        Err(ModsOpError::AlreadyInstalled)
    );
}

#[tokio::test]
async fn refuses_a_dependency_pinned_to_another_version_than_the_one_present() {
    let world = world().await;
    let pinned =
        json!([{"dependency_type": "required", "project_id": "BASE", "version_id": "basev2"}]);
    world.simple("AAA", pinned).await;

    let error = world.service.mods_install(ORBIT, "AAA").await.unwrap_err();

    assert!(
        matches!(error, ModsOpError::VersionConflict { .. }),
        "{error:?}"
    );
    assert!(world.files(ORBIT).is_empty());
}

#[tokio::test]
async fn refuses_a_mod_that_says_it_cannot_live_with_one_that_is_there() {
    let world = world().await;
    world
        .simple(
            "AAA",
            json!([{"dependency_type": "incompatible", "project_id": "BASE"}]),
        )
        .await;

    let error = world.service.mods_install(ORBIT, "AAA").await.unwrap_err();

    assert!(
        matches!(error, ModsOpError::Incompatible { .. }),
        "{error:?}"
    );
    assert!(world.files(ORBIT).is_empty());
    // Where that mod is not present there is nothing to clash with.
    world.service.mods_install(FABRIC, "AAA").await.unwrap();
}

#[tokio::test]
async fn never_writes_over_a_file_that_is_already_there() {
    for existing in ["AAA.jar", "aaa.JAR.disabled"] {
        let world = world().await;
        world.simple("AAA", json!([])).await;
        let mods = world.dir(FABRIC).join("mods");
        std::fs::create_dir_all(&mods).unwrap();
        std::fs::write(mods.join(existing), b"mine").unwrap();

        let error = world.service.mods_install(FABRIC, "AAA").await.unwrap_err();

        assert!(matches!(error, ModsOpError::NameTaken { .. }), "{error:?}");
        assert_eq!(std::fs::read(mods.join(existing)).unwrap(), b"mine");
    }
}

#[tokio::test]
async fn distrusts_what_the_answer_says_about_a_file() {
    let breakages: [(&str, Value); 9] = [
        ("url", json!("https://evil.example/AAA.jar")),
        ("filename", json!("../AAA.jar")),
        ("filename", json!("nul.jar")),
        ("filename", json!("AAA.jar:stream.jar")),
        ("filename", json!("sub/AAA.jar")),
        ("filename", json!("AAA.exe")),
        ("hashes", json!({"sha512": "abc"})),
        ("size", json!(0)),
        ("size", json!(10_000_000_000u64)),
    ];
    for (field, value) in breakages {
        let world = world().await;
        let mut version = world.version("AAA", "AAAv1", "AAA.jar", json!([])).await;
        version["files"][0][field] = value.clone();
        world.publish("AAA", &[version]).await;

        let error = world.service.mods_install(FABRIC, "AAA").await.unwrap_err();

        assert!(
            matches!(error, ModsOpError::InvalidResponse { .. }),
            "{field} {value}: {error:?}"
        );
        assert!(world.files(FABRIC).is_empty());
    }
}

#[tokio::test]
async fn content_that_does_not_match_leaves_nothing_behind() {
    let world = world().await;
    world.simple("LIB", json!([])).await;
    let mut version = world
        .version("AAA", "AAAv1", "AAA.jar", json!([required("LIB")]))
        .await;
    version["files"][0]["hashes"]["sha512"] = json!("0".repeat(128));
    world.publish("AAA", &[version]).await;

    let error = world.service.mods_install(FABRIC, "AAA").await.unwrap_err();

    assert!(matches!(error, ModsOpError::Integrity { .. }), "{error:?}");
    assert!(world.files(FABRIC).is_empty());
    assert!(world.service.mods_list(FABRIC).await.unwrap().is_empty());
}

#[tokio::test]
async fn takes_the_newest_release_over_a_newer_beta() {
    let world = world().await;
    let mut beta = world.version("AAA", "betav", "beta.jar", json!([])).await;
    beta["version_type"] = json!("beta");
    let release = world.version("AAA", "relv", "release.jar", json!([])).await;
    world.publish("AAA", &[beta, release]).await;

    world.service.mods_install(FABRIC, "AAA").await.unwrap();

    assert_eq!(world.files(FABRIC), ["release.jar"]);
}

#[tokio::test]
async fn lists_the_three_kinds_and_only_lets_the_right_ones_change() {
    let world = world().await;
    world.simple("AAA", json!([])).await;
    world.service.mods_install(ORBIT, "AAA").await.unwrap();
    std::fs::write(world.dir(ORBIT).join("mods/mine.jar"), b"mine").unwrap();

    let list = world.service.mods_list(ORBIT).await.unwrap();

    let kinds: Vec<_> = list
        .iter()
        .map(|m| {
            (
                m.file.as_str(),
                m.source,
                m.present,
                m.removable,
                m.toggleable,
            )
        })
        .collect();
    assert_eq!(
        kinds,
        [
            // Not downloaded until the first launch.
            ("base.jar", ModSource::Base, false, false, false),
            ("AAA.jar", ModSource::Modrinth, true, true, true),
            ("mine.jar", ModSource::Local, true, false, false),
        ]
    );
    assert_eq!(
        world.service.mods_remove(ORBIT, "mine.jar").await,
        Err(ModsOpError::NotAllowed)
    );
    assert_eq!(
        world
            .service
            .mods_set_enabled(ORBIT, "mine.jar", false)
            .await,
        Err(ModsOpError::NotAllowed)
    );
}

#[tokio::test]
async fn disables_enables_and_removes_what_it_added() {
    let world = world().await;
    world.simple("AAA", json!([])).await;
    world.service.mods_install(FABRIC, "AAA").await.unwrap();

    world
        .service
        .mods_set_enabled(FABRIC, "AAA.jar", false)
        .await
        .unwrap();
    assert_eq!(world.files(FABRIC), ["AAA.jar.disabled"]);
    assert!(!world.service.mods_list(FABRIC).await.unwrap()[0].enabled);

    world
        .service
        .mods_set_enabled(FABRIC, "AAA.jar", true)
        .await
        .unwrap();
    assert_eq!(world.files(FABRIC), ["AAA.jar"]);

    world.service.mods_remove(FABRIC, "AAA.jar").await.unwrap();
    assert!(world.files(FABRIC).is_empty());
    assert!(world.service.mods_list(FABRIC).await.unwrap().is_empty());
}

#[tokio::test]
async fn a_name_with_spaces_and_brackets_works_like_any_other() {
    const NAME: &str = "[Fabric] My Mod (v2) §.jar";
    let world = world().await;
    let mut version = world.version("AAA", "AAAv1", "AAA.jar", json!([])).await;
    version["files"][0]["filename"] = json!(NAME);
    world.publish("AAA", &[version]).await;

    world.service.mods_install(FABRIC, "AAA").await.unwrap();
    world
        .service
        .mods_set_enabled(FABRIC, NAME, false)
        .await
        .unwrap();

    assert_eq!(world.files(FABRIC), [format!("{NAME}.disabled")]);
    let list = world.service.mods_list(FABRIC).await.unwrap();
    assert_eq!(list.len(), 1);
    assert!(list[0].present && !list[0].enabled && list[0].toggleable && list[0].removable);

    world.service.mods_remove(FABRIC, NAME).await.unwrap();

    assert!(world.files(FABRIC).is_empty());
}

#[tokio::test]
async fn never_writes_over_a_jar_windows_takes_for_the_same_beyond_ascii() {
    let world = world().await;
    let mods = world.dir(FABRIC).join("mods");
    std::fs::create_dir_all(&mods).unwrap();
    std::fs::write(mods.join("é.jar"), b"mine").unwrap();
    let mut version = world.version("AAA", "AAAv1", "AAA.jar", json!([])).await;
    version["files"][0]["filename"] = json!("É.jar");
    world.publish("AAA", &[version]).await;

    let outcome = world.service.mods_install(FABRIC, "AAA").await;

    assert!(
        matches!(outcome, Err(ModsOpError::NameTaken { .. })),
        "{outcome:?}"
    );
    assert_eq!(std::fs::read(mods.join("é.jar")).unwrap(), b"mine");
}

/// What the list of files misses, the last look before moving a file into place still sees.
#[tokio::test]
async fn looks_at_the_place_itself_before_moving_a_file_into_it() {
    let world = world().await;
    world.simple("AAA", json!([required("LIB")])).await;
    world.simple("LIB", json!([])).await;
    let mods = world.dir(FABRIC).join("mods");
    // A folder is not listed as a mod, yet it takes the name.
    std::fs::create_dir_all(mods.join("AAA.jar")).unwrap();

    let outcome = world.service.mods_install(FABRIC, "AAA").await;

    assert_eq!(
        outcome,
        Err(ModsOpError::NameTaken {
            file: "AAA.jar".to_owned()
        })
    );
    // What had already been placed is taken back.
    assert_eq!(world.files(FABRIC), ["AAA.jar"]);
    assert!(world.service.mods_list(FABRIC).await.unwrap().is_empty());
}

const PACK: Identity<'static> = Identity {
    id: "pack-PACKID",
    minecraft: "26.3",
    mode: "modpack",
    loader: "0.19.2",
};

impl World {
    /// A modpack's folder as an install leaves it: `(file, project, enabled)` for each of its
    /// mods, with the body `pack <file>`. An empty project is one the launcher could not tell.
    fn pack_folder(&self, mods: &[(&str, &str, bool)]) -> ModFolder {
        let dir = self.root.path().join("data/instances/pack-PACKID");
        std::fs::create_dir_all(dir.join("mods")).unwrap();
        let entries: Vec<Value> = mods
            .iter()
            .map(|(file, project, enabled)| {
                let body = format!("pack {file}");
                let name = if *enabled {
                    (*file).to_owned()
                } else {
                    format!("{file}.disabled")
                };
                std::fs::write(dir.join("mods").join(name), &body).unwrap();
                json!({
                    "file": file, "source": "pack", "projectId": project,
                    "versionId": if project.is_empty() { String::new() } else { format!("{project}v0") },
                    "sha512": sha512_hex(body.as_bytes()), "enabled": enabled, "dependency": false,
                })
            })
            .collect();
        let record = json!({
            "schema": 1, "id": PACK.id, "minecraft": PACK.minecraft, "mode": PACK.mode,
            "loader": PACK.loader, "mods": entries,
        });
        std::fs::write(dir.join("instance.json"), record.to_string()).unwrap();
        ModFolder {
            dir,
            base: Vec::new(),
        }
    }

    fn modrinth(&self) -> Modrinth {
        Modrinth::new(ModrinthEndpoints {
            api_url: format!("{}/v2", self.server.uri()),
            files_origin: self.server.uri(),
        })
    }

    async fn add_to(&self, folder: &ModFolder, project: &str) -> Result<Vec<String>, ModsOpError> {
        let modrinth = self.modrinth();
        let resolution = folder
            .resolve(&modrinth, PACK.minecraft, project, None)
            .await?;
        let added = folder.apply(&modrinth, PACK, resolution).await?;
        Ok(added.files)
    }
}

fn recorded(folder: &ModFolder) -> Vec<(String, String)> {
    let record: Value =
        serde_json::from_slice(&std::fs::read(folder.dir.join("instance.json")).unwrap()).unwrap();
    assert_eq!(record["mode"], "modpack");
    record["mods"]
        .as_array()
        .unwrap()
        .iter()
        .map(|m| {
            let text = |key: &str| m[key].as_str().unwrap().to_owned();
            (text("file"), text("source"))
        })
        .collect()
}

#[tokio::test]
async fn a_mod_of_the_pack_is_switched_off_and_on_but_not_removed() {
    let world = world().await;
    let folder = world.pack_folder(&[("a b.jar", "AAA", true), ("extra.jar", "", false)]);

    let list = folder.list().unwrap();

    let seen: Vec<_> = list
        .iter()
        .map(|m| {
            (
                m.file.as_str(),
                m.source,
                m.project_id.as_deref(),
                m.enabled,
            )
        })
        .collect();
    assert_eq!(
        seen,
        [
            ("a b.jar", ModSource::Pack, Some("AAA"), true),
            ("extra.jar", ModSource::Pack, None, false),
        ]
    );
    assert!(list.iter().all(|m| m.toggleable && !m.removable));
    folder.set_enabled(PACK, "a b.jar", false).unwrap();
    folder.set_enabled(PACK, "extra.jar", true).unwrap();
    assert!(folder.dir.join("mods/a b.jar.disabled").is_file());
    assert!(folder.dir.join("mods/extra.jar").is_file());
    assert_eq!(
        folder.remove(PACK, "extra.jar"),
        Err(ModsOpError::NotAllowed)
    );
}

#[tokio::test]
async fn the_mods_of_an_installed_modpack_are_managed_like_a_targets() {
    use launcher_lib::game::modpack::record::{self, PackRecord};

    let world = world().await;
    let folder = world.pack_folder(&[("a.jar", "AAA", true)]);
    let pack = PlayTarget::parse("pack:PACKID").unwrap();
    // A folder without its pack.json is not a modpack.
    assert_eq!(
        world.service.mods_list(pack.clone()).await,
        Err(ModsOpError::NoModsForTarget)
    );
    let installed = PackRecord {
        schema: record::SCHEMA,
        id: PACK.id.to_owned(),
        name: "A Pack".to_owned(),
        project_id: "PACKID".to_owned(),
        version_id: "VER1".to_owned(),
        version_number: "1.0".to_owned(),
        minecraft: PACK.minecraft.to_owned(),
        loader_version: PACK.loader.to_owned(),
        mrpack_sha512: "a".repeat(128),
        installed_at: 0,
        icon_url: None,
        files: Vec::new(),
    };
    record::save(&folder.dir, &installed).unwrap();
    world.simple("BBB", json!([required("AAA")])).await;

    world
        .service
        .mods_install(pack.clone(), "BBB")
        .await
        .unwrap();
    world
        .service
        .mods_set_enabled(pack.clone(), "a.jar", false)
        .await
        .unwrap();

    let list = world.service.mods_list(pack).await.unwrap();
    let seen: Vec<_> = list
        .iter()
        .map(|m| (m.file.as_str(), m.source, m.enabled))
        .collect();
    assert_eq!(
        seen,
        [
            ("a.jar", ModSource::Pack, false),
            ("BBB.jar", ModSource::Modrinth, true),
        ]
    );
    assert_eq!(recorded(&folder).len(), 2);
}

#[tokio::test]
async fn what_the_pack_brings_counts_as_installed() {
    let world = world().await;
    let folder = world.pack_folder(&[("a.jar", "AAA", true), ("unknown.jar", "", true)]);
    // AAA is not published: asking Modrinth for it would fail.
    world.simple("BBB", json!([required("AAA")])).await;

    assert_eq!(
        world.add_to(&folder, "AAA").await,
        Err(ModsOpError::AlreadyInstalled)
    );
    assert_eq!(world.add_to(&folder, "BBB").await.unwrap(), ["BBB.jar"]);
    assert_eq!(
        recorded(&folder),
        [
            ("a.jar".to_owned(), "pack".to_owned()),
            ("unknown.jar".to_owned(), "pack".to_owned()),
            ("BBB.jar".to_owned(), "modrinth".to_owned()),
        ]
    );
}

#[tokio::test]
async fn a_name_a_missing_file_left_free_ends_up_with_one_entry() {
    let world = world().await;
    let folder = world.pack_folder(&[("NEW.jar", "OLD", true)]);
    std::fs::remove_file(folder.dir.join("mods/NEW.jar")).unwrap();
    world.simple("NEW", json!([])).await;

    world.add_to(&folder, "NEW").await.unwrap();

    assert_eq!(
        recorded(&folder),
        [("NEW.jar".to_owned(), "modrinth".to_owned())]
    );
    let list = folder.list().unwrap();
    assert_eq!(list.len(), 1);
    assert!(list[0].removable);
}

#[tokio::test]
async fn removing_a_file_the_player_changed_forgets_it_but_keeps_it() {
    let world = world().await;
    world.simple("AAA", json!([])).await;
    world.service.mods_install(FABRIC, "AAA").await.unwrap();
    std::fs::write(world.dir(FABRIC).join("mods/AAA.jar"), b"patched").unwrap();

    let removed = world.service.mods_remove(FABRIC, "AAA.jar").await.unwrap();

    assert!(removed.kept_file);
    assert_eq!(world.files(FABRIC), ["AAA.jar"]);
    let list = world.service.mods_list(FABRIC).await.unwrap();
    assert_eq!(list[0].source, ModSource::Local);
}

#[tokio::test]
async fn says_when_something_it_needs_is_disabled() {
    let world = world().await;
    world.simple("LIB", json!([])).await;
    world.simple("AAA", json!([required("LIB")])).await;
    world.service.mods_install(FABRIC, "LIB").await.unwrap();
    world
        .service
        .mods_set_enabled(FABRIC, "LIB.jar", false)
        .await
        .unwrap();

    let added = world.service.mods_install(FABRIC, "AAA").await.unwrap();

    assert_eq!(added.disabled_dependencies, ["LIB.jar"]);
}

#[tokio::test]
async fn only_the_fabric_targets_take_mods() {
    let world = world().await;
    for target in [LaunchTarget::VANILLA_263, LaunchTarget::Orbit189] {
        assert_eq!(
            world.service.mods_install(target, "AAA").await,
            Err(ModsOpError::NoModsForTarget)
        );
    }
}

#[tokio::test]
async fn searches_fabric_mods_for_the_version_and_drops_foreign_icons() {
    let world = world().await;
    let hit = |id: &str, icon: String| {
        json!({"project_id": id, "slug": id, "title": id, "author": "someone",
               "description": "<b>text</b>", "downloads": 7, "icon_url": icon})
    };
    let hits = json!({"total_hits": 2, "offset": 0, "limit": 20, "hits": [
        hit("AAA", format!("{}/icon.png", world.server.uri())),
        hit("BBB", "https://evil.example/icon.png".to_owned()),
    ]});
    Mock::given(method("GET"))
        .and(path("/v2/search"))
        .and(query_param(
            "facets",
            r#"[["project_type:mod"],["categories:fabric"],["versions:26.3"],["client_side:required","client_side:optional"]]"#,
        ))
        .and(query_param("query", "so"))
        .respond_with(ResponseTemplate::new(200).set_body_json(hits))
        .mount(&world.server)
        .await;

    let page = world.service.mods_search(FABRIC, "so", 0).await.unwrap();

    assert_eq!(page.total, 2);
    assert!(page.hits[0].icon_url.is_some());
    assert_eq!(page.hits[1].icon_url, None);
}

/// One file for Fabric and NeoForge shares one list of requirements, as Zoomify's does.
#[tokio::test]
async fn skips_what_a_file_for_several_loaders_asks_of_another_loader() {
    let world = world().await;
    let mut shared = world
        .version("AAA", "AAAv1", "AAA.jar", json!([required("FORGEONLY")]))
        .await;
    shared["loaders"] = json!(["fabric", "neoforge"]);
    world.publish("AAA", &[shared]).await;
    // Nothing for Fabric, and the project does not support it at all.
    world
        .answer("/v2/project/FORGEONLY/version", &json!([]))
        .await;
    world
        .answer(
            "/v2/project/FORGEONLY",
            &json!({"title": "Forge only", "loaders": ["forge", "neoforge"]}),
        )
        .await;

    let added = world.service.mods_install(FABRIC, "AAA").await.unwrap();

    assert_eq!(added.files, ["AAA.jar"]);
}

#[tokio::test]
async fn still_refuses_a_requirement_that_only_lacks_this_version() {
    let world = world().await;
    let mut shared = world
        .version("AAA", "AAAv1", "AAA.jar", json!([required("LATE")]))
        .await;
    shared["loaders"] = json!(["fabric", "neoforge"]);
    world.publish("AAA", &[shared]).await;
    world.answer("/v2/project/LATE/version", &json!([])).await;
    world
        .answer(
            "/v2/project/LATE",
            &json!({"title": "Late", "loaders": ["fabric"]}),
        )
        .await;
    // A file only for Fabric means every requirement is for Fabric.
    world.simple("BBB", json!([required("GONE")])).await;
    world.publish("GONE", &[]).await;

    assert_eq!(
        world.service.mods_install(FABRIC, "AAA").await,
        Err(ModsOpError::NoCompatibleVersion {
            name: "Late".to_owned()
        })
    );
    assert!(matches!(
        world.service.mods_install(FABRIC, "BBB").await,
        Err(ModsOpError::NoCompatibleVersion { .. })
    ));
    assert!(world.files(FABRIC).is_empty());
}

/// A game keeps its log open, also one started by another copy of the launcher or before this one
/// was reopened. It also holds its jars, so they stay as they are; adding one touches none of them,
/// and the game loads it the next time. Windows only: the log is how a game in use is noticed.
#[cfg(windows)]
#[tokio::test]
async fn a_game_in_use_takes_new_mods_but_keeps_the_ones_it_has() {
    let world = world().await;
    world.simple("AAA", json!([])).await;
    world.simple("BBB", json!([])).await;
    world.service.mods_install(FABRIC, "AAA").await.unwrap();
    let log = world.dir(FABRIC).join("logs/latest.log");
    std::fs::create_dir_all(log.parent().unwrap()).unwrap();
    std::fs::write(&log, "started").unwrap();
    let running_game = std::fs::OpenOptions::new().append(true).open(&log).unwrap();

    world.service.mods_install(FABRIC, "BBB").await.unwrap();
    let record = std::fs::read(world.dir(FABRIC).join("instance.json")).unwrap();
    let toggle = world
        .service
        .mods_set_enabled(FABRIC, "AAA.jar", false)
        .await;
    let remove = world.service.mods_remove(FABRIC, "AAA.jar").await;

    assert_eq!(toggle, Err(ModsOpError::Busy));
    assert_eq!(remove, Err(ModsOpError::Busy));
    assert_eq!(world.files(FABRIC), ["AAA.jar", "BBB.jar"]);
    assert_eq!(
        std::fs::read(world.dir(FABRIC).join("instance.json")).unwrap(),
        record
    );
    drop(running_game);
    world.service.mods_remove(FABRIC, "AAA.jar").await.unwrap();
}

#[tokio::test]
async fn says_busy_instead_of_waiting_while_another_launcher_installs() {
    let world = world().await;
    world.simple("AAA", json!([])).await;
    let shared = world.root.path().join("data/shared");
    std::fs::create_dir_all(&shared).unwrap();
    let other_launcher = std::fs::File::create(shared.join(".lock")).unwrap();
    other_launcher.try_lock().unwrap();

    let outcome = tokio::time::timeout(
        std::time::Duration::from_secs(5),
        world.service.mods_install(FABRIC, "AAA"),
    )
    .await;

    assert_eq!(outcome.expect("it must not wait"), Err(ModsOpError::Busy));
    assert!(world.files(FABRIC).is_empty());
}

#[tokio::test]
async fn does_not_rename_a_file_the_player_replaced() {
    let world = world().await;
    world.simple("AAA", json!([])).await;
    world.service.mods_install(FABRIC, "AAA").await.unwrap();
    let path = world.dir(FABRIC).join("mods/AAA.jar");
    std::fs::write(&path, "my own build").unwrap();

    let toggle = world
        .service
        .mods_set_enabled(FABRIC, "AAA.jar", false)
        .await;

    assert_eq!(toggle, Err(ModsOpError::NotAllowed));
    assert_eq!(world.files(FABRIC), ["AAA.jar"]);
}

#[tokio::test]
async fn a_jar_with_a_disabled_twin_is_listed_as_running() {
    let world = world().await;
    let mods = world.dir(FABRIC).join("mods");
    std::fs::create_dir_all(&mods).unwrap();
    std::fs::write(mods.join("x.jar"), "new").unwrap();
    std::fs::write(mods.join("x.jar.disabled"), "old").unwrap();

    // Also when the two differ in case, which sorts the other way round.
    std::fs::write(mods.join("y.jar"), "new").unwrap();
    std::fs::write(mods.join("Y.jar.disabled"), "old").unwrap();

    let listed = world.service.mods_list(FABRIC).await.unwrap();

    assert_eq!(listed.len(), 2);
    assert!(listed.iter().all(|listed| listed.enabled), "{listed:?}");
}

#[tokio::test]
async fn asks_once_for_a_requirement_repeated_many_times() {
    let world = world().await;
    let again = json!({"dependency_type": "required", "project_id": null, "version_id": "LIBv1"});
    world.simple("AAA", Value::Array(vec![again; 500])).await;
    let library = world.version("LIB", "LIBv1", "LIB.jar", json!([])).await;
    Mock::given(method("GET"))
        .and(path("/v2/version/LIBv1"))
        .respond_with(ResponseTemplate::new(200).set_body_json(&library))
        .expect(1)
        .mount(&world.server)
        .await;

    let added = world.service.mods_install(FABRIC, "AAA").await.unwrap();

    assert_eq!(added.files, ["AAA.jar", "LIB.jar"]);
}

#[tokio::test]
async fn gives_up_on_an_endless_list_of_requirements() {
    let world = world().await;
    let many = (0..500)
        .map(|n| json!({"dependency_type": "required", "project_id": "BASE", "version_id": format!("v{n}")}))
        .collect();
    world.simple("AAA", Value::Array(many)).await;

    // BASE is present in Orbit, at another version than any of these.
    let outcome = world.service.mods_install(ORBIT, "AAA").await;

    assert!(
        matches!(
            outcome,
            Err(ModsOpError::TooMany | ModsOpError::VersionConflict { .. })
        ),
        "{outcome:?}"
    );
    assert!(world.files(ORBIT).is_empty());
}

/// Two versions of AAA, the newer first.
async fn two_versions(world: &World) {
    let newer = world.version("AAA", "AAAv2", "AAA-2.jar", json!([])).await;
    let older = world.version("AAA", "AAAv1", "AAA-1.jar", json!([])).await;
    world.publish("AAA", &[newer, older]).await;
}

#[tokio::test]
async fn adds_the_version_the_player_chose_instead_of_the_newest() {
    let world = world().await;
    two_versions(&world).await;

    let added = world
        .service
        .mods_install_version(FABRIC, "AAA", Some("AAAv1"))
        .await
        .unwrap();

    assert_eq!(added.files, ["AAA-1.jar"]);
    assert_eq!(world.files(FABRIC), ["AAA-1.jar"]);
    let listed = world.service.mods_list(FABRIC).await.unwrap();
    assert_eq!(listed[0].version_id.as_deref(), Some("AAAv1"));
}

#[tokio::test]
async fn a_chosen_version_must_be_of_that_project() {
    let world = world().await;
    world.simple("AAA", json!([])).await;
    world.simple("BBB", json!([])).await;

    for version in ["BBBv1", "../AAAv1"] {
        let outcome = world
            .service
            .mods_install_version(FABRIC, "AAA", Some(version))
            .await;

        assert!(
            matches!(outcome, Err(ModsOpError::InvalidResponse { .. })),
            "{version}: {outcome:?}"
        );
    }
    assert!(world.files(FABRIC).is_empty());
}

#[tokio::test]
async fn a_chosen_version_must_be_for_the_minecraft_of_the_target() {
    let world = world().await;
    let mut other = world.version("AAA", "AAAv1", "AAA.jar", json!([])).await;
    other["game_versions"] = json!(["1.21.11"]);
    world.publish("AAA", &[other]).await;

    let outcome = world
        .service
        .mods_install_version(FABRIC, "AAA", Some("AAAv1"))
        .await;

    assert!(
        matches!(outcome, Err(ModsOpError::InvalidResponse { .. })),
        "{outcome:?}"
    );
    assert!(world.files(FABRIC).is_empty());
}

#[tokio::test]
async fn a_chosen_beta_is_not_reported_as_a_fallback_but_its_requirement_is() {
    let world = world().await;
    let mut library = world.version("LIB", "LIBv1", "LIB.jar", json!([])).await;
    library["version_type"] = json!("beta");
    world.publish("LIB", &[library]).await;
    let mut beta = world
        .version("AAA", "AAAv1", "AAA.jar", json!([required("LIB")]))
        .await;
    beta["version_type"] = json!("beta");
    world.publish("AAA", &[beta]).await;

    let added = world
        .service
        .mods_install_version(FABRIC, "AAA", Some("AAAv1"))
        .await
        .unwrap();

    assert_eq!(added.prereleases, ["LIB.jar"]);
}

#[tokio::test]
async fn takes_mods_for_any_fabric_version_before_its_game_is_downloaded() {
    let world = world().await;
    let mut version = world.version("AAA", "AAA1", "AAA.jar", json!([])).await;
    version["game_versions"] = json!(["1.20.1"]);
    Mock::given(method("GET"))
        .and(path("/v2/project/AAA/version"))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!([version])))
        .mount(&world.server)
        .await;
    let target = PlayTarget::parse("1.20.1-fabric").expect("1.20.1 with Fabric");

    world
        .service
        .mods_install(target.clone(), "AAA")
        .await
        .unwrap();

    let folder = world.root.path().join("data/instances/1.20.1-fabric");
    assert!(folder.join("mods/AAA.jar").is_file());
    let listed = world.service.mods_list(target).await.unwrap();
    assert_eq!(listed.len(), 1);
    let requests = world.server.received_requests().await.unwrap();
    let asked: Vec<String> = requests
        .iter()
        .flat_map(|request| request.url.query_pairs())
        .filter(|(key, _)| key == "game_versions")
        .map(|(_, value)| value.into_owned())
        .collect();
    assert!(!asked.is_empty());
    assert!(
        asked.iter().all(|value| value == r#"["1.20.1"]"#),
        "{asked:?}"
    );
}

#[tokio::test]
async fn vanilla_takes_no_mods_on_any_version() {
    let world = world().await;
    let target = PlayTarget::parse("1.20.1-vanilla").expect("1.20.1 vanilla");

    let listed = world.service.mods_list(target).await;

    assert_eq!(listed, Err(ModsOpError::NoModsForTarget));
}

#[tokio::test]
async fn adding_a_mod_to_orbit_first_brings_over_the_previous_folder() {
    let world = world().await;
    world.simple("AAA", json!([])).await;
    let previous = world.dir(ORBIT).with_file_name("26.1.2-orbit");
    std::fs::create_dir_all(&previous).unwrap();
    std::fs::write(previous.join("options.txt"), "fov:1.0").unwrap();

    world.service.mods_install(ORBIT, "AAA").await.unwrap();

    let options = std::fs::read_to_string(world.dir(ORBIT).join("options.txt"));
    assert_eq!(options.unwrap(), "fov:1.0");
    assert_eq!(world.files(ORBIT), ["AAA.jar"]);
}
