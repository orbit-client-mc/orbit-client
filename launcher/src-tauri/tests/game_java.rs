//! Java discovery against real processes: the `fake_java` example copied into fake JDK folders.

mod game_support;

use std::fs;
use std::path::Path;

use game_support::fake_java;
use launcher_lib::game::java::{JavaSearch, find, probe};

fn install_fake_jdk(root: &Path, folder: &str, version: &str) {
    let bin = root.join(folder).join("bin");
    fs::create_dir_all(&bin).unwrap();
    let java = bin.join(format!("java{}", std::env::consts::EXE_SUFFIX));
    fs::copy(fake_java(), &java).unwrap();
    let mut sidecar = java.into_os_string();
    sidecar.push(".version");
    fs::write(sidecar, version).unwrap();
}

#[test]
fn probing_a_real_process_reads_its_version_banner() {
    let root = tempfile::tempdir().unwrap();
    install_fake_jdk(root.path(), "jdk-21.0.2", "21.0.2");
    let java = root
        .path()
        .join("jdk-21.0.2/bin")
        .join(format!("java{}", std::env::consts::EXE_SUFFIX));

    let runtime = probe(&java).unwrap();

    assert_eq!(runtime.major, 21);
    assert_eq!(runtime.version, "21.0.2");
    assert_eq!(runtime.vendor.as_deref(), Some("Corretto"));
}

#[test]
fn probing_something_that_is_not_java_gives_nothing() {
    let root = tempfile::tempdir().unwrap();
    let not_java = root.path().join("notes.txt");
    fs::write(&not_java, "hello").unwrap();

    assert_eq!(probe(&not_java), None);
    assert_eq!(probe(&root.path().join("missing.exe")), None);
}

#[test]
fn finds_the_21_among_several_installed_jdks() {
    let root = tempfile::tempdir().unwrap();
    install_fake_jdk(root.path(), "jdk-26.0.1", "26.0.1");
    install_fake_jdk(root.path(), "jdk-17.0.14", "17.0.14");
    install_fake_jdk(root.path(), "jdk-21.0.13", "21.0.13");
    let search = JavaSearch {
        jdk_folders: vec![root.path().to_owned()],
        ..JavaSearch::default()
    };

    let found = find(&search, probe).unwrap();

    assert_eq!(found.major, 21);
    assert_eq!(found.version, "21.0.13");
}

#[test]
fn finds_nothing_when_only_other_versions_are_installed() {
    let root = tempfile::tempdir().unwrap();
    install_fake_jdk(root.path(), "jdk-26.0.1", "26.0.1");
    let search = JavaSearch {
        jdk_folders: vec![root.path().to_owned()],
        ..JavaSearch::default()
    };

    // `java` on the PATH is also a candidate; keep the test about the folder by checking that no
    // result comes from it.
    let found = find(&search, probe);

    assert!(found.is_none_or(|runtime| !runtime.path.starts_with(root.path())));
}
