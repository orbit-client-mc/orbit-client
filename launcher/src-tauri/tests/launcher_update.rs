//! The newer launcher's installer: downloaded from the release, checked, and only when newer.

use launcher_lib::game::mojang::fetch::sha512_hex;
use launcher_lib::game::release::ReleaseSource;
use launcher_lib::update::{self, UpdateError};
use serde_json::json;
use wiremock::matchers::{method, path};
use wiremock::{Mock, MockServer, ResponseTemplate};

const INSTALLER: &[u8] = b"MZ pretend installer";

/// A release `version` whose manifest lists `body`'s size and `listed_bytes`' hash.
async fn release(version: &str, body: &[u8], listed_bytes: &[u8]) -> (MockServer, ReleaseSource) {
    release_listing(version, body, body.len() as u64, listed_bytes).await
}

/// The same, listing `size` as the installer's size.
async fn release_listing(
    version: &str,
    body: &[u8],
    size: u64,
    listed_bytes: &[u8],
) -> (MockServer, ReleaseSource) {
    let server = MockServer::start().await;
    let prefix = format!("{}/releases/download/", server.uri());
    let name = "Orbit-client-setup.exe";
    let manifest = json!({"schema": 1, "version": version, "files": [
        {"kind": "installer", "name": name, "url": format!("{prefix}v{version}/{name}"),
         "size": size, "sha256": "x", "sha512": sha512_hex(listed_bytes)}]});
    Mock::given(method("GET"))
        .and(path("/latest/manifest.json"))
        .respond_with(ResponseTemplate::new(200).set_body_json(manifest))
        .mount(&server)
        .await;
    Mock::given(method("GET"))
        .and(path(format!("/releases/download/v{version}/{name}")))
        .respond_with(ResponseTemplate::new(200).set_body_bytes(body.to_vec()))
        .mount(&server)
        .await;
    let source = ReleaseSource {
        manifest_url: format!("{}/latest/manifest.json", server.uri()),
        download_prefix: prefix,
        origins: vec![server.uri()],
        packs: Vec::new(),
    };
    (server, source)
}

#[tokio::test]
async fn a_newer_release_is_offered_and_an_equal_one_is_not() {
    let (_server, source) = release("0.2.0", INSTALLER, INSTALLER).await;

    assert_eq!(
        update::newer_launcher(&source, "0.1.9").await.unwrap(),
        Some("0.2.0".to_owned())
    );
    assert_eq!(
        update::newer_launcher(&source, "0.2.0").await.unwrap(),
        None
    );
}

#[tokio::test]
async fn the_newer_installer_is_downloaded_alone_in_its_folder() {
    let (_server, source) = release("0.2.0", INSTALLER, INSTALLER).await;
    let dir = tempfile::tempdir().unwrap();
    let updates = dir.path().join("updates");
    std::fs::create_dir_all(&updates).unwrap();
    std::fs::write(updates.join("Orbit-client-0.1.5-setup.exe"), b"old").unwrap();

    let installer = update::download_installer(&source, "0.1.9", &updates)
        .await
        .unwrap();

    assert_eq!(installer.path, updates.join("Orbit-client-0.2.0-setup.exe"));
    assert_eq!(std::fs::read(&installer.path).unwrap(), INSTALLER);
    assert_eq!(std::fs::read_dir(&updates).unwrap().count(), 1);
}

#[tokio::test]
async fn an_installer_that_is_not_the_listed_one_is_not_kept() {
    let (_server, source) = release("0.2.0", INSTALLER, b"MZ another installer").await;
    let dir = tempfile::tempdir().unwrap();

    let result = update::download_installer(&source, "0.1.9", dir.path()).await;

    assert!(
        matches!(result, Err(UpdateError::Download(_))),
        "{result:?}"
    );
    assert!(!dir.path().join("Orbit-client-0.2.0-setup.exe").exists());
}

#[tokio::test]
async fn nothing_is_downloaded_when_the_release_is_not_newer() {
    let (_server, source) = release("0.2.0", INSTALLER, INSTALLER).await;
    let dir = tempfile::tempdir().unwrap();

    let result = update::download_installer(&source, "0.2.0", dir.path()).await;

    assert!(matches!(result, Err(UpdateError::NotNewer)), "{result:?}");
}

#[tokio::test]
async fn an_older_release_is_neither_offered_nor_downloaded() {
    let (_server, source) = release("0.1.0", INSTALLER, INSTALLER).await;
    let dir = tempfile::tempdir().unwrap();

    assert_eq!(
        update::newer_launcher(&source, "0.1.1").await.unwrap(),
        None
    );
    let result = update::download_installer(&source, "0.1.1", dir.path()).await;
    assert!(matches!(result, Err(UpdateError::NotNewer)), "{result:?}");
}

#[tokio::test]
async fn an_installer_listed_larger_than_allowed_is_refused() {
    let (_server, source) = release_listing("0.2.0", INSTALLER, 65 * 1024 * 1024, INSTALLER).await;
    let dir = tempfile::tempdir().unwrap();

    let result = update::download_installer(&source, "0.1.9", dir.path()).await;

    assert!(matches!(result, Err(UpdateError::Release(_))), "{result:?}");
}

/// Until it has been started, nothing can put another file in the installer's place.
#[cfg(windows)]
#[tokio::test]
async fn the_ready_installer_can_be_read_but_not_changed_or_removed() {
    let (_server, source) = release("0.2.0", INSTALLER, INSTALLER).await;
    let dir = tempfile::tempdir().unwrap();
    let installer = update::download_installer(&source, "0.1.9", dir.path())
        .await
        .unwrap();

    assert_eq!(std::fs::read(&installer.path).unwrap(), INSTALLER);
    assert!(std::fs::write(&installer.path, b"MZ evil").is_err());
    assert!(std::fs::remove_file(&installer.path).is_err());
    assert!(std::fs::rename(&installer.path, dir.path().join("moved.exe")).is_err());

    let path = installer.path.clone();
    drop(installer);
    std::fs::remove_file(path).unwrap();
}
