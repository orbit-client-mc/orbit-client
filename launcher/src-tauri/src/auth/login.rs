use std::sync::{Arc, Mutex, MutexGuard, PoisonError};

use serde::Serialize;
use tokio::task::AbortHandle;

use super::error::AuthError;
use super::service::{AccountList, AuthService};
use super::types::PendingLogin;

/// How a login ended, as the UI is told. A cancelled login ends with no outcome at all.
#[derive(Debug, Clone, Serialize, PartialEq, Eq)]
#[serde(tag = "status", rename_all = "camelCase")]
pub enum LoginOutcome {
    /// The account list as it is now, with the new account selected.
    Success {
        accounts: AccountList,
    },
    Failed {
        error: AuthError,
    },
}

/// The one login that may be waiting for the player. `handle` is empty while the code is still
/// being requested, so a cancel in that window still has something to clear.
struct Active {
    id: u64,
    handle: Option<AbortHandle>,
}

#[derive(Default)]
struct Slot {
    next_id: u64,
    active: Option<Active>,
}

/// Runs at most one Microsoft login at a time, in the background, and lets it be cancelled.
pub struct LoginCoordinator {
    service: Arc<AuthService>,
    slot: Arc<Mutex<Slot>>,
}

impl LoginCoordinator {
    pub fn new(service: Arc<AuthService>) -> Self {
        Self {
            service,
            slot: Arc::new(Mutex::new(Slot::default())),
        }
    }

    /// Requests a login code and returns what the player has to do with it. The wait for the player
    /// then continues in the background and `on_done` is called once with how it ended, after the
    /// slot is free again so the caller may start another login from inside it.
    pub async fn begin<F>(&self, on_done: F) -> Result<PendingLogin, AuthError>
    where
        F: FnOnce(LoginOutcome) + Send + 'static,
    {
        let id = self.reserve()?;
        let pending = match self.service.begin_login().await {
            Ok(pending) => pending,
            Err(error) => {
                release(&self.slot, id);
                return Err(error);
            }
        };

        let mut slot = lock(&self.slot);
        if slot.active.as_ref().is_none_or(|active| active.id != id) {
            return Err(AuthError::Cancelled);
        }
        let task = tokio::spawn(wait_for_player(
            self.service.clone(),
            self.slot.clone(),
            id,
            pending.clone(),
            on_done,
        ));
        if let Some(active) = slot.active.as_mut() {
            active.handle = Some(task.abort_handle());
        }
        Ok(pending)
    }

    /// Stops the login in progress. Returns whether there was one.
    pub fn cancel(&self) -> bool {
        let Some(active) = lock(&self.slot).active.take() else {
            return false;
        };
        if let Some(handle) = active.handle {
            handle.abort();
        }
        true
    }

    fn reserve(&self) -> Result<u64, AuthError> {
        let mut slot = lock(&self.slot);
        if slot.active.is_some() {
            return Err(AuthError::LoginInProgress);
        }
        slot.next_id += 1;
        let id = slot.next_id;
        slot.active = Some(Active { id, handle: None });
        Ok(id)
    }
}

async fn wait_for_player<F>(
    service: Arc<AuthService>,
    slot: Arc<Mutex<Slot>>,
    id: u64,
    pending: PendingLogin,
    on_done: F,
) where
    F: FnOnce(LoginOutcome),
{
    let result = service.complete_login(&pending).await;
    release(&slot, id);
    on_done(match result {
        Ok(_) => LoginOutcome::Success {
            accounts: service.accounts(),
        },
        Err(error) => LoginOutcome::Failed { error },
    });
}

/// Frees the slot, but only if it still belongs to login `id`: a cancelled login's late finish must
/// not clear a newer one.
fn release(slot: &Mutex<Slot>, id: u64) {
    let mut slot = lock(slot);
    if slot.active.as_ref().is_some_and(|active| active.id == id) {
        slot.active = None;
    }
}

fn lock<T>(mutex: &Mutex<T>) -> MutexGuard<'_, T> {
    mutex.lock().unwrap_or_else(PoisonError::into_inner)
}
