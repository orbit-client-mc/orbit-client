//! What can be played, each choice with its own game folder: a version and a mode, of which only
//! the combinations that work are listed, or an installed modpack.

use std::path::{Path, PathBuf};

use serde::{Deserialize, Serialize};

use super::version::GameVersion;
use crate::modrinth::is_id;

const PACK_PREFIX: &str = "pack:";

/// The one downloaded version Orbit's own mods are built for.
const ORBIT_VERSION: GameVersion = GameVersion::release(26, 3);
pub(crate) const ORBIT_189_ID: &str = "1.8.9-orbit";
const ORBIT_263_ID: &str = "26.3-orbit";
/// What the choice of Orbit on the previous modern version was saved as: it moves to the current one.
pub(super) const PREVIOUS_ORBIT_ID: &str = "26.1.2-orbit";

/// A fixed choice. Its id is `<version>-<mode>`.
#[derive(Debug, Clone, Copy, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(try_from = "String", into = "String")]
pub enum LaunchTarget {
    /// This repository's client for 1.8.9.
    #[default]
    Orbit189,
    Vanilla(GameVersion),
    /// Fabric with the launcher's base mods and whatever the player adds.
    Orbit263,
    /// Fabric with only what the player adds.
    Fabric(GameVersion),
}

impl LaunchTarget {
    pub const VANILLA_263: Self = Self::Vanilla(ORBIT_VERSION);
    pub const FABRIC_263: Self = Self::Fabric(ORBIT_VERSION);

    pub fn parse(text: &str) -> Option<Self> {
        match text {
            ORBIT_189_ID => Some(Self::Orbit189),
            ORBIT_263_ID | PREVIOUS_ORBIT_ID => Some(Self::Orbit263),
            _ => {
                let (version, mode) = text.rsplit_once('-')?;
                let version = GameVersion::parse(version)?;
                match mode {
                    "vanilla" => Some(Self::Vanilla(version)),
                    "fabric" => Some(Self::Fabric(version)),
                    _ => None,
                }
            }
        }
    }

    /// The Mojang version downloaded for this target; `None` for the local client build.
    pub fn downloaded_version(self) -> Option<String> {
        self.version().map(|version| version.to_string())
    }

    fn version(self) -> Option<GameVersion> {
        match self {
            Self::Orbit189 => None,
            Self::Orbit263 => Some(ORBIT_VERSION),
            Self::Vanilla(version) | Self::Fabric(version) => Some(version),
        }
    }

    /// For the targets that put Fabric on top of the downloaded version, the mode's name.
    pub fn fabric_mode(self) -> Option<&'static str> {
        match self {
            Self::Orbit189 | Self::Vanilla(_) => None,
            Self::Orbit263 => Some("orbit"),
            Self::Fabric(_) => Some("fabric"),
        }
    }

    /// The id the UI, the settings file and the game folder use.
    pub fn id(self) -> String {
        match self {
            Self::Orbit189 => ORBIT_189_ID.to_owned(),
            Self::Orbit263 => ORBIT_263_ID.to_owned(),
            Self::Vanilla(version) => format!("{version}-vanilla"),
            Self::Fabric(version) => format!("{version}-fabric"),
        }
    }

    pub fn java_major(self) -> u32 {
        self.version()
            .map_or(super::java::REQUIRED_MAJOR, GameVersion::java_major)
    }

    /// The game folder under the launcher's data folder. 1.8.9 keeps the one it always had.
    pub fn instance_dir(self, data_dir: &Path) -> PathBuf {
        let name = match self {
            Self::Orbit189 => "default".to_owned(),
            _ => self.id(),
        };
        data_dir.join("instances").join(name)
    }
}

impl TryFrom<String> for LaunchTarget {
    type Error = String;

    fn try_from(text: String) -> Result<Self, Self::Error> {
        Self::parse(&text).ok_or_else(|| format!("unknown target {text:?}"))
    }
}

impl From<LaunchTarget> for String {
    fn from(target: LaunchTarget) -> Self {
        target.id()
    }
}

/// An installed modpack, known by its Modrinth project. The id is checked, so it is safe in a
/// folder name and an address.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PackId(String);

impl PackId {
    pub fn new(project_id: &str) -> Option<Self> {
        is_id(project_id).then(|| Self(project_id.to_owned()))
    }

    pub fn project_id(&self) -> &str {
        &self.0
    }

    /// Also the id the pack's `pack.json` and `instance.json` carry.
    pub fn folder_name(&self) -> String {
        format!("pack-{}", self.0)
    }

    pub fn instance_dir(&self, data_dir: &Path) -> PathBuf {
        data_dir.join("instances").join(self.folder_name())
    }
}

/// What the player chose to play. It travels and is saved as one string: a target's id, or
/// `pack:` and the project id of a modpack.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(try_from = "String", into = "String")]
pub enum PlayTarget {
    Fixed(LaunchTarget),
    Pack(PackId),
}

impl Default for PlayTarget {
    fn default() -> Self {
        Self::Fixed(LaunchTarget::default())
    }
}

impl From<LaunchTarget> for PlayTarget {
    fn from(target: LaunchTarget) -> Self {
        Self::Fixed(target)
    }
}

impl PlayTarget {
    pub fn parse(text: &str) -> Option<Self> {
        match text.strip_prefix(PACK_PREFIX) {
            Some(project_id) => PackId::new(project_id).map(Self::Pack),
            None => LaunchTarget::parse(text).map(Self::Fixed),
        }
    }
}

impl TryFrom<String> for PlayTarget {
    type Error = String;

    fn try_from(text: String) -> Result<Self, Self::Error> {
        Self::parse(&text).ok_or_else(|| format!("unknown target {text:?}"))
    }
}

impl From<PlayTarget> for String {
    fn from(target: PlayTarget) -> Self {
        match target {
            PlayTarget::Fixed(target) => target.id(),
            PlayTarget::Pack(pack) => format!("{PACK_PREFIX}{}", pack.0),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const SAMPLES: [LaunchTarget; 4] = [
        LaunchTarget::Orbit189,
        LaunchTarget::VANILLA_263,
        LaunchTarget::Orbit263,
        LaunchTarget::FABRIC_263,
    ];

    #[test]
    fn the_ids_are_the_ones_the_ui_and_the_settings_file_use() {
        assert_eq!(
            serde_json::to_string(&LaunchTarget::Orbit189).unwrap(),
            r#""1.8.9-orbit""#
        );
        assert_eq!(
            serde_json::to_string(&LaunchTarget::VANILLA_263).unwrap(),
            r#""26.3-vanilla""#
        );
    }

    #[test]
    fn the_id_method_matches_what_is_serialized() {
        for target in SAMPLES {
            assert_eq!(
                serde_json::to_string(&target).unwrap(),
                format!("\"{}\"", target.id())
            );
        }
    }

    #[test]
    fn a_choice_is_one_string_for_the_fixed_targets_and_for_packs() {
        for (text, choice) in [
            ("26.3-orbit", PlayTarget::Fixed(LaunchTarget::Orbit263)),
            (
                "pack:AbC123",
                PlayTarget::Pack(PackId::new("AbC123").unwrap()),
            ),
        ] {
            let json = format!("\"{text}\"");

            assert_eq!(serde_json::from_str::<PlayTarget>(&json).unwrap(), choice);
            assert_eq!(serde_json::to_string(&choice).unwrap(), json);
        }
    }

    #[test]
    fn the_orbit_choice_saved_for_the_previous_version_moves_to_the_current_one() {
        assert_eq!(
            LaunchTarget::parse("26.1.2-orbit"),
            Some(LaunchTarget::Orbit263)
        );
        assert_eq!(LaunchTarget::Orbit263.id(), "26.3-orbit");
    }

    #[test]
    fn every_fixed_target_can_be_chosen_by_its_id() {
        for target in SAMPLES {
            assert_eq!(
                PlayTarget::parse(&target.id()),
                Some(PlayTarget::Fixed(target))
            );
        }
    }

    #[test]
    fn refuses_what_is_not_a_target_or_a_project_id() {
        for text in [
            "",
            "99-x",
            "pack",
            "pack:",
            "pack:../x",
            "pack:a b",
            "pack:a/b",
            "PACK:AbC123",
            "pack:pack:AbC123",
        ] {
            assert_eq!(PlayTarget::parse(text), None, "{text:?}");
            let json = serde_json::to_string(text).unwrap();
            assert!(serde_json::from_str::<PlayTarget>(&json).is_err());
        }
    }

    #[test]
    fn every_stable_fabric_version_can_be_played_as_vanilla_or_fabric() {
        for text in [
            "1.14-vanilla",
            "1.14-fabric",
            "1.16.5-fabric",
            "1.20.1-fabric",
            "1.21.11-vanilla",
            "26.1-fabric",
            "26.3-vanilla",
        ] {
            let json = format!("\"{text}\"");

            let chosen = PlayTarget::parse(text).unwrap_or_else(|| panic!("{text}"));

            assert_eq!(serde_json::to_string(&chosen).unwrap(), json);
            assert_eq!(serde_json::from_str::<PlayTarget>(&json).unwrap(), chosen);
        }
    }

    #[test]
    fn a_version_is_a_folder_name_so_only_its_exact_shape_is_taken() {
        for text in [
            "1.13.2-fabric",
            "1.8.9-fabric",
            "1.8.9-vanilla",
            "2.0-vanilla",
            "100.1-vanilla",
            "1.20.1-orbit",
            "26.1-orbit",
            "1.20.1-forge",
            "1.20.1",
            "01.20-fabric",
            "1.20.01-fabric",
            "1.20.1.1-fabric",
            "1.+20-fabric",
            "1..1-fabric",
            "1.20.-fabric",
            "../1.20-fabric",
            "1.20/..-fabric",
            "1.20-pre1-fabric",
            "24w14a-vanilla",
            " 1.20.1-fabric",
            "1.20.1-fabric ",
            "1.20.1-Fabric",
            "-fabric",
        ] {
            assert_eq!(PlayTarget::parse(text), None, "{text:?}");
        }
    }

    #[test]
    fn a_pack_lives_in_a_folder_named_after_its_project() {
        let pack = PackId::new("AbC123").unwrap();

        assert_eq!(
            pack.instance_dir(Path::new("d")),
            Path::new("d").join("instances").join("pack-AbC123")
        );
    }

    #[test]
    fn each_target_has_its_own_folder_and_orbit_keeps_the_old_one() {
        let data = Path::new("d");

        assert_eq!(
            LaunchTarget::Orbit189.instance_dir(data),
            data.join("instances").join("default")
        );
        assert_ne!(
            LaunchTarget::VANILLA_263.instance_dir(data),
            LaunchTarget::Orbit189.instance_dir(data)
        );
    }
}
