use std::collections::HashSet;
use std::path::PathBuf;
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};
use std::time::Duration;

use reqwest::Url;
use serde::Serialize;

use super::endpoints::Endpoints;
use super::error::AuthError;
use super::msa::MsaClient;
use super::registry::{Account, AccountRegistry};
use super::secret::Secret;
use super::sleeper::Sleeper;
use super::store::SecretStore;
use super::types::{DeviceCode, MicrosoftTokens, MinecraftSession, PendingLogin, Poll};

const LINK_URL: &str = "https://www.microsoft.com/link";
/// Microsoft asks to add 5 s to the poll interval on every `slow_down`.
const SLOW_DOWN: Duration = Duration::from_secs(5);
// Microsoft's real answers are an interval of 5 s and a lifetime of 15 minutes. The values come from
// the network, so they are bounded: an absurd one must neither keep the loop alive for days nor
// overflow a `Duration` (the release build aborts on a panic).
const MIN_POLL_SECS: u64 = 1;
const MAX_FIRST_POLL_SECS: u64 = 30;
const MAX_POLL_INTERVAL: Duration = Duration::from_secs(60);
const MAX_CODE_LIFETIME_SECS: u64 = 1800;

pub struct AuthConfig {
    /// `None` when the build has no Microsoft client ID: accounts can still be listed and removed.
    pub client_id: Option<String>,
    pub endpoints: Endpoints,
    /// Where `launcher.json` lives.
    pub data_dir: PathBuf,
    pub store: Arc<dyn SecretStore>,
    pub sleeper: Arc<dyn Sleeper>,
}

/// An account plus whether the player has to sign in again before it can be used.
#[derive(Debug, Clone, Serialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct AccountEntry {
    pub uuid: String,
    pub username: String,
    pub added_at: u64,
    pub needs_sign_in: bool,
}

#[derive(Debug, Clone, Serialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct AccountList {
    pub accounts: Vec<AccountEntry>,
    pub selected: Option<String>,
}

/// Accounts, their refresh tokens and the Microsoft login chain. No token ever leaves this type
/// except as a [`MinecraftSession`] handed to the Rust code that launches the game.
pub struct AuthService {
    client: Option<MsaClient>,
    store: Arc<dyn SecretStore>,
    sleeper: Arc<dyn Sleeper>,
    registry: Mutex<AccountRegistry>,
    /// Accounts whose refresh token Microsoft reported as no longer valid.
    needs_sign_in: Mutex<HashSet<String>>,
    /// Serializes "read the refresh token, exchange it, store the rotated one": two of these at once
    /// would present the same token twice, and Microsoft invalidates it after the first.
    rotation: tokio::sync::Mutex<()>,
}

impl AuthService {
    pub fn new(config: AuthConfig) -> Result<Self, AuthError> {
        let client = match config.client_id.filter(|id| !id.trim().is_empty()) {
            Some(id) => Some(MsaClient::new(id, config.endpoints)?),
            None => None,
        };
        Ok(Self {
            client,
            store: config.store,
            sleeper: config.sleeper,
            registry: Mutex::new(AccountRegistry::load(&config.data_dir)?),
            needs_sign_in: Mutex::new(HashSet::new()),
            rotation: tokio::sync::Mutex::new(()),
        })
    }

    pub fn accounts(&self) -> AccountList {
        let registry = lock(&self.registry);
        let flagged = lock(&self.needs_sign_in);
        let accounts = registry
            .accounts()
            .iter()
            .map(|account| AccountEntry {
                uuid: account.uuid.clone(),
                username: account.username.clone(),
                added_at: account.added_at,
                needs_sign_in: flagged.contains(&account.uuid)
                    || self.secret_is_missing(&account.uuid),
            })
            .collect();
        AccountList {
            accounts,
            selected: registry.selected().map(str::to_owned),
        }
    }

    pub fn select(&self, uuid: &str) -> Result<(), AuthError> {
        lock(&self.registry).select(uuid)
    }

    /// Forgets an account: its secret first, so a failure leaves the account listed and retryable.
    pub fn remove(&self, uuid: &str) -> Result<(), AuthError> {
        if lock(&self.registry).find(uuid).is_none() {
            return Err(AuthError::AccountNotFound);
        }
        self.store.delete(uuid)?;
        lock(&self.registry).remove(uuid)?;
        lock(&self.needs_sign_in).remove(uuid);
        Ok(())
    }

    /// Starts a device-code login: the player opens the link and enters the code.
    pub async fn begin_login(&self) -> Result<PendingLogin, AuthError> {
        let code = self.client()?.start_device_code().await?;
        let link_uri = Url::parse_with_params(LINK_URL, [("otc", code.user_code.as_str())])
            .map_err(|error| AuthError::Internal {
                message: error.to_string(),
            })?
            .to_string();
        Ok(PendingLogin {
            user_code: code.user_code.clone(),
            verification_uri: code.verification_uri.clone(),
            link_uri,
            expires_in: code.expires_in.min(MAX_CODE_LIFETIME_SECS),
            code,
        })
    }

    /// Waits for the player to approve `pending`, then adds the account. The refresh token is held in
    /// memory until the profile call says whose it is, and is then stored under that UUID.
    pub async fn complete_login(&self, pending: &PendingLogin) -> Result<Account, AuthError> {
        let client = self.client()?;
        let tokens = self.poll_until_approved(client, &pending.code).await?;
        let session = self.minecraft_session_from(client, &tokens.access).await?;
        let _rotation = self.rotation.lock().await;
        self.store.set(session.uuid(), &tokens.refresh)?;
        let account = lock(&self.registry).add_or_update(session.uuid(), session.username())?;
        lock(&self.needs_sign_in).remove(session.uuid());
        Ok(account)
    }

    /// A fresh Minecraft session for a saved account, with no browser. The rotated refresh token is
    /// stored before the Xbox steps because Microsoft has already invalidated the old one.
    pub async fn minecraft_session(&self, uuid: &str) -> Result<MinecraftSession, AuthError> {
        let client = self.client()?;
        let account = lock(&self.registry)
            .find(uuid)
            .cloned()
            .ok_or(AuthError::AccountNotFound)?;
        let tokens = self.rotate_refresh_token(client, uuid).await?;
        let session = self.minecraft_session_from(client, &tokens.access).await?;
        if session.uuid() != uuid {
            return Err(AuthError::unexpected("profile"));
        }
        if session.username() != account.username {
            lock(&self.registry).rename(uuid, session.username())?;
        }
        Ok(session)
    }

    async fn rotate_refresh_token(
        &self,
        client: &MsaClient,
        uuid: &str,
    ) -> Result<MicrosoftTokens, AuthError> {
        let _rotation = self.rotation.lock().await;
        let Some(stored) = self.store.get(uuid)? else {
            self.flag_for_sign_in(uuid);
            return Err(AuthError::SignInRequired);
        };
        match client.refresh(&stored).await {
            Ok(tokens) => {
                self.store.set(uuid, &tokens.refresh)?;
                lock(&self.needs_sign_in).remove(uuid);
                Ok(tokens)
            }
            Err(AuthError::SignInRequired) => {
                self.flag_for_sign_in(uuid);
                Err(AuthError::SignInRequired)
            }
            Err(error) => Err(error),
        }
    }

    async fn poll_until_approved(
        &self,
        client: &MsaClient,
        code: &DeviceCode,
    ) -> Result<MicrosoftTokens, AuthError> {
        let first_interval = code.interval.clamp(MIN_POLL_SECS, MAX_FIRST_POLL_SECS);
        let mut interval = Duration::from_secs(first_interval);
        let max_polls = (code.expires_in.min(MAX_CODE_LIFETIME_SECS) / first_interval).max(1);
        for _ in 0..=max_polls {
            match client.poll_device_code(code).await? {
                Poll::Done(tokens) => return Ok(tokens),
                Poll::SlowDown => {
                    interval = interval.saturating_add(SLOW_DOWN).min(MAX_POLL_INTERVAL)
                }
                Poll::Pending => {}
            }
            self.sleeper.sleep(interval).await;
        }
        Err(AuthError::CodeExpired)
    }

    async fn minecraft_session_from(
        &self,
        client: &MsaClient,
        microsoft_access: &Secret,
    ) -> Result<MinecraftSession, AuthError> {
        let xbox = client.xbox_live(microsoft_access).await?;
        let xsts = client.xsts(&xbox).await?;
        let minecraft_token = client.minecraft_token(&xsts).await?;
        client.profile(minecraft_token).await
    }

    fn client(&self) -> Result<&MsaClient, AuthError> {
        self.client.as_ref().ok_or(AuthError::NotConfigured)
    }

    fn flag_for_sign_in(&self, uuid: &str) {
        lock(&self.needs_sign_in).insert(uuid.to_owned());
    }

    /// A store that cannot answer is not reported here: the real attempt to play surfaces that error.
    fn secret_is_missing(&self, uuid: &str) -> bool {
        matches!(self.store.get(uuid), Ok(None))
    }
}

fn lock<T>(mutex: &Mutex<T>) -> MutexGuard<'_, T> {
    mutex.lock().unwrap_or_else(PoisonError::into_inner)
}
