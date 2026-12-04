use super::*;

fn put(path: &str, enabled: bool, hash: &str) -> Put {
    Put {
        file: PlacedFile {
            path: path.to_owned(),
            sha512: hash.to_owned(),
            size: 1,
            origin: Origin::Index,
        },
        enabled,
        ids: Default::default(),
    }
}

#[test]
fn a_mod_is_a_jar_right_inside_mods_enabled_or_not() {
    for (path, expected) in [
        ("mods/a.jar", Some(("a.jar", true))),
        ("Mods/a.JAR", Some(("a.JAR", true))),
        ("mods/a.jar.disabled", Some(("a.jar", false))),
        ("mods/a.jar.DISABLED", Some(("a.jar", false))),
        ("mods/ñandú.jar", Some(("ñandú.jar", true))),
        ("mods/sub/a.jar", None),
        ("mods/readme.txt", None),
        ("mods/ñ", None),
        ("config/a.jar", None),
        ("a.jar", None),
    ] {
        assert_eq!(mod_jar(path), expected, "{path}");
    }
}

#[test]
fn a_jar_and_its_disabled_twin_make_one_entry_for_the_enabled_one() {
    for placed in [
        [
            put("mods/a.jar", true, "on"),
            put("mods/A.jar.disabled", true, "off"),
        ],
        [
            put("mods/A.jar.disabled", true, "off"),
            put("mods/a.jar", true, "on"),
        ],
    ] {
        let found = jars(&placed);

        assert_eq!(found.len(), 1);
        assert_eq!(
            (
                found[0].file.as_str(),
                found[0].sha512.as_str(),
                found[0].enabled
            ),
            ("a.jar", "on", true)
        );
    }
}

#[test]
fn a_mod_the_index_leaves_off_is_a_disabled_entry() {
    let found = jars(&[put("mods/a.jar", false, "x")]);

    assert!(!found[0].enabled);
}

#[test]
fn a_name_from_modrinth_is_kept_to_plain_text_of_a_bounded_length() {
    assert_eq!(plain("  A \u{7}Pack\n ", "id"), "A Pack");
    assert_eq!(plain("\u{0}\n ", "id"), "id");
    assert_eq!(
        plain(&"ñ".repeat(300), "id").chars().count(),
        MAX_NAME_CHARS
    );
}

#[test]
fn saves_are_the_players_whatever_their_case() {
    assert!(is_save("saves/World/level.dat"));
    assert!(is_save("Saves/x"));
    assert!(!is_save("config/saves/x"));
    assert!(!is_save("savesx/y"));
}
