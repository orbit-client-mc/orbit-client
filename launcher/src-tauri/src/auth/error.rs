use serde::Serialize;
use thiserror::Error;

use super::store::StoreError;

/// Everything that can go wrong signing in. Serialized as `{ "kind": "...", ...details }` for the UI,
/// which owns the player-facing wording; the messages here are for logs. Never carries tokens or
/// response bodies, only status codes and short provider error codes.
#[derive(Debug, Error, Serialize, Clone, PartialEq, Eq)]
#[serde(tag = "kind", rename_all = "camelCase")]
pub enum AuthError {
    #[error("the Microsoft client ID is not configured")]
    NotConfigured,
    #[error("could not reach Microsoft, or it failed; try again")]
    Network,
    #[error("the login was declined in the browser")]
    Declined,
    #[error("the login code expired")]
    CodeExpired,
    #[error("the saved login is no longer valid; sign in again")]
    SignInRequired,
    #[error("Microsoft rejected the request ({error})")]
    ProviderRejected { error: String },
    #[error("the account has no Xbox profile")]
    XboxNoAccount,
    #[error("Xbox Live is not available in the account country")]
    XboxCountryBlocked,
    #[error("the account needs adult verification on xbox.com")]
    XboxAdultVerification,
    #[error("child accounts must join a Microsoft family")]
    XboxChildAccount,
    #[error("Xbox (XSTS) rejected the login (XErr {code})")]
    XstsRejected { code: u64 },
    #[error("Xbox Live rejected the login (HTTP {status})")]
    XboxRejected { status: u16 },
    #[error("Minecraft services rejected the Xbox login (HTTP {status})")]
    MinecraftLoginRejected { status: u16 },
    #[error("the account does not own Minecraft: Java Edition")]
    NoMinecraft,
    #[error("could not read the Minecraft profile (HTTP {status})")]
    ProfileUnavailable { status: u16 },
    #[error("unexpected response at step {step}")]
    UnexpectedResponse { step: String },
    #[error("no secure credential store is available on this system")]
    SecureStorageUnavailable,
    #[error("the secure credential store failed: {message}")]
    SecureStorage { message: String },
    #[error("could not read or write the launcher data: {message}")]
    Storage { message: String },
    #[error("that account is not in the launcher")]
    AccountNotFound,
    #[error("a login is already in progress")]
    LoginInProgress,
    #[error("the login was cancelled")]
    Cancelled,
    #[error("internal error: {message}")]
    Internal { message: String },
}

impl From<StoreError> for AuthError {
    fn from(error: StoreError) -> Self {
        match error {
            StoreError::Unavailable => Self::SecureStorageUnavailable,
            StoreError::Failed(message) => Self::SecureStorage { message },
        }
    }
}

impl AuthError {
    pub fn unexpected(step: &str) -> Self {
        Self::UnexpectedResponse {
            step: step.to_owned(),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn serializes_with_a_kind_tag_and_its_details() {
        let json = serde_json::to_string(&AuthError::XstsRejected { code: 7 }).unwrap();

        assert_eq!(json, r#"{"kind":"xstsRejected","code":7}"#);
    }

    #[test]
    fn unit_variants_serialize_to_just_the_kind() {
        let json = serde_json::to_string(&AuthError::SignInRequired).unwrap();

        assert_eq!(json, r#"{"kind":"signInRequired"}"#);
    }
}
