use serde::Serialize;

use super::secret::Secret;

/// The device-code login as Microsoft returned it. The `device_code` stays in Rust.
#[derive(Debug, Clone)]
pub struct DeviceCode {
    pub device_code: Secret,
    pub user_code: String,
    pub verification_uri: String,
    pub expires_in: u64,
    pub interval: u64,
}

/// Result of one poll of the device-code token endpoint.
#[derive(Debug)]
pub enum Poll {
    Pending,
    SlowDown,
    Done(MicrosoftTokens),
}

#[derive(Debug, Clone)]
pub struct MicrosoftTokens {
    pub access: Secret,
    pub refresh: Secret,
}

#[derive(Debug, Clone)]
pub struct XboxToken {
    pub token: Secret,
    pub user_hash: String,
}

/// A logged-in Minecraft account. The access token is only readable through [`Self::access_token`]
/// and is redacted in `Debug`; it is handed to the game process in phase 2 and never sent to the UI.
#[derive(Debug, Clone)]
pub struct MinecraftSession {
    username: String,
    uuid: String,
    access_token: Secret,
}

impl MinecraftSession {
    pub fn new(username: String, uuid: String, access_token: Secret) -> Self {
        Self {
            username,
            uuid,
            access_token,
        }
    }

    pub fn username(&self) -> &str {
        &self.username
    }

    pub fn uuid(&self) -> &str {
        &self.uuid
    }

    pub fn access_token(&self) -> &str {
        self.access_token.expose()
    }
}

/// What the UI needs to show while the player approves the login in the browser.
#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct PendingLogin {
    pub user_code: String,
    pub verification_uri: String,
    /// `microsoft.com/link` with the code already filled in.
    pub link_uri: String,
    pub expires_in: u64,
    #[serde(skip)]
    pub(super) code: DeviceCode,
}
