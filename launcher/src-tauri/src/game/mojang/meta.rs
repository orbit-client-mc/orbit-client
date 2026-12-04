//! The parts of Mojang's version manifest, version JSON and asset index the launcher reads.

use std::collections::BTreeMap;

use serde::Deserialize;

use super::rules::Rule;

#[derive(Debug, Deserialize)]
pub struct VersionManifest {
    pub versions: Vec<ManifestEntry>,
}

#[derive(Debug, Deserialize)]
pub struct ManifestEntry {
    pub id: String,
    pub url: String,
    pub sha1: String,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct VersionMeta {
    pub id: String,
    #[serde(rename = "type")]
    pub kind: String,
    pub main_class: String,
    pub java_version: JavaVersion,
    pub asset_index: AssetIndexRef,
    pub downloads: Downloads,
    pub libraries: Vec<Library>,
    pub arguments: Arguments,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct JavaVersion {
    pub major_version: u32,
}

#[derive(Debug, Clone, Deserialize)]
pub struct AssetIndexRef {
    pub id: String,
    pub sha1: String,
    pub size: u64,
    pub url: String,
}

#[derive(Debug, Clone, Deserialize)]
pub struct Downloads {
    pub client: Artifact,
}

#[derive(Debug, Clone, Deserialize)]
pub struct Artifact {
    /// Where the file goes under `libraries/`; the client jar has none.
    #[serde(default)]
    pub path: Option<String>,
    pub sha1: String,
    pub size: u64,
    pub url: String,
}

#[derive(Debug, Clone, Deserialize)]
pub struct Library {
    pub name: String,
    pub downloads: LibraryDownloads,
    #[serde(default)]
    pub rules: Vec<Rule>,
    /// Up to 1.18.2: for each system, which of the classifiers holds its native libraries.
    #[serde(default)]
    pub natives: BTreeMap<String, String>,
    #[serde(default)]
    pub extract: Extract,
}

/// What stays inside a jar of native libraries.
#[derive(Debug, Clone, Default, Deserialize)]
pub struct Extract {
    #[serde(default)]
    pub exclude: Vec<String>,
}

#[derive(Debug, Clone, Deserialize)]
pub struct LibraryDownloads {
    pub artifact: Option<Artifact>,
    #[serde(default)]
    pub classifiers: BTreeMap<String, Artifact>,
}

#[derive(Debug, Clone, Deserialize)]
pub struct Arguments {
    pub game: Vec<Argument>,
    pub jvm: Vec<Argument>,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(untagged)]
pub enum Argument {
    Plain(String),
    Conditional { rules: Vec<Rule>, value: Values },
}

#[derive(Debug, Clone, Deserialize)]
#[serde(untagged)]
pub enum Values {
    One(String),
    Many(Vec<String>),
}

#[derive(Debug, Deserialize)]
pub struct AssetIndex {
    pub objects: BTreeMap<String, AssetObject>,
}

#[derive(Debug, Deserialize)]
pub struct AssetObject {
    pub hash: String,
    pub size: u64,
}

/// A version JSON cut down to what is read, with the shapes 26.1.2 uses.
#[cfg(test)]
pub(crate) const SAMPLE_VERSION: &str = r#"{
  "id": "26.1.2", "type": "release", "mainClass": "net.minecraft.client.main.Main",
  "javaVersion": {"component": "java-runtime-epsilon", "majorVersion": 25},
  "assetIndex": {"id": "30", "sha1": "00", "size": 1, "totalSize": 1, "url": "u"},
  "downloads": {"client": {"sha1": "00", "size": 1, "url": "u"}},
  "libraries": [{"name": "a:b:1", "downloads": {"artifact": {"path": "a/b/1/b-1.jar", "sha1": "00", "size": 1, "url": "u"}}}],
  "arguments": {
    "default-user-jvm": [],
    "jvm": [
      {"rules": [{"action": "allow", "os": {"name": "osx"}}], "value": ["-XstartOnFirstThread"]},
      {"rules": [{"action": "allow", "os": {"name": "nowhere"}}], "value": "-Dnowhere=true"},
      "-Djava.library.path=${natives_directory}", "-cp", "${classpath}"
    ],
    "game": [
      "--username", "${auth_player_name}", "--gameDir", "${game_directory}", "--accessToken", "${auth_access_token}",
      {"rules": [{"action": "allow", "features": {"is_demo_user": true}}], "value": "--demo"}
    ]
  }
}"#;

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reads_both_argument_shapes() {
        let meta: VersionMeta = serde_json::from_str(SAMPLE_VERSION).unwrap();

        assert_eq!(meta.java_version.major_version, 25);
        assert!(matches!(
            meta.arguments.jvm[0],
            Argument::Conditional { .. }
        ));
        assert!(matches!(meta.arguments.jvm[2], Argument::Plain(_)));
    }
}
