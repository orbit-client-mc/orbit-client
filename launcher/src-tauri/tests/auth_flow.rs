mod support;

use std::sync::atomic::Ordering;
use std::time::Duration;

use launcher_lib::auth::{AuthError, Secret, SecretStore};
use support::{
    Harness, OTHER_UUID, UUID, UnavailableStore, done, failure, pending, profile_json, stored,
};

// ---- device-code login (ported from MicrosoftLoginTest) ----

#[tokio::test]
async fn device_code_flow_returns_the_account_and_stores_its_refresh_token() {
    let h = Harness::start().await;
    let service = h.service();

    let (pending, account) = h.sign_in(&service).await;

    assert_eq!(account.username, "hazch");
    assert_eq!(account.uuid, UUID);
    assert_eq!(pending.user_code, "ABCD-EFGH");
    assert_eq!(
        pending.link_uri,
        "https://www.microsoft.com/link?otc=ABCD-EFGH"
    );
    assert_eq!(h.polls.load(Ordering::SeqCst), 2);
    assert_eq!(stored(&h.store, UUID).as_deref(), Some("new-refresh"));
    assert!(h.bodies("/devicecode").await[0].contains("client_id=test-client"));
    assert!(h.bodies("/devicecode").await[0].contains("XboxLive.signin"));
    assert!(h.bodies("/login").await[0].contains("XBL3.0 x=uhs123;xsts-token"));
    let profile = &h.requests("/profile").await[0];
    assert_eq!(
        profile.headers.get("authorization").unwrap(),
        "Bearer mc-access"
    );
}

#[tokio::test]
async fn a_new_account_becomes_the_selected_one() {
    let h = Harness::start().await;
    let service = h.service();

    h.sign_in(&service).await;

    let list = service.accounts();
    assert_eq!(list.selected.as_deref(), Some(UUID));
    assert_eq!(list.accounts.len(), 1);
    assert!(!list.accounts[0].needs_sign_in);
}

#[tokio::test]
async fn an_account_without_an_xbox_profile_gets_its_own_error() {
    let h = Harness::start().await;
    h.set(|b| b.xsts = (401, r#"{"XErr":2148916233}"#.into()));
    let service = h.service();
    let pending = service.begin_login().await.unwrap();

    let error = service.complete_login(&pending).await.unwrap_err();

    assert!(matches!(error, AuthError::XboxNoAccount), "{error:?}");
    assert!(service.accounts().accounts.is_empty());
    assert_eq!(stored(&h.store, UUID), None);
}

#[tokio::test]
async fn each_known_xsts_error_code_maps_to_a_distinct_error() {
    type Matcher = fn(&AuthError) -> bool;
    let cases: [(u64, Matcher); 4] = [
        (2148916233, |e| matches!(e, AuthError::XboxNoAccount)),
        (2148916235, |e| matches!(e, AuthError::XboxCountryBlocked)),
        (2148916236, |e| {
            matches!(e, AuthError::XboxAdultVerification)
        }),
        (2148916238, |e| matches!(e, AuthError::XboxChildAccount)),
    ];
    for (code, expected) in cases {
        let h = Harness::start().await;
        h.set(|b| b.xsts = (401, format!(r#"{{"XErr":{code}}}"#)));
        let service = h.service();
        let pending = service.begin_login().await.unwrap();

        let error = service.complete_login(&pending).await.unwrap_err();

        assert!(expected(&error), "XErr {code} gave {error:?}");
    }
}

#[tokio::test]
async fn an_unknown_xsts_error_keeps_its_code_for_the_support_message() {
    let h = Harness::start().await;
    h.set(|b| b.xsts = (401, r#"{"XErr":2148916999}"#.into()));
    let service = h.service();
    let pending = service.begin_login().await.unwrap();

    let error = service.complete_login(&pending).await.unwrap_err();

    assert!(
        matches!(error, AuthError::XstsRejected { code: 2148916999 }),
        "{error:?}"
    );
}

#[tokio::test]
async fn an_account_without_minecraft_java_gets_its_own_error() {
    let h = Harness::start().await;
    h.set(|b| b.profile = (404, r#"{"error":"NOT_FOUND"}"#.into()));
    let service = h.service();
    let pending = service.begin_login().await.unwrap();

    let error = service.complete_login(&pending).await.unwrap_err();

    assert!(matches!(error, AuthError::NoMinecraft), "{error:?}");
}

#[tokio::test]
async fn a_client_id_minecraft_does_not_approve_is_reported_as_such() {
    let h = Harness::start().await;
    h.set(|b| b.login_status = 403);
    let service = h.service();
    let pending = service.begin_login().await.unwrap();

    let error = service.complete_login(&pending).await.unwrap_err();

    assert!(
        matches!(error, AuthError::MinecraftLoginRejected { status: 403 }),
        "{error:?}"
    );
}

#[tokio::test]
async fn the_session_never_prints_its_token() {
    let h = Harness::start().await;
    let service = h.service();
    h.sign_in(&service).await;
    h.set(|b| b.valid_refresh = "new-refresh".into());

    let session = service.minecraft_session(UUID).await.unwrap();

    assert_eq!(session.access_token(), "mc-access");
    let printed = format!("{session:?}");
    assert!(!printed.contains("mc-access"), "{printed}");
    assert!(printed.contains("hazch"));
}

// ---- polling behaviour ----

#[tokio::test]
async fn slow_down_adds_five_seconds_to_the_poll_interval() {
    let h = Harness::start().await;
    h.set(|b| {
        b.poll_script = [failure("slow_down"), pending(), done("new-refresh")].into();
    });
    let service = h.service();

    h.sign_in(&service).await;

    let waits = h.sleeper.0.lock().unwrap().clone();
    assert_eq!(waits, vec![Duration::from_secs(6), Duration::from_secs(6)]);
}

#[tokio::test]
async fn an_absurd_poll_interval_is_clamped_and_slow_down_cannot_overflow_it() {
    let h = Harness::start().await;
    h.set(|b| {
        b.device_interval = u64::MAX;
        b.poll_script = [failure("slow_down"), pending(), done("new-refresh")].into();
    });
    let service = h.service();

    // Adding to an interval near the maximum would panic, and the release build aborts on panic.
    h.sign_in(&service).await;

    let waits = h.sleeper.0.lock().unwrap().clone();
    assert_eq!(
        waits,
        vec![Duration::from_secs(35), Duration::from_secs(35)]
    );
}

#[tokio::test]
async fn a_server_cannot_keep_the_poll_loop_alive_for_longer_than_half_an_hour() {
    let h = Harness::start().await;
    h.set(|b| {
        b.device_expires_in = u64::MAX;
        b.device_interval = 600;
        b.poll_script = [].into();
    });
    let service = h.service();
    let pending = service.begin_login().await.unwrap();

    let ended =
        tokio::time::timeout(Duration::from_secs(20), service.complete_login(&pending)).await;

    let error = ended.expect("the loop must end by itself").unwrap_err();
    assert!(matches!(error, AuthError::CodeExpired), "{error:?}");
    assert!(
        pending.expires_in <= 1800,
        "the UI is told the clamped lifetime"
    );
    assert!(
        h.polls.load(Ordering::SeqCst) <= 62,
        "polls: {}",
        h.polls.load(Ordering::SeqCst)
    );
}

#[tokio::test]
async fn declining_in_the_browser_is_reported_as_declined() {
    let h = Harness::start().await;
    h.set(|b| b.poll_script = [failure("authorization_declined")].into());
    let service = h.service();
    let pending = service.begin_login().await.unwrap();

    let error = service.complete_login(&pending).await.unwrap_err();

    assert!(matches!(error, AuthError::Declined), "{error:?}");
}

#[tokio::test]
async fn an_expired_code_is_reported_as_expired() {
    let h = Harness::start().await;
    h.set(|b| b.poll_script = [failure("expired_token")].into());
    let service = h.service();
    let pending = service.begin_login().await.unwrap();

    let error = service.complete_login(&pending).await.unwrap_err();

    assert!(matches!(error, AuthError::CodeExpired), "{error:?}");
}

#[tokio::test]
async fn polling_gives_up_once_the_code_has_expired() {
    let h = Harness::start().await;
    h.set(|b| {
        b.device_expires_in = 3;
        b.poll_script.clear();
    });
    let service = h.service();
    let pending = service.begin_login().await.unwrap();

    let error = service.complete_login(&pending).await.unwrap_err();

    assert!(matches!(error, AuthError::CodeExpired), "{error:?}");
    assert!(
        h.polls.load(Ordering::SeqCst) <= 5,
        "polled {} times",
        h.polls.load(Ordering::SeqCst)
    );
}

#[tokio::test]
async fn an_unexpected_provider_error_is_kept_as_a_short_code() {
    let h = Harness::start().await;
    h.set(|b| b.poll_script = [failure("invalid_client")].into());
    let service = h.service();
    let pending = service.begin_login().await.unwrap();

    let error = service.complete_login(&pending).await.unwrap_err();

    match error {
        AuthError::ProviderRejected { error } => assert_eq!(error, "invalid_client"),
        other => panic!("{other:?}"),
    }
}

// ---- silent refresh of a saved account ----

#[tokio::test]
async fn a_saved_account_refreshes_without_a_browser_and_rotates_its_token() {
    let h = Harness::start().await;
    let service = h.service();
    h.sign_in(&service).await;
    h.set(|b| b.valid_refresh = "new-refresh".into());
    let device_codes_before = h.bodies("/devicecode").await.len();

    let session = service.minecraft_session(UUID).await.unwrap();

    assert_eq!(session.username(), "hazch");
    assert_eq!(h.bodies("/devicecode").await.len(), device_codes_before);
    assert_eq!(stored(&h.store, UUID).as_deref(), Some("rotated-1"));
}

#[tokio::test]
async fn the_rotated_token_is_saved_before_the_xbox_steps_can_fail() {
    let h = Harness::start().await;
    let service = h.service();
    h.sign_in(&service).await;
    h.set(|b| {
        b.valid_refresh = "new-refresh".into();
        b.xsts = (500, String::new());
    });

    let error = service.minecraft_session(UUID).await.unwrap_err();

    assert!(matches!(error, AuthError::Network), "{error:?}");
    assert_eq!(stored(&h.store, UUID).as_deref(), Some("rotated-1"));
}

#[tokio::test]
async fn a_revoked_token_asks_for_sign_in_and_keeps_the_account_listed() {
    let h = Harness::start().await;
    let service = h.service();
    h.sign_in(&service).await;
    h.set(|b| b.valid_refresh = "something-else".into());

    let error = service.minecraft_session(UUID).await.unwrap_err();

    assert!(matches!(error, AuthError::SignInRequired), "{error:?}");
    let list = service.accounts();
    assert_eq!(list.accounts.len(), 1);
    assert!(list.accounts[0].needs_sign_in);
}

#[tokio::test]
async fn a_microsoft_outage_keeps_the_saved_login_untouched() {
    let h = Harness::start().await;
    let service = h.service();
    h.sign_in(&service).await;
    h.set(|b| b.refresh_outage = true);

    let error = service.minecraft_session(UUID).await.unwrap_err();

    assert!(matches!(error, AuthError::Network), "{error:?}");
    assert_eq!(stored(&h.store, UUID).as_deref(), Some("new-refresh"));
    assert!(!service.accounts().accounts[0].needs_sign_in);
}

#[tokio::test]
async fn an_account_whose_secret_is_gone_asks_for_sign_in() {
    let h = Harness::start().await;
    let service = h.service();
    h.sign_in(&service).await;
    h.store.delete(UUID).unwrap();

    assert!(service.accounts().accounts[0].needs_sign_in);
    let error = service.minecraft_session(UUID).await.unwrap_err();
    assert!(matches!(error, AuthError::SignInRequired), "{error:?}");
}

#[tokio::test]
async fn refreshing_an_unknown_account_is_an_error() {
    let h = Harness::start().await;

    let error = h.service().minecraft_session(UUID).await.unwrap_err();

    assert!(matches!(error, AuthError::AccountNotFound), "{error:?}");
}

#[tokio::test]
async fn two_refreshes_at_once_never_reuse_a_rotated_token() {
    let h = Harness::start().await;
    let service = h.service();
    h.sign_in(&service).await;
    h.set(|b| b.valid_refresh = "new-refresh".into());

    let (first, second) = tokio::join!(
        service.minecraft_session(UUID),
        service.minecraft_session(UUID)
    );

    first.unwrap();
    second.unwrap();
    assert_eq!(stored(&h.store, UUID).as_deref(), Some("rotated-2"));
}

// ---- account list ----

#[tokio::test]
async fn signing_in_twice_with_the_same_account_updates_it_instead_of_duplicating() {
    let h = Harness::start().await;
    let service = h.service();
    h.sign_in(&service).await;
    h.set(|b| {
        b.poll_script = [done("second-refresh")].into();
        b.profile = (200, profile_json("renamed", UUID));
    });

    h.sign_in(&service).await;

    let list = service.accounts();
    assert_eq!(list.accounts.len(), 1);
    assert_eq!(list.accounts[0].username, "renamed");
    assert_eq!(stored(&h.store, UUID).as_deref(), Some("second-refresh"));
}

#[tokio::test]
async fn signing_in_again_clears_the_needs_sign_in_flag() {
    let h = Harness::start().await;
    let service = h.service();
    h.sign_in(&service).await;
    h.set(|b| b.valid_refresh = "something-else".into());
    service.minecraft_session(UUID).await.unwrap_err();
    h.set(|b| b.poll_script = [done("fresh")].into());

    h.sign_in(&service).await;

    assert!(!service.accounts().accounts[0].needs_sign_in);
}

#[tokio::test]
async fn removing_an_account_deletes_its_secret_and_picks_another_selection() {
    let h = Harness::start().await;
    let service = h.service();
    h.sign_in(&service).await;
    h.set(|b| {
        b.poll_script = [done("other-refresh")].into();
        b.profile = (200, profile_json("second", OTHER_UUID));
    });
    h.sign_in(&service).await;
    assert_eq!(service.accounts().selected.as_deref(), Some(OTHER_UUID));

    service.remove(OTHER_UUID).unwrap();

    assert_eq!(stored(&h.store, OTHER_UUID), None);
    let list = service.accounts();
    assert_eq!(list.accounts.len(), 1);
    assert_eq!(list.selected.as_deref(), Some(UUID));
}

#[tokio::test]
async fn removing_the_last_account_leaves_nothing_selected() {
    let h = Harness::start().await;
    let service = h.service();
    h.sign_in(&service).await;

    service.remove(UUID).unwrap();

    assert!(service.accounts().accounts.is_empty());
    assert_eq!(service.accounts().selected, None);
}

#[tokio::test]
async fn selecting_an_unknown_account_is_an_error() {
    let h = Harness::start().await;

    let error = h.service().select(UUID).unwrap_err();

    assert!(matches!(error, AuthError::AccountNotFound), "{error:?}");
}

#[tokio::test]
async fn the_account_list_survives_a_restart_without_holding_any_token() {
    let h = Harness::start().await;
    h.sign_in(&h.service()).await;

    let reopened = h.service();

    assert_eq!(reopened.accounts().accounts[0].username, "hazch");
    let file = std::fs::read_to_string(h.dir.path().join("launcher.json")).unwrap();
    assert!(file.contains(UUID));
    assert!(
        !file.contains("new-refresh") && !file.contains("ms-access") && !file.contains("mc-access")
    );
}

// ---- secure storage and configuration ----

#[tokio::test]
async fn without_a_secure_store_login_fails_clearly_and_adds_no_account() {
    let h = Harness::start().await;
    let service = h.service_with(std::sync::Arc::new(UnavailableStore));
    let pending = service.begin_login().await.unwrap();

    let error = service.complete_login(&pending).await.unwrap_err();

    assert!(
        matches!(error, AuthError::SecureStorageUnavailable),
        "{error:?}"
    );
    assert!(service.accounts().accounts.is_empty());
}

#[tokio::test]
async fn a_missing_client_id_is_reported_instead_of_calling_microsoft() {
    let h = Harness::start().await;
    let service = launcher_lib::auth::AuthService::new(launcher_lib::auth::AuthConfig {
        client_id: None,
        endpoints: h.endpoints(),
        data_dir: h.dir.path().to_path_buf(),
        store: h.store.clone(),
        sleeper: h.sleeper.clone(),
    })
    .unwrap();

    let error = service.begin_login().await.unwrap_err();

    assert!(matches!(error, AuthError::NotConfigured), "{error:?}");
    assert!(h.bodies("/devicecode").await.is_empty());
}

#[tokio::test]
async fn secrets_are_redacted_when_printed() {
    let secret = Secret::new("super-secret-refresh-token");

    assert!(!format!("{secret:?}").contains("super-secret"));
    assert_eq!(secret.expose(), "super-secret-refresh-token");
}
