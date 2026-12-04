use super::*;

fn at(seconds: u64) -> SystemTime {
    UNIX_EPOCH + Duration::from_secs(seconds)
}

/// A pack's folder and a `kept/` folder holding its worlds, as a removal leaves them halfway.
fn moved_aside(root: &Path) -> (PathBuf, Kept) {
    let pack = root.join("pack");
    let dir = root.join("kept");
    fs::create_dir_all(&pack).unwrap();
    fs::create_dir_all(dir.join("saves/World")).unwrap();
    fs::write(dir.join("saves/World/level.dat"), "my world").unwrap();
    fs::write(dir.join(record::FILE_NAME), "{}").unwrap();
    let kept = Kept {
        dir,
        moved: vec!["saves"],
    };
    (pack, kept)
}

#[test]
fn undoing_puts_everything_back_and_leaves_no_trace() {
    let root = tempfile::tempdir().unwrap();
    let (pack, kept) = moved_aside(root.path());

    let error = kept.undo(&pack, PackError::NotInstalled);

    assert_eq!(error, PackError::NotInstalled);
    assert!(pack.join("saves/World/level.dat").is_file());
    assert!(!root.path().join("kept").exists());
}

#[cfg(windows)]
#[test]
fn what_cannot_go_back_stays_in_kept_and_the_error_says_where() {
    use std::os::windows::fs::OpenOptionsExt;

    let root = tempfile::tempdir().unwrap();
    let (pack, kept) = moved_aside(root.path());
    let dir = kept.dir.clone();
    // As an antivirus might: others may read it, and nobody may move it.
    let _held = fs::File::options()
        .read(true)
        .share_mode(1)
        .open(dir.join("saves/World/level.dat"))
        .unwrap();

    let error = kept.undo(&pack, PackError::NotInstalled);

    let expected = PackError::LeftInKept {
        kept_dir: dir.to_string_lossy().into_owned(),
    };
    assert_eq!(error, expected);
    assert!(dir.join("saves/World/level.dat").is_file());
    assert!(dir.join(record::FILE_NAME).is_file());
}

#[test]
fn a_date_is_the_day_in_utc() {
    for (seconds, expected) in [
        (0, "1970-01-01"),
        (86_399, "1970-01-01"),
        (951_782_400, "2000-02-29"),
        (1_709_251_199, "2024-02-29"),
        (1_709_251_200, "2024-03-01"),
        (1_795_867_200, "2026-11-28"),
        (1_798_761_599, "2026-12-31"),
        (1_798_761_600, "2027-01-01"),
    ] {
        assert_eq!(date(at(seconds)), expected, "{seconds}");
    }
}

#[test]
fn a_packs_name_becomes_a_folder_name_windows_accepts() {
    for (name, expected) in [
        ("A Fine Pack", "A Fine Pack"),
        ("Pack: [1.21] <b>/\\|?*\"", "Pack_ [1.21] _b_______"),
        ("  ..Dots..  ", "Dots"),
        ("Ñandú 🎮", "Ñandú 🎮"),
        ("", "ID"),
        ("...", "ID"),
        ("CON", "ID"),
        ("a\nb", "a_b"),
    ] {
        assert_eq!(label(name, "ID"), expected, "{name:?}");
    }
    assert_eq!(label(&"x".repeat(200), "ID").len(), MAX_LABEL_CHARS);
}
