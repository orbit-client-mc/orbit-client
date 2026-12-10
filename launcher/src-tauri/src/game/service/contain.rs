//! Whether a downloaded version or modpack starts inside its AppContainer, decided before the
//! account's session is fetched: a launch that cannot be isolated stops before it holds a token.

use std::path::Path;

use crate::game::GameError;
use crate::game::carry_over::previous_of;
use crate::game::java::JavaRuntime;
use crate::game::sandbox::{self, Container, Containment, Isolation};

/// The step of the error for an instance that ran isolated and has no choice to start otherwise.
pub const WAS_ISOLATED_STEP: &str = "was isolated";

/// The container to start the game in, if any, and the Java to start: for a container, the real
/// path of the one found, as it is not looked up on `PATH`.
pub fn container_for(
    isolation: Isolation,
    data_dir: &Path,
    instance_dir: &Path,
    java: JavaRuntime,
) -> Result<(Option<Container>, JavaRuntime), GameError> {
    match isolation {
        Isolation::Off => Ok((None, java)),
        Isolation::Unchosen => {
            // A folder copied from an isolated one holds what that game wrote.
            let was_contained = sandbox::was_contained(instance_dir)
                .and_then(|was| match previous_of(instance_dir)? {
                    Some(previous) if !was => sandbox::was_contained(&previous),
                    _ => Ok(was),
                })
                .map_err(|error| GameError::Isolation {
                    step: WAS_ISOLATED_STEP.to_owned(),
                    message: error.to_string(),
                })?;
            if was_contained {
                return Err(GameError::Isolation {
                    step: WAS_ISOLATED_STEP.to_owned(),
                    message: format!(
                        "{} ran isolated, and no choice to start it otherwise is saved",
                        instance_dir.display()
                    ),
                });
            }
            Ok((None, java))
        }
        Isolation::AppContainer => {
            let located = sandbox::locate_java(&java.path)?;
            let containment = Containment::for_instance(data_dir, instance_dir, &located.home)?;
            let container = sandbox::prepare(&containment)?;
            Ok((
                Some(container),
                JavaRuntime {
                    path: located.executable,
                    ..java
                },
            ))
        }
    }
}

#[cfg(all(test, windows))]
mod tests {
    use super::*;

    /// Takes the test's grant and AppContainer away, even when it fails.
    struct Released<'a>(&'a Path);

    impl Drop for Released<'_> {
        fn drop(&mut self) {
            if let Err(error) = sandbox::release(self.0) {
                eprintln!("could not release the test AppContainer: {error}");
            }
        }
    }

    #[test]
    fn a_folder_copied_from_an_isolated_one_does_not_start_without_a_choice() {
        if sandbox::needs_admin_setup().expect("checks the setup") {
            eprintln!("skipped, the isolation setup has not been done on this PC");
            return;
        }
        let data = tempfile::tempdir().unwrap();
        let previous = data.path().join("instances").join("26.1.2-orbit");
        let copy = previous.with_file_name("26.3-orbit");
        std::fs::create_dir_all(&previous).unwrap();
        std::fs::create_dir_all(&copy).unwrap();
        let start = || {
            let java = JavaRuntime {
                path: "java".into(),
                version: "25".to_owned(),
                major: 25,
                vendor: None,
            };
            container_for(Isolation::Unchosen, data.path(), &copy, java)
        };
        assert!(start().is_ok());

        let _released = Released(&previous);
        sandbox::prepare(&Containment {
            name: sandbox::name_for(&previous),
            instance_dir: previous.clone(),
            readable: Vec::new(),
            ledger: data.path().join("grants.tsv"),
        })
        .expect("prepares the AppContainer");

        assert!(matches!(start(), Err(GameError::Isolation { .. })));
    }
}
