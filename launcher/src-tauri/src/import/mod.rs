//! Bringing settings, servers and resource packs from another launcher into the game folder.
//!
//! The other launcher's files are only read. In the game folder, settings and servers are merged and
//! the previous files are kept under `.pvpclient/backups`; resource packs are only added.

pub mod error;
pub mod packs;
pub mod run;
pub mod servers;
pub mod settings;
pub mod sources;

pub use error::ImportError;

/// The names the window relies on (`src/lib/import-types.ts`): a rename on this side fails here
/// instead of reaching the window as `undefined`.
#[cfg(test)]
mod wire_tests {
    use serde_json::json;

    use super::ImportError;
    use super::run::{ImportReport, Selection};
    use super::servers::SourceOrInstance;
    use super::sources::{self, ImportRoots, LauncherKind};

    #[test]
    fn a_scan_is_written_in_camel_case_without_the_internal_folder() {
        let root = tempfile::tempdir().unwrap();
        let packs = root.path().join(".minecraft").join("resourcepacks");
        std::fs::create_dir_all(&packs).unwrap();
        std::fs::write(packs.join("a.zip"), b"1").unwrap();
        let roots = ImportRoots {
            app_data: Some(root.path().to_path_buf()),
            user_profile: None,
        };

        let scan = serde_json::to_value(sources::scan(&roots, None)).unwrap();

        let folder = scan["sources"][0]["folder"].clone();
        assert_eq!(
            scan,
            json!({
                "sources": [{
                    "id": "vanilla", "kind": "vanilla", "name": ".minecraft", "folder": folder,
                    "usedBy": [], "hasSettings": false, "servers": 0,
                    "resourcePacks": [{ "name": "a.zip", "bytes": 1, "installed": false }],
                }],
                "withoutFiles": [],
            })
        );
    }

    #[test]
    fn every_launcher_has_the_name_the_window_knows() {
        use LauncherKind::*;
        let kinds = [
            Vanilla, Prism, MultiMc, PolyMc, CurseForge, Modrinth, Lunar, Feather, Badlion,
        ];

        assert_eq!(
            serde_json::to_value(kinds).unwrap(),
            json!([
                "vanilla",
                "prism",
                "multiMc",
                "polyMc",
                "curseForge",
                "modrinth",
                "lunar",
                "feather",
                "badlion"
            ])
        );
    }

    #[test]
    fn reads_the_selection_and_writes_the_report_and_errors() {
        let selection: Selection = serde_json::from_value(json!({
            "controls": true, "options": false, "servers": true, "resourcePacks": ["a.zip"]
        }))
        .unwrap();
        assert!(selection.controls && selection.servers && !selection.options);
        assert_eq!(selection.resource_packs, ["a.zip"]);

        assert_eq!(
            serde_json::to_value(ImportReport::default()).unwrap(),
            json!({
                "controlsImported": false, "optionsImported": false,
                "selectedPacksApplied": false, "serversAdded": 0, "packsCopied": 0,
                "packsSkipped": 0, "backupDir": null,
            })
        );
        assert_eq!(
            serde_json::to_value(ImportError::InvalidServers {
                which: SourceOrInstance::Instance
            })
            .unwrap(),
            json!({ "kind": "invalidServers", "which": "instance" })
        );
        assert_eq!(
            serde_json::to_value(ImportError::GameRunning).unwrap(),
            json!({ "kind": "gameRunning" })
        );
    }
}
