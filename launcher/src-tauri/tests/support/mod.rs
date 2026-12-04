//! A fake Microsoft / Xbox / Minecraft backend on a local port, plus the pieces the tests inject.
//! Mirrors the server in the game's `MicrosoftLoginTest`, with a refresh token that rotates like the real one.
// Every test binary compiles this module but uses a different part of it.
#![allow(dead_code)]

use std::collections::VecDeque;
use std::sync::atomic::{AtomicUsize, Ordering};
use std::sync::{Arc, Mutex};
use std::time::Duration;

use launcher_lib::auth::{
    AuthConfig, AuthService, Endpoints, MemoryStore, PendingLogin, Secret, SecretStore, Sleeper,
};
use tempfile::TempDir;
use wiremock::matchers::{method, path};
use wiremock::{Mock, MockServer, Request, ResponseTemplate};

pub const UUID: &str = "069a79f444e94726a5befca90e38aaf5";
pub const OTHER_UUID: &str = "11111111222233334444555566667777";

const XBOX_OK: &str = r#"{"Token":"xbl-token","DisplayClaims":{"xui":[{"uhs":"uhs123"}]}}"#;
const XSTS_OK: &str = r#"{"Token":"xsts-token","DisplayClaims":{"xui":[{"uhs":"uhs123"}]}}"#;

/// What the fake server answers; tests change it before acting.
pub struct Behavior {
    /// Answers to the device-code poll, in order. When exhausted the poll keeps saying "pending".
    pub poll_script: VecDeque<(u16, String)>,
    pub device_expires_in: u64,
    /// The poll interval, in seconds, the device-code answer asks for.
    pub device_interval: u64,
    /// The only refresh token the server accepts right now; every accepted refresh rotates it.
    pub valid_refresh: String,
    pub refresh_outage: bool,
    pub xsts: (u16, String),
    pub login_status: u16,
    pub profile: (u16, String),
    pub rotations: usize,
}

impl Behavior {
    fn new() -> Self {
        Self {
            poll_script: VecDeque::from([pending(), done("new-refresh")]),
            device_expires_in: 900,
            device_interval: 1,
            valid_refresh: "stored-refresh".into(),
            refresh_outage: false,
            xsts: (200, XSTS_OK.into()),
            login_status: 200,
            profile: (200, profile_json("hazch", UUID)),
            rotations: 0,
        }
    }
}

pub fn pending() -> (u16, String) {
    (400, r#"{"error":"authorization_pending"}"#.into())
}

pub fn failure(error: &str) -> (u16, String) {
    (400, format!(r#"{{"error":"{error}"}}"#))
}

pub fn done(refresh: &str) -> (u16, String) {
    (
        200,
        format!(r#"{{"access_token":"ms-access","refresh_token":"{refresh}"}}"#),
    )
}

pub fn profile_json(name: &str, uuid: &str) -> String {
    format!(r#"{{"id":"{uuid}","name":"{name}"}}"#)
}

/// Records every wait instead of sleeping, so poll intervals cost no real time.
#[derive(Default)]
pub struct RecordingSleeper(pub Mutex<Vec<Duration>>);

impl Sleeper for RecordingSleeper {
    fn sleep(
        &self,
        duration: Duration,
    ) -> std::pin::Pin<Box<dyn std::future::Future<Output = ()> + Send + '_>> {
        self.0.lock().unwrap().push(duration);
        Box::pin(async {})
    }
}

/// A store that behaves like a Linux box without a Secret Service.
pub struct UnavailableStore;

impl SecretStore for UnavailableStore {
    fn get(&self, _: &str) -> Result<Option<Secret>, launcher_lib::auth::StoreError> {
        Err(launcher_lib::auth::StoreError::Unavailable)
    }
    fn set(&self, _: &str, _: &Secret) -> Result<(), launcher_lib::auth::StoreError> {
        Err(launcher_lib::auth::StoreError::Unavailable)
    }
    fn delete(&self, _: &str) -> Result<(), launcher_lib::auth::StoreError> {
        Err(launcher_lib::auth::StoreError::Unavailable)
    }
}

pub struct Harness {
    pub server: MockServer,
    pub behavior: Arc<Mutex<Behavior>>,
    pub store: Arc<MemoryStore>,
    pub sleeper: Arc<RecordingSleeper>,
    pub dir: TempDir,
    pub polls: Arc<AtomicUsize>,
}

impl Harness {
    pub async fn start() -> Self {
        let server = MockServer::start().await;
        let behavior = Arc::new(Mutex::new(Behavior::new()));
        let polls = Arc::new(AtomicUsize::new(0));
        mount_device_code(&server, &behavior).await;
        mount_token(&server, &behavior, &polls).await;
        mount_fixed(&server, "/xbl", &behavior, |_| (200, XBOX_OK.into())).await;
        mount_fixed(&server, "/xsts", &behavior, |b| b.xsts.clone()).await;
        mount_fixed(&server, "/login", &behavior, |b| {
            (
                b.login_status,
                r#"{"access_token":"mc-access","expires_in":86400}"#.into(),
            )
        })
        .await;
        mount_fixed(&server, "/profile", &behavior, |b| b.profile.clone()).await;
        Self {
            server,
            behavior,
            store: Arc::new(MemoryStore::default()),
            sleeper: Arc::new(RecordingSleeper::default()),
            dir: TempDir::new().unwrap(),
            polls,
        }
    }

    pub fn endpoints(&self) -> Endpoints {
        Endpoints::with_base(&self.server.uri())
    }

    pub fn service(&self) -> AuthService {
        self.service_with(self.store.clone())
    }

    pub fn service_with(&self, store: Arc<dyn SecretStore>) -> AuthService {
        AuthService::new(AuthConfig {
            client_id: Some("test-client".into()),
            endpoints: self.endpoints(),
            data_dir: self.dir.path().to_path_buf(),
            store,
            sleeper: self.sleeper.clone(),
        })
        .unwrap()
    }

    pub fn set(&self, change: impl FnOnce(&mut Behavior)) {
        change(&mut self.behavior.lock().unwrap());
    }

    /// Signs `uuid` in through the device-code flow and returns the pending login that was shown.
    pub async fn sign_in(
        &self,
        service: &AuthService,
    ) -> (PendingLogin, launcher_lib::auth::Account) {
        let pending = service.begin_login().await.unwrap();
        let account = service.complete_login(&pending).await.unwrap();
        (pending, account)
    }

    /// Bodies the fake server received on `route`, oldest first.
    pub async fn bodies(&self, route: &str) -> Vec<String> {
        self.requests(route)
            .await
            .into_iter()
            .map(|r| String::from_utf8_lossy(&r.body).into_owned())
            .collect()
    }

    pub async fn requests(&self, route: &str) -> Vec<Request> {
        let all = self.server.received_requests().await.unwrap_or_default();
        all.into_iter()
            .filter(|request| request.url.path() == route)
            .collect()
    }
}

async fn mount_device_code(server: &MockServer, behavior: &Arc<Mutex<Behavior>>) {
    let behavior = behavior.clone();
    Mock::given(method("POST"))
        .and(path("/devicecode"))
        .respond_with(move |_: &Request| {
            let (expires, interval) = {
                let behavior = behavior.lock().unwrap();
                (behavior.device_expires_in, behavior.device_interval)
            };
            ResponseTemplate::new(200).set_body_string(format!(
                r#"{{"device_code":"dev-code","user_code":"ABCD-EFGH","verification_uri":"https://microsoft.com/link","expires_in":{expires},"interval":{interval}}}"#
            ))
        })
        .mount(server)
        .await;
}

async fn mount_token(
    server: &MockServer,
    behavior: &Arc<Mutex<Behavior>>,
    polls: &Arc<AtomicUsize>,
) {
    let behavior = behavior.clone();
    let polls = polls.clone();
    Mock::given(method("POST"))
        .and(path("/token"))
        .respond_with(move |request: &Request| {
            let body = String::from_utf8_lossy(&request.body).into_owned();
            let mut state = behavior.lock().unwrap();
            let (status, text) = if body.contains("grant_type=refresh_token") {
                refresh_answer(&mut state, &body)
            } else {
                polls.fetch_add(1, Ordering::SeqCst);
                state.poll_script.pop_front().unwrap_or_else(pending)
            };
            ResponseTemplate::new(status).set_body_string(text)
        })
        .mount(server)
        .await;
}

fn refresh_answer(state: &mut Behavior, body: &str) -> (u16, String) {
    if state.refresh_outage {
        return (503, String::new());
    }
    if !body.contains(&format!("refresh_token={}", state.valid_refresh)) {
        return failure("invalid_grant");
    }
    state.rotations += 1;
    state.valid_refresh = format!("rotated-{}", state.rotations);
    done(&state.valid_refresh)
}

async fn mount_fixed(
    server: &MockServer,
    route: &'static str,
    behavior: &Arc<Mutex<Behavior>>,
    answer: impl Fn(&Behavior) -> (u16, String) + Send + Sync + 'static,
) {
    let behavior = behavior.clone();
    Mock::given(method(if route == "/profile" { "GET" } else { "POST" }))
        .and(path(route))
        .respond_with(move |_: &Request| {
            let (status, text) = answer(&behavior.lock().unwrap());
            ResponseTemplate::new(status).set_body_string(text)
        })
        .mount(server)
        .await;
}

/// The stored refresh token for `uuid`, as plain text, for assertions.
pub fn stored(store: &MemoryStore, uuid: &str) -> Option<String> {
    store
        .get(uuid)
        .unwrap()
        .map(|secret| secret.expose().to_owned())
}
