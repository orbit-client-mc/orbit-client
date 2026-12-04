//! The command line a version's JSON describes, with its `${placeholders}` filled in.

use std::path::{Path, PathBuf};

use crate::auth::MinecraftSession;

use super::super::GameError;
use super::super::command::{LaunchCommand, check_session};
use super::super::java::JavaRuntime;
use super::install::{InstallError, Installed};
use super::meta::{Argument, Values};
use super::rules::{self, Platform};

/// A line the game prints once its window is up; the supervisor's time limit covers a machine where
/// it never appears.
const STARTED_MARKER: &str = "Sound engine started";
const LAUNCHER_NAME: &str = "orbit-launcher";
/// The launcher has neither of these; the game only reports them to Mojang.
const NOT_USED: &str = "0";

/// What Fabric changes in the version's own command line.
pub struct FabricLaunch<'a> {
    pub main_class: &'a str,
    pub jvm_args: &'a [String],
    pub libraries: Vec<PathBuf>,
}

pub struct VanillaInputs<'a> {
    pub fabric: Option<FabricLaunch<'a>>,
    pub java: &'a JavaRuntime,
    pub installed: &'a Installed,
    pub instance_dir: &'a Path,
    pub natives_dir: &'a Path,
    pub log4j_config: &'a Path,
    /// Already composed, validated and fitted to this Java.
    pub jvm_args: Vec<String>,
    pub session: &'a MinecraftSession,
}

fn expand(arguments: &[Argument], platform: Platform) -> Vec<&str> {
    let mut expanded = Vec::new();
    for argument in arguments {
        match argument {
            Argument::Plain(value) => expanded.push(value.as_str()),
            Argument::Conditional { rules, value } if rules::allows(rules, platform) => match value
            {
                Values::One(value) => expanded.push(value.as_str()),
                Values::Many(values) => expanded.extend(values.iter().map(String::as_str)),
            },
            Argument::Conditional { .. } => {}
        }
    }
    expanded
}

/// Replaces every `${name}`. A value is never expanded again, and an unknown name is an error: the
/// game must not receive a literal placeholder.
fn substitute(
    template: &str,
    value_of: &dyn Fn(&str) -> Option<String>,
) -> Result<String, GameError> {
    let mut result = String::new();
    let mut rest = template;
    while let Some((before, after)) = rest.split_once("${") {
        let Some((name, remaining)) = after.split_once('}') else {
            break;
        };
        result.push_str(before);
        let value = value_of(name).ok_or_else(|| {
            GameError::from(InstallError::Metadata {
                message: format!("unknown placeholder ${{{name}}}"),
            })
        })?;
        result.push_str(&value);
        rest = remaining;
    }
    result.push_str(rest);
    Ok(result)
}

pub fn build(inputs: VanillaInputs<'_>) -> Result<LaunchCommand, GameError> {
    let VanillaInputs {
        java,
        installed,
        instance_dir,
        natives_dir,
        log4j_config,
        jvm_args,
        session,
        fabric,
    } = inputs;
    check_session(session)?;
    let platform = Platform::current();
    let meta = &installed.meta;
    let loader = fabric.iter().flat_map(|fabric| &fabric.libraries);
    let classpath = std::env::join_paths(
        loader
            .chain(&installed.libraries)
            .chain(std::iter::once(&installed.client_jar)),
    )
    .map_err(|error| GameError::Instance {
        message: error.to_string(),
    })?
    .to_string_lossy()
    .into_owned();
    let text = |path: &Path| path.to_string_lossy().into_owned();
    let value_of = |name: &str| -> Option<String> {
        Some(match name {
            "auth_player_name" => session.username().to_owned(),
            "auth_uuid" => session.uuid().to_owned(),
            "auth_access_token" => session.access_token().to_owned(),
            "user_type" => "msa".to_owned(),
            "clientid" | "auth_xuid" => NOT_USED.to_owned(),
            "version_name" => meta.id.clone(),
            "version_type" => meta.kind.clone(),
            "game_directory" => text(instance_dir),
            "assets_root" => text(&installed.assets_dir),
            "assets_index_name" => meta.asset_index.id.clone(),
            "natives_directory" => text(natives_dir),
            "launcher_name" => LAUNCHER_NAME.to_owned(),
            "launcher_version" => env!("CARGO_PKG_VERSION").to_owned(),
            "classpath" => classpath.clone(),
            _ => return None,
        })
    };

    let mut args = jvm_args;
    for template in expand(&meta.arguments.jvm, platform) {
        args.push(substitute(template, &value_of)?);
    }
    // Fixed text from the pinned profile: it has no placeholders, and its spaces are part of it.
    if let Some(fabric) = &fabric {
        args.extend(fabric.jvm_args.iter().cloned());
    }
    args.extend([
        // The launcher's own log layout, and stdout/stderr in UTF-8 so accents survive the pipe.
        format!("-Dlog4j.configurationFile={}", log4j_config.display()),
        "-Dlog4j2.formatMsgNoLookups=true".to_owned(),
        "-Dstdout.encoding=UTF-8".to_owned(),
        "-Dstderr.encoding=UTF-8".to_owned(),
        fabric
            .as_ref()
            .map_or_else(|| meta.main_class.clone(), |f| f.main_class.to_owned()),
    ]);
    for template in expand(&meta.arguments.game, platform) {
        args.push(substitute(template, &value_of)?);
    }
    Ok(LaunchCommand {
        program: java.path.clone(),
        args,
        working_dir: instance_dir.to_owned(),
        secrets: vec![session.access_token().to_owned()],
        started_marker: STARTED_MARKER,
        container: None,
    })
}

#[cfg(test)]
mod tests {
    use super::super::meta::{SAMPLE_VERSION, VersionMeta};
    use super::*;
    use crate::auth::Secret;

    const TOKEN: &str = "eyJhbGciOiJIUzI1NiJ9.eyJ4Ijoie30.c2lnbmF0dXJl";

    fn command(name: &str, meta: VersionMeta) -> Result<LaunchCommand, GameError> {
        let java = JavaRuntime {
            path: PathBuf::from("C:/jdk25/bin/java.exe"),
            version: "25.0.1".to_owned(),
            major: 25,
            vendor: None,
        };
        let installed = Installed {
            meta,
            client_jar: PathBuf::from("C:/shared/client.jar"),
            libraries: vec![PathBuf::from("C:/shared/a.jar")],
            assets_dir: PathBuf::from("C:/shared/assets"),
            natives: Vec::new(),
        };
        let session = MinecraftSession::new(
            name.to_owned(),
            "148f1abc635241fa9c91f666c3b04082".to_owned(),
            Secret::new(TOKEN),
        );
        build(VanillaInputs {
            fabric: None,
            java: &java,
            installed: &installed,
            instance_dir: Path::new("C:/inst"),
            natives_dir: Path::new("C:/inst/natives"),
            log4j_config: Path::new("C:/inst/log4j2.xml"),
            jvm_args: vec!["-Xmx2G".to_owned()],
            session: &session,
        })
    }

    fn sample() -> VersionMeta {
        serde_json::from_str(SAMPLE_VERSION).unwrap()
    }

    #[test]
    fn fills_the_placeholders_and_orders_jvm_main_class_and_game() {
        let args = command("Enzo", sample()).unwrap().args;

        let main = args
            .iter()
            .position(|a| a == "net.minecraft.client.main.Main")
            .unwrap();
        assert_eq!(args[0], "-Xmx2G");
        assert!(args[..main].contains(&"-Djava.library.path=C:/inst/natives".to_owned()));
        let cp = args.iter().position(|a| a == "-cp").unwrap();
        assert_eq!(
            std::env::split_paths(&args[cp + 1]).collect::<Vec<_>>(),
            ["C:/shared/a.jar", "C:/shared/client.jar"].map(PathBuf::from)
        );
        assert_eq!(
            args[main + 1..],
            [
                "--username",
                "Enzo",
                "--gameDir",
                "C:/inst",
                "--accessToken",
                TOKEN
            ]
        );
        assert!(!args.iter().any(|a| {
            a.contains("${")
                || a == "--demo"
                || a == "-XstartOnFirstThread"
                || a == "-Dnowhere=true"
        }));
    }

    #[test]
    fn the_token_is_scrubbed_and_not_printed() {
        let command = command("Enzo", sample()).unwrap();

        assert_eq!(command.secrets, [TOKEN]);
        assert!(!format!("{command:?}").contains(TOKEN));
    }

    #[test]
    fn a_name_is_checked_and_a_value_is_never_expanded_again() {
        assert!(command("a b", sample()).is_err());
        assert_eq!(
            substitute("x=${a}", &|_| Some("${a}".to_owned())).unwrap(),
            "x=${a}"
        );
    }

    #[test]
    fn an_unknown_placeholder_stops_the_launch() {
        let mut meta = sample();
        meta.arguments
            .game
            .push(Argument::Plain("${something_new}".to_owned()));

        assert!(command("Enzo", meta).is_err());
    }
}
