//! Downloads follow a redirect only to a server they already trust: GitHub's release files are
//! served that way, and nothing else may be reached through one.

use launcher_lib::game::mojang::fetch::Fetcher;
use launcher_lib::game::mojang::install::InstallError;
use wiremock::matchers::{method, path};
use wiremock::{Mock, MockServer, ResponseTemplate};

const BODY: &[u8] = b"the file";
const LIMIT: u64 = 1024;

/// `first` sends `/file` on to `second`, which has it.
async fn servers() -> (MockServer, MockServer) {
    let (first, second) = (MockServer::start().await, MockServer::start().await);
    Mock::given(method("GET"))
        .and(path("/file"))
        .respond_with(
            ResponseTemplate::new(302).insert_header("location", format!("{}/file", second.uri())),
        )
        .mount(&first)
        .await;
    Mock::given(method("GET"))
        .and(path("/file"))
        .respond_with(ResponseTemplate::new(200).set_body_bytes(BODY))
        .mount(&second)
        .await;
    (first, second)
}

#[tokio::test]
async fn a_redirect_to_another_trusted_server_is_followed() {
    let (first, second) = servers().await;
    let fetcher = Fetcher::new(vec![first.uri(), second.uri()]).unwrap();

    let body = fetcher
        .bytes(&format!("{}/file", first.uri()), LIMIT)
        .await
        .unwrap();

    assert_eq!(body, BODY);
}

#[tokio::test]
async fn a_redirect_to_a_server_not_trusted_is_refused_without_asking_it() {
    let (first, second) = servers().await;
    let fetcher = Fetcher::new(vec![first.uri()]).unwrap();

    let result = fetcher.bytes(&format!("{}/file", first.uri()), LIMIT).await;

    assert!(
        matches!(result, Err(InstallError::Untrusted { .. })),
        "{result:?}"
    );
    assert!(second.received_requests().await.unwrap().is_empty());
}

#[tokio::test]
async fn two_redirects_between_trusted_servers_are_followed_as_github_needs() {
    let (second, third) = servers().await;
    let first = MockServer::start().await;
    Mock::given(method("GET"))
        .and(path("/latest"))
        .respond_with(
            ResponseTemplate::new(302).insert_header("location", format!("{}/file", second.uri())),
        )
        .mount(&first)
        .await;
    let fetcher = Fetcher::new(vec![first.uri(), second.uri(), third.uri()]).unwrap();

    let body = fetcher
        .bytes(&format!("{}/latest", first.uri()), LIMIT)
        .await
        .unwrap();

    assert_eq!(body, BODY);
}
