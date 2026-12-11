//! Microsoft sign-in and the launcher's account list.
//!
//! Ported from the game's `mod/legacy/modules/auth` (device code, Xbox Live, XSTS, Minecraft services) with two
//! differences that the launcher needs: several accounts, and refresh tokens kept in the operating
//! system's credential store instead of a JSON file (contract C4).

mod endpoints;
mod error;
mod login;
mod msa;
mod registry;
mod secret;
mod service;
mod sleeper;
mod store;
mod types;

pub use endpoints::Endpoints;
pub use error::AuthError;
pub use login::{LoginCoordinator, LoginOutcome};
pub use registry::Account;
pub use secret::Secret;
pub use service::{AccountEntry, AccountList, AuthConfig, AuthService};
pub use sleeper::{Sleeper, TokioSleeper};
pub use store::{KeyringStore, MemoryStore, SecretStore, StoreError};
pub use types::{MinecraftSession, PendingLogin};
