use super::*;

fn downloaded(path: &str, enabled: bool) -> IndexFile {
    IndexFile {
        path: path.to_owned(),
        url: format!("https://cdn.modrinth.com/{path}"),
        sha512: "ab".repeat(64),
        size: 1,
        enabled,
    }
}

fn kept(index: &[IndexFile], overrides: &[&str]) -> Vec<String> {
    merge(index, overrides.iter().copied())
        .unwrap()
        .into_iter()
        .map(|file| file.path.clone())
        .collect()
}

#[test]
fn what_the_overrides_do_not_touch_is_downloaded() {
    let index = [downloaded("mods/a.jar", true), downloaded("config/b", true)];

    assert_eq!(
        kept(&index, &["options.txt", "config/c"]),
        ["mods/a.jar", "config/b"]
    );
}

#[test]
fn an_override_replaces_the_download_of_the_same_file_whatever_its_case() {
    let index = [
        downloaded("mods/a.jar", true),
        downloaded("config/B.json", true),
    ];

    assert_eq!(kept(&index, &["Config/b.json"]), ["mods/a.jar"]);
}

#[test]
fn a_mod_and_its_disabled_name_are_the_same_mod() {
    for (index, replacement) in [
        // An optional mod, which would be written as `x.jar.disabled`, shipped for real.
        (downloaded("mods/x.jar", false), "mods/x.jar"),
        (downloaded("mods/x.jar", false), "mods/x.jar.disabled"),
        // A mod the overrides ship switched off.
        (downloaded("mods/x.jar", true), "mods/X.jar.disabled"),
    ] {
        assert!(kept(&[index], &[replacement]).is_empty(), "{replacement}");
    }
}

#[test]
fn outside_mods_the_disabled_name_is_just_another_file() {
    let index = [downloaded("config/x.jar", true)];

    assert_eq!(kept(&index, &["config/x.jar.disabled"]), ["config/x.jar"]);
}

#[test]
fn a_file_and_a_folder_cannot_share_a_name_across_the_two() {
    for (index, over) in [("config", "config/a"), ("config/a", "Config")] {
        let files = [downloaded(index, true)];

        let outcome = merge(&files, [over]);

        assert!(
            matches!(outcome, Err(IndexError::UnsafePath(_))),
            "{index} {over}"
        );
    }
}
