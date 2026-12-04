use super::*;

#[test]
fn accepts_the_kinds_of_names_real_packs_use() {
    for path in [
        "mods/sodium-fabric-0.9.2+mc26.1.2.jar",
        "mods/[Fabric 1.21] Better Mod (v2).jar",
        "resourcepacks/§d§lGlowy Nether Portals.zip",
        "resourcepacks/Chat Reporting Helper.zip",
        "shaderpacks/ComplementaryReimagined_r5.8.1 + EuphoriaPatches_1.9.3/shaders/a.glsl",
        "config/yosbr/options.txt",
        ".mixin.out/class/a.class",
        "options.txt",
    ] {
        assert!(instance_path(path).is_some(), "{path}");
    }
}

#[test]
fn builds_the_path_part_by_part() {
    let expected: std::path::PathBuf = ["mods", "a b.jar"].iter().collect();

    assert_eq!(instance_path("mods/a b.jar"), Some(expected));
}

#[test]
fn refuses_whatever_could_leave_the_folder_or_confuse_windows() {
    for path in [
        "",
        "/mods/a.jar",
        "mods//a.jar",
        "mods/",
        "..",
        "mods/../../a.jar",
        "./a",
        "mods/.",
        r"mods\a.jar",
        "C:/a",
        "C:a.jar",
        "mods/a.jar:stream",
        "mods/a<b",
        "mods/a>b",
        "mods/a\"b",
        "mods/a|b",
        "mods/a?b",
        "mods/a*b",
        "mods/a\u{0}b",
        "mods/a\nb",
        "mods/a\u{7f}b",
        "mods/a.jar.",
        "mods/a.jar ",
        "mods /a.jar",
        "config./a",
        "CON",
        "mods/nul.jar",
        "mods/Aux .txt",
        "config/COM1.json",
        "config/lpt9",
        "config/com¹.txt",
        "CONIN$",
        "conout$.log",
        "com0.txt",
        "lpt0",
    ] {
        assert_eq!(instance_path(path), None, "{path:?}");
    }
}

#[test]
fn names_that_only_look_reserved_are_fine() {
    for path in [
        "console.txt",
        "com10.json",
        "nulls/a",
        "auxiliary.jar",
        "lpt",
    ] {
        assert!(instance_path(path).is_some(), "{path}");
    }
}

#[test]
fn a_path_has_a_length_that_fits_under_the_windows_limit() {
    let fits = "a".repeat(MAX_PATH_UNITS);
    let long = "a".repeat(MAX_PATH_UNITS + 1);

    assert!(instance_path(&fits).is_some());
    assert!(instance_path(&long).is_none());
    // The total is counted as Windows counts it, not in bytes: this one is 200 bytes.
    assert!(instance_path(&"ñ".repeat(100)).is_some());
    // One part, though, has a limit in bytes too.
    assert!(instance_path(&"ñ".repeat(128)).is_none());
}

#[test]
fn knows_the_places_only_the_launcher_writes() {
    for path in [
        ".pvpclient/log4j2.xml",
        ".PvPClient/x",
        "logs/latest.log",
        "Logs/a",
        "pack.json",
        "PACK.JSON",
        "instance.json",
        "pack.json/inside",
        // The short name Windows may give the launcher's folder.
        "PVPCLI~1/x.cfg",
        "pvpcli~2",
    ] {
        assert!(is_launcher_path(path), "{path}");
    }
    for path in [
        "config/pack.json",
        "resourcepacks/logs/a",
        "saves/w/level.dat",
        "logs.txt",
        "pvpcli/x",
        "config/PVPCLI~1",
    ] {
        assert!(!is_launcher_path(path), "{path}");
    }
}

#[test]
fn knows_what_a_double_click_would_run() {
    for path in [
        "a.exe",
        "config/B.BAT",
        "x.cmd",
        "x.com",
        "x.scr",
        "x.ps1",
        "x.vbs",
        "x.lnk",
        "x.msi",
        "x.hta",
        "x.pif",
        "x.wsf",
        "x.wsh",
        "x.jse",
        "x.VBE",
        "x.reg",
        "x.msp",
        "x.cpl",
        "x.msc",
        "x.chm",
        "x.appref-ms",
        "x.url",
        "x.scf",
        "x.library-ms",
        "saves/w/x.searchConnector-ms",
    ] {
        assert!(is_click_to_run(path), "{path}");
    }
    for path in [
        "mods/a.jar",
        "config/lib.dll",
        "kubejs/a.js",
        "A.class",
        "exe",
        "a.exe/readme.txt",
    ] {
        assert!(!is_click_to_run(path), "{path}");
    }
}

#[test]
fn two_paths_that_windows_sees_as_one_collide() {
    let mut set = PathSet::default();

    assert!(set.insert("mods/A.jar"));
    assert!(!set.insert("Mods/a.JAR"));
    assert!(set.insert("mods/b.jar"));
}

#[test]
fn a_file_cannot_also_be_a_folder() {
    let mut set = PathSet::default();
    assert!(set.insert("config/a"));

    assert!(!set.insert("config"));
    assert!(!set.insert("Config/A/b"));
    assert!(set.insert("config/b"));
}
