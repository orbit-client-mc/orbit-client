//! Starts the real client from this repository's build, through the launcher's own code.
//!
//! Ignored by default: it needs Java 21, `build/libs/pvpclient-*.jar` and the Gradle and Loom caches,
//! and it opens the game window for about half a minute. It uses an offline session (a placeholder
//! token), so it never touches an account, and a throwaway game folder, so it never touches
//! `%APPDATA%`. Run it with:
//!
//! `cargo test --test game_real_launch -- --ignored --nocapture`

mod game_support;

use std::sync::Arc;
use std::time::Duration;

use game_support::{Recorder, is_exited, is_running};
use launcher_lib::auth::{AuthError, MinecraftSession, Secret};
use launcher_lib::game::fabric::manage::ModsOpError;
use launcher_lib::game::fabric::profile::{self, FabricEndpoints};
use launcher_lib::game::instance::Instance;
use launcher_lib::game::java::JavaSearch;
use launcher_lib::game::jvm_args::{GcPreset, JvmSettings};
use launcher_lib::game::log::LogLevel;
use launcher_lib::game::modpack::error::PackError;
use launcher_lib::game::modpack::record::{self, PackRecord};
use launcher_lib::game::mojang::fetch::Endpoints;
use launcher_lib::game::project;
use launcher_lib::game::release::ReleaseSource;
use launcher_lib::game::sandbox::Isolation;
use launcher_lib::game::service::GameService;
use launcher_lib::game::sources::LocalLayout;
use launcher_lib::game::supervisor::{EventSink, GameStatus};
use launcher_lib::game::target::{LaunchTarget, PackId, PlayTarget};

/// Downloads 26.1.2 from Mojang and starts it. `ORBIT_SMOKE_DIR` keeps the download between runs;
/// without it a throwaway folder is used.
///
/// `cargo test --test game_real_launch starts_real_vanilla -- --ignored --nocapture`
#[tokio::test(flavor = "multi_thread")]
#[ignore = "downloads about 600 MB from Mojang, needs Java 25 and opens a game window"]
async fn starts_real_vanilla_26_1_2() {
    smoke(LaunchTarget::VANILLA_2612).await;
}

#[tokio::test]
#[ignore = "downloads about 600 MB from Mojang, Fabric and Modrinth, and opens a window"]
async fn starts_real_orbit_26_1_2_with_its_base_mods() {
    let lines = smoke(LaunchTarget::Orbit2612).await;
    assert!(
        lines
            .iter()
            .any(|line| line.contains("Loading ") && line.contains(" mods")),
        "Fabric never listed its mods"
    );
}

/// Downloads the version in `ORBIT_SMOKE_TARGET`, such as `1.16.5-vanilla` or `1.20.1-fabric`, and
/// starts it with the Java that version asks for.
///
/// `cargo test --test game_real_launch starts_the_real_version -- --ignored --nocapture`
#[tokio::test]
#[ignore = "downloads a whole version of the game and opens a window"]
async fn starts_the_real_version_in_orbit_smoke_target() {
    let id = std::env::var("ORBIT_SMOKE_TARGET").expect("ORBIT_SMOKE_TARGET");
    let target = LaunchTarget::parse(&id).expect("a target the launcher knows");

    let lines = smoke(target).await;

    if let Some(minecraft) = id.strip_suffix("-fabric") {
        let loading = format!("Loading Minecraft {minecraft} with Fabric Loader");
        assert!(lines.iter().any(|line| line.contains(&loading)));
    }
}

#[tokio::test]
#[ignore = "asks the real Fabric and Mojang for their lists; no game"]
async fn reads_the_real_list_of_versions() {
    let folder = tempfile::tempdir().unwrap();
    let service = real_service(folder.path(), &Recorder::new());

    let listed = service.game_versions().await;

    println!("{} versions: {:?}", listed.versions.len(), listed.versions);
    assert!(listed.is_complete);
    for wanted in ["1.14", "1.16.5", "1.18.2", "1.20.1", "1.21.11", "26.1.2"] {
        assert!(listed.versions.iter().any(|v| v == wanted), "{wanted}");
    }
}

/// A modpack whose version list is far heavier than any other answer of Modrinth.
#[tokio::test]
#[ignore = "asks the real Modrinth; no game"]
async fn reads_the_longest_real_version_lists() {
    let folder = tempfile::tempdir().unwrap();
    let service = real_service(folder.path(), &Recorder::new());

    for slug in ["legacy-minecraft", "prominence-2-fabric", "fabric-api"] {
        let id = service
            .packs_search("1.20.1", &slug.replace('-', " "), 0)
            .await
            .unwrap()
            .hits
            .into_iter()
            .find(|hit| hit.slug == slug)
            .map_or_else(|| slug.to_owned(), |hit| hit.project_id);
        let id = if slug == "fabric-api" {
            "P7dR8mSH".to_owned()
        } else {
            id
        };
        let versions = service.project_versions(&id).await;
        println!("{slug} ({id}): {:?}", versions.as_ref().map(Vec::len));
        assert!(versions.is_ok_and(|found| !found.is_empty()), "{slug}");
    }
}

/// Fabric's real profiles for a loader before 0.12 and one after, each with its libraries.
#[tokio::test]
#[ignore = "downloads two loaders from the real Fabric; no game"]
async fn resolves_real_old_and_new_loader_profiles() {
    let shared = tempfile::tempdir().unwrap();
    let endpoints = FabricEndpoints::production();

    for (minecraft, loader) in [
        ("1.16.5", "0.11.3"),
        ("1.16.5", "0.11.7"),
        ("1.16.5", "0.12.0"),
    ] {
        let resolved = profile::resolve(&endpoints, minecraft, loader)
            .await
            .unwrap_or_else(|error| panic!("{loader}: {error:?}"));
        resolved.save(shared.path()).unwrap();
        let saved = profile::load(shared.path(), &endpoints, minecraft, loader).unwrap();
        println!(
            "{loader}: {} libraries, {}",
            saved.libraries.len(),
            saved.main_class
        );
    }
}

/// A modpack folder for 1.16.5 that pins a Fabric Loader from before 0.12.
#[tokio::test]
#[ignore = "downloads Minecraft 1.16.5 and an old Fabric loader, needs Java 8 and opens a window"]
async fn starts_a_real_modpack_folder_with_an_old_loader() {
    let recorder = Recorder::new();
    let throwaway = tempfile::tempdir().unwrap();
    let data = data_folder(&throwaway);
    let service = real_service(&data, &recorder);
    let pack = PackId::new("OLDLOADER").unwrap();
    let folder = pack.instance_dir(&data);
    std::fs::create_dir_all(&folder).unwrap();
    let record = PackRecord {
        schema: record::SCHEMA,
        id: pack.folder_name(),
        name: "Old loader".to_owned(),
        project_id: pack.project_id().to_owned(),
        version_id: "none".to_owned(),
        version_number: "0".to_owned(),
        minecraft: "1.16.5".to_owned(),
        loader_version: "0.11.7".to_owned(),
        mrpack_sha512: "0".repeat(128),
        installed_at: 0,
        icon_url: None,
        files: Vec::new(),
    };
    record::save(&folder, &record).unwrap();

    let lines = start_and_check(
        &data,
        &service,
        &recorder,
        PlayTarget::Pack(pack),
        Vec::new(),
    )
    .await;

    assert!(
        lines
            .iter()
            .any(|line| line.contains("fabricloader") || line.contains("Fabric"))
    );
}

/// Makes a 1.21.11 modpack's folder by hand, adds the real Fabric API to it and starts it: the real
/// Fabric profile, Mojang's 1.21.11 and Java 21.
///
/// `cargo test --test game_real_launch starts_a_real_1_21_11 -- --ignored --nocapture`
#[tokio::test]
#[ignore = "downloads Minecraft 1.21.11 and its Fabric loader, needs Java 21 and opens a window"]
async fn starts_a_real_1_21_11_modpack_folder() {
    let lines = smoke(PlayTarget::Pack(PackId::new("SMOKETEST").unwrap())).await;

    let has = |needle: &str| lines.iter().any(|line| line.contains(needle));
    assert!(has("Loading Minecraft 1.21.11 with Fabric Loader 0.19.3"));
    assert!(has("fabric-api"), "the added mod was never listed");
}

/// Finds a modpack on the real Modrinth, installs it, adds a mod to it and starts it.
/// `ORBIT_SMOKE_PACK` is its slug (Fabulously Optimized by default) and `ORBIT_SMOKE_MC` the
/// Minecraft version. With `ORBIT_SMOKE_REMOVE` it then removes the pack, right after the game
/// closes.
///
/// `cargo test --test game_real_launch installs_and_starts -- --ignored --nocapture`
#[tokio::test]
#[ignore = "downloads a real modpack from Modrinth with its game, and opens a window"]
async fn installs_and_starts_a_real_modpack() {
    const APPLESKIN: &str = "EsAfCjCV";
    let setting =
        |name: &str, default: &str| std::env::var(name).unwrap_or_else(|_| default.to_owned());
    let slug = setting("ORBIT_SMOKE_PACK", "fabulously-optimized");
    let minecraft = setting("ORBIT_SMOKE_MC", "1.21.11");
    let recorder = Recorder::new();
    let throwaway = tempfile::tempdir().unwrap();
    let data = data_folder(&throwaway);
    let service = real_service(&data, &recorder);

    let page = service
        .packs_search(&minecraft, &slug.replace('-', " "), 0)
        .await
        .expect("the real search");
    let hit = page
        .hits
        .iter()
        .find(|hit| hit.slug == slug)
        .unwrap_or_else(|| panic!("{slug} is not among the results"));
    let started = std::time::Instant::now();
    let stages = std::sync::Mutex::new(Vec::new());
    let outcome = service
        .packs_install(&hit.project_id, &minecraft, &|progress| {
            let mut stages = stages.lock().unwrap();
            if stages.last() != Some(&progress.stage) {
                println!("{:?}: {} bytes", progress.stage, progress.total_bytes);
                stages.push(progress.stage);
            }
        })
        .await;
    println!(
        "install of {slug} took {:?}: {outcome:?}",
        started.elapsed()
    );
    // A run that keeps its folder finds the pack already there.
    assert!(
        matches!(outcome, Ok(_) | Err(PackError::AlreadyInstalled)),
        "{outcome:?}"
    );
    let pack = PackId::new(&hit.project_id).unwrap();
    let installed = record::load(&pack.instance_dir(&data), pack.project_id()).unwrap();
    println!(
        "{} {}, loader {}, {} files of its own",
        installed.name,
        installed.version_number,
        installed.loader_version,
        installed.files.len()
    );
    assert!(
        service
            .packs_list()
            .await
            .unwrap()
            .iter()
            .any(|listed| listed.id == hit.project_id && listed.problem.is_none())
    );
    let target = PlayTarget::Pack(pack.clone());

    let added = match service.mods_install(target.clone(), APPLESKIN).await {
        Ok(added) => added.files,
        Err(ModsOpError::AlreadyInstalled) => Vec::new(),
        Err(error) => panic!("{error:?}"),
    };
    println!("added to the pack: {added:?}");
    let mods = service.mods_list(target.clone()).await.unwrap();
    let apis: Vec<&str> = mods
        .iter()
        .map(|m| m.file.as_str())
        .filter(|file| file.to_ascii_lowercase().starts_with("fabric-api"))
        .collect();
    assert_eq!(apis.len(), 1, "Fabric API once: {apis:?}");
    assert!(mods.iter().all(|m| m.present), "{mods:?}");
    // One of the pack's own mods, with an awkward name if it has one.
    let own: Vec<_> = mods
        .iter()
        .filter(|m| m.toggleable && !m.removable)
        .collect();
    let toggled = own
        .iter()
        .find(|m| m.file.contains([' ', '[', '(']))
        .or_else(|| own.iter().find(|m| m.enabled))
        .expect("the pack has a mod");
    println!("toggling {:?}", toggled.file);
    for enabled in [!toggled.enabled, toggled.enabled] {
        service
            .mods_set_enabled(target.clone(), &toggled.file, enabled)
            .await
            .unwrap();
    }

    let lines = start_and_check(&data, &service, &recorder, target, added).await;
    assert!(
        lines.iter().any(|line| line.contains(&format!(
            "Loading Minecraft {minecraft} with Fabric Loader {}",
            installed.loader_version
        ))),
        "the pack's loader never said it was loading"
    );
    if std::env::var_os("ORBIT_SMOKE_REMOVE").is_some() {
        remove_and_check(&data, &service, &pack).await;
    }
}

/// Removes the pack the game has just been played in. The title screen makes no world, so one is
/// put there by hand.
async fn remove_and_check(data: &std::path::Path, service: &Arc<GameService>, pack: &PackId) {
    let folder = pack.instance_dir(data);
    let world = folder.join("saves/SmokeWorld");
    std::fs::create_dir_all(&world).unwrap();
    std::fs::write(world.join("level.dat"), "smoke").unwrap();

    let started = std::time::Instant::now();
    let removed = service
        .packs_remove(pack.project_id())
        .await
        .expect("the removal right after the game closed");

    let kept = std::path::PathBuf::from(removed.kept_dir.expect("the world was kept"));
    println!("removed in {:?}; kept in {kept:?}", started.elapsed());
    for entry in std::fs::read_dir(&kept).unwrap() {
        println!("kept: {:?}", entry.unwrap().file_name());
    }
    assert_eq!(
        std::fs::read_to_string(kept.join("saves/SmokeWorld/level.dat")).unwrap(),
        "smoke"
    );
    assert!(kept.join("pack.json").is_file());
    assert!(!folder.exists());
    let leftovers: Vec<_> = std::fs::read_dir(data.join("instances"))
        .unwrap()
        .map(|entry| entry.unwrap().file_name().to_string_lossy().into_owned())
        .filter(|name| name.starts_with(".removing-"))
        .collect();
    assert_eq!(leftovers, Vec::<String>::new(), "all of it was deleted");
    let listed = service.packs_list().await.unwrap();
    assert!(listed.iter().all(|other| other.id != pack.project_id()));
}

/// What installing a modpack will leave on disk, as far as starting it needs.
fn make_pack_folder(data: &std::path::Path, pack: &PackId) {
    let folder = pack.instance_dir(data);
    std::fs::create_dir_all(&folder).unwrap();
    let record = PackRecord {
        schema: record::SCHEMA,
        id: pack.folder_name(),
        name: "Smoke test".to_owned(),
        project_id: pack.project_id().to_owned(),
        version_id: "none".to_owned(),
        version_number: "0".to_owned(),
        minecraft: "1.21.11".to_owned(),
        loader_version: "0.19.3".to_owned(),
        mrpack_sha512: "0".repeat(128),
        installed_at: 0,
        icon_url: None,
        files: Vec::new(),
    };
    record::save(&folder, &record).unwrap();
}

/// Asks the real Modrinth for Zoomify, which brings requirements of its own, and adds it to Orbit.
async fn add_real_zoomify(service: &Arc<GameService>) -> Vec<String> {
    let page = service
        .mods_search(LaunchTarget::Orbit2612, "zoomify", 0)
        .await
        .expect("the real search");
    let hit = page
        .hits
        .iter()
        .find(|hit| hit.slug == "zoomify")
        .expect("Zoomify is among the results");
    assert!(
        hit.icon_url.is_some(),
        "its icon is on Modrinth's file server"
    );
    let added = service
        .mods_install(LaunchTarget::Orbit2612, &hit.project_id)
        .await
        .expect("the real install");
    println!("added {added:?}");
    for listed in service.mods_list(LaunchTarget::Orbit2612).await.unwrap() {
        println!(
            "listed {} {:?} present={}",
            listed.file, listed.source, listed.present
        );
    }
    added.files
}

/// The 1.8.9 client as a player gets it: no project folder and no Gradle caches, everything from
/// Mojang, the pinned Maven repositories and the newest GitHub release, into a throwaway folder
/// (or `ORBIT_SMOKE_DIR`).
///
/// `cargo test --test game_real_launch starts_the_published -- --ignored --nocapture`
#[tokio::test(flavor = "multi_thread")]
#[ignore = "downloads about 150 MB and the newest release, needs Java 21 and opens a window"]
async fn starts_the_published_1_8_9_client_without_the_project() {
    let recorder = Recorder::new();
    let throwaway = tempfile::tempdir().unwrap();
    let data = data_folder(&throwaway);
    let service = Arc::new(
        GameService::new(
            Arc::clone(&recorder) as Arc<dyn EventSink>,
            Instance::default_in(&data),
            None::<LocalLayout>,
            JavaSearch::from_environment(),
        )
        .with_vanilla(data.clone(), Endpoints::mojang())
        .with_orbit_release(ReleaseSource::github()),
    );
    let readiness = service.readiness().await;
    println!(
        "before: installed {:?}, problems {:?}",
        readiness.installed, readiness.problems
    );
    let started = std::time::Instant::now();

    service
        .launch_target(LaunchTarget::Orbit189, smoke_settings(), offline_session)
        .await
        .expect("the download and launch should start");
    println!("downloaded and spawned in {:?}", started.elapsed());
    recorder
        .wait_for_status(Duration::from_secs(180), |status| {
            is_running(status) || is_exited(status)
        })
        .await;
    tokio::time::sleep(Duration::from_secs(10)).await;
    let still = service.status();
    let lines = service.logs();
    for line in &lines {
        println!("[{:?}] {}", line.level, line.text);
    }
    let stopped = service.stop();

    assert!(
        matches!(still, GameStatus::Running { .. }),
        "it is not running: {still:?}"
    );
    assert!(stopped);
    recorder
        .wait_for_status(Duration::from_secs(30), is_exited)
        .await;
    assert!(
        lines
            .iter()
            .any(|line| line.text.contains("PvPClient started on")),
        "the client never said it started"
    );
    assert_eq!(service.readiness().await.installed, Some(true));
}

fn smoke_settings() -> JvmSettings {
    JvmSettings {
        memory_gb: 2,
        gc: GcPreset::G1,
        always_pre_touch: false,
        disable_explicit_gc: false,
        big_code_cache: false,
        extra_args: String::new(),
    }
}

/// A placeholder session: the game starts offline and no account is touched.
async fn offline_session() -> Result<MinecraftSession, AuthError> {
    Ok(MinecraftSession::new(
        "SmokeTest".to_owned(),
        "0".repeat(32),
        Secret::new("0"),
    ))
}

#[tokio::test]
#[ignore = "asks the real Modrinth and downloads a few mods into a temporary folder; no game"]
async fn adds_a_real_mod_from_modrinth() {
    let folder = tempfile::tempdir().unwrap();
    let service = Arc::new(
        GameService::new(
            Recorder::new() as Arc<dyn EventSink>,
            Instance::new(folder.path().join("instances/default")),
            LocalLayout::from_environment(project::project_root().expect("a debug build")),
            JavaSearch::from_environment(),
        )
        .with_vanilla(folder.path().to_owned(), Endpoints::mojang()),
    );

    let files = add_real_zoomify(&service).await;

    assert!(files.len() > 1, "its requirements came with it: {files:?}");
    for file in files {
        let path = folder.path().join("instances/26.1.2-orbit/mods").join(file);
        assert!(path.is_file(), "{path:?}");
    }
}

/// `ORBIT_SMOKE_DIR` keeps what is downloaded between runs; without it `throwaway` is used.
fn data_folder(throwaway: &tempfile::TempDir) -> std::path::PathBuf {
    std::env::var_os("ORBIT_SMOKE_DIR")
        .map(std::path::PathBuf::from)
        .unwrap_or_else(|| throwaway.path().to_owned())
}

/// The launcher as it really is, over `data`.
fn real_service(data: &std::path::Path, recorder: &Arc<Recorder>) -> Arc<GameService> {
    Arc::new(
        GameService::new(
            Arc::clone(recorder) as Arc<dyn EventSink>,
            Instance::new(data.join("instances/default")),
            LocalLayout::from_environment(project::project_root().expect("a debug build")),
            JavaSearch::from_environment(),
        )
        .with_vanilla(data.to_owned(), Endpoints::mojang()),
    )
}

async fn smoke(target: impl Into<PlayTarget>) -> Vec<String> {
    let target = target.into();
    let recorder = Recorder::new();
    let throwaway = tempfile::tempdir().unwrap();
    let data = data_folder(&throwaway);
    let service = real_service(&data, &recorder);

    let added = match &target {
        PlayTarget::Pack(pack) => {
            make_pack_folder(&data, pack);
            // Fabric API: when it is already there from an earlier run, nothing is added.
            let outcome = service.mods_install(target.clone(), "P7dR8mSH").await;
            println!("adding Fabric API to the pack: {outcome:?}");
            match outcome {
                Ok(added) => added.files,
                Err(ModsOpError::AlreadyInstalled) => Vec::new(),
                Err(error) => panic!("{error:?}"),
            }
        }
        PlayTarget::Fixed(_) if std::env::var_os("ORBIT_SMOKE_ADD").is_some() => {
            add_real_zoomify(&service).await
        }
        PlayTarget::Fixed(_) => Vec::new(),
    };
    start_and_check(&data, &service, &recorder, target, added).await
}

/// Starts `target` offline, waits for the game to be up, checks that another launcher cannot
/// change the first of `added` while it runs, and stops it.
async fn start_and_check(
    data: &std::path::Path,
    service: &Arc<GameService>,
    recorder: &Arc<Recorder>,
    target: PlayTarget,
    added: Vec<String>,
) -> Vec<String> {
    let settings = JvmSettings {
        memory_gb: 2,
        gc: GcPreset::G1,
        always_pre_touch: false,
        disable_explicit_gc: false,
        big_code_cache: false,
        extra_args: String::new(),
    };
    let started = std::time::Instant::now();
    // With `ORBIT_SMOKE_ISOLATED` the game runs in its AppContainer, as the launcher's setting does.
    let isolation = if std::env::var_os("ORBIT_SMOKE_ISOLATED").is_some() {
        Isolation::AppContainer
    } else {
        Isolation::Off
    };
    service
        .launch_target_with(target.clone(), settings, isolation, || async {
            Ok::<_, AuthError>(MinecraftSession::new(
                "SmokeTest".to_owned(),
                "0".repeat(32),
                Secret::new("0"),
            ))
        })
        .await
        .expect("the install and launch should start");
    println!("installed and spawned in {:?}", started.elapsed());

    recorder
        .wait_for_status(Duration::from_secs(180), |status| {
            is_running(status) || is_exited(status)
        })
        .await;
    tokio::time::sleep(Duration::from_secs(10)).await;
    let still = service.status();
    let lines = service.logs();
    // A second launcher knows nothing of this game, and still must not touch its mods.
    let other_launcher = real_service(data, &Recorder::new());
    let during = match added.first() {
        Some(file) => Some(
            other_launcher
                .mods_set_enabled(target.clone(), file, false)
                .await,
        ),
        None => None,
    };
    for line in &lines {
        println!("[{:?}] {}", line.level, line.text);
    }
    let stopped = service.stop();

    assert!(
        matches!(still, GameStatus::Running { .. }),
        "it is not running: {still:?}"
    );
    assert!(stopped);
    recorder
        .wait_for_status(Duration::from_secs(30), is_exited)
        .await;
    if let (Some(during), Some(file)) = (during, added.first()) {
        assert_eq!(during, Err(ModsOpError::Busy), "with the game open");
        let after = other_launcher.mods_set_enabled(target, file, false).await;
        assert_eq!(after, Ok(()), "with the game closed");
        println!("the second launcher was refused while the game ran, and not after");
    }
    assert!(
        lines
            .iter()
            .any(|line| line.text.contains("Sound engine started")),
        "the line that marks the game as up never appeared"
    );
    lines.into_iter().map(|line| line.text).collect()
}

#[tokio::test]
#[ignore = "starts the real game: needs Java 21, a built jar and the Gradle/Loom caches, and opens a window"]
async fn starts_the_real_client_and_keeps_it_running() {
    let recorder = Recorder::new();
    let folder = tempfile::tempdir().unwrap();
    let service = Arc::new(GameService::new(
        Arc::clone(&recorder) as Arc<dyn EventSink>,
        Instance::new(folder.path().join("instance")),
        LocalLayout::from_environment(project::project_root().expect("a debug build")),
        JavaSearch::from_environment(),
    ));

    let readiness = service.readiness().await;
    println!(
        "java: {:?}\njar: {:?}\nproblems: {:?}",
        readiness.java, readiness.jar, readiness.problems
    );
    assert_eq!(
        readiness.problems,
        [],
        "the local build is not ready to launch"
    );
    assert_eq!(readiness.java.as_ref().map(|java| java.major), Some(21));

    let settings = JvmSettings {
        memory_gb: 2,
        gc: GcPreset::Zgc,
        always_pre_touch: false,
        disable_explicit_gc: true,
        big_code_cache: true,
        extra_args: String::new(),
    };
    service
        .launch(settings, || async {
            Ok::<_, AuthError>(MinecraftSession::new(
                "SmokeTest".to_owned(),
                "0".repeat(32),
                Secret::new("0"),
            ))
        })
        .await
        .expect("the launch should start");

    recorder
        .wait_for_status(Duration::from_secs(180), is_running)
        .await;
    tokio::time::sleep(Duration::from_secs(8)).await;
    let still = service.status();
    let lines = service.logs();
    for line in lines.iter().filter(|line| line.level >= LogLevel::Warn) {
        println!("[{:?}] {}", line.level, line.text);
    }

    assert!(
        service.stop(),
        "the game should still be running to be stopped"
    );
    let exited = recorder
        .wait_for_status(Duration::from_secs(30), is_exited)
        .await;

    assert!(
        matches!(still, GameStatus::Running { .. }),
        "it died within 8 s of starting: {still:?}"
    );
    assert!(
        matches!(exited, GameStatus::Exited { crashed: false, .. }),
        "{exited:?}"
    );
    let has = |needle: &str| lines.iter().any(|line| line.text.contains(needle));
    assert!(
        has("Created: 512x512 textures-atlas"),
        "the textures never loaded"
    );
    assert!(
        has("Auth active: Microsoft login off"),
        "the game's own login must stay off (C1)"
    );
}
