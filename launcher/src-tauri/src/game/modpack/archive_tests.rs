use std::io::Write;

use zip::write::SimpleFileOptions;
use zip::{CompressionMethod, ZipWriter};

use super::*;
use crate::game::mojang::fetch::sha512_hex;

fn options() -> SimpleFileOptions {
    SimpleFileOptions::default().compression_method(CompressionMethod::Deflated)
}

fn zip_of(entries: &[(&str, &[u8])]) -> tempfile::NamedTempFile {
    let file = tempfile::NamedTempFile::new().unwrap();
    let mut writer = ZipWriter::new(file.reopen().unwrap());
    for (name, body) in entries {
        writer.start_file(*name, options()).unwrap();
        writer.write_all(body).unwrap();
    }
    writer.finish().unwrap();
    file
}

fn open(file: &tempfile::NamedTempFile) -> PackArchive {
    PackArchive::open(file.path()).unwrap()
}

fn paths(plan: &Overrides) -> Vec<(&str, Origin)> {
    plan.files
        .iter()
        .map(|f| (f.path.as_str(), f.origin))
        .collect()
}

#[test]
fn reads_the_index_and_refuses_a_zip_without_one() {
    let with = zip_of(&[("modrinth.index.json", b"{}")]);
    let without = zip_of(&[("overrides/a", b"x")]);

    assert_eq!(open(&with).index().unwrap(), b"{}");
    assert!(matches!(
        open(&without).index(),
        Err(ArchiveError::Invalid(_))
    ));
}

#[test]
fn an_index_larger_than_the_limit_is_refused() {
    let big = vec![b' '; MAX_INDEX_BYTES as usize + 1];
    let file = zip_of(&[("modrinth.index.json", &big)]);

    assert!(matches!(open(&file).index(), Err(ArchiveError::TooLarge)));
}

#[test]
fn client_overrides_win_and_server_overrides_stay_out() {
    let file = zip_of(&[
        ("client-overrides/config/a.json", b"client"),
        ("overrides/config/A.json", b"common"),
        ("overrides/options.txt", b"o"),
        ("server-overrides/server.properties", b"s"),
        ("readme.md", b"r"),
    ]);

    let plan = open(&file).overrides().unwrap();

    assert_eq!(
        paths(&plan),
        [
            ("config/a.json", Origin::ClientOverrides),
            ("options.txt", Origin::Overrides),
        ]
    );
}

#[test]
fn a_client_override_replaces_a_mod_whether_either_side_is_disabled() {
    let file = zip_of(&[
        ("overrides/mods/a.jar", b"common"),
        ("client-overrides/mods/A.jar.disabled", b"client"),
        ("overrides/mods/b.jar.disabled", b"common"),
        ("client-overrides/mods/b.jar", b"client"),
        // One folder shipping both is the pack's business, and so are files outside mods.
        ("overrides/mods/c.jar", b"on"),
        ("overrides/mods/c.jar.disabled", b"off"),
        ("overrides/config/d.jar", b"common"),
        ("client-overrides/config/d.jar.disabled", b"client"),
    ]);

    let plan = open(&file).overrides().unwrap();

    assert_eq!(
        paths(&plan),
        [
            ("config/d.jar", Origin::Overrides),
            ("config/d.jar.disabled", Origin::ClientOverrides),
            ("mods/A.jar.disabled", Origin::ClientOverrides),
            ("mods/b.jar", Origin::ClientOverrides),
            ("mods/c.jar", Origin::Overrides),
            ("mods/c.jar.disabled", Origin::Overrides),
        ]
    );
}

#[test]
fn leaves_out_launcher_places_and_double_click_programs_and_counts_them() {
    let file = zip_of(&[
        ("overrides/instance.json", b"x"),
        ("overrides/.pvpclient/log4j2.xml", b"x"),
        ("overrides/tool.exe", b"x"),
        ("overrides/config/lib.dll", b"x"),
        ("overrides/saves/World/level.dat", b"x"),
    ]);

    let plan = open(&file).overrides().unwrap();

    assert_eq!(
        paths(&plan),
        [
            ("config/lib.dll", Origin::Overrides),
            ("saves/World/level.dat", Origin::Overrides),
        ]
    );
    assert_eq!(plan.skipped, 3);
}

#[test]
fn an_unsafe_name_refuses_the_whole_pack() {
    for name in [
        "overrides/../outside.txt",
        "overrides/a/../../outside.txt",
        r"overrides\config\a",
        "overrides/C:/a",
        "overrides/nul",
    ] {
        let file = zip_of(&[(name, b"x")]);

        assert!(
            matches!(open(&file).overrides(), Err(ArchiveError::UnsafePath(_))),
            "{name}"
        );
    }
}

#[test]
fn two_overrides_of_one_folder_that_windows_sees_as_one_are_refused() {
    let file = zip_of(&[("overrides/a.txt", b"1"), ("overrides/A.txt", b"2")]);

    assert!(matches!(
        open(&file).overrides(),
        Err(ArchiveError::UnsafePath(_))
    ));
}

#[test]
fn a_link_inside_the_zip_is_refused() {
    let file = tempfile::NamedTempFile::new().unwrap();
    let mut writer = ZipWriter::new(file.reopen().unwrap());
    writer
        .add_symlink("overrides/link", "C:/Windows", SimpleFileOptions::default())
        .unwrap();
    writer.finish().unwrap();

    assert!(matches!(
        open(&file).overrides(),
        Err(ArchiveError::Invalid(_))
    ));
}

#[test]
fn extracts_each_file_with_its_hash_and_size() {
    let file = zip_of(&[
        ("overrides/config/a b.json", b"hello"),
        ("client-overrides/mods/c.jar", b"jar"),
    ]);
    let dest = tempfile::tempdir().unwrap();
    let mut archive = open(&file);
    let plan = archive.overrides().unwrap();

    let placed = archive.extract(&plan.files, dest.path()).unwrap();

    assert_eq!(
        std::fs::read(dest.path().join("config/a b.json")).unwrap(),
        b"hello"
    );
    let a = placed.iter().find(|f| f.path == "config/a b.json").unwrap();
    assert_eq!(
        (a.size, a.sha512.as_str()),
        (5, sha512_hex(b"hello").as_str())
    );
    assert_eq!(placed.len(), 2);
}

#[test]
fn never_writes_over_a_file_that_is_already_there() {
    let file = zip_of(&[("overrides/a.txt", b"new")]);
    let dest = tempfile::tempdir().unwrap();
    std::fs::write(dest.path().join("a.txt"), "old").unwrap();
    let mut archive = open(&file);
    let plan = archive.overrides().unwrap();

    assert!(archive.extract(&plan.files, dest.path()).is_err());
    assert_eq!(
        std::fs::read_to_string(dest.path().join("a.txt")).unwrap(),
        "old"
    );
}

/// Rewrites the uncompressed size a zip declares for its only entry, in both headers.
fn declare_size(file: &tempfile::NamedTempFile, size: u32) {
    let mut bytes = std::fs::read(file.path()).unwrap();
    for (signature, offset) in [(b"PK\x03\x04", 22), (b"PK\x01\x02", 24)] {
        let at = bytes.windows(4).position(|w| w == signature).unwrap() + offset;
        bytes[at..at + 4].copy_from_slice(&size.to_le_bytes());
    }
    std::fs::write(file.path(), bytes).unwrap();
}

#[test]
fn content_longer_than_declared_is_cut_off_and_refused() {
    let body = vec![b'a'; 100_000];
    let file = zip_of(&[("overrides/bomb.txt", &body)]);
    declare_size(&file, 10);
    let dest = tempfile::tempdir().unwrap();
    let mut archive = open(&file);
    let plan = archive.overrides().unwrap();

    assert!(archive.extract(&plan.files, dest.path()).is_err());
    let written = std::fs::metadata(dest.path().join("bomb.txt")).map_or(0, |m| m.len());
    assert!(written <= 11, "{written}");
}

#[test]
fn a_declared_size_over_the_limits_is_refused_before_extracting() {
    let file = zip_of(&[("overrides/a.bin", b"x")]);
    declare_size(&file, (MAX_OVERRIDE_BYTES + 1) as u32);

    assert!(matches!(
        open(&file).overrides(),
        Err(ArchiveError::TooLarge)
    ));
}
