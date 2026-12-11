use std::path::Path;
use std::{env, fs};

const VARIABLE: &str = "PVPCLIENT_MSA_CLIENT_ID";
/// The game's own Gradle build keeps the same client ID, so a checkout of the whole repository
/// builds the launcher with no setup.
const GRADLE_PROPERTIES: &str = "../../mod/legacy/gradle.properties";
const GRADLE_KEY: &str = "msa_client_id";

fn main() {
    println!("cargo:rerun-if-env-changed={VARIABLE}");
    println!("cargo:rerun-if-changed={GRADLE_PROPERTIES}");
    match client_id() {
        Some(id) => println!("cargo:rustc-env={VARIABLE}={id}"),
        None => println!(
            "cargo:warning=no Microsoft client ID: set {VARIABLE} or {GRADLE_KEY} in mod/legacy/gradle.properties; \
             signing in will be unavailable"
        ),
    }
    tauri_build::build();
}

/// The environment wins over `gradle.properties`, so CI can build with its own application.
fn client_id() -> Option<String> {
    let from_environment = env::var(VARIABLE).ok();
    let from_properties = fs::read_to_string(Path::new(GRADLE_PROPERTIES))
        .ok()
        .and_then(|text| property(&text, GRADLE_KEY));
    from_environment
        .into_iter()
        .chain(from_properties)
        .map(|value| value.trim().to_owned())
        .find(|value| looks_like_client_id(value))
}

fn property(text: &str, key: &str) -> Option<String> {
    text.lines()
        .filter_map(|line| line.split_once('='))
        .find(|(name, _)| name.trim() == key)
        .map(|(_, value)| value.to_owned())
}

/// An application ID is a GUID. Checking the shape also keeps anything odd, like a line break, out
/// of the `cargo:` directive that carries it.
fn looks_like_client_id(value: &str) -> bool {
    !value.is_empty()
        && value.len() <= 36
        && value
            .chars()
            .all(|character| character.is_ascii_hexdigit() || character == '-')
}
