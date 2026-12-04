use super::*;

fn record() -> PackRecord {
    PackRecord {
        schema: SCHEMA,
        id: "pack-AbC123".to_owned(),
        name: "My Pack".to_owned(),
        project_id: "AbC123".to_owned(),
        version_id: "v1".to_owned(),
        version_number: "1.0.0".to_owned(),
        minecraft: "1.21.11".to_owned(),
        loader_version: "0.18.4".to_owned(),
        mrpack_sha512: "a".repeat(128),
        installed_at: 1_790_000_000,
        icon_url: None,
        files: vec![PlacedFile {
            path: "mods/a b.jar".to_owned(),
            sha512: "b".repeat(128),
            size: 3,
            origin: Origin::ClientOverrides,
        }],
    }
}

#[test]
fn comes_back_as_it_was_written() {
    let dir = tempfile::tempdir().unwrap();

    save(dir.path(), &record()).unwrap();

    assert_eq!(load(dir.path(), "AbC123"), Ok(record()));
    let json: serde_json::Value =
        serde_json::from_slice(&std::fs::read(dir.path().join(FILE_NAME)).unwrap()).unwrap();
    assert_eq!(json["projectId"], "AbC123");
    assert_eq!(json["loaderVersion"], "0.18.4");
    assert_eq!(json["files"][0]["origin"], "client-overrides");
}

#[test]
fn another_id_that_only_differs_in_case_is_not_this_pack() {
    let dir = tempfile::tempdir().unwrap();
    save(dir.path(), &record()).unwrap();

    assert_eq!(load(dir.path(), "abc123"), Err(RecordError::Missing));
}

#[test]
fn a_folder_without_it_is_a_missing_pack() {
    let dir = tempfile::tempdir().unwrap();

    assert_eq!(load(dir.path(), "AbC123"), Err(RecordError::Missing));
}

fn set_aside(dir: &std::path::Path) -> Vec<String> {
    std::fs::read_dir(dir)
        .unwrap()
        .map(|entry| entry.unwrap().file_name().to_string_lossy().into_owned())
        .filter(|name| name.starts_with("pack.json.corrupt-"))
        .collect()
}

#[test]
fn a_damaged_file_is_set_aside() {
    for content in ["{oops", r#"{"schema":1,"id":"x"}"#] {
        let dir = tempfile::tempdir().unwrap();
        std::fs::write(dir.path().join(FILE_NAME), content).unwrap();

        assert_eq!(
            load(dir.path(), "AbC123"),
            Err(RecordError::Corrupt),
            "{content}"
        );
        assert!(!dir.path().join(FILE_NAME).exists());
        let kept = set_aside(dir.path());
        assert_eq!(kept.len(), 1);
        assert_eq!(
            std::fs::read_to_string(dir.path().join(&kept[0])).unwrap(),
            content
        );
    }
}

#[test]
fn a_newer_file_is_left_alone() {
    let dir = tempfile::tempdir().unwrap();
    let file = dir.path().join(FILE_NAME);
    let content = r#"{"schema":2,"anything":true}"#;
    std::fs::write(&file, content).unwrap();

    assert_eq!(load(dir.path(), "AbC123"), Err(RecordError::NewerSchema));
    assert_eq!(std::fs::read_to_string(&file).unwrap(), content);
}

#[test]
fn values_that_would_be_used_as_paths_or_addresses_are_checked() {
    for bad in [
        PackRecord {
            loader_version: "../../x".to_owned(),
            ..record()
        },
        PackRecord {
            id: "pack-other".to_owned(),
            ..record()
        },
        PackRecord {
            icon_url: Some("https://evil.test/a.png".to_owned()),
            ..record()
        },
        PackRecord {
            files: vec![PlacedFile {
                path: "../a".to_owned(),
                ..record().files[0].clone()
            }],
            ..record()
        },
    ] {
        let dir = tempfile::tempdir().unwrap();
        save(dir.path(), &bad).unwrap();

        assert_eq!(
            load(dir.path(), "AbC123"),
            Err(RecordError::Corrupt),
            "{bad:?}"
        );
    }
}

#[test]
fn a_minecraft_version_it_cannot_play_counts_as_damaged() {
    let dir = tempfile::tempdir().unwrap();
    let other = PackRecord {
        minecraft: "1.8.9".to_owned(),
        ..record()
    };
    save(dir.path(), &other).unwrap();

    assert_eq!(load(dir.path(), "AbC123"), Err(RecordError::Corrupt));
}
