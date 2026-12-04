use std::collections::HashMap;
use std::sync::{Mutex, PoisonError};

use thiserror::Error;

use super::secret::Secret;

/// Why the credential store could not do what was asked. There is deliberately no plaintext fallback:
/// without a secure store the player cannot sign in, and is told so.
#[derive(Debug, Error, Clone, PartialEq, Eq)]
pub enum StoreError {
    #[error("no secure credential store is available")]
    Unavailable,
    #[error("the credential store failed: {0}")]
    Failed(String),
}

/// One secret (a Microsoft refresh token) per account, keyed by the account's UUID.
pub trait SecretStore: Send + Sync {
    fn get(&self, account: &str) -> Result<Option<Secret>, StoreError>;
    fn set(&self, account: &str, secret: &Secret) -> Result<(), StoreError>;
    /// Deleting a secret that does not exist is not an error.
    fn delete(&self, account: &str) -> Result<(), StoreError>;
}

/// The operating system's credential store: Windows Credential Manager, macOS Keychain, or the
/// Secret Service on Linux.
///
/// Secrets are written as raw bytes, not as a password string: Windows stores passwords as UTF-16
/// and caps a credential at 2560 bytes, which would cap a Microsoft refresh token at 1280 characters.
pub struct KeyringStore {
    service: String,
}

impl KeyringStore {
    pub fn new(service: &str) -> Self {
        Self {
            service: service.to_owned(),
        }
    }

    fn entry(&self, account: &str) -> Result<keyring::Entry, StoreError> {
        keyring::Entry::new(&self.service, account).map_err(map_keyring_error)
    }
}

impl SecretStore for KeyringStore {
    fn get(&self, account: &str) -> Result<Option<Secret>, StoreError> {
        match self.entry(account)?.get_secret() {
            Ok(bytes) => String::from_utf8(bytes)
                .map(|text| Some(Secret::new(text)))
                .map_err(|_| StoreError::Failed("the stored secret is not valid text".into())),
            Err(keyring::Error::NoEntry) => Ok(None),
            Err(error) => Err(map_keyring_error(error)),
        }
    }

    fn set(&self, account: &str, secret: &Secret) -> Result<(), StoreError> {
        self.entry(account)?
            .set_secret(secret.expose().as_bytes())
            .map_err(map_keyring_error)
    }

    fn delete(&self, account: &str) -> Result<(), StoreError> {
        match self.entry(account)?.delete_credential() {
            Ok(()) | Err(keyring::Error::NoEntry) => Ok(()),
            Err(error) => Err(map_keyring_error(error)),
        }
    }
}

fn map_keyring_error(error: keyring::Error) -> StoreError {
    match error {
        keyring::Error::NoDefaultStore | keyring::Error::NoStorageAccess(_) => {
            StoreError::Unavailable
        }
        other => StoreError::Failed(other.to_string()),
    }
}

/// An in-process store for tests.
#[derive(Default)]
pub struct MemoryStore(Mutex<HashMap<String, Secret>>);

impl SecretStore for MemoryStore {
    fn get(&self, account: &str) -> Result<Option<Secret>, StoreError> {
        Ok(self
            .0
            .lock()
            .unwrap_or_else(PoisonError::into_inner)
            .get(account)
            .cloned())
    }

    fn set(&self, account: &str, secret: &Secret) -> Result<(), StoreError> {
        self.0
            .lock()
            .unwrap_or_else(PoisonError::into_inner)
            .insert(account.to_owned(), secret.clone());
        Ok(())
    }

    fn delete(&self, account: &str) -> Result<(), StoreError> {
        self.0
            .lock()
            .unwrap_or_else(PoisonError::into_inner)
            .remove(account);
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn memory_store_round_trips_and_deleting_twice_is_fine() {
        let store = MemoryStore::default();

        assert!(store.get("a").unwrap().is_none());
        store.set("a", &Secret::new("one")).unwrap();
        assert_eq!(store.get("a").unwrap().unwrap().expose(), "one");
        store.set("a", &Secret::new("two")).unwrap();
        assert_eq!(store.get("a").unwrap().unwrap().expose(), "two");
        store.delete("a").unwrap();
        store.delete("a").unwrap();
        assert!(store.get("a").unwrap().is_none());
    }

    /// Talks to the real operating-system store, so it is not part of the normal run:
    /// `cargo test -- --ignored os_keyring`. It writes and removes one throwaway credential.
    #[test]
    #[ignore = "uses the real OS credential store"]
    fn os_keyring_holds_a_secret_longer_than_a_windows_password_would_allow() {
        let store = KeyringStore::new("PvPClient-test");
        let account = "00000000000000000000000000000001";
        let long = "M.C5".repeat(600); // 2400 bytes: over 1280 characters, under Windows' 2560-byte cap

        store.set(account, &Secret::new(long.clone())).unwrap();
        let read = store.get(account).unwrap();
        store.delete(account).unwrap();
        let after = store.get(account).unwrap();

        assert_eq!(read.unwrap().expose(), long);
        assert!(after.is_none());
    }
}
