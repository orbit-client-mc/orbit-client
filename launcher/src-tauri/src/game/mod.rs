//! Starting the game: finds Java and the game's files, validates the JVM arguments, spawns the
//! process and streams its log.
//!
//! There are two ways to get the files. The 1.8.9 client is the jar this repository builds
//! (`mod/legacy/build/libs`), with libraries and assets from the local Gradle and Loom caches; nothing is
//! downloaded for it. The other versions are installed from Mojang by [`mojang`], with Fabric and
//! mods on top from [`fabric`].

pub mod carry_over;
pub mod catalog;
pub mod command;
pub mod crash_log;
pub mod error;
pub mod fabric;
pub mod instance;
pub mod java;
pub mod jvm_args;
pub mod log;
pub mod modpack;
pub mod mojang;
pub mod project;
pub mod release;
pub mod sandbox;
pub mod service;
pub mod sources;
pub mod supervisor;
pub mod target;
pub mod version;

pub use error::GameError;

/// The [`release::pack_id`] of each version whose files the launcher pins, for the releases to be
/// matched against.
pub(crate) fn embedded_pack_ids() -> Vec<(String, String)> {
    [
        (
            fabric::pack::FabricPack::for_26_3().minecraft,
            fabric::pack::PACK_26_3,
        ),
        (
            sources::published::LegacyPack::for_1_8_9().minecraft,
            sources::published::PACK_1_8_9,
        ),
    ]
    .into_iter()
    .map(|(minecraft, pack)| (minecraft, release::pack_id(pack)))
    .collect()
}
