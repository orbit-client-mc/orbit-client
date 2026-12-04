//! Installing a modpack from end to end against a local server standing in for Modrinth and
//! Fabric. The packs are made here; nothing real is downloaded.

mod game_support;
mod modpack_support;

use std::path::Path;
use std::sync::Arc;
use std::time::Duration;

use launcher_lib::game::fabric::manage::ModSource;
use launcher_lib::game::modpack::error::PackError;
use launcher_lib::game::modpack::install::PackStage;
use launcher_lib::game::modpack::record::{self, Origin, RecordError};
use launcher_lib::game::mojang::fetch::sha512_hex;
use launcher_lib::game::service::GameService;
use launcher_lib::game::target::PlayTarget;
use modpack_support::*;
use serde_json::{Value, json};

#[tokio::test(flavor = "multi_thread")]
async fn installs_what_the_pack_says_where_it_says() {
    let shop = Shop::open().await;
    let files = [
        shop.indexed("mods/sodium.jar", "AAAA", b"sodium", "required")
            .await,
        shop.indexed("mods/extra.jar", "BBBB", b"extra", "optional")
            .await,
        shop.indexed("mods/server.jar", "CCCC", b"server", "unsupported")
            .await,
        shop.indexed("config/replaced.txt", "DDDD", b"from the index", "required")
            .await,
    ];
    let pack = mrpack(
        &files,
        &[
            ("overrides/config/replaced.txt", b"from overrides"),
            ("overrides/config/both.txt", b"overrides"),
            ("client-overrides/config/both.txt", b"client overrides"),
            ("server-overrides/config/server.txt", b"server"),
            ("overrides/mods/bundled one [1].jar", b"bundled"),
            ("overrides/saves/World/level.dat", b"a world"),
            ("overrides/setup.exe", b"not run"),
            ("overrides/instance.json", b"not the pack's to write"),
        ],
    );
    let mrpack_hash = sha512_hex(&pack);
    shop.publish(ID, pack).await;
    let service = shop.service("21.0.2");
    let (seen, progress) = collect();

    let installed = service
        .packs_install(ID, MINECRAFT, &progress)
        .await
        .unwrap();
    // The click-to-run file and the one that is the launcher's to write.
    assert_eq!(installed.skipped_files, 2);
    let summary = installed.pack;

    let dir = shop.pack_dir();
    assert_eq!(read(&dir, "mods/sodium.jar"), "sodium");
    assert_eq!(read(&dir, "mods/extra.jar.disabled"), "extra");
    assert_eq!(read(&dir, "mods/bundled one [1].jar"), "bundled");
    assert_eq!(read(&dir, "config/replaced.txt"), "from overrides");
    assert_eq!(read(&dir, "config/both.txt"), "client overrides");
    assert_eq!(read(&dir, "saves/World/level.dat"), "a world");
    for absent in [
        "mods/extra.jar",
        "mods/server.jar",
        "config/server.txt",
        "setup.exe",
        ".pvpclient",
        "modrinth.index.json",
    ] {
        assert!(!dir.join(absent).exists(), "{absent}");
    }
    assert!(!shop.staging().exists());
    // What an override replaces is not downloaded at all.
    assert!(
        !shop
            .paths_asked()
            .await
            .iter()
            .any(|p| p.contains("/DDDD/"))
    );

    let record = record::load(&dir, ID).unwrap();
    assert_eq!(
        (record.id.as_str(), record.name.as_str()),
        ("pack-PACKID", "A Fine Pack")
    );
    assert_eq!(
        (record.version_id.as_str(), record.version_number.as_str()),
        ("VER2", "2.0")
    );
    assert_eq!(
        (record.minecraft.as_str(), record.loader_version.as_str()),
        (MINECRAFT, LOADER)
    );
    assert_eq!(record.mrpack_sha512, mrpack_hash);
    assert_eq!(record.icon_url.as_deref(), Some(ICON));
    assert!(record.installed_at > 0);
    let mut recorded: Vec<(&str, Origin, &str)> = record
        .files
        .iter()
        .map(|f| (f.path.as_str(), f.origin, f.sha512.as_str()))
        .collect();
    recorded.sort_by_key(|(path, _, _)| *path);
    let expected = [
        (
            "config/both.txt",
            Origin::ClientOverrides,
            "client overrides",
        ),
        ("config/replaced.txt", Origin::Overrides, "from overrides"),
        ("mods/bundled one [1].jar", Origin::Overrides, "bundled"),
        ("mods/extra.jar", Origin::Index, "extra"),
        ("mods/sodium.jar", Origin::Index, "sodium"),
    ]
    .map(|(path, origin, body)| (path, origin, sha512_hex(body.as_bytes())));
    // The saved world is the player's: it is not in the list.
    assert_eq!(
        recorded,
        expected
            .iter()
            .map(|(path, origin, hash)| (*path, *origin, hash.as_str()))
            .collect::<Vec<_>>()
    );

    let instance: Value = serde_json::from_str(&read(&dir, "instance.json")).unwrap();
    assert_eq!(
        (&instance["id"], &instance["mode"], &instance["loader"]),
        (&json!("pack-PACKID"), &json!("modpack"), &json!(LOADER))
    );
    let mut mods: Vec<(String, String, String, bool)> = instance["mods"]
        .as_array()
        .unwrap()
        .iter()
        .map(|m| {
            assert_eq!(m["source"], "pack");
            (
                m["file"].as_str().unwrap().to_owned(),
                m["projectId"].as_str().unwrap().to_owned(),
                m["versionId"].as_str().unwrap().to_owned(),
                m["enabled"].as_bool().unwrap(),
            )
        })
        .collect();
    mods.sort();
    let entry = |file: &str, project: &str, version: &str, enabled| {
        (
            file.to_owned(),
            project.to_owned(),
            version.to_owned(),
            enabled,
        )
    };
    assert_eq!(
        mods,
        [
            entry("bundled one [1].jar", "", "", true),
            entry("extra.jar", "BBBB", "BBBBv1", false),
            entry("sodium.jar", "AAAA", "AAAAv1", true),
        ]
    );

    let shared = shop.data().join("shared");
    assert!(shared.join("loaders/fabric/1.21.11/0.19.2.json").is_file());
    assert!(
        shared
            .join("libraries/net/fabricmc/fabric-loader/0.19.2/fabric-loader-0.19.2.jar")
            .is_file()
    );

    assert_eq!(
        (summary.id.as_str(), summary.name.as_deref()),
        (ID, Some("A Fine Pack"))
    );
    assert_eq!(summary.problem, None);
    assert_eq!(service.packs_list().await.unwrap(), [summary]);
    let listed = service
        .mods_list(PlayTarget::parse("pack:PACKID").unwrap())
        .await
        .unwrap();
    assert_eq!(listed.len(), 3);
    assert!(listed.iter().all(|m| m.source == ModSource::Pack));

    let seen = seen.lock().unwrap();
    let mut stages: Vec<PackStage> = seen.iter().map(|p| p.stage).collect();
    stages.dedup();
    assert_eq!(
        stages,
        [PackStage::Pack, PackStage::Files, PackStage::Extracting]
    );
    let files_done = seen
        .iter()
        .rev()
        .find(|p| p.stage == PackStage::Files)
        .unwrap();
    assert_eq!(files_done.done_bytes, files_done.total_bytes);
    assert_eq!(files_done.total_bytes, "sodiumextra".len() as u64);
}

#[tokio::test]
async fn a_file_that_is_not_what_the_index_says_leaves_nothing_behind() {
    let shop = Shop::open().await;
    let mut wrong = shop
        .indexed("mods/one.jar", "AAAA", b"one", "required")
        .await;
    wrong["hashes"]["sha512"] = json!(sha512_hex(b"something else"));
    shop.publish(ID, mrpack(&[wrong], &[])).await;

    let outcome = shop
        .service("21.0.2")
        .packs_install(ID, MINECRAFT, &quiet)
        .await;

    assert!(
        matches!(outcome, Err(PackError::Integrity { .. })),
        "{outcome:?}"
    );
    nothing_was_installed(&shop);
}

#[tokio::test]
async fn a_pack_that_reaches_outside_its_folder_is_refused_whole() {
    let shop = Shop::open().await;
    let one = shop
        .indexed("mods/one.jar", "AAAA", b"one", "required")
        .await;
    shop.publish(ID, mrpack(&[one], &[("overrides/../outside.txt", b"x")]))
        .await;

    let outcome = shop
        .service("21.0.2")
        .packs_install(ID, MINECRAFT, &quiet)
        .await;

    assert!(
        matches!(outcome, Err(PackError::InvalidPack { .. })),
        "{outcome:?}"
    );
    nothing_was_installed(&shop);
    assert!(!shop.data().join("instances/outside.txt").exists());
    // Refused before any of its files were fetched.
    assert!(
        !shop
            .paths_asked()
            .await
            .iter()
            .any(|p| p.contains("/AAAA/"))
    );
}

#[tokio::test]
async fn files_whose_names_look_like_temporaries_do_not_get_in_each_others_way() {
    let shop = Shop::open().await;
    let files = [
        shop.indexed("config/a", "AAAA", b"the first", "required")
            .await,
        shop.indexed("config/a.part", "BBBB", b"the second", "required")
            .await,
    ];
    shop.publish(ID, mrpack(&files, &[])).await;

    shop.service("21.0.2")
        .packs_install(ID, MINECRAFT, &quiet)
        .await
        .unwrap();

    assert_eq!(read(&shop.pack_dir(), "config/a"), "the first");
    assert_eq!(read(&shop.pack_dir(), "config/a.part"), "the second");
}

#[tokio::test]
async fn an_installed_pack_is_not_installed_over() {
    let shop = Shop::open().await;
    shop.publish_small(ID).await;
    let service = shop.service("21.0.2");
    service.packs_install(ID, MINECRAFT, &quiet).await.unwrap();
    std::fs::write(shop.pack_dir().join("mine.txt"), "mine").unwrap();
    let asked = shop.paths_asked().await.len();

    let again = service.packs_install(ID, MINECRAFT, &quiet).await;

    assert_eq!(again.unwrap_err(), PackError::AlreadyInstalled);
    assert_eq!(shop.paths_asked().await.len(), asked);
    assert_eq!(read(&shop.pack_dir(), "mine.txt"), "mine");
}

#[tokio::test]
async fn a_folder_without_a_usable_record_stops_the_install_before_any_download() {
    let shop = Shop::open().await;
    shop.publish_small(ID).await;
    let service = shop.service("21.0.2");
    std::fs::create_dir_all(shop.pack_dir().join("mods")).unwrap();
    std::fs::write(shop.pack_dir().join("mods/kept.jar"), "kept").unwrap();
    std::fs::write(shop.pack_dir().join("pack.json"), "{ not json").unwrap();
    let in_the_way = PackError::FolderInTheWay {
        folder: shop.pack_dir().to_string_lossy().into_owned(),
    };

    let listed = service.packs_list().await.unwrap();
    // The second time, the damaged record has already been set aside.
    for _ in 0..2 {
        let outcome = service.packs_install(ID, MINECRAFT, &quiet).await;
        assert_eq!(outcome.unwrap_err(), in_the_way);
    }

    assert_eq!(read(&shop.pack_dir(), "mods/kept.jar"), "kept");
    assert!(shop.paths_asked().await.is_empty());
    // It is listed as damaged, so that it can be removed.
    assert_eq!(listed.len(), 1);
    assert_eq!(listed[0].id, ID);
    assert_eq!(listed[0].name, None);
    assert_eq!(listed[0].problem, Some(RecordError::Corrupt));
    let listed = service.packs_list().await.unwrap();
    assert_eq!(listed[0].problem, Some(RecordError::Missing));
}

#[tokio::test]
async fn an_id_that_differs_only_in_case_does_not_touch_the_other_pack() {
    let shop = Shop::open().await;
    shop.publish_small(ID).await;
    shop.publish_small("packid").await;
    let service = shop.service("21.0.2");
    service.packs_install(ID, MINECRAFT, &quiet).await.unwrap();
    let asked = shop.paths_asked().await.len();

    let twin = service.packs_install("packid", MINECRAFT, &quiet).await;

    assert!(
        matches!(twin, Err(PackError::FolderInTheWay { .. })),
        "{twin:?}"
    );
    assert_eq!(shop.paths_asked().await.len(), asked);
    let listed = service.packs_list().await.unwrap();
    assert_eq!(listed.len(), 1);
    assert_eq!((listed[0].id.as_str(), listed[0].problem), (ID, None));
}

#[tokio::test]
async fn without_the_right_java_nothing_is_asked_for() {
    let shop = Shop::open().await;
    shop.publish_small(ID).await;

    let outcome = shop
        .service("25.0.1")
        .packs_install(ID, MINECRAFT, &quiet)
        .await;

    assert_eq!(outcome.unwrap_err(), PackError::JavaNotFound { major: 21 });
    assert!(shop.paths_asked().await.is_empty());
}

#[tokio::test]
async fn refuses_a_version_of_minecraft_or_an_id_it_cannot_use() {
    let shop = Shop::open().await;
    let service = shop.service("21.0.2");

    let old = service.packs_install(ID, "1.13.2", &quiet).await;
    let bad = service.packs_install("../outside", MINECRAFT, &quiet).await;

    assert_eq!(
        old.unwrap_err(),
        PackError::UnsupportedMinecraft {
            minecraft: "1.13.2".to_owned()
        }
    );
    assert!(
        matches!(bad, Err(PackError::InvalidResponse { .. })),
        "{bad:?}"
    );
    assert!(shop.paths_asked().await.is_empty());
}

#[tokio::test]
async fn a_pack_without_a_version_for_that_minecraft_says_so() {
    let shop = Shop::open().await;
    shop.publish_versions(ID, json!([])).await;

    let outcome = shop
        .service("21.0.2")
        .packs_install(ID, MINECRAFT, &quiet)
        .await;

    assert_eq!(outcome.unwrap_err(), PackError::NoCompatibleVersion);
    nothing_was_installed(&shop);
}

#[tokio::test]
async fn only_a_mrpack_of_a_reasonable_size_from_the_file_server_is_downloaded() {
    let shop = Shop::open().await;
    let url = format!("{}/pack", shop.server.uri());
    for (project, file, size, from) in [
        ("JARFILE", "a.jar", 10_u64, url.clone()),
        ("HUGE", "a.mrpack", 257 * 1024 * 1024, url.clone()),
        (
            "AWAY",
            "a.mrpack",
            10,
            "https://example.org/a.mrpack".to_owned(),
        ),
    ] {
        let version = json!({
            "id": "VER2", "project_id": project, "version_number": "2.0",
            "version_type": "release", "game_versions": [MINECRAFT], "loaders": ["fabric"],
            "files": [{"primary": true, "filename": file, "size": size, "url": from,
                       "hashes": {"sha512": "a".repeat(128)}}],
        });
        shop.publish_versions(project, json!([version])).await;

        let outcome = shop
            .service("21.0.2")
            .packs_install(project, MINECRAFT, &quiet)
            .await;

        assert!(
            matches!(outcome, Err(PackError::InvalidResponse { .. })),
            "{project}: {outcome:?}"
        );
    }
    assert!(!shop.paths_asked().await.iter().any(|p| p == "/pack"));
}

#[tokio::test(flavor = "multi_thread")]
async fn cancelling_leaves_nothing_and_the_download_never_blocks_the_game() {
    let shop = Shop::open().await;
    let slow = shop
        .indexed_after("mods/slow.jar", "AAAA", b"slow", "required", STALLED)
        .await;
    shop.publish(ID, mrpack(&[slow], &[])).await;
    let service = shop.service("21.0.2");
    assert!(!service.packs_install_cancel());

    let running = start(&service, ID);
    shop.wait_for_request("/data/AAAA/").await;
    // The shared folder is free while the pack downloads, so something else can start.
    drop(lock_shared(&shop.data()));
    assert!(service.packs_install_cancel());

    let outcome = tokio::time::timeout(WAIT, running).await.unwrap().unwrap();
    assert_eq!(outcome, Err(PackError::Cancelled));
    nothing_was_installed(&shop);
    assert!(!service.packs_install_cancel());
}

#[tokio::test(flavor = "multi_thread")]
async fn only_one_pack_is_installed_at_a_time() {
    let shop = Shop::open().await;
    let slow = shop
        .indexed_after("mods/slow.jar", "AAAA", b"slow", "required", STALLED)
        .await;
    shop.publish(ID, mrpack(&[slow], &[])).await;
    shop.publish_small("OTHER").await;
    let service = shop.service("21.0.2");
    let running = start(&service, ID);
    shop.wait_for_request("/data/AAAA/").await;

    let here = service.packs_install("OTHER", MINECRAFT, &quiet).await;
    // Another launcher, installing the same pack.
    let elsewhere = shop
        .service("21.0.2")
        .packs_install(ID, MINECRAFT, &quiet)
        .await;

    assert_eq!(here.unwrap_err(), PackError::Busy);
    assert_eq!(elsewhere.unwrap_err(), PackError::Busy);
    assert!(
        shop.staging().is_dir(),
        "the one that runs keeps its folder"
    );
    service.packs_install_cancel();
    let _ = running.await.unwrap();
    service
        .packs_install("OTHER", MINECRAFT, &quiet)
        .await
        .unwrap();
}

#[tokio::test]
async fn what_an_interrupted_install_left_is_thrown_away() {
    let shop = Shop::open().await;
    shop.publish_small(ID).await;
    std::fs::create_dir_all(shop.staging().join("mods")).unwrap();
    std::fs::write(shop.staging().join("mods/old.jar"), "old").unwrap();

    shop.service("21.0.2")
        .packs_install(ID, MINECRAFT, &quiet)
        .await
        .unwrap();

    assert!(!shop.pack_dir().join("mods/old.jar").exists());
    assert!(shop.pack_dir().join("mods/one.jar").is_file());
}

#[tokio::test(flavor = "multi_thread")]
async fn publishing_waits_for_the_shared_folder_and_can_still_be_cancelled() {
    let shop = Shop::open().await;
    shop.publish_small(ID).await;
    let service = shop.service("21.0.2");
    let _held = lock_shared(&shop.data());

    let running = start(&service, ID);
    wait_until("the pack is ready", || {
        shop.staging().join("pack.json").is_file()
    })
    .await;
    tokio::time::sleep(Duration::from_millis(300)).await;
    assert!(!shop.pack_dir().exists());
    assert!(service.packs_install_cancel());

    let outcome = tokio::time::timeout(WAIT, running).await.unwrap().unwrap();
    assert_eq!(outcome, Err(PackError::Cancelled));
    nothing_was_installed(&shop);
}

/// An open file that others may read but not rename or delete, as an antivirus leaves one.
#[cfg(windows)]
fn hold(path: &Path) -> std::fs::File {
    use std::os::windows::fs::OpenOptionsExt;
    const SHARE_READ: u32 = 1;
    std::fs::File::options()
        .read(true)
        .share_mode(SHARE_READ)
        .open(path)
        .unwrap()
}

/// Starts an install and holds one of its files from before it is published.
#[cfg(windows)]
async fn held_at_publishing(
    shop: &Shop,
    service: &Arc<GameService>,
) -> (
    tokio::task::JoinHandle<Result<(), PackError>>,
    std::fs::File,
) {
    let shared = lock_shared(&shop.data());
    let running = start(service, ID);
    wait_until("the pack is ready", || {
        shop.staging().join("pack.json").is_file()
    })
    .await;
    let held = hold(&shop.staging().join("mods/one.jar"));
    drop(shared);
    (running, held)
}

#[cfg(windows)]
#[tokio::test(flavor = "multi_thread")]
async fn publishing_tries_again_while_windows_still_holds_a_file() {
    let shop = Shop::open().await;
    shop.publish_small(ID).await;
    let service = shop.service("21.0.2");

    let (running, held) = held_at_publishing(&shop, &service).await;
    tokio::time::sleep(Duration::from_millis(700)).await;
    assert!(!shop.pack_dir().exists());
    drop(held);

    let outcome = tokio::time::timeout(WAIT, running).await.unwrap().unwrap();
    assert_eq!(outcome, Ok(()));
    assert!(shop.pack_dir().join("mods/one.jar").is_file());
}

#[cfg(windows)]
#[tokio::test(flavor = "multi_thread")]
async fn publishing_gives_up_with_its_own_error() {
    let shop = Shop::open().await;
    shop.publish_small(ID).await;
    let service = shop.service("21.0.2");

    let (running, _held) = held_at_publishing(&shop, &service).await;

    let outcome = tokio::time::timeout(WAIT, running).await.unwrap().unwrap();
    assert!(
        matches!(outcome, Err(PackError::PublishDenied { .. })),
        "{outcome:?}"
    );
    assert!(!shop.pack_dir().exists());
}

#[tokio::test]
async fn searches_modpacks_for_the_chosen_minecraft() {
    let shop = Shop::open().await;
    let page = json!({"total_hits": 1, "hits": [{
        "project_id": ID, "slug": "fine", "title": "A Fine Pack", "author": "someone",
        "description": "fine", "downloads": 7, "icon_url": "https://example.org/x.png",
    }]});
    shop.serve("/v2/search", page.to_string().into_bytes())
        .await;
    let service = shop.service("21.0.2");

    let found = service.packs_search(MINECRAFT, " fine ", 0).await.unwrap();
    let old = service.packs_search("1.13.2", "", 0).await;

    assert_eq!(found.total, 1);
    assert_eq!(found.hits[0].project_id, ID);
    assert_eq!(found.hits[0].icon_url, None);
    let requests = shop.server.received_requests().await.unwrap();
    assert_eq!(requests.len(), 1);
    let facets = requests[0]
        .url
        .query_pairs()
        .find(|(key, _)| key == "facets")
        .unwrap()
        .1
        .into_owned();
    for facet in [
        "project_type:modpack",
        "categories:fabric",
        "versions:1.21.11",
    ] {
        assert!(facets.contains(facet), "{facets}");
    }
    assert!(matches!(old, Err(PackError::UnsupportedMinecraft { .. })));
    // Any version Fabric supports, not only the ones the launcher started with.
    service.packs_search("1.20.1", "", 0).await.unwrap();
}

/// Publishes one version of `owner`, by id only: no newest-version listing knows of it.
async fn publish_by_id(shop: &Shop, project: &str, id: &str, owner: &str) {
    let one = shop
        .indexed("mods/one.jar", "AAAA", b"one", "required")
        .await;
    let pack = mrpack(&[one], &[]);
    let at = format!("/data/{owner}/versions/{id}/chosen.mrpack");
    let version = json!({
        "id": id, "project_id": owner, "version_number": "1.0-chosen", "version_type": "beta",
        "game_versions": [MINECRAFT], "loaders": ["fabric"], "dependencies": [],
        "files": [{
            "primary": true, "filename": "chosen.mrpack", "size": pack.len(),
            "url": format!("{}{at}", shop.server.uri()),
            "hashes": {"sha512": sha512_hex(&pack)},
        }],
    });
    shop.serve(&at, pack).await;
    shop.serve(
        &format!("/v2/version/{id}"),
        version.to_string().into_bytes(),
    )
    .await;
    let about = json!({"id": project, "title": "A Fine Pack", "icon_url": ICON});
    shop.serve(
        &format!("/v2/project/{project}"),
        about.to_string().into_bytes(),
    )
    .await;
}

#[tokio::test(flavor = "multi_thread")]
async fn installs_the_pack_version_the_player_chose() {
    let shop = Shop::open().await;
    publish_by_id(&shop, ID, "OLDER", ID).await;
    let service = shop.service("21.0.2");

    let installed = service
        .packs_install_version(ID, MINECRAFT, Some("OLDER"), &quiet)
        .await
        .unwrap();

    assert_eq!(installed.pack.version_number.as_deref(), Some("1.0-chosen"));
    let record = record::load(&shop.pack_dir(), ID).unwrap();
    assert_eq!(record.version_id, "OLDER");
}

#[tokio::test(flavor = "multi_thread")]
async fn a_chosen_pack_version_must_be_of_that_project() {
    let shop = Shop::open().await;
    publish_by_id(&shop, ID, "OTHERS", "SOMEONE").await;
    let service = shop.service("21.0.2");

    for version in ["OTHERS", "../OTHERS"] {
        let outcome = service
            .packs_install_version(ID, MINECRAFT, Some(version), &quiet)
            .await;

        assert!(
            matches!(outcome, Err(PackError::InvalidResponse { .. })),
            "{version}: {outcome:?}"
        );
    }
    nothing_was_installed(&shop);
}
