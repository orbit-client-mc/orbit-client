use std::fs;
use std::io::{self, Write};
use std::path::{Path, PathBuf};
use std::time::{SystemTime, UNIX_EPOCH};

use serde::{Deserialize, Serialize};

use super::error::AuthError;
use super::msa::is_profile_id;

const FILE_NAME: &str = "launcher.json";
const SCHEMA: u32 = 1;

/// A signed-in Minecraft account as the launcher lists it. No secret lives here (contract C4):
/// the refresh token is in the operating system's credential store, keyed by `uuid`.
#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct Account {
    pub uuid: String,
    pub username: String,
    /// Unix seconds when the account was first added.
    pub added_at: u64,
}

/// `launcher.json`: the accounts and which one is selected. `selectedAccount` is the one field
/// beyond contract C4's list; it is a pointer to a UUID, not a secret.
#[derive(Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
struct FileData {
    schema: u32,
    #[serde(default)]
    accounts: Vec<Account>,
    #[serde(default)]
    selected_account: Option<String>,
}

pub struct AccountRegistry {
    path: PathBuf,
    accounts: Vec<Account>,
    selected: Option<String>,
}

impl AccountRegistry {
    /// Reads `launcher.json` from `dir`. A missing file is an empty registry. A corrupt file is moved
    /// aside (never deleted) and the registry starts empty, as the game's own config does. A file written
    /// by a newer launcher is an error, so it is never overwritten.
    pub fn load(dir: &Path) -> Result<Self, AuthError> {
        let path = dir.join(FILE_NAME);
        let text = match fs::read_to_string(&path) {
            Ok(text) => text,
            Err(error) if error.kind() == io::ErrorKind::NotFound => return Ok(Self::empty(path)),
            Err(error) => return Err(storage_error(&error)),
        };
        match serde_json::from_str::<FileData>(&text) {
            Ok(data) if data.schema == SCHEMA => Ok(Self::from_data(path, data)),
            Ok(data) => Err(AuthError::Storage {
                message: format!(
                    "launcher.json uses schema {}, which this launcher does not understand",
                    data.schema
                ),
            }),
            Err(_) => {
                move_aside(&path)?;
                Ok(Self::empty(path))
            }
        }
    }

    pub fn accounts(&self) -> &[Account] {
        &self.accounts
    }

    pub fn selected(&self) -> Option<&str> {
        self.selected.as_deref()
    }

    pub fn find(&self, uuid: &str) -> Option<&Account> {
        self.accounts.iter().find(|account| account.uuid == uuid)
    }

    /// Adds the account, or updates its name when it is already listed, and selects it.
    pub fn add_or_update(&mut self, uuid: &str, username: &str) -> Result<Account, AuthError> {
        if !is_profile_id(uuid) {
            return Err(AuthError::unexpected("profile"));
        }
        let account = Account {
            uuid: uuid.to_owned(),
            username: username.to_owned(),
            added_at: self
                .find(uuid)
                .map_or_else(now_seconds, |existing| existing.added_at),
        };
        let accounts = self.replaced_or_appended(account.clone());
        self.commit(accounts, Some(uuid.to_owned()))?;
        Ok(account)
    }

    /// Updates the name of a listed account (a player can rename their Minecraft account).
    pub fn rename(&mut self, uuid: &str, username: &str) -> Result<(), AuthError> {
        let Some(existing) = self.find(uuid) else {
            return Err(AuthError::AccountNotFound);
        };
        if existing.username == username {
            return Ok(());
        }
        let renamed = Account {
            username: username.to_owned(),
            ..existing.clone()
        };
        self.commit(self.replaced_or_appended(renamed), self.selected.clone())
    }

    pub fn select(&mut self, uuid: &str) -> Result<(), AuthError> {
        if self.find(uuid).is_none() {
            return Err(AuthError::AccountNotFound);
        }
        self.commit(self.accounts.clone(), Some(uuid.to_owned()))
    }

    /// Removes the account; when it was selected, the first remaining account is selected instead.
    pub fn remove(&mut self, uuid: &str) -> Result<(), AuthError> {
        if self.find(uuid).is_none() {
            return Err(AuthError::AccountNotFound);
        }
        let accounts: Vec<Account> = self
            .accounts
            .iter()
            .filter(|account| account.uuid != uuid)
            .cloned()
            .collect();
        let selected = if self.selected.as_deref() == Some(uuid) {
            accounts.first().map(|account| account.uuid.clone())
        } else {
            self.selected.clone()
        };
        self.commit(accounts, selected)
    }

    fn empty(path: PathBuf) -> Self {
        Self {
            path,
            accounts: Vec::new(),
            selected: None,
        }
    }

    /// Drops entries with a malformed UUID or a repeated one, and repairs a dangling selection.
    fn from_data(path: PathBuf, data: FileData) -> Self {
        let mut accounts: Vec<Account> = Vec::new();
        for account in data.accounts {
            if is_profile_id(&account.uuid)
                && !accounts.iter().any(|kept| kept.uuid == account.uuid)
            {
                accounts.push(account);
            }
        }
        let selected = data
            .selected_account
            .filter(|uuid| accounts.iter().any(|account| &account.uuid == uuid))
            .or_else(|| accounts.first().map(|account| account.uuid.clone()));
        Self {
            path,
            accounts,
            selected,
        }
    }

    fn replaced_or_appended(&self, account: Account) -> Vec<Account> {
        let mut accounts = self.accounts.clone();
        match accounts
            .iter()
            .position(|existing| existing.uuid == account.uuid)
        {
            Some(index) => accounts[index] = account,
            None => accounts.push(account),
        }
        accounts
    }

    /// Writes the new state first and only then adopts it, so a failed write changes nothing.
    fn commit(
        &mut self,
        accounts: Vec<Account>,
        selected: Option<String>,
    ) -> Result<(), AuthError> {
        let data = FileData {
            schema: SCHEMA,
            accounts,
            selected_account: selected,
        };
        write_atomically(&self.path, &data)?;
        self.accounts = data.accounts;
        self.selected = data.selected_account;
        Ok(())
    }
}

fn write_atomically(path: &Path, data: &FileData) -> Result<(), AuthError> {
    let json = serde_json::to_vec_pretty(data).map_err(|error| AuthError::Storage {
        message: error.to_string(),
    })?;
    let parent = path.parent().unwrap_or_else(|| Path::new("."));
    fs::create_dir_all(parent).map_err(|error| storage_error(&error))?;
    let temp = path.with_extension("json.tmp");
    let result = fs::File::create(&temp)
        .and_then(|mut file| file.write_all(&json).and_then(|()| file.sync_all()))
        .and_then(|()| fs::rename(&temp, path));
    if result.is_err() {
        // Best effort: the failed write is already reported through `result`.
        let _ = fs::remove_file(&temp);
    }
    result.map_err(|error| storage_error(&error))
}

fn move_aside(path: &Path) -> Result<(), AuthError> {
    let aside = path.with_extension(format!("json.corrupt-{}", now_seconds()));
    fs::rename(path, aside).map_err(|error| storage_error(&error))
}

fn storage_error(error: &io::Error) -> AuthError {
    AuthError::Storage {
        message: error.to_string(),
    }
}

pub(super) fn now_seconds() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map_or(0, |elapsed| elapsed.as_secs())
}

#[cfg(test)]
mod tests {
    use super::*;
    use tempfile::TempDir;

    const A: &str = "069a79f444e94726a5befca90e38aaf5";
    const B: &str = "11111111222233334444555566667777";

    #[test]
    fn a_missing_file_is_an_empty_registry() {
        let dir = TempDir::new().unwrap();

        let registry = AccountRegistry::load(dir.path()).unwrap();

        assert!(registry.accounts().is_empty());
        assert_eq!(registry.selected(), None);
    }

    #[test]
    fn accounts_survive_a_reload_and_the_new_one_is_selected() {
        let dir = TempDir::new().unwrap();
        let mut registry = AccountRegistry::load(dir.path()).unwrap();
        registry.add_or_update(A, "one").unwrap();
        registry.add_or_update(B, "two").unwrap();

        let reloaded = AccountRegistry::load(dir.path()).unwrap();

        assert_eq!(reloaded.accounts().len(), 2);
        assert_eq!(reloaded.selected(), Some(B));
    }

    #[test]
    fn adding_a_known_uuid_updates_the_name_and_keeps_the_original_date() {
        let dir = TempDir::new().unwrap();
        let mut registry = AccountRegistry::load(dir.path()).unwrap();
        let first = registry.add_or_update(A, "old").unwrap();

        let second = registry.add_or_update(A, "new").unwrap();

        assert_eq!(registry.accounts().len(), 1);
        assert_eq!(second.username, "new");
        assert_eq!(second.added_at, first.added_at);
    }

    #[test]
    fn a_malformed_uuid_is_rejected_and_nothing_is_written() {
        let dir = TempDir::new().unwrap();
        let mut registry = AccountRegistry::load(dir.path()).unwrap();

        let error = registry.add_or_update("../../evil", "x").unwrap_err();

        assert!(matches!(error, AuthError::UnexpectedResponse { .. }));
        assert!(!dir.path().join(FILE_NAME).exists());
    }

    #[test]
    fn a_corrupt_file_is_moved_aside_and_the_registry_starts_empty() {
        let dir = TempDir::new().unwrap();
        fs::write(dir.path().join(FILE_NAME), "{ not json").unwrap();

        let registry = AccountRegistry::load(dir.path()).unwrap();

        assert!(registry.accounts().is_empty());
        assert!(!dir.path().join(FILE_NAME).exists());
        let aside: Vec<_> = fs::read_dir(dir.path()).unwrap().flatten().collect();
        assert!(aside.iter().any(|entry| {
            entry
                .file_name()
                .to_string_lossy()
                .starts_with("launcher.json.corrupt-")
        }));
    }

    #[test]
    fn a_file_from_a_newer_launcher_is_an_error_and_is_left_untouched() {
        let dir = TempDir::new().unwrap();
        let newer = r#"{"schema":2,"accounts":[]}"#;
        fs::write(dir.path().join(FILE_NAME), newer).unwrap();

        let result = AccountRegistry::load(dir.path());

        assert!(matches!(result, Err(AuthError::Storage { .. })));
        assert_eq!(
            fs::read_to_string(dir.path().join(FILE_NAME)).unwrap(),
            newer
        );
    }

    #[test]
    fn loading_repairs_bad_entries_and_a_dangling_selection() {
        let dir = TempDir::new().unwrap();
        let json = format!(
            r#"{{"schema":1,"accounts":[{{"uuid":"bad","username":"x","addedAt":1}},{{"uuid":"{A}","username":"ok","addedAt":2}},{{"uuid":"{A}","username":"dup","addedAt":3}}],"selectedAccount":"{B}"}}"#
        );
        fs::write(dir.path().join(FILE_NAME), json).unwrap();

        let registry = AccountRegistry::load(dir.path()).unwrap();

        assert_eq!(registry.accounts().len(), 1);
        assert_eq!(registry.accounts()[0].username, "ok");
        assert_eq!(registry.selected(), Some(A));
    }

    #[test]
    fn removing_the_selected_account_selects_the_first_remaining_one() {
        let dir = TempDir::new().unwrap();
        let mut registry = AccountRegistry::load(dir.path()).unwrap();
        registry.add_or_update(A, "one").unwrap();
        registry.add_or_update(B, "two").unwrap();

        registry.remove(B).unwrap();

        assert_eq!(registry.selected(), Some(A));
        registry.remove(A).unwrap();
        assert_eq!(registry.selected(), None);
    }

    #[test]
    fn selecting_or_removing_an_unknown_account_is_an_error() {
        let dir = TempDir::new().unwrap();
        let mut registry = AccountRegistry::load(dir.path()).unwrap();

        assert_eq!(registry.select(A), Err(AuthError::AccountNotFound));
        assert_eq!(registry.remove(A), Err(AuthError::AccountNotFound));
    }

    #[test]
    fn the_file_holds_no_secret_fields() {
        let dir = TempDir::new().unwrap();
        let mut registry = AccountRegistry::load(dir.path()).unwrap();
        registry.add_or_update(A, "one").unwrap();

        let file = fs::read_to_string(dir.path().join(FILE_NAME)).unwrap();

        assert!(!file.to_lowercase().contains("token"));
        assert!(file.contains("\"schema\": 1"));
    }
}
