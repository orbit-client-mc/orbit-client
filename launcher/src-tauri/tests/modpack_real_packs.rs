//! Reads real `.mrpack` files through the same checks an install uses, writing nothing. Run with
//! `ORBIT_PACKS_DIR` naming a folder of packs:
//! `cargo test --test modpack_real_packs -- --ignored --nocapture`

use launcher_lib::game::modpack::archive::PackArchive;
use launcher_lib::game::modpack::index;
use launcher_lib::game::modpack::merge::merge;

const FILE_SERVER: &str = "https://cdn.modrinth.com";

#[test]
#[ignore = "needs real packs: set ORBIT_PACKS_DIR"]
fn accepts_the_packs_in_the_folder() {
    let folder = std::env::var("ORBIT_PACKS_DIR").expect("ORBIT_PACKS_DIR");
    let mut read = 0;
    let mut refused = Vec::new();
    for entry in std::fs::read_dir(folder).unwrap() {
        let path = entry.unwrap().path();
        if path.extension().is_none_or(|e| e != "mrpack") {
            continue;
        }
        read += 1;
        let name = path.file_name().unwrap().to_string_lossy().into_owned();
        let checked = PackArchive::open(&path)
            .map_err(|e| e.to_string())
            .and_then(|mut archive| {
                let bytes = archive.index().map_err(|e| e.to_string())?;
                let json: serde_json::Value =
                    serde_json::from_slice(&bytes).map_err(|e| e.to_string())?;
                let minecraft = json["dependencies"]["minecraft"]
                    .as_str()
                    .unwrap_or_default()
                    .to_owned();
                let pack =
                    index::parse(&bytes, &minecraft, FILE_SERVER).map_err(|e| e.to_string())?;
                let overrides = archive.overrides().map_err(|e| e.to_string())?;
                let paths = overrides.files.iter().map(|file| file.path.as_str());
                let kept = merge(&pack.files, paths).map_err(|e| e.to_string())?;
                Ok(format!(
                    "{minecraft} loader {}: {} files ({} left out, {} replaced by overrides), \
                     {} overrides ({} left out)",
                    pack.loader,
                    pack.files.len(),
                    pack.skipped,
                    pack.files.len() - kept.len(),
                    overrides.files.len(),
                    overrides.skipped,
                ))
            });
        match checked {
            Ok(summary) => println!("{name}: {summary}"),
            Err(error) => refused.push(format!("{name}: {error}")),
        }
    }
    assert!(read > 0, "no packs in the folder");
    assert!(refused.is_empty(), "refused:\n{}", refused.join("\n"));
}
