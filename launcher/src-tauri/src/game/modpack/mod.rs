//! Modrinth modpacks. Everything inside a pack is untrusted: [`path`] says where it may write,
//! [`index`] and [`archive`] read the `.mrpack`, [`merge`] puts both together, [`install`] makes
//! the pack's folder, [`remove`] takes it away, and [`record`] is `pack.json`, which says what in
//! it came from the pack.

use super::version::GameVersion;

pub mod archive;
pub mod error;
pub mod index;
pub mod install;
pub mod merge;
pub mod path;
pub mod record;
pub mod remove;

/// The `mode` of a modpack's `instance.json`.
pub(crate) const INSTANCE_MODE: &str = "modpack";

/// The Java a pack for `minecraft` runs on; `None` for a version the launcher cannot play.
pub fn java_for(minecraft: &str) -> Option<u32> {
    GameVersion::parse(minecraft).map(GameVersion::java_major)
}
