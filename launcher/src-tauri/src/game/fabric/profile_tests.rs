use serde_json::{Value, json};
use wiremock::matchers::{method, path};
use wiremock::{Mock, MockServer, ResponseTemplate};

use super::*;
use crate::game::mojang::fetch::{sha1_hex, sha512_hex};

const MC: &str = "1.21.11";
const LOADER: &str = "0.19.3";
const LOADER_PATH: &str = "net/fabricmc/fabric-loader/0.19.3/fabric-loader-0.19.3.jar";
const INTERMEDIARY_PATH: &str = "net/fabricmc/intermediary/1.21.11/intermediary-1.21.11.jar";
const ASM_PATH: &str = "org/ow2/asm/asm/9.9/asm-9.9.jar";

struct Server(MockServer);

impl Server {
    fn endpoints(&self) -> FabricEndpoints {
        FabricEndpoints {
            meta_url: self.0.uri(),
            maven_url: format!("{}/maven", self.0.uri()),
        }
    }

    async fn serve(&self, at: &str, body: impl Into<Vec<u8>>) {
        Mock::given(method("GET"))
            .and(path(at))
            .respond_with(ResponseTemplate::new(200).set_body_bytes(body.into()))
            .mount(&self.0)
            .await;
    }

    /// The profile as Fabric publishes it: one library with its size and two without.
    fn profile(&self) -> Value {
        let maven = format!("{}/maven/", self.0.uri());
        json!({
            "id": "fabric-loader-0.19.3-1.21.11", "inheritsFrom": MC,
            "mainClass": "net.fabricmc.loader.impl.launch.knot.KnotClient",
            "arguments": {"game": [], "jvm": [
                "-XX:+UnlockDiagnosticVMOptions", "-XX:-UseBASE64Intrinsics",
                "-DFabricMcEmu= net.minecraft.client.main.Main ",
            ]},
            "libraries": [
                {"name": "org.ow2.asm:asm:9.9", "url": maven, "sha1": sha1_hex(b"asm"), "size": 3},
                {"name": "net.fabricmc:intermediary:1.21.11", "url": maven},
                {"name": "net.fabricmc:fabric-loader:0.19.3", "url": maven},
            ],
        })
    }

    async fn publish(&self, profile: &Value) {
        self.serve(
            &format!("/v2/versions/loader/{MC}/{LOADER}/profile/json"),
            profile.to_string(),
        )
        .await;
        for (file, body) in [(LOADER_PATH, "loader"), (INTERMEDIARY_PATH, "intermediary")] {
            self.serve(&format!("/maven/{file}"), body).await;
            self.serve(
                &format!("/maven/{file}.sha512"),
                sha512_hex(body.as_bytes()),
            )
            .await;
        }
    }
}

async fn server() -> Server {
    Server(MockServer::start().await)
}

#[tokio::test]
async fn learns_the_size_of_what_the_profile_does_not_say_and_checks_it() {
    let server = server().await;
    server.publish(&server.profile()).await;
    let shared = tempfile::tempdir().unwrap();

    let resolved = resolve(&server.endpoints(), MC, LOADER).await.unwrap();

    // Nothing is written until it is saved.
    assert_eq!(std::fs::read_dir(shared.path()).unwrap().count(), 0);
    let libraries = &resolved.profile.libraries;
    let paths: Vec<&str> = libraries.iter().map(|l| l.path.as_str()).collect();
    assert_eq!(paths, [ASM_PATH, INTERMEDIARY_PATH, LOADER_PATH]);
    assert_eq!(
        (libraries[2].size, libraries[2].sha1.as_str()),
        (6, sha1_hex(b"loader").as_str())
    );
    assert_eq!(
        libraries[0].url,
        format!("{}/maven/{ASM_PATH}", server.0.uri())
    );

    resolved.save(shared.path()).unwrap();

    assert_eq!(
        std::fs::read(shared.path().join("libraries").join(LOADER_PATH)).unwrap(),
        b"loader"
    );
    assert!(
        shared
            .path()
            .join("loaders/fabric/1.21.11/0.19.3.json")
            .is_file()
    );
    assert_eq!(
        load(shared.path(), &server.endpoints(), MC, LOADER),
        Some(resolved.profile)
    );
}

#[tokio::test]
async fn refuses_a_profile_that_asks_for_anything_unexpected() {
    let breakages: [(&str, Value); 10] = [
        (
            "/mainClass",
            json!("net.fabricmc.loader.launch.knot.KnotClient"),
        ),
        ("/inheritsFrom", json!("26.1.2")),
        ("/mainClass", json!("evil.Main")),
        ("/arguments/jvm/0", json!("-javaagent:evil.jar")),
        ("/arguments/game", json!(["--demo"])),
        ("/libraries/0/url", json!("https://evil.test/")),
        ("/libraries/0/name", json!("org.ow2.asm:..:9.9")),
        ("/libraries/0/name", json!("org.ow2.asm:asm:9.9:extra")),
        ("/libraries/0/sha1", json!("zz")),
        // Without the loader itself.
        ("/libraries/2/name", json!("net.fabricmc:other:0.19.3")),
    ];
    for (pointer, value) in breakages {
        let server = server().await;
        let mut profile = server.profile();
        *profile.pointer_mut(pointer).unwrap() = value.clone();
        server.publish(&profile).await;

        let outcome = resolve(&server.endpoints(), MC, LOADER).await;

        assert!(
            matches!(outcome, Err(InstallError::Metadata { .. })),
            "{pointer} {value}: {outcome:?}"
        );
    }
}

#[tokio::test]
async fn a_jar_that_does_not_match_the_hash_beside_it_is_refused() {
    let server = server().await;
    Mock::given(method("GET"))
        .and(path(format!("/maven/{LOADER_PATH}.sha512")))
        .respond_with(ResponseTemplate::new(200).set_body_string("0".repeat(128)))
        .with_priority(1)
        .mount(&server.0)
        .await;
    server.publish(&server.profile()).await;

    let outcome = resolve(&server.endpoints(), MC, LOADER).await;

    assert!(
        matches!(outcome, Err(InstallError::Integrity { .. })),
        "{outcome:?}"
    );
}

#[tokio::test]
async fn names_that_are_not_versions_never_reach_an_address() {
    let server = server().await;
    for (minecraft, loader) in [("../x", LOADER), (MC, "0.19/../3"), (MC, "")] {
        let outcome = resolve(&server.endpoints(), minecraft, loader).await;

        assert!(matches!(outcome, Err(InstallError::Metadata { .. })));
    }
    assert!(server.0.received_requests().await.unwrap().is_empty());
}

#[tokio::test]
async fn a_saved_profile_that_was_changed_or_damaged_is_not_used() {
    let server = server().await;
    server.publish(&server.profile()).await;
    let shared = tempfile::tempdir().unwrap();
    let resolved = resolve(&server.endpoints(), MC, LOADER).await.unwrap();
    resolved.save(shared.path()).unwrap();
    let file = shared.path().join("loaders/fabric/1.21.11/0.19.3.json");
    let good: Value = serde_json::from_slice(&std::fs::read(&file).unwrap()).unwrap();
    let breakages: [(&str, Value); 5] = [
        ("/jvmArgs/0", json!("-javaagent:evil.jar")),
        ("/mainClass", json!("evil.Main")),
        ("/libraries/0/path", json!("../../evil.jar")),
        ("/libraries/0/url", json!("https://evil.test/asm.jar")),
        ("/minecraft", json!("26.1.2")),
    ];

    for (pointer, value) in breakages {
        let mut bad = good.clone();
        *bad.pointer_mut(pointer).unwrap() = value;
        std::fs::write(&file, bad.to_string()).unwrap();

        assert_eq!(
            load(shared.path(), &server.endpoints(), MC, LOADER),
            None,
            "{pointer}"
        );
    }
    std::fs::write(&file, "{").unwrap();
    assert_eq!(load(shared.path(), &server.endpoints(), MC, LOADER), None);
}

/// A running game keeps its loader open, and Windows would refuse to replace it.
#[tokio::test]
async fn saving_leaves_a_jar_that_is_already_right_untouched() {
    let server = server().await;
    server.publish(&server.profile()).await;
    let shared = tempfile::tempdir().unwrap();
    let resolved = resolve(&server.endpoints(), MC, LOADER).await.unwrap();
    resolved.save(shared.path()).unwrap();
    let jar = shared.path().join("libraries").join(LOADER_PATH);
    let mut permissions = std::fs::metadata(&jar).unwrap().permissions();
    permissions.set_readonly(true);
    std::fs::set_permissions(&jar, permissions).unwrap();

    let again = resolved.save(shared.path());

    assert_eq!(again, Ok(()));
}

const OLD_LOADER: &str = "0.11.7";
const OLD_LOADER_PATH: &str = "net/fabricmc/fabric-loader/0.11.7/fabric-loader-0.11.7.jar";
const REMAPPER_PATH: &str = "net/fabricmc/tiny-remapper/0.3.0.70/tiny-remapper-0.3.0.70.jar";

/// A profile as Fabric publishes it for a loader before 0.12. Its remapper has no `.sha512`.
async fn publish_old(server: &Server, main_class: &str, remapper_sha1: &str) {
    let maven = format!("{}/maven/", server.0.uri());
    let profile = json!({
        "inheritsFrom": MC,
        "mainClass": main_class,
        "arguments": {"game": [], "jvm": ["-DFabricMcEmu= net.minecraft.client.main.Main "]},
        "libraries": [
            {"name": "net.fabricmc:tiny-remapper:0.3.0.70", "url": maven},
            {"name": "net.fabricmc:fabric-loader:0.11.7", "url": maven},
        ],
    });
    server
        .serve(
            &format!("/v2/versions/loader/{MC}/{OLD_LOADER}/profile/json"),
            profile.to_string(),
        )
        .await;
    server
        .serve(&format!("/maven/{REMAPPER_PATH}"), "remapper")
        .await;
    server
        .serve(
            &format!("/maven/{REMAPPER_PATH}.sha1"),
            remapper_sha1.to_owned(),
        )
        .await;
    server
        .serve(&format!("/maven/{OLD_LOADER_PATH}"), "old loader")
        .await;
    server
        .serve(
            &format!("/maven/{OLD_LOADER_PATH}.sha512"),
            sha512_hex(b"old loader"),
        )
        .await;
}

const OLD_MAIN_CLASS: &str = "net.fabricmc.loader.launch.knot.KnotClient";

#[tokio::test]
async fn an_old_loader_starts_from_its_old_class_and_may_be_checked_with_sha1() {
    let server = server().await;
    publish_old(&server, OLD_MAIN_CLASS, &sha1_hex(b"remapper")).await;
    let shared = tempfile::tempdir().unwrap();

    let resolved = resolve(&server.endpoints(), MC, OLD_LOADER).await.unwrap();
    resolved.save(shared.path()).unwrap();

    assert_eq!(resolved.profile.main_class, OLD_MAIN_CLASS);
    assert_eq!(
        load(shared.path(), &server.endpoints(), MC, OLD_LOADER),
        Some(resolved.profile)
    );
}

#[tokio::test]
async fn an_old_library_that_does_not_match_its_sha1_is_refused() {
    let server = server().await;
    publish_old(&server, OLD_MAIN_CLASS, &"0".repeat(40)).await;

    let outcome = resolve(&server.endpoints(), MC, OLD_LOADER).await;

    assert!(
        matches!(outcome, Err(InstallError::Integrity { .. })),
        "{outcome:?}"
    );
}

#[tokio::test]
async fn an_old_loader_may_not_use_the_new_main_class() {
    let server = server().await;
    publish_old(&server, MAIN_CLASS, &sha1_hex(b"remapper")).await;

    let outcome = resolve(&server.endpoints(), MC, OLD_LOADER).await;

    assert!(
        matches!(outcome, Err(InstallError::Metadata { .. })),
        "{outcome:?}"
    );
}

#[tokio::test]
async fn a_newer_loader_is_never_checked_with_sha1() {
    let server = server().await;
    Mock::given(method("GET"))
        .and(path(format!("/maven/{INTERMEDIARY_PATH}.sha512")))
        .respond_with(ResponseTemplate::new(404))
        .with_priority(1)
        .mount(&server.0)
        .await;
    server
        .serve(
            &format!("/maven/{INTERMEDIARY_PATH}.sha1"),
            sha1_hex(b"intermediary"),
        )
        .await;
    server.publish(&server.profile()).await;

    let outcome = resolve(&server.endpoints(), MC, LOADER).await;

    assert!(
        matches!(outcome, Err(InstallError::Network { .. })),
        "{outcome:?}"
    );
}
