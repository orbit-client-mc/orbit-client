//! The "isolate the game" setting: what turning it on needs on this PC, and doing it.
//!
//! Turning it on may need the one-time administrator setup (see `game::sandbox`), which Windows
//! asks the player about. The setting is saved only once that is done, so a saved "on" always
//! means a launch that can be isolated.

use serde::Serialize;
use thiserror::Error;

use crate::settings::SettingsError;

/// What the settings screen shows next to the switch.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct IsolationStatus {
    /// Isolation exists on this system (Windows only).
    pub supported: bool,
    /// Turning it on will show Windows' administrator prompt first.
    pub needs_admin_setup: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Error, Serialize)]
#[serde(
    tag = "kind",
    rename_all = "camelCase",
    rename_all_fields = "camelCase"
)]
pub enum IsolationError {
    #[error("isolation is only available on Windows")]
    #[cfg_attr(windows, allow(dead_code))]
    Unsupported,
    /// The player said no to Windows' administrator prompt.
    #[error("the administrator prompt was declined")]
    Declined,
    #[error("the isolation setup failed: {message}")]
    Failed { message: String },
    #[error("could not save the setting: {error}")]
    Settings { error: SettingsError },
}

pub fn status() -> Result<IsolationStatus, IsolationError> {
    #[cfg(windows)]
    {
        let needs_admin_setup =
            crate::game::sandbox::needs_admin_setup().map_err(|error| IsolationError::Failed {
                message: error.to_string(),
            })?;
        Ok(IsolationStatus {
            supported: true,
            needs_admin_setup,
        })
    }
    #[cfg(not(windows))]
    {
        Ok(IsolationStatus {
            supported: false,
            needs_admin_setup: false,
        })
    }
}

/// Does what turning isolation on needs, asking Windows for the administrator setup when it is
/// still to be done. Blocks until the player has answered.
pub fn prepare_to_enable() -> Result<(), IsolationError> {
    #[cfg(windows)]
    {
        use crate::game::sandbox::{self, SetupError};
        if !status()?.needs_admin_setup {
            return Ok(());
        }
        sandbox::request_admin_setup().map_err(|error| match error {
            SetupError::Declined => IsolationError::Declined,
            SetupError::Failed(error) => IsolationError::Failed {
                message: error.to_string(),
            },
        })?;
        // Checked again: the setup reports success by its exit code, the folders say it for real.
        if status()?.needs_admin_setup {
            return Err(IsolationError::Failed {
                message: "the folders are still closed after the setup".to_owned(),
            });
        }
        Ok(())
    }
    #[cfg(not(windows))]
    {
        Err(IsolationError::Unsupported)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn errors_reach_the_ui_with_a_kind_tag() {
        let json = serde_json::to_string(&IsolationError::Failed {
            message: "x".to_owned(),
        })
        .unwrap();

        assert_eq!(json, r#"{"kind":"failed","message":"x"}"#);
        assert_eq!(
            serde_json::to_string(&IsolationError::Declined).unwrap(),
            r#"{"kind":"declined"}"#
        );
    }

    #[test]
    fn the_status_uses_the_names_the_ui_reads() {
        let json = serde_json::to_string(&IsolationStatus {
            supported: true,
            needs_admin_setup: false,
        })
        .unwrap();

        assert_eq!(json, r#"{"supported":true,"needsAdminSetup":false}"#);
    }
}
