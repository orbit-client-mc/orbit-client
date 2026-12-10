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
