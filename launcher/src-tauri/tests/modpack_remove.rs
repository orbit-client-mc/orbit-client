//! Removing a modpack: what the player made is kept, everything else of that one folder goes, and
//! nothing outside it is ever touched.

#![cfg(windows)]

mod game_support;
mod modpack_support;

use std::os::windows::fs::OpenOptionsExt;
use std::path::{Path, PathBuf};
use std::sync::Arc;

use launcher_lib::game::modpack::error::PackError;
use launcher_lib::game::service::GameService;
use launcher_lib::settings::SavedSettings;
use modpack_support::*;

impl Shop {
    fn instances(&self) -> PathBuf {
        self.data().join("instances")
    }

    /// An installed pack with a world, a screenshot and something the player added.
    async fn installed_and_played(&self) -> Arc<GameService> {
        self.publish_small(ID).await;
        let service = self.service("21.0.2");
        service.packs_install(ID, MINECRAFT, &quiet).await.unwrap();
        write(&self.pack_dir(), "saves/World/level.dat", "my world");
        write(&self.pack_dir(), "screenshots/shot.png", "my shot");
        write(&self.pack_dir(), "config/mine.toml", "my settings");
        service
    }

    /// The names in `kept/`.
    fn kept(&self) -> Vec<String> {
        names(&self.data().join("kept"))
    }

    fn leftovers(&self) -> Vec<String> {
        names(&self.instances())
            .into_iter()
            .filter(|name| name.starts_with(".removing-"))
            .collect()
    }
}

fn names(folder: &Path) -> Vec<String> {
    let mut names: Vec<String> = std::fs::read_dir(folder)
        .map(|entries| {
            entries
                .map(|entry| entry.unwrap().file_name().to_string_lossy().into_owned())
                .collect()
        })
        .unwrap_or_default();
    names.sort();
    names
}

fn write(dir: &Path, file: &str, content: &str) {
    let path = dir.join(file);
    std::fs::create_dir_all(path.parent().unwrap()).unwrap();
    std::fs::write(path, content).unwrap();
}

/// A Windows junction at `link` to `target`; making one needs no special rights.
fn junction(link: &Path, target: &Path) {
    std::fs::create_dir_all(link.parent().unwrap()).unwrap();
    let native = |path: &Path| path.components().collect::<PathBuf>();
    let made = std::process::Command::new("cmd")
        .args(["/c", "mklink", "/J"])
        .arg(native(link))
        .arg(native(target))
        .output()
        .unwrap();
    assert!(made.status.success(), "{made:?}");
}

/// A folder outside anything the launcher owns, with a file that must survive.
fn precious(shop: &Shop, name: &str) -> PathBuf {
    let folder = shop.root.path().join(name);
    write(&folder, "precious.txt", "keep me");
    folder
}

fn is_untouched(folder: &Path) {
    assert_eq!(read(folder, "precious.txt"), "keep me", "{folder:?}");
}

#[tokio::test]
async fn keeps_the_worlds_and_screenshots_and_deletes_the_rest() {
    let shop = Shop::open().await;
    let service = shop.installed_and_played().await;
    let record = read(&shop.pack_dir(), "pack.json");

    let removed = service.packs_remove(ID).await.unwrap();

    let kept = PathBuf::from(removed.kept_dir.expect("there was something to keep"));
    assert_eq!(read(&kept, "saves/World/level.dat"), "my world");
    assert_eq!(read(&kept, "screenshots/shot.png"), "my shot");
    assert_eq!(read(&kept, "pack.json"), record);
    assert_eq!(names(&kept), ["pack.json", "saves", "screenshots"]);
    assert_eq!(kept.parent().unwrap(), shop.data().join("kept"));
    let folder = kept.file_name().unwrap().to_str().unwrap();
    assert!(folder.starts_with("A Fine Pack 20"), "{folder}");
    assert!(!shop.pack_dir().exists());
    assert_eq!(shop.leftovers(), Vec::<String>::new());
    assert_eq!(service.packs_list().await.unwrap(), []);
    // What every version shares stays.
    assert!(shop.data().join("shared/loaders/fabric").is_dir());
}

#[tokio::test]
async fn a_pack_nothing_was_played_in_leaves_nothing_to_keep() {
    let shop = Shop::open().await;
    shop.publish_small(ID).await;
    let service = shop.service("21.0.2");
    service.packs_install(ID, MINECRAFT, &quiet).await.unwrap();
    std::fs::create_dir_all(shop.pack_dir().join("saves")).unwrap();

    let removed = service.packs_remove(ID).await.unwrap();

    assert_eq!(removed.kept_dir, None);
    assert!(!shop.data().join("kept").exists());
    assert!(!shop.pack_dir().exists());
}

#[tokio::test]
async fn two_removals_on_one_day_do_not_mix_what_they_keep() {
    let shop = Shop::open().await;
    let service = shop.installed_and_played().await;
    service.packs_remove(ID).await.unwrap();
    service.packs_install(ID, MINECRAFT, &quiet).await.unwrap();
    write(&shop.pack_dir(), "saves/Other/level.dat", "another world");

    let second = service.packs_remove(ID).await.unwrap();

    assert_eq!(shop.kept().len(), 2, "{:?}", shop.kept());
    let second = PathBuf::from(second.kept_dir.unwrap());
    assert_eq!(names(&second.join("saves")), ["Other"]);
}

#[tokio::test]
async fn there_is_nothing_to_remove_for_a_pack_that_is_not_installed() {
    let shop = Shop::open().await;
    let service = shop.service("21.0.2");

    for id in [ID, "../outside", ""] {
        let outcome = service.packs_remove(id).await;
        assert_eq!(outcome.unwrap_err(), PackError::NotInstalled, "{id:?}");
    }
}

#[tokio::test]
async fn an_id_that_differs_only_in_case_removes_nothing() {
    let shop = Shop::open().await;
    let service = shop.installed_and_played().await;

    let outcome = service.packs_remove("packid").await;

    assert_eq!(outcome.unwrap_err(), PackError::NotInstalled);
    assert_eq!(read(&shop.pack_dir(), "saves/World/level.dat"), "my world");
    assert!(shop.pack_dir().join("pack.json").is_file());
    assert!(shop.kept().is_empty());
}

#[tokio::test]
async fn a_folder_holding_another_projects_pack_is_left_alone() {
    let shop = Shop::open().await;
    let service = shop.installed_and_played().await;
    // Renamed by hand: the folder says one project and its record another.
    let renamed = shop.instances().join("pack-OTHER");
    std::fs::rename(shop.pack_dir(), &renamed).unwrap();

    let outcome = service.packs_remove("OTHER").await;

    assert!(
        matches!(outcome, Err(PackError::FolderInTheWay { .. })),
        "{outcome:?}"
    );
    assert_eq!(read(&renamed, "saves/World/level.dat"), "my world");
    assert!(renamed.join("pack.json").is_file());
}

#[tokio::test]
async fn a_pack_with_a_damaged_record_can_still_be_removed() {
    let shop = Shop::open().await;
    let service = shop.installed_and_played().await;
    write(&shop.pack_dir(), "pack.json", "{ not json");
    service.packs_list().await.unwrap();

    let removed = service.packs_remove(ID).await.unwrap();

    let kept = PathBuf::from(removed.kept_dir.unwrap());
    let folder = kept.file_name().unwrap().to_str().unwrap();
    assert!(folder.starts_with("PACKID 20"), "{folder}");
    assert_eq!(read(&kept, "saves/World/level.dat"), "my world");
    assert!(!shop.pack_dir().exists());
}

fn nothing_changed(shop: &Shop) {
    assert_eq!(read(&shop.pack_dir(), "saves/World/level.dat"), "my world");
    assert_eq!(read(&shop.pack_dir(), "screenshots/shot.png"), "my shot");
    assert_eq!(read(&shop.pack_dir(), "mods/one.jar"), "one");
    assert!(shop.pack_dir().join("pack.json").is_file());
    assert!(shop.kept().is_empty(), "{:?}", shop.kept());
    assert_eq!(shop.leftovers(), Vec::<String>::new());
}

/// Opens `file` letting others only read it, so that nobody can rename or delete it.
fn hold(file: &Path, share: u32) -> std::fs::File {
    std::fs::File::options()
        .create(true)
        .truncate(false)
        .read(true)
        .write(true)
        .share_mode(share)
        .open(file)
        .unwrap()
}

#[tokio::test]
async fn nothing_is_removed_while_a_game_has_the_pack_open() {
    let shop = Shop::open().await;
    let service = shop.installed_and_played().await;
    write(&shop.pack_dir(), "logs/latest.log", "");
    // Another launcher's game: it holds its log as Minecraft does.
    let _log = hold(&shop.pack_dir().join("logs/latest.log"), 1);

    let outcome = service.packs_remove(ID).await;

    assert_eq!(outcome.unwrap_err(), PackError::GameRunning);
    nothing_changed(&shop);
}

#[tokio::test]
async fn nothing_is_removed_while_another_launcher_works_on_the_shared_folder() {
    let shop = Shop::open().await;
    let service = shop.installed_and_played().await;
    let _held = lock_shared(&shop.data());

    let outcome = service.packs_remove(ID).await;

    assert_eq!(outcome.unwrap_err(), PackError::GameRunning);
    nothing_changed(&shop);
}

#[tokio::test]
async fn a_file_somebody_holds_keeps_the_whole_pack_in_place() {
    for held in [
        "mods/one.jar",
        "saves/World/level.dat",
        "screenshots/shot.png",
    ] {
        let shop = Shop::open().await;
        let service = shop.installed_and_played().await;
        let file = hold(&shop.pack_dir().join(held), 1);

        let outcome = service.packs_remove(ID).await;
        drop(file);

        assert!(
            matches!(outcome, Err(PackError::RemoveDenied { .. })),
            "{held}: {outcome:?}"
        );
        nothing_changed(&shop);
    }
}

#[tokio::test]
async fn deleting_a_pack_does_not_follow_the_links_inside_it() {
    let shop = Shop::open().await;
    let service = shop.installed_and_played().await;
    let linked = precious(&shop, "linked-config");
    let deeper = precious(&shop, "linked-deeper");
    junction(&shop.pack_dir().join("config/shared"), &linked);
    junction(&shop.pack_dir().join("a/b/c"), &deeper);

    service.packs_remove(ID).await.unwrap();

    assert!(!shop.pack_dir().exists());
    assert_eq!(shop.leftovers(), Vec::<String>::new());
    is_untouched(&linked);
    is_untouched(&deeper);
}

#[tokio::test]
async fn saves_that_are_a_link_are_kept_as_the_link() {
    let shop = Shop::open().await;
    let service = shop.installed_and_played().await;
    let elsewhere = precious(&shop, "worlds-elsewhere");
    std::fs::remove_dir_all(shop.pack_dir().join("saves")).unwrap();
    junction(&shop.pack_dir().join("saves"), &elsewhere);

    let removed = service.packs_remove(ID).await.unwrap();

    is_untouched(&elsewhere);
    let kept = PathBuf::from(removed.kept_dir.unwrap());
    assert_eq!(read(&kept, "saves/precious.txt"), "keep me");
}

#[tokio::test]
async fn a_pack_folder_that_is_itself_a_link_is_not_removed() {
    let shop = Shop::open().await;
    let service = shop.installed_and_played().await;
    let moved = shop.root.path().join("moved-pack");
    std::fs::rename(shop.pack_dir(), &moved).unwrap();
    junction(&shop.pack_dir(), &moved);

    let outcome = service.packs_remove(ID).await;

    assert_eq!(outcome.unwrap_err(), PackError::NotInstalled);
    assert_eq!(read(&moved, "saves/World/level.dat"), "my world");
}

#[tokio::test]
async fn a_pack_from_a_newer_launcher_is_left_alone() {
    let shop = Shop::open().await;
    let service = shop.installed_and_played().await;
    // It may keep things of the player's where this launcher does not know to look.
    let newer = r#"{"schema": 2, "projectId": "PACKID"}"#;
    write(&shop.pack_dir(), "pack.json", newer);

    let outcome = service.packs_remove(ID).await;

    assert_eq!(outcome.unwrap_err(), PackError::NewerLauncher);
    assert_eq!(read(&shop.pack_dir(), "pack.json"), newer);
    nothing_changed(&shop);
}

#[tokio::test]
async fn a_world_that_is_a_link_into_the_pack_itself_stops_the_removal() {
    for link in ["saves/Linked", "screenshots"] {
        let shop = Shop::open().await;
        let service = shop.installed_and_played().await;
        // Only the link would be kept, and what it leads to deleted.
        write(&shop.pack_dir(), "elsewhere/level.dat", "linked world");
        if link == "screenshots" {
            std::fs::remove_dir_all(shop.pack_dir().join(link)).unwrap();
        }
        junction(
            &shop.pack_dir().join(link),
            &shop.pack_dir().join("elsewhere"),
        );

        let outcome = service.packs_remove(ID).await;

        assert!(
            matches!(outcome, Err(PackError::LinkedIntoPack { .. })),
            "{link}: {outcome:?}"
        );
        assert_eq!(
            read(&shop.pack_dir(), "elsewhere/level.dat"),
            "linked world"
        );
        assert_eq!(read(&shop.pack_dir(), "saves/World/level.dat"), "my world");
        assert!(shop.kept().is_empty());
    }
}

#[tokio::test]
async fn what_an_earlier_removal_could_not_delete_goes_with_the_next_one() {
    let shop = Shop::open().await;
    let service = shop.installed_and_played().await;
    let outside = precious(&shop, "outside-leftover");
    let leftover = shop.instances().join(".removing-OLD-123");
    write(&leftover, "mods/old.jar", "old");
    junction(&leftover.join("link"), &outside);
    // A leftover that is itself a link goes as a link.
    let linked = precious(&shop, "outside-root");
    junction(&shop.instances().join(".removing-LINK-1"), &linked);

    service.packs_remove(ID).await.unwrap();

    assert_eq!(shop.leftovers(), Vec::<String>::new());
    is_untouched(&outside);
    is_untouched(&linked);
}

#[tokio::test]
async fn clearing_what_an_interrupted_install_left_does_not_follow_links() {
    let shop = Shop::open().await;
    shop.publish_small(ID).await;
    let service = shop.service("21.0.2");
    let inside = precious(&shop, "linked-from-staging");
    junction(&shop.staging().join("config/link"), &inside);

    service.packs_install(ID, MINECRAFT, &quiet).await.unwrap();
    service.packs_remove(ID).await.unwrap();
    // And a staging folder that is itself a link.
    let root = precious(&shop, "linked-as-staging");
    junction(&shop.staging(), &root);
    service.packs_install(ID, MINECRAFT, &quiet).await.unwrap();

    is_untouched(&inside);
    is_untouched(&root);
    assert!(shop.pack_dir().join("mods/one.jar").is_file());
    assert!(!shop.pack_dir().join("precious.txt").exists());
}

fn choice(target: &str) -> SavedSettings {
    let target = serde_json::from_value(serde_json::json!(target)).unwrap();
    SavedSettings {
        target: Some(target),
        ..SavedSettings::default()
    }
}

#[tokio::test]
async fn a_saved_choice_of_a_pack_that_is_gone_counts_as_no_choice() {
    let shop = Shop::open().await;
    let service = shop.installed_and_played().await;
    let chosen = choice("pack:PACKID");
    assert_eq!(service.usable_settings(chosen.clone()).await, chosen);
    for kept in [choice("26.1.2-fabric"), SavedSettings::default()] {
        assert_eq!(service.usable_settings(kept.clone()).await, kept);
    }
    // An id that differs only in case is another project.
    let twin = service.usable_settings(choice("pack:packid")).await;
    assert_eq!(twin.target, None);

    service.packs_remove(ID).await.unwrap();

    assert_eq!(service.usable_settings(chosen).await.target, None);
}

#[tokio::test]
async fn listing_the_packs_deletes_what_a_removal_left_behind() {
    let shop = Shop::open().await;
    let service = shop.service("21.0.2");
    let outside = precious(&shop, "outside-listing");
    let leftover = shop.instances().join(".removing-OLD-9");
    write(&leftover, "mods/old.jar", "old");
    junction(&leftover.join("link"), &outside);

    assert_eq!(service.packs_list().await.unwrap(), []);

    wait_until("the leftovers are gone", || shop.leftovers().is_empty()).await;
    is_untouched(&outside);
}
