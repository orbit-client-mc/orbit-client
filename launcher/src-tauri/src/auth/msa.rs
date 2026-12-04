use std::time::Duration;

use reqwest::redirect::Policy;
use serde_json::{Value, json};

use super::endpoints::Endpoints;
use super::error::AuthError;
use super::secret::Secret;
use super::types::{DeviceCode, MicrosoftTokens, MinecraftSession, Poll, XboxToken};

const SCOPE: &str = "XboxLive.signin offline_access";
const CONNECT_TIMEOUT: Duration = Duration::from_secs(10);
const REQUEST_TIMEOUT: Duration = Duration::from_secs(20);
const HTTP_OK: u16 = 200;
const HTTP_UNAUTHORIZED: u16 = 401;
const HTTP_NOT_FOUND: u16 = 404;
const HTTP_TOO_MANY_REQUESTS: u16 = 429;
const MAX_PROVIDER_CODE_LEN: usize = 64;

const XERR_NO_XBOX_ACCOUNT: u64 = 2_148_916_233;
const XERR_COUNTRY_BLOCKED: u64 = 2_148_916_235;
const XERR_ADULT_VERIFICATION: u64 = 2_148_916_236;
const XERR_CHILD_ACCOUNT: u64 = 2_148_916_238;

/// One HTTP call per step of the Microsoft, Xbox Live, XSTS and Minecraft services chain. Ported from
/// the game's `MsaClient`: same bodies, same error mapping, no redirects, 10 s connect and 20 s request.
pub struct MsaClient {
    client_id: String,
    endpoints: Endpoints,
    http: reqwest::Client,
}

struct Reply {
    status: u16,
    json: Value,
}

impl MsaClient {
    pub fn new(client_id: String, endpoints: Endpoints) -> Result<Self, AuthError> {
        let http = reqwest::Client::builder()
            .connect_timeout(CONNECT_TIMEOUT)
            .timeout(REQUEST_TIMEOUT)
            .redirect(Policy::none())
            .build()
            .map_err(|error| AuthError::Internal {
                message: format!("could not build the HTTP client: {error}"),
            })?;
        Ok(Self {
            client_id,
            endpoints,
            http,
        })
    }

    pub async fn start_device_code(&self) -> Result<DeviceCode, AuthError> {
        let reply = self
            .post_form(
                &self.endpoints.device_code,
                &[("client_id", &self.client_id), ("scope", SCOPE)],
            )
            .await?;
        let json = require_ok(&reply, provider_error)?;
        Ok(DeviceCode {
            device_code: Secret::new(text(json, "device_code", "devicecode")?),
            user_code: text(json, "user_code", "devicecode")?,
            verification_uri: text(json, "verification_uri", "devicecode")?,
            expires_in: number(json, "expires_in", "devicecode")?,
            interval: number(json, "interval", "devicecode")?,
        })
    }

    pub async fn poll_device_code(&self, code: &DeviceCode) -> Result<Poll, AuthError> {
        let reply = self
            .post_form(
                &self.endpoints.token,
                &[
                    ("grant_type", "urn:ietf:params:oauth:grant-type:device_code"),
                    ("client_id", &self.client_id),
                    ("device_code", code.device_code.expose()),
                ],
            )
            .await?;
        if reply.status == HTTP_OK {
            return Ok(Poll::Done(tokens(&reply.json)?));
        }
        match provider_code(&reply.json).as_str() {
            "authorization_pending" => Ok(Poll::Pending),
            "slow_down" => Ok(Poll::SlowDown),
            "authorization_declined" => Err(AuthError::Declined),
            "expired_token" => Err(AuthError::CodeExpired),
            _ => Err(provider_error(reply.status, &reply.json)),
        }
    }

    /// `SignInRequired` only when Microsoft says the token is no longer valid. An outage or a
    /// network failure is `Network`, so the caller keeps the stored token and can try again.
    pub async fn refresh(&self, refresh_token: &Secret) -> Result<MicrosoftTokens, AuthError> {
        let reply = self
            .post_form(
                &self.endpoints.token,
                &[
                    ("grant_type", "refresh_token"),
                    ("client_id", &self.client_id),
                    ("refresh_token", refresh_token.expose()),
                    ("scope", SCOPE),
                ],
            )
            .await?;
        if reply.status == HTTP_OK {
            return tokens(&reply.json);
        }
        match provider_code(&reply.json).as_str() {
            "invalid_grant" | "interaction_required" | "consent_required" if reply.status < 500 => {
                Err(AuthError::SignInRequired)
            }
            _ => Err(provider_error(reply.status, &reply.json)),
        }
    }

    pub async fn xbox_live(&self, microsoft_access: &Secret) -> Result<XboxToken, AuthError> {
        let body = json!({
            "Properties": {
                "AuthMethod": "RPS",
                "SiteName": "user.auth.xboxlive.com",
                "RpsTicket": format!("d={}", microsoft_access.expose()),
            },
            "RelyingParty": "http://auth.xboxlive.com",
            "TokenType": "JWT",
        });
        let reply = self.post_json(&self.endpoints.xbox_live, &body).await?;
        xbox_token(require_ok(&reply, |status, _| xbox_rejected(status))?)
    }

    pub async fn xsts(&self, xbox_live: &XboxToken) -> Result<XboxToken, AuthError> {
        let body = json!({
            "Properties": { "SandboxId": "RETAIL", "UserTokens": [xbox_live.token.expose()] },
            "RelyingParty": "rp://api.minecraftservices.com/",
            "TokenType": "JWT",
        });
        let reply = self.post_json(&self.endpoints.xsts, &body).await?;
        if reply.status == HTTP_UNAUTHORIZED {
            return Err(xsts_error(&reply.json));
        }
        xbox_token(require_ok(&reply, |status, _| xbox_rejected(status))?)
    }

    pub async fn minecraft_token(&self, xsts: &XboxToken) -> Result<Secret, AuthError> {
        let body = json!({ "identityToken": format!("XBL3.0 x={};{}", xsts.user_hash, xsts.token.expose()) });
        let reply = self
            .post_json(&self.endpoints.minecraft_login, &body)
            .await?;
        let json = require_ok(&reply, |status, _| {
            if is_transient(status) {
                AuthError::Network
            } else {
                AuthError::MinecraftLoginRejected { status }
            }
        })?;
        Ok(Secret::new(text(json, "access_token", "minecraft login")?))
    }

    pub async fn profile(&self, minecraft_token: Secret) -> Result<MinecraftSession, AuthError> {
        let response = self
            .http
            .get(&self.endpoints.profile)
            .bearer_auth(minecraft_token.expose())
            .send()
            .await
            .map_err(network_error)?;
        let reply = read_reply(response).await?;
        if reply.status == HTTP_NOT_FOUND {
            return Err(AuthError::NoMinecraft);
        }
        let json = require_ok(&reply, |status, _| {
            if is_transient(status) {
                AuthError::Network
            } else {
                AuthError::ProfileUnavailable { status }
            }
        })?;
        let uuid = text(json, "id", "profile")?;
        if !is_profile_id(&uuid) {
            return Err(AuthError::unexpected("profile"));
        }
        Ok(MinecraftSession::new(
            text(json, "name", "profile")?,
            uuid,
            minecraft_token,
        ))
    }

    async fn post_form(&self, url: &str, fields: &[(&str, &str)]) -> Result<Reply, AuthError> {
        let response = self
            .http
            .post(url)
            .form(fields)
            .send()
            .await
            .map_err(network_error)?;
        read_reply(response).await
    }

    async fn post_json(&self, url: &str, body: &Value) -> Result<Reply, AuthError> {
        let response = self
            .http
            .post(url)
            .header("Accept", "application/json")
            .json(body)
            .send()
            .await
            .map_err(network_error)?;
        read_reply(response).await
    }
}

/// A Minecraft profile id is 32 hex digits (a UUID without dashes).
pub(super) fn is_profile_id(value: &str) -> bool {
    value.len() == 32 && value.bytes().all(|byte| byte.is_ascii_hexdigit())
}

async fn read_reply(response: reqwest::Response) -> Result<Reply, AuthError> {
    let status = response.status().as_u16();
    let body = response.text().await.map_err(network_error)?;
    let json = serde_json::from_str(&body).unwrap_or(Value::Null);
    Ok(Reply { status, json })
}

fn network_error(_: reqwest::Error) -> AuthError {
    // The error text can contain the URL; it never contains a token, but there is nothing in it the player can act on.
    AuthError::Network
}

fn is_transient(status: u16) -> bool {
    status >= 500 || status == HTTP_TOO_MANY_REQUESTS
}

fn require_ok(
    reply: &Reply,
    on_error: impl FnOnce(u16, &Value) -> AuthError,
) -> Result<&Value, AuthError> {
    if reply.status == HTTP_OK {
        Ok(&reply.json)
    } else {
        Err(on_error(reply.status, &reply.json))
    }
}

/// A short, safe OAuth error code from the body; empty when there is none.
fn provider_code(json: &Value) -> String {
    json.get("error")
        .and_then(Value::as_str)
        .filter(|code| {
            code.len() <= MAX_PROVIDER_CODE_LEN
                && code.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'_')
        })
        .unwrap_or_default()
        .to_owned()
}

fn provider_error(status: u16, json: &Value) -> AuthError {
    if is_transient(status) {
        return AuthError::Network;
    }
    let error = provider_code(json);
    AuthError::ProviderRejected {
        error: if error.is_empty() {
            format!("http_{status}")
        } else {
            error
        },
    }
}

fn xbox_rejected(status: u16) -> AuthError {
    if is_transient(status) {
        AuthError::Network
    } else {
        AuthError::XboxRejected { status }
    }
}

fn xsts_error(json: &Value) -> AuthError {
    match json.get("XErr").and_then(Value::as_u64).unwrap_or(0) {
        XERR_NO_XBOX_ACCOUNT => AuthError::XboxNoAccount,
        XERR_COUNTRY_BLOCKED => AuthError::XboxCountryBlocked,
        XERR_ADULT_VERIFICATION => AuthError::XboxAdultVerification,
        XERR_CHILD_ACCOUNT => AuthError::XboxChildAccount,
        code => AuthError::XstsRejected { code },
    }
}

fn tokens(json: &Value) -> Result<MicrosoftTokens, AuthError> {
    Ok(MicrosoftTokens {
        access: Secret::new(text(json, "access_token", "token")?),
        refresh: Secret::new(text(json, "refresh_token", "token")?),
    })
}

fn xbox_token(json: &Value) -> Result<XboxToken, AuthError> {
    let user_hash = json
        .pointer("/DisplayClaims/xui/0/uhs")
        .and_then(Value::as_str)
        .ok_or_else(|| AuthError::unexpected("xbox"))?
        .to_owned();
    Ok(XboxToken {
        token: Secret::new(text(json, "Token", "xbox")?),
        user_hash,
    })
}

fn text(json: &Value, key: &str, step: &str) -> Result<String, AuthError> {
    json.get(key)
        .and_then(Value::as_str)
        .map(str::to_owned)
        .ok_or_else(|| AuthError::unexpected(step))
}

fn number(json: &Value, key: &str, step: &str) -> Result<u64, AuthError> {
    json.get(key)
        .and_then(Value::as_u64)
        .ok_or_else(|| AuthError::unexpected(step))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn profile_ids_are_32_hex_digits() {
        assert!(is_profile_id("069a79f444e94726a5befca90e38aaf5"));
        assert!(!is_profile_id("069a79f4-44e9-4726-a5be-fca90e38aaf5"));
        assert!(!is_profile_id("../../etc/passwd"));
        assert!(!is_profile_id(""));
    }

    #[test]
    fn provider_codes_are_kept_only_when_short_and_plain() {
        assert_eq!(
            provider_code(&json!({"error": "invalid_client"})),
            "invalid_client"
        );
        assert_eq!(provider_code(&json!({"error": "a b"})), "");
        assert_eq!(provider_code(&json!({"error": "x".repeat(200)})), "");
        assert_eq!(provider_code(&Value::Null), "");
    }
}
