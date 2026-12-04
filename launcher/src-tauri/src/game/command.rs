//! Builds the `java` command line. Every value that reaches it is validated here, and the access
//! token never appears in a message, a `Debug` print or the summary shown to the player.

use std::fmt;
use std::path::{Path, PathBuf};

use crate::auth::MinecraftSession;

use super::GameError;
use super::instance::Prepared;
use super::java::JavaRuntime;
use super::sandbox::Container;
use super::sources::{GameFiles, MINECRAFT_VERSION};

pub const MAIN_CLASS: &str = "net.fabricmc.loader.impl.launch.knot.KnotClient";
/// Printed by the client's own module once it is up.
pub const CLIENT_STARTED_MARKER: &str = "PvPClient started on";
const MAX_TOKEN_LEN: usize = 4096;

pub struct LaunchInputs<'a> {
    pub java: &'a JavaRuntime,
    pub files: &'a GameFiles,
    pub prepared: &'a Prepared,
    pub instance_dir: &'a Path,
    /// Already composed and validated by `jvm_args::compose`.
    pub jvm_args: Vec<String>,
    pub session: &'a MinecraftSession,
}

/// A ready command. Not `Debug`-printable with its arguments, on purpose.
pub struct LaunchCommand {
    pub program: PathBuf,
    pub args: Vec<String>,
    pub working_dir: PathBuf,
    /// Values to scrub from the game's output.
    pub secrets: Vec<String>,
    /// Text of the output line that means the window can be used.
    pub started_marker: &'static str,
    /// The AppContainer to start it in, when the game runs isolated.
    pub container: Option<Container>,
}

impl fmt::Debug for LaunchCommand {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.debug_struct("LaunchCommand")
            .field("program", &self.program)
            .field("working_dir", &self.working_dir)
            .field("args", &format_args!("<{} arguments>", self.args.len()))
            .field("isolated", &self.container.is_some())
            .finish()
    }
}

/// Minecraft account names: 3 to 16 of letters, digits and underscore. A shorter name than the game
/// allows is still accepted; what matters here is that nothing outside this set reaches the argv.
fn valid_username(name: &str) -> bool {
    (1..=16).contains(&name.len()) && name.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'_')
}

/// The profile id, as 32 hex digits.
fn valid_uuid(uuid: &str) -> bool {
    uuid.len() == 32 && uuid.bytes().all(|b| b.is_ascii_hexdigit())
}

/// Minecraft access tokens are JWTs: base64url segments joined by dots.
fn valid_token(token: &str) -> bool {
    !token.is_empty()
        && token.len() <= MAX_TOKEN_LEN
        && token.bytes().all(|b| {
            b.is_ascii_alphanumeric() || matches!(b, b'.' | b'-' | b'_' | b'=' | b'+' | b'/')
        })
}

fn invalid(field: &str) -> GameError {
    GameError::InvalidSession {
        field: field.to_owned(),
    }
}

/// Nothing of a session reaches a command line without passing this.
pub(super) fn check_session(session: &MinecraftSession) -> Result<(), GameError> {
    if !valid_username(session.username()) {
        return Err(invalid("name"));
    }
    if !valid_uuid(session.uuid()) {
        return Err(invalid("id"));
    }
    if !valid_token(session.access_token()) {
        return Err(invalid("token"));
    }
    Ok(())
}

pub fn build(inputs: LaunchInputs<'_>) -> Result<LaunchCommand, GameError> {
    let LaunchInputs {
        java,
        files,
        prepared,
        instance_dir,
        jvm_args,
        session,
    } = inputs;
    check_session(session)?;

    let classpath = std::env::join_paths(
        files
            .libraries
            .iter()
            .chain(&files.loader)
            .chain(std::iter::once(&prepared.intermediary_dir))
            .chain(std::iter::once(&files.client_jar)),
    )
    .map_err(|error| GameError::Instance {
        message: error.to_string(),
    })?;

    let mut args = jvm_args;
    args.extend([
        // Loader, as Ornithe's launch profile for it sets them.
        "-Dfabric.fixPackageAccess=true".to_owned(),
        format!("-Dfabric.gameVersion={MINECRAFT_VERSION}"),
        // The launcher's own log layout, and stdout/stderr in UTF-8 so accents survive the pipe.
        format!(
            "-Dlog4j.configurationFile={}",
            prepared.log4j_config.display()
        ),
        "-Dlog4j2.formatMsgNoLookups=true".to_owned(),
        "-Dstdout.encoding=UTF-8".to_owned(),
        "-Dstderr.encoding=UTF-8".to_owned(),
        "-cp".to_owned(),
        classpath.to_string_lossy().into_owned(),
        MAIN_CLASS.to_owned(),
    ]);
    let token = session.access_token().to_owned();
    for (flag, value) in [
        ("--username", session.username().to_owned()),
        ("--version", MINECRAFT_VERSION.to_owned()),
        ("--gameDir", instance_dir.to_string_lossy().into_owned()),
        (
            "--assetsDir",
            files.assets_dir.to_string_lossy().into_owned(),
        ),
        ("--assetIndex", files.asset_index.clone()),
        ("--accessToken", token.clone()),
        ("--uuid", session.uuid().to_owned()),
        ("--userProperties", "{}".to_owned()),
        ("--userType", "msa".to_owned()),
    ] {
        args.push(flag.to_owned());
        args.push(value);
    }

    Ok(LaunchCommand {
        program: java.path.clone(),
        args,
        working_dir: instance_dir.to_owned(),
        secrets: vec![token],
        started_marker: CLIENT_STARTED_MARKER,
        container: None,
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::auth::Secret;

    const TOKEN: &str = "eyJhbGciOiJIUzI1NiJ9.eyJ4Ijoie30.c2lnbmF0dXJl";
    const UUID: &str = "148f1abc635241fa9c91f666c3b04082";

    fn session(name: &str, uuid: &str, token: &str) -> MinecraftSession {
        MinecraftSession::new(name.to_owned(), uuid.to_owned(), Secret::new(token))
    }

    fn command_for(session: &MinecraftSession) -> Result<LaunchCommand, GameError> {
        let java = JavaRuntime {
            path: PathBuf::from("C:/jdk21/bin/java.exe"),
            version: "21.0.2".to_owned(),
            major: 21,
            vendor: None,
        };
        let files = GameFiles {
            libraries: vec![
                PathBuf::from("C:/libs/a.jar"),
                PathBuf::from("C:/libs/b.jar"),
            ],
            loader: vec![
                PathBuf::from("C:/libs/asm.jar"),
                PathBuf::from("C:/libs/loader.jar"),
            ],
            mods: Vec::new(),
            client_jar: PathBuf::from("C:/loom/minecraft-client.jar"),
            intermediary_tiny: PathBuf::from("C:/loom/x.tiny"),
            assets_dir: PathBuf::from("C:/loom/assets"),
            asset_index: "1.8".to_owned(),
        };
        let prepared = Prepared {
            log4j_config: PathBuf::from("C:/inst/.pvpclient/log4j2.xml"),
            intermediary_dir: PathBuf::from("C:/inst/.pvpclient/intermediary"),
        };
        build(LaunchInputs {
            java: &java,
            files: &files,
            prepared: &prepared,
            instance_dir: Path::new("C:/inst"),
            jvm_args: vec!["-Xms3G".to_owned(), "-Xmx3G".to_owned()],
            session,
        })
    }

    fn value_after<'a>(args: &'a [String], flag: &str) -> &'a str {
        let at = args.iter().position(|arg| arg == flag).unwrap();
        &args[at + 1]
    }

    #[test]
    fn puts_the_jvm_arguments_first_then_the_main_class_then_the_game_arguments() {
        let command = command_for(&session("EnzoL_", UUID, TOKEN)).unwrap();

        let main_at = command
            .args
            .iter()
            .position(|arg| arg == MAIN_CLASS)
            .unwrap();
        assert_eq!(command.args[..2], ["-Xms3G", "-Xmx3G"]);
        assert_eq!(command.args[main_at - 2], "-cp");
        assert_eq!(command.args[main_at + 1], "--username");
        assert_eq!(command.program, PathBuf::from("C:/jdk21/bin/java.exe"));
        assert_eq!(command.working_dir, PathBuf::from("C:/inst"));
    }

    #[test]
    fn the_classpath_is_libraries_loader_intermediary_then_the_vanilla_jar() {
        let command = command_for(&session("EnzoL_", UUID, TOKEN)).unwrap();

        let classpath = value_after(&command.args, "-cp");

        let entries: Vec<PathBuf> = std::env::split_paths(classpath).collect();
        assert_eq!(
            entries,
            [
                "C:/libs/a.jar",
                "C:/libs/b.jar",
                "C:/libs/asm.jar",
                "C:/libs/loader.jar",
                "C:/inst/.pvpclient/intermediary",
                "C:/loom/minecraft-client.jar",
            ]
            .map(PathBuf::from)
        );
    }

    #[test]
    fn passes_the_session_the_way_a_standard_launcher_does() {
        let command = command_for(&session("EnzoL_", UUID, TOKEN)).unwrap();

        assert_eq!(value_after(&command.args, "--username"), "EnzoL_");
        assert_eq!(value_after(&command.args, "--uuid"), UUID);
        assert_eq!(value_after(&command.args, "--accessToken"), TOKEN);
        assert_eq!(value_after(&command.args, "--userType"), "msa");
        assert_eq!(value_after(&command.args, "--version"), "1.8.9");
        assert_eq!(value_after(&command.args, "--assetIndex"), "1.8");
        assert_eq!(value_after(&command.args, "--userProperties"), "{}");
        assert_eq!(command.secrets, [TOKEN]);
    }

    #[test]
    fn never_enables_the_games_own_microsoft_login() {
        let command = command_for(&session("EnzoL_", UUID, TOKEN)).unwrap();

        assert!(!command.args.iter().any(|arg| arg.contains("msaClientId")));
    }

    #[test]
    fn sets_the_loader_and_logging_properties() {
        let command = command_for(&session("EnzoL_", UUID, TOKEN)).unwrap();

        for expected in [
            "-Dfabric.fixPackageAccess=true",
            "-Dfabric.gameVersion=1.8.9",
            "-Dlog4j.configurationFile=C:/inst/.pvpclient/log4j2.xml",
            "-Dlog4j2.formatMsgNoLookups=true",
            "-Dstdout.encoding=UTF-8",
        ] {
            assert!(command.args.iter().any(|arg| arg == expected), "{expected}");
        }
    }

    #[test]
    fn refuses_a_name_that_could_carry_extra_arguments() {
        for name in [
            "",
            "a b",
            "x--username",
            "name\n",
            "ünï",
            "WayTooLongNameForMinecraft",
        ] {
            let error = command_for(&session(name, UUID, TOKEN)).err().unwrap();

            assert_eq!(
                error,
                GameError::InvalidSession {
                    field: "name".to_owned()
                },
                "{name:?}"
            );
        }
    }

    #[test]
    fn refuses_an_id_that_is_not_32_hex_digits() {
        for uuid in [
            "",
            "148f1abc-6352-41fa-9c91-f666c3b04082",
            "xyz",
            &UUID.replace('1', "g"),
        ] {
            let error = command_for(&session("EnzoL_", uuid, TOKEN)).err().unwrap();

            assert_eq!(
                error,
                GameError::InvalidSession {
                    field: "id".to_owned()
                }
            );
        }
    }

    #[test]
    fn refuses_a_token_with_spaces_quotes_or_control_characters() {
        for token in ["", "a b", "a\"b", "tok\nen", "tok;en"] {
            let error = command_for(&session("EnzoL_", UUID, token)).err().unwrap();

            assert_eq!(
                error,
                GameError::InvalidSession {
                    field: "token".to_owned()
                }
            );
        }
    }

    #[test]
    fn an_invalid_session_error_does_not_contain_the_values() {
        let error = command_for(&session("bad name", UUID, TOKEN))
            .err()
            .unwrap();

        let text = format!(
            "{error} {error:?} {}",
            serde_json::to_string(&error).unwrap()
        );

        assert!(!text.contains("bad name"));
        assert!(!text.contains(TOKEN));
    }

    #[test]
    fn debug_output_hides_the_arguments_and_so_the_token() {
        let command = command_for(&session("EnzoL_", UUID, TOKEN)).unwrap();

        assert!(!format!("{command:?}").contains(TOKEN));
    }
}
