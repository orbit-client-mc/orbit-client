//! The exact JSON the webview receives. `src/lib/game-types.ts` is written from these assertions, so
//! a renamed field fails here instead of showing up as `undefined` in the window.

use std::path::PathBuf;

use launcher_lib::auth::AuthError;
use launcher_lib::game::GameError;
use launcher_lib::game::fabric::manage::{Added, InstalledMod, ModSource, ModsOpError, Removed};
use launcher_lib::game::java::JavaRuntime;
use launcher_lib::game::jvm_args::IssueCode;
use launcher_lib::game::log::{LogLevel, LogLine, LogStream};
use launcher_lib::game::modpack::error::PackError;
use launcher_lib::game::modpack::install::{PackProgress, PackStage};
use launcher_lib::game::modpack::record::RecordError;
use launcher_lib::game::modpack::remove::PackRemoved;
use launcher_lib::game::mojang::install::InstallProgress;
use launcher_lib::game::project::ProjectJar;
use launcher_lib::game::service::{PackInstalled, PackSummary, Readiness};
use launcher_lib::game::supervisor::GameStatus;
use launcher_lib::game::target::{LaunchTarget, PlayTarget};
use launcher_lib::modrinth::{
    Channel, GalleryImage, ModHit, ProjectKind, ProjectPage, SearchPage, VersionSummary,
};
use serde_json::{Value, json};

fn wire<T: serde::Serialize>(value: &T) -> Value {
    serde_json::to_value(value).unwrap()
}

#[test]
fn every_game_status_is_tagged_by_state_with_camel_case_fields() {
    assert_eq!(wire(&GameStatus::Idle), json!({ "state": "idle" }));
    assert_eq!(wire(&GameStatus::Starting), json!({ "state": "starting" }));
    assert_eq!(
        wire(&GameStatus::Running {
            pid: 4242,
            started_at: 1_795_521_829
        }),
        json!({ "state": "running", "pid": 4242, "startedAt": 1_795_521_829u64 })
    );
    assert_eq!(
        wire(&GameStatus::Exited {
            code: Some(1),
            crashed: true,
            ran_seconds: 12
        }),
        json!({ "state": "exited", "code": 1, "crashed": true, "ranSeconds": 12 })
    );
    assert_eq!(
        wire(&GameStatus::Exited {
            code: None,
            crashed: false,
            ran_seconds: 0
        }),
        json!({ "state": "exited", "code": null, "crashed": false, "ranSeconds": 0 }),
        "a process killed by a signal has no exit code"
    );
}

#[test]
fn a_log_line_carries_its_sequence_level_stream_and_text() {
    let line = LogLine {
        seq: 7,
        level: LogLevel::Warn,
        stream: LogStream::Stderr,
        text: "[04:37:12] [main/WARN] (FabricLoader) hi".to_owned(),
    };

    assert_eq!(
        wire(&line),
        json!({ "seq": 7, "level": "warn", "stream": "stderr", "text": "[04:37:12] [main/WARN] (FabricLoader) hi" })
    );
    for (level, name) in [
        (LogLevel::Debug, "debug"),
        (LogLevel::Info, "info"),
        (LogLevel::Warn, "warn"),
        (LogLevel::Error, "error"),
    ] {
        assert_eq!(wire(&level), json!(name));
    }
    for (stream, name) in [
        (LogStream::Stdout, "stdout"),
        (LogStream::Stderr, "stderr"),
        (LogStream::Launcher, "launcher"),
    ] {
        assert_eq!(wire(&stream), json!(name));
    }
}

#[test]
fn download_progress_uses_camel_case() {
    let progress = InstallProgress {
        done_bytes: 1,
        total_bytes: 2,
    };

    assert_eq!(wire(&progress), json!({ "doneBytes": 1, "totalBytes": 2 }));
}

#[test]
fn readiness_nests_the_java_runtime_the_jar_and_the_problems() {
    let readiness = Readiness {
        target: LaunchTarget::Orbit189.into(),
        minecraft: None,
        java_major: 21,
        installed: None,
        java: Some(JavaRuntime {
            path: PathBuf::from("C:/jdk/bin/java.exe"),
            version: "21.0.2".to_owned(),
            major: 21,
            vendor: Some("Corretto".to_owned()),
        }),
        jar: Some(ProjectJar {
            path: PathBuf::from("C:/repo/build/libs/pvpclient.jar"),
            built_at: 1_795_521_829,
            newer_sources: 3,
            newest_source: Some("modules/pvp/src/A.java".to_owned()),
        }),
        problems: vec![GameError::JavaNotFound { major: 21 }],
        instance_dir: "C:/data/instances/default".to_owned(),
    };

    assert_eq!(
        wire(&readiness),
        json!({
            "target": "1.8.9-orbit",
            "minecraft": null,
            "javaMajor": 21,
            "installed": null,
            "java": {
                "path": "C:/jdk/bin/java.exe",
                "version": "21.0.2",
                "major": 21,
                "vendor": "Corretto"
            },
            "jar": {
                "path": "C:/repo/build/libs/pvpclient.jar",
                "builtAt": 1_795_521_829u64,
                "newerSources": 3,
                "newestSource": "modules/pvp/src/A.java"
            },
            "problems": [{ "kind": "javaNotFound", "major": 21 }],
            "instanceDir": "C:/data/instances/default"
        })
    );
}

#[test]
fn readiness_with_nothing_found_uses_null_not_missing_fields() {
    let readiness = Readiness {
        target: LaunchTarget::VANILLA_2612.into(),
        minecraft: Some("26.1.2".to_owned()),
        java_major: 25,
        installed: Some(false),
        java: None,
        jar: None,
        problems: Vec::new(),
        instance_dir: String::new(),
    };

    let json = wire(&readiness);

    assert_eq!(json["target"], json!("26.1.2-vanilla"));
    assert_eq!(json["minecraft"], json!("26.1.2"));
    assert_eq!(json["installed"], json!(false));
    assert_eq!(json["java"], Value::Null);
    assert_eq!(json["jar"], Value::Null);
    assert_eq!(json["problems"], json!([]));
}

#[test]
fn a_search_page_is_the_same_for_mods_and_packs() {
    let page = SearchPage {
        hits: vec![ModHit {
            project_id: "AbC123".to_owned(),
            slug: "fine".to_owned(),
            title: "Fine".to_owned(),
            author: "someone".to_owned(),
            description: "a pack".to_owned(),
            downloads: 7,
            icon_url: None,
        }],
        total: 41,
        offset: 20,
    };

    assert_eq!(
        wire(&page),
        json!({
            "hits": [{
                "projectId": "AbC123", "slug": "fine", "title": "Fine", "author": "someone",
                "description": "a pack", "downloads": 7, "iconUrl": null
            }],
            "total": 41,
            "offset": 20
        })
    );
}

#[test]
fn the_shapes_of_a_project_page_and_its_versions() {
    let page = ProjectPage {
        project_id: "AbC123".to_owned(),
        kind: ProjectKind::Modpack,
        title: "Fine".to_owned(),
        description: "short".to_owned(),
        body: "# long".to_owned(),
        icon_url: None,
        downloads: 7,
        followers: 2,
        categories: vec!["adventure".to_owned()],
        license: None,
        published: "2021-01-03T00:53:34Z".to_owned(),
        updated: "2026-11-25T00:08:28Z".to_owned(),
        gallery: vec![GalleryImage {
            url: "small".to_owned(),
            full_url: "full".to_owned(),
            title: None,
            description: Some("a picture".to_owned()),
        }],
    };
    assert_eq!(
        wire(&page),
        json!({
            "projectId": "AbC123", "kind": "modpack", "title": "Fine", "description": "short",
            "body": "# long", "iconUrl": null, "downloads": 7, "followers": 2,
            "categories": ["adventure"], "license": null,
            "published": "2021-01-03T00:53:34Z", "updated": "2026-11-25T00:08:28Z",
            "gallery": [{
                "url": "small", "fullUrl": "full", "title": null, "description": "a picture"
            }]
        })
    );
    assert_eq!(wire(&ProjectKind::Mod), json!("mod"));
    let version = VersionSummary {
        id: "V1".to_owned(),
        number: "1.0".to_owned(),
        name: "One".to_owned(),
        channel: Channel::Alpha,
        minecraft: vec!["26.1.2".to_owned()],
        published: "2026-11-25T00:08:28Z".to_owned(),
        downloads: 3,
    };
    assert_eq!(
        wire(&version),
        json!({
            "id": "V1", "number": "1.0", "name": "One", "channel": "alpha",
            "minecraft": ["26.1.2"], "published": "2026-11-25T00:08:28Z", "downloads": 3
        })
    );
}

#[test]
fn the_shapes_of_the_mod_commands() {
    let installed = InstalledMod {
        file: "a b.jar".to_owned(),
        source: ModSource::Pack,
        project_id: None,
        version_id: Some("AbC123".to_owned()),
        enabled: false,
        present: true,
        dependency: false,
        toggleable: true,
        removable: false,
    };
    assert_eq!(
        wire(&installed),
        json!({
            "file": "a b.jar", "source": "pack", "projectId": null, "versionId": "AbC123",
            "enabled": false, "present": true, "dependency": false, "toggleable": true, "removable": false
        })
    );
    for (source, name) in [
        (ModSource::Base, "base"),
        (ModSource::Modrinth, "modrinth"),
        (ModSource::Local, "local"),
    ] {
        assert_eq!(wire(&source), json!(name));
    }
    let added = Added {
        files: vec!["a.jar".to_owned()],
        disabled_dependencies: vec!["b.jar".to_owned()],
        prereleases: Vec::new(),
    };
    assert_eq!(
        wire(&added),
        json!({ "files": ["a.jar"], "disabledDependencies": ["b.jar"], "prereleases": [] })
    );
    assert_eq!(
        wire(&Removed { kept_file: true }),
        json!({ "keptFile": true })
    );

    let name = || "A".to_owned();
    let errors = [
        (
            ModsOpError::NoModsForTarget,
            json!({ "kind": "noModsForTarget" }),
        ),
        (ModsOpError::Busy, json!({ "kind": "busy" })),
        (
            ModsOpError::AlreadyInstalled,
            json!({ "kind": "alreadyInstalled" }),
        ),
        (
            ModsOpError::NoCompatibleVersion { name: name() },
            json!({ "kind": "noCompatibleVersion", "name": "A" }),
        ),
        (
            ModsOpError::VersionConflict { name: name() },
            json!({ "kind": "versionConflict", "name": "A" }),
        ),
        (
            ModsOpError::Incompatible {
                name: name(),
                with: "B".to_owned(),
            },
            json!({ "kind": "incompatible", "name": "A", "with": "B" }),
        ),
        (
            ModsOpError::NameTaken { file: name() },
            json!({ "kind": "nameTaken", "file": "A" }),
        ),
        (ModsOpError::TooMany, json!({ "kind": "tooMany" })),
        (ModsOpError::NotAllowed, json!({ "kind": "notAllowed" })),
        (
            ModsOpError::InvalidResponse { message: name() },
            json!({ "kind": "invalidResponse", "message": "A" }),
        ),
        (
            ModsOpError::Network { message: name() },
            json!({ "kind": "network", "message": "A" }),
        ),
        (
            ModsOpError::Integrity { file: name() },
            json!({ "kind": "integrity", "file": "A" }),
        ),
        (
            ModsOpError::DiskSpace {
                needed_mb: 2,
                free_mb: 1,
            },
            json!({ "kind": "diskSpace", "neededMb": 2, "freeMb": 1 }),
        ),
        (
            ModsOpError::Storage { message: name() },
            json!({ "kind": "storage", "message": "A" }),
        ),
    ];
    for (error, expected) in errors {
        assert_eq!(wire(&error), expected);
    }
}

#[test]
fn the_shapes_of_the_modpack_commands() {
    let summary = PackSummary {
        id: "AbC123".to_owned(),
        name: Some("A Pack".to_owned()),
        version_number: Some("1.2".to_owned()),
        minecraft: Some("1.21.11".to_owned()),
        icon_url: None,
        problem: None,
    };
    assert_eq!(
        wire(&summary),
        json!({
            "id": "AbC123", "name": "A Pack", "versionNumber": "1.2", "minecraft": "1.21.11",
            "iconUrl": null, "problem": null
        })
    );
    assert_eq!(
        wire(&PackInstalled {
            pack: summary.clone(),
            skipped_files: 2,
        }),
        json!({ "pack": wire(&summary), "skippedFiles": 2 })
    );
    assert_eq!(
        wire(&PackRemoved { kept_dir: None }),
        json!({ "keptDir": null })
    );
    let progress = PackProgress {
        stage: PackStage::Extracting,
        done_bytes: 1,
        total_bytes: 2,
    };
    assert_eq!(
        wire(&progress),
        json!({ "stage": "extracting", "doneBytes": 1, "totalBytes": 2 })
    );
    assert_eq!(wire(&PackStage::Pack), json!("pack"));
    assert_eq!(wire(&PackStage::Files), json!("files"));

    let text = || "x".to_owned();
    let errors = [
        (PackError::Busy, json!({ "kind": "busy" })),
        (PackError::NotInstalled, json!({ "kind": "notInstalled" })),
        (PackError::GameRunning, json!({ "kind": "gameRunning" })),
        (
            PackError::LeftInKept { kept_dir: text() },
            json!({ "kind": "leftInKept", "keptDir": "x" }),
        ),
        (
            PackError::LinkedIntoPack { path: text() },
            json!({ "kind": "linkedIntoPack", "path": "x" }),
        ),
        (PackError::NewerLauncher, json!({ "kind": "newerLauncher" })),
        (
            PackError::RemoveDenied { message: text() },
            json!({ "kind": "removeDenied", "message": "x" }),
        ),
        (
            PackError::AlreadyInstalled,
            json!({ "kind": "alreadyInstalled" }),
        ),
        (
            PackError::FolderInTheWay { folder: text() },
            json!({ "kind": "folderInTheWay", "folder": "x" }),
        ),
        (
            PackError::UnsupportedMinecraft { minecraft: text() },
            json!({ "kind": "unsupportedMinecraft", "minecraft": "x" }),
        ),
        (
            PackError::NoCompatibleVersion,
            json!({ "kind": "noCompatibleVersion" }),
        ),
        (
            PackError::JavaNotFound { major: 21 },
            json!({ "kind": "javaNotFound", "major": 21 }),
        ),
        (PackError::Cancelled, json!({ "kind": "cancelled" })),
        (
            PackError::InvalidPack { message: text() },
            json!({ "kind": "invalidPack", "message": "x" }),
        ),
        (PackError::TooLarge, json!({ "kind": "tooLarge" })),
        (
            PackError::InvalidResponse { message: text() },
            json!({ "kind": "invalidResponse", "message": "x" }),
        ),
        (
            PackError::Network {
                url: text(),
                message: text(),
            },
            json!({ "kind": "network", "url": "x", "message": "x" }),
        ),
        (
            PackError::Integrity { file: text() },
            json!({ "kind": "integrity", "file": "x" }),
        ),
        (
            PackError::DiskSpace {
                needed_mb: 2,
                free_mb: 1,
            },
            json!({ "kind": "diskSpace", "neededMb": 2, "freeMb": 1 }),
        ),
        (
            PackError::PublishDenied { message: text() },
            json!({ "kind": "publishDenied", "message": "x" }),
        ),
        (
            PackError::Storage { message: text() },
            json!({ "kind": "storage", "message": "x" }),
        ),
    ];
    for (error, expected) in errors {
        assert_eq!(wire(&error), expected);
    }
}

#[test]
fn a_chosen_modpack_travels_as_one_string() {
    let choice = PlayTarget::parse("pack:AbC123").unwrap();

    assert_eq!(wire(&choice), json!("pack:AbC123"));
    for (problem, name) in [
        (RecordError::Missing, "missing"),
        (RecordError::Corrupt, "corrupt"),
        (RecordError::NewerSchema, "newerSchema"),
        (RecordError::Unreadable, "unreadable"),
    ] {
        assert_eq!(wire(&problem), json!(name));
    }
}

#[test]
fn every_game_error_has_its_kind_and_camel_case_details() {
    let cases: Vec<(GameError, Value)> = vec![
        (
            GameError::JavaNotFound { major: 25 },
            json!({ "kind": "javaNotFound", "major": 25 }),
        ),
        (
            GameError::DownloadFailed {
                url: "https://x/y".to_owned(),
                message: "HTTP 500".to_owned(),
            },
            json!({ "kind": "downloadFailed", "url": "https://x/y", "message": "HTTP 500" }),
        ),
        (
            GameError::DownloadCorrupt {
                file: "https://x/y".to_owned(),
            },
            json!({ "kind": "downloadCorrupt", "file": "https://x/y" }),
        ),
        (
            GameError::VersionMetadata {
                message: "bad".to_owned(),
            },
            json!({ "kind": "versionMetadata", "message": "bad" }),
        ),
        (
            GameError::DiskSpace {
                needed_mb: 900,
                free_mb: 100,
            },
            json!({ "kind": "diskSpace", "neededMb": 900, "freeMb": 100 }),
        ),
        (
            GameError::InstallCancelled,
            json!({ "kind": "installCancelled" }),
        ),
        (
            GameError::ModpackUnavailable {
                problem: RecordError::NewerSchema,
            },
            json!({ "kind": "modpackUnavailable", "problem": "newerSchema" }),
        ),
        (
            GameError::ProjectJarMissing {
                libs_dir: "C:/r/build/libs".to_owned(),
            },
            json!({ "kind": "projectJarMissing", "libsDir": "C:/r/build/libs" }),
        ),
        (
            GameError::ClasspathListMissing {
                path: "C:/r/.gradle/x.txt".to_owned(),
            },
            json!({ "kind": "classpathListMissing", "path": "C:/r/.gradle/x.txt" }),
        ),
        (
            GameError::FilesMissing {
                what: "the vanilla client".to_owned(),
                path: "C:/x.jar".to_owned(),
            },
            json!({ "kind": "filesMissing", "what": "the vanilla client", "path": "C:/x.jar" }),
        ),
        (
            GameError::InvalidJvmArgs {
                arg: Some("-javaagent:x".to_owned()),
                code: IssueCode::Agent,
            },
            json!({ "kind": "invalidJvmArgs", "arg": "-javaagent:x", "code": "agent" }),
        ),
        (
            GameError::InvalidJvmArgs {
                arg: None,
                code: IssueCode::TooLong,
            },
            json!({ "kind": "invalidJvmArgs", "arg": null, "code": "tooLong" }),
        ),
        (
            GameError::MemoryOutOfRange { gb: 99 },
            json!({ "kind": "memoryOutOfRange", "gb": 99 }),
        ),
        (
            GameError::InvalidSession {
                field: "uuid".to_owned(),
            },
            json!({ "kind": "invalidSession", "field": "uuid" }),
        ),
        (
            GameError::Session {
                error: AuthError::SignInRequired,
            },
            json!({ "kind": "session", "error": { "kind": "signInRequired" } }),
        ),
        (
            GameError::AlreadyRunning,
            json!({ "kind": "alreadyRunning" }),
        ),
        (
            GameError::ImportInProgress,
            json!({ "kind": "importInProgress" }),
        ),
        (
            GameError::Instance {
                message: "disk full".to_owned(),
            },
            json!({ "kind": "instance", "message": "disk full" }),
        ),
        (
            GameError::Spawn {
                message: "not found".to_owned(),
            },
            json!({ "kind": "spawn", "message": "not found" }),
        ),
    ];

    for (error, expected) in cases {
        assert_eq!(wire(&error), expected, "{error:?}");
    }
}
