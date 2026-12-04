mod support;

use std::sync::Arc;
use std::sync::atomic::Ordering;
use std::time::Duration;

use launcher_lib::auth::{
    AuthConfig, AuthError, AuthService, Endpoints, LoginCoordinator, LoginOutcome, MemoryStore,
    TokioSleeper,
};
use support::{Harness, UUID, failure};
use tokio::sync::oneshot;
use tokio::time::timeout;

const WAIT: Duration = Duration::from_secs(10);

fn coordinator(h: &Harness) -> LoginCoordinator {
    LoginCoordinator::new(Arc::new(h.service()))
}

/// Starts a login and returns what the UI would show plus a receiver for the final outcome.
async fn begin(
    coordinator: &LoginCoordinator,
) -> (
    Result<launcher_lib::auth::PendingLogin, AuthError>,
    oneshot::Receiver<LoginOutcome>,
) {
    let (sender, receiver) = oneshot::channel();
    let pending = coordinator
        .begin(move |outcome| {
            // The receiver is dropped by tests that only care about cancellation.
            let _ = sender.send(outcome);
        })
        .await;
    (pending, receiver)
}

#[tokio::test]
async fn shows_the_code_then_delivers_the_account_list_with_the_new_account_selected() {
    let h = Harness::start().await;
    let coordinator = coordinator(&h);

    let (pending, outcome) = begin(&coordinator).await;

    assert_eq!(pending.unwrap().user_code, "ABCD-EFGH");
    match timeout(WAIT, outcome).await.unwrap().unwrap() {
        LoginOutcome::Success { accounts } => {
            assert_eq!(accounts.accounts.len(), 1);
            assert_eq!(accounts.accounts[0].uuid, UUID);
            assert_eq!(accounts.selected.as_deref(), Some(UUID));
        }
        other => panic!("expected success, got {other:?}"),
    }
}

#[tokio::test]
async fn delivers_the_error_when_the_player_declines_in_the_browser() {
    let h = Harness::start().await;
    h.set(|b| b.poll_script = [failure("authorization_declined")].into());
    let coordinator = coordinator(&h);

    let (pending, outcome) = begin(&coordinator).await;

    assert!(pending.is_ok());
    match timeout(WAIT, outcome).await.unwrap().unwrap() {
        LoginOutcome::Failed { error } => assert_eq!(error, AuthError::Declined),
        other => panic!("expected a failure, got {other:?}"),
    }
}

#[tokio::test]
async fn refuses_a_second_login_while_one_is_waiting_for_the_player() {
    let h = Harness::start().await;
    h.set(|b| {
        b.poll_script.clear();
        b.device_expires_in = 1_000_000;
    });
    let coordinator = coordinator(&h);
    let (first, _outcome) = begin(&coordinator).await;
    assert!(first.is_ok());

    let (second, _other) = begin(&coordinator).await;

    assert_eq!(second.unwrap_err(), AuthError::LoginInProgress);
    assert!(coordinator.cancel());
}

#[tokio::test]
async fn frees_the_slot_before_reporting_the_outcome() {
    let h = Harness::start().await;
    let coordinator = coordinator(&h);
    let (_pending, outcome) = begin(&coordinator).await;
    timeout(WAIT, outcome).await.unwrap().unwrap();

    // The UI may react to the outcome by starting another login straight away.
    let (again, _outcome) = begin(&coordinator).await;

    assert!(again.is_ok(), "the slot was still taken: {again:?}");
}

#[tokio::test]
async fn cancel_stops_polling_and_lets_a_new_login_start() {
    let h = Harness::start().await;
    h.set(|b| {
        b.poll_script.clear();
        b.device_expires_in = 1_000_000;
    });
    let coordinator = coordinator(&h);
    let (_pending, mut outcome) = begin(&coordinator).await;
    while h.polls.load(Ordering::SeqCst) < 2 {
        tokio::task::yield_now().await;
    }

    assert!(coordinator.cancel());

    let polls_at_cancel = h.polls.load(Ordering::SeqCst);
    tokio::time::sleep(Duration::from_millis(150)).await;
    assert_eq!(h.polls.load(Ordering::SeqCst), polls_at_cancel);
    assert!(
        outcome.try_recv().is_err(),
        "a cancelled login must not report an outcome"
    );
    let (again, _outcome) = begin(&coordinator).await;
    assert!(again.is_ok());
    coordinator.cancel();
}

#[tokio::test]
async fn cancel_reports_whether_there_was_anything_to_cancel() {
    let h = Harness::start().await;
    let coordinator = coordinator(&h);

    assert!(!coordinator.cancel());
}

#[tokio::test]
async fn frees_the_slot_when_the_code_could_not_be_requested() {
    let h = Harness::start().await;
    let service = AuthService::new(AuthConfig {
        client_id: None,
        endpoints: Endpoints::with_base(&h.server.uri()),
        data_dir: h.dir.path().to_path_buf(),
        store: Arc::new(MemoryStore::default()),
        sleeper: Arc::new(TokioSleeper),
    })
    .unwrap();
    let coordinator = LoginCoordinator::new(Arc::new(service));

    let (first, _outcome) = begin(&coordinator).await;
    let (second, _outcome) = begin(&coordinator).await;

    assert_eq!(first.unwrap_err(), AuthError::NotConfigured);
    assert_eq!(second.unwrap_err(), AuthError::NotConfigured);
}

#[tokio::test]
async fn cancel_while_the_code_is_being_requested_ends_the_login_as_cancelled() {
    let h = Harness::start().await;
    let coordinator = coordinator(&h);

    // `join!` polls `begin` first, so it has taken the slot and is waiting for the code when the
    // second future cancels.
    let ((begun, _outcome), cancelled) =
        tokio::join!(begin(&coordinator), async { coordinator.cancel() });

    assert!(cancelled);
    assert_eq!(begun.unwrap_err(), AuthError::Cancelled);
    let (again, _outcome) = begin(&coordinator).await;
    assert!(again.is_ok());
    coordinator.cancel();
}
