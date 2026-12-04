use serde_json::{Value, json};

use super::*;

const CDN: &str = "https://cdn.modrinth.com";

fn hash() -> String {
    "ab".repeat(64)
}

fn file(path: &str) -> Value {
    json!({
        "path": path,
        "hashes": {"sha1": "x", "sha512": hash()},
        "env": {"client": "required", "server": "required"},
        "downloads": [format!("{CDN}/data/PROJ1/versions/VER1/a.jar")],
        "fileSize": 10,
    })
}

fn index(files: Vec<Value>) -> Value {
    json!({
        "formatVersion": 1, "game": "minecraft", "versionId": "1.0", "name": "A Pack",
        "files": files,
        "dependencies": {"minecraft": "26.1.2", "fabric-loader": "0.19.2"},
    })
}

fn read(value: &Value) -> Result<PackIndex, IndexError> {
    parse(value.to_string().as_bytes(), "26.1.2", CDN)
}

fn with(mut value: Value, pointer: &str, replacement: Value) -> Value {
    *value.pointer_mut(pointer).unwrap() = replacement;
    value
}

#[test]
fn reads_what_to_download_and_where_it_goes() {
    let pack = read(&index(vec![file("mods/a.jar")])).unwrap();

    assert_eq!(pack.loader, "0.19.2");
    assert_eq!(
        pack.files,
        [IndexFile {
            path: "mods/a.jar".to_owned(),
            url: format!("{CDN}/data/PROJ1/versions/VER1/a.jar"),
            sha512: hash(),
            size: 10,
            enabled: true,
        }]
    );
    assert_eq!(pack.skipped, 0);
}

#[test]
fn refuses_anything_but_a_fabric_pack_for_the_chosen_version() {
    let good = index(vec![]);
    for bad in [
        with(good.clone(), "/formatVersion", json!(2)),
        with(good.clone(), "/game", json!("terraria")),
        with(good.clone(), "/dependencies/minecraft", json!("1.21.11")),
        with(
            good.clone(),
            "/dependencies/fabric-loader",
            json!("0.19.2/../x"),
        ),
        with(good.clone(), "/dependencies/fabric-loader", json!("")),
        with(
            good.clone(),
            "/dependencies",
            json!({"minecraft": "26.1.2"}),
        ),
        with(
            good.clone(),
            "/dependencies",
            json!({"minecraft": "26.1.2", "quilt-loader": "1.0"}),
        ),
        with(
            good.clone(),
            "/dependencies",
            json!({"minecraft": "26.1.2", "fabric-loader": "0.19.2", "forge": "1"}),
        ),
    ] {
        assert!(
            matches!(read(&bad), Err(IndexError::Unsupported(_))),
            "{bad}"
        );
    }
    assert!(matches!(
        parse(b"not json", "26.1.2", CDN),
        Err(IndexError::Invalid(_))
    ));
}

#[test]
fn every_file_needs_a_hash_a_size_and_an_address_on_the_file_server() {
    let good = index(vec![file("mods/a.jar")]);
    for bad in [
        with(good.clone(), "/files/0/hashes", json!({"sha1": "x"})),
        with(good.clone(), "/files/0/hashes/sha512", json!("zz")),
        with(good.clone(), "/files/0/fileSize", json!(0)),
        with(good.clone(), "/files/0/fileSize", json!(MAX_FILE_BYTES + 1)),
        with(good.clone(), "/files/0/downloads", json!([])),
        with(
            good.clone(),
            "/files/0/downloads",
            json!(["https://github.com/a/b.jar"]),
        ),
        with(
            good.clone(),
            "/files/0/downloads",
            json!(["https://cdn.modrinth.com.evil.test/a.jar"]),
        ),
        with(
            good.clone(),
            "/files/0/downloads",
            json!(["http://cdn.modrinth.com/a.jar"]),
        ),
    ] {
        assert!(matches!(read(&bad), Err(IndexError::Invalid(_))), "{bad}");
    }
}

#[test]
fn takes_the_address_that_is_on_the_file_server_among_several() {
    let two = with(
        index(vec![file("mods/a.jar")]),
        "/files/0/downloads",
        json!([
            "https://github.com/a/b.jar",
            format!("{CDN}/data/P/versions/V/a.jar")
        ]),
    );

    assert_eq!(
        read(&two).unwrap().files[0].url,
        format!("{CDN}/data/P/versions/V/a.jar")
    );
}

#[test]
fn a_path_that_is_not_safe_or_repeats_refuses_the_whole_pack() {
    for files in [
        vec![file("../a.jar")],
        vec![file("mods/nul.jar")],
        vec![file("mods/a.jar"), file("Mods/A.jar")],
        vec![file("config"), file("config/a")],
    ] {
        assert!(matches!(
            read(&index(files)),
            Err(IndexError::UnsafePath(_))
        ));
    }
}

#[test]
fn too_many_or_too_much_is_refused() {
    let many = (0..=MAX_FILES)
        .map(|n| file(&format!("mods/{n}.jar")))
        .collect();
    assert!(matches!(read(&index(many)), Err(IndexError::TooLarge)));

    let huge = (0..5)
        .map(|n| {
            let mut one = file(&format!("mods/{n}.jar"));
            one["fileSize"] = json!(MAX_FILE_BYTES);
            one
        })
        .collect();
    assert!(matches!(read(&index(huge)), Err(IndexError::TooLarge)));
}

#[test]
fn follows_what_each_file_says_about_the_client() {
    let client = |path: &str, value: &str| {
        let mut one = file(path);
        one["env"]["client"] = json!(value);
        one
    };
    let mut no_env = file("mods/no-env.jar");
    no_env.as_object_mut().unwrap().remove("env");

    let pack = read(&index(vec![
        no_env,
        client("mods/server-only.jar", "unsupported"),
        client("mods/extra.jar", "optional"),
        client("resourcepacks/extra.zip", "optional"),
    ]))
    .unwrap();

    let got: Vec<(&str, bool)> = pack
        .files
        .iter()
        .map(|f| (f.path.as_str(), f.enabled))
        .collect();
    // An optional mod comes disabled; any other optional file stays out.
    assert_eq!(got, [("mods/no-env.jar", true), ("mods/extra.jar", false)]);
}

#[test]
fn leaves_out_what_only_the_launcher_writes_and_what_a_double_click_runs() {
    let pack = read(&index(vec![
        file("instance.json"),
        file(".pvpclient/x.dll"),
        file("config/run.exe"),
        file("mods/a.jar"),
    ]))
    .unwrap();

    assert_eq!(pack.files.len(), 1);
    assert_eq!(pack.skipped, 3);
}

#[test]
fn reads_the_modrinth_ids_from_a_cdn_address() {
    assert_eq!(
        cdn_ids("https://cdn.modrinth.com/data/AANobbMI/versions/tZQ3jqnf/sodium%2B1.jar"),
        Some(("AANobbMI".to_owned(), "tZQ3jqnf".to_owned()))
    );
    for other in [
        "https://cdn.modrinth.com/AANobbMI/versions/tZQ3jqnf/a.jar",
        "https://cdn.modrinth.com/data/a-b/versions/tZQ3jqnf/a.jar",
        "https://cdn.modrinth.com/data/AANobbMI/a.jar",
        "nonsense",
    ] {
        assert_eq!(cdn_ids(other), None, "{other}");
    }
}
