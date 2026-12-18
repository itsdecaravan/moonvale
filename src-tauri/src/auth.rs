//! Microsoft sign-in for Minecraft.
//!
//! The chain (every step trades one token for the next):
//!   1. Microsoft device code  → player opens microsoft.com/link and types a code
//!   2. Microsoft access token  (+ refresh token, so they stay signed in)
//!   3. Xbox Live token         → 4. XSTS token
//!   5. Minecraft access token  → 6. Minecraft profile (name + UUID; also proves they own the game)
//!
//! Security rules (see CLAUDE.md):
//! - Moonvale never sees the player's password: they type it on Microsoft's own site.
//! - The refresh token is stored ONLY in Windows Credential Manager (encrypted by Windows
//!   for this Windows user). Access tokens live in memory only and are never written to disk.
//! - No token ever leaves this module except the Minecraft token handed to the game at launch.
//!   Nothing here is logged, and error messages never include tokens or response bodies.

use crate::net;
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::Mutex;
use std::time::{Duration, Instant};

/// Moonvale's Azure app ID. Public by design (like a username for the app) and safe to commit.
/// There is deliberately no client secret: desktop apps can't keep one secret.
pub const CLIENT_ID: &str = "4e61e58f-75f1-4a29-90df-2586f9c5e24d";

const DEVICE_CODE_URL: &str = "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode";
const TOKEN_URL: &str = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token";
const XBL_URL: &str = "https://user.auth.xboxlive.com/user/authenticate";
const XSTS_URL: &str = "https://xsts.auth.xboxlive.com/xsts/authorize";
const MC_LOGIN_URL: &str = "https://api.minecraftservices.com/authentication/login_with_xbox";
const MC_PROFILE_URL: &str = "https://api.minecraftservices.com/minecraft/profile";
const SCOPE: &str = "XboxLive.signin offline_access";

/// The only page the "open login page" button may open.
pub const LOGIN_PAGE: &str = "https://www.microsoft.com/link";

const KEYRING_SERVICE: &str = "gg.moonvale.launcher";
const KEYRING_USER: &str = "microsoft-refresh-token";

/// What the UI is allowed to know about the account. No tokens.
#[derive(Serialize, Clone)]
pub struct Profile {
    pub name: String,
    pub uuid: String,
}

/// What the UI shows while the player signs in.
#[derive(Serialize, Clone)]
#[serde(rename_all = "camelCase")]
pub struct LoginCode {
    pub user_code: String,
    pub verification_uri: String,
    pub expires_in: u64,
}

/// A signed-in session, kept in memory only.
struct Session {
    profile: Profile,
    mc_token: String,
    expires_at: Instant,
}

struct PendingLogin {
    device_code: String,
    interval: u64,
    expires_at: Instant,
}

static SESSION: Mutex<Option<Session>> = Mutex::new(None);
static PENDING: Mutex<Option<PendingLogin>> = Mutex::new(None);
/// Bumped by logout, so a sign-in or refresh that was already running can't save itself afterwards.
static LOGOUT_GEN: AtomicU64 = AtomicU64::new(0);

// ---------- step 1–2: Microsoft ----------

#[derive(Deserialize)]
struct DeviceCodeResponse {
    device_code: String,
    user_code: String,
    verification_uri: String,
    expires_in: u64,
    interval: u64,
}

#[derive(Deserialize)]
struct MsTokenResponse {
    access_token: String,
    refresh_token: String,
}

#[derive(Deserialize)]
struct MsErrorResponse {
    error: String,
}

/// Ask Microsoft for a code the player types at microsoft.com/link.
pub async fn start_login() -> Result<LoginCode, String> {
    let res = net::client()
        .post(DEVICE_CODE_URL)
        .form(&[("client_id", CLIENT_ID), ("scope", SCOPE)])
        .send()
        .await
        .map_err(|_| "Couldn't reach Microsoft. Check your internet connection.".to_string())?;
    if !res.status().is_success() {
        return Err(format!(
            "Microsoft refused the sign-in request ({}). Is 'Allow public client flows' turned on for the Azure app?",
            res.status()
        ));
    }
    let dc: DeviceCodeResponse = res.json().await.map_err(|_| "Unexpected reply from Microsoft".to_string())?;
    *PENDING.lock().unwrap() = Some(PendingLogin {
        device_code: dc.device_code,
        interval: dc.interval.max(1),
        expires_at: Instant::now() + Duration::from_secs(dc.expires_in),
    });
    Ok(LoginCode { user_code: dc.user_code, verification_uri: dc.verification_uri, expires_in: dc.expires_in })
}

/// Wait until the player has entered the code (or it expires), then finish the whole chain.
pub async fn finish_login() -> Result<Profile, String> {
    let (device_code, mut interval, expires_at) = {
        let pending = PENDING.lock().unwrap();
        let p = pending.as_ref().ok_or("No sign-in in progress")?;
        (p.device_code.clone(), p.interval, p.expires_at)
    };

    let ms = loop {
        if Instant::now() >= expires_at {
            *PENDING.lock().unwrap() = None;
            return Err("The sign-in code expired. Try again.".into());
        }
        tokio::time::sleep(Duration::from_secs(interval)).await;
        // cancelled by the UI (or a newer login started)?
        if PENDING.lock().unwrap().as_ref().is_none_or(|p| p.device_code != device_code) {
            return Err("Sign-in cancelled".into());
        }

        let res = net::client()
            .post(TOKEN_URL)
            .form(&[
                ("grant_type", "urn:ietf:params:oauth:grant-type:device_code"),
                ("client_id", CLIENT_ID),
                ("device_code", device_code.as_str()),
            ])
            .send()
            .await
            .map_err(|_| "Lost connection to Microsoft".to_string())?;

        if res.status().is_success() {
            break res.json::<MsTokenResponse>().await.map_err(|_| "Unexpected reply from Microsoft".to_string())?;
        }
        let err = res.json::<MsErrorResponse>().await.map(|e| e.error).unwrap_or_default();
        match err.as_str() {
            "authorization_pending" => continue,
            "slow_down" => interval += 5,
            "authorization_declined" => {
                *PENDING.lock().unwrap() = None;
                return Err("Sign-in was declined".into());
            }
            "expired_token" => {
                *PENDING.lock().unwrap() = None;
                return Err("The sign-in code expired. Try again.".into());
            }
            _ => {
                *PENDING.lock().unwrap() = None;
                return Err("Microsoft sign-in failed".into());
            }
        }
    };
    *PENDING.lock().unwrap() = None;

    finish_chain(ms).await
}

pub fn cancel_login() {
    *PENDING.lock().unwrap() = None;
}

async fn refresh_ms(refresh_token: &str) -> Result<MsTokenResponse, String> {
    let res = net::client()
        .post(TOKEN_URL)
        .form(&[
            ("grant_type", "refresh_token"),
            ("client_id", CLIENT_ID),
            ("refresh_token", refresh_token),
            ("scope", SCOPE),
        ])
        .send()
        .await
        .map_err(|_| "Couldn't reach Microsoft".to_string())?;
    if !res.status().is_success() {
        return Err("Your Microsoft sign-in expired. Please sign in again.".into());
    }
    res.json().await.map_err(|_| "Unexpected reply from Microsoft".to_string())
}

// ---------- step 3–6: Xbox → Minecraft ----------

async fn post_json(url: &str, body: Value, what: &str) -> Result<Value, String> {
    let res = net::client()
        .post(url)
        .header("Accept", "application/json")
        .json(&body)
        .send()
        .await
        .map_err(|_| format!("Couldn't reach {what}"))?;
    let status = res.status();
    let value: Value = res.json().await.unwrap_or(Value::Null);
    if status.is_success() {
        return Ok(value);
    }
    // Xbox explains common problems with an error number; translate the ones players hit.
    match value["XErr"].as_u64() {
        Some(2148916233) => Err("This Microsoft account has no Xbox profile yet. Sign in once at xbox.com, then try again.".into()),
        Some(2148916235) => Err("Xbox Live isn't available in your country.".into()),
        Some(2148916236) | Some(2148916237) => Err("This account needs adult verification on xbox.com first.".into()),
        Some(2148916238) => Err("This is a child account. An adult needs to add it to a Microsoft family first.".into()),
        _ if status == 403 && what == "Minecraft" => Err(
            "Minecraft refused the sign-in. Moonvale is still waiting for Mojang to approve it — try again later.".into(),
        ),
        _ => Err(format!("{what} sign-in failed ({status})")),
    }
}

async fn finish_chain(ms: MsTokenResponse) -> Result<Profile, String> {
    let generation = LOGOUT_GEN.load(Ordering::SeqCst);
    // 3. Xbox Live
    let xbl = post_json(
        XBL_URL,
        json!({
            "Properties": { "AuthMethod": "RPS", "SiteName": "user.auth.xboxlive.com", "RpsTicket": format!("d={}", ms.access_token) },
            "RelyingParty": "http://auth.xboxlive.com",
            "TokenType": "JWT"
        }),
        "Xbox Live",
    )
    .await?;
    let xbl_token = xbl["Token"].as_str().ok_or("Unexpected reply from Xbox Live")?;

    // 4. XSTS
    let xsts = post_json(
        XSTS_URL,
        json!({
            "Properties": { "SandboxId": "RETAIL", "UserTokens": [xbl_token] },
            "RelyingParty": "rp://api.minecraftservices.com/",
            "TokenType": "JWT"
        }),
        "Xbox Live",
    )
    .await?;
    let xsts_token = xsts["Token"].as_str().ok_or("Unexpected reply from Xbox Live")?;
    let uhs = xsts["DisplayClaims"]["xui"][0]["uhs"].as_str().ok_or("Unexpected reply from Xbox Live")?;

    // 5. Minecraft
    let mc = post_json(MC_LOGIN_URL, json!({ "identityToken": format!("XBL3.0 x={uhs};{xsts_token}") }), "Minecraft").await?;
    let mc_token = mc["access_token"].as_str().ok_or("Unexpected reply from Minecraft")?.to_string();
    let expires_in = mc["expires_in"].as_u64().unwrap_or(3600);

    // 6. Profile (404 = this account doesn't own Minecraft: Java Edition)
    let res = net::client()
        .get(MC_PROFILE_URL)
        .bearer_auth(&mc_token)
        .send()
        .await
        .map_err(|_| "Couldn't reach Minecraft".to_string())?;
    if res.status() == 404 {
        return Err("This Microsoft account doesn't own Minecraft: Java Edition.".into());
    }
    if !res.status().is_success() {
        return Err(format!("Couldn't load your Minecraft profile ({})", res.status()));
    }
    let p: Value = res.json().await.map_err(|_| "Unexpected reply from Minecraft".to_string())?;
    let profile = Profile {
        name: p["name"].as_str().ok_or("Unexpected reply from Minecraft")?.to_string(),
        uuid: p["id"].as_str().ok_or("Unexpected reply from Minecraft")?.to_string(),
    };

    // Signed out while this was running? Then don't save anything.
    if LOGOUT_GEN.load(Ordering::SeqCst) != generation {
        return Err("Signed out".into());
    }
    // Only now that everything worked: remember the refresh token, encrypted by Windows.
    save_refresh_token(&ms.refresh_token)?;
    *SESSION.lock().unwrap() = Some(Session {
        profile: profile.clone(),
        mc_token,
        // refresh a few minutes early so a launch never starts with a token about to expire
        expires_at: Instant::now() + Duration::from_secs(expires_in.saturating_sub(300)),
    });
    Ok(profile)
}

// ---------- staying signed in ----------

fn keyring_entry() -> Result<keyring::Entry, String> {
    keyring::Entry::new(KEYRING_SERVICE, KEYRING_USER).map_err(|_| "Windows Credential Manager is unavailable".to_string())
}

fn save_refresh_token(token: &str) -> Result<(), String> {
    keyring_entry()?
        .set_password(token)
        .map_err(|_| "Couldn't save your sign-in to Windows Credential Manager".to_string())
}

fn load_refresh_token() -> Option<String> {
    keyring_entry().ok()?.get_password().ok()
}

/// The signed-in profile, restoring it from the saved refresh token on first use.
pub async fn current_profile() -> Result<Option<Profile>, String> {
    if let Some(s) = SESSION.lock().unwrap().as_ref() {
        return Ok(Some(s.profile.clone()));
    }
    let Some(refresh) = load_refresh_token() else { return Ok(None) };
    let ms = refresh_ms(&refresh).await?;
    finish_chain(ms).await.map(Some)
}

/// A valid (profile, Minecraft token) for launching, refreshing it if it's about to expire.
/// The token goes straight to the game's command line and nowhere else.
pub async fn launch_credentials() -> Result<Option<(Profile, String)>, String> {
    {
        let session = SESSION.lock().unwrap();
        if let Some(s) = session.as_ref() {
            if Instant::now() < s.expires_at {
                return Ok(Some((s.profile.clone(), s.mc_token.clone())));
            }
        }
    }
    let Some(refresh) = load_refresh_token() else { return Ok(None) };
    let ms = refresh_ms(&refresh).await?;
    let profile = finish_chain(ms).await?;
    let token = SESSION.lock().unwrap().as_ref().map(|s| s.mc_token.clone()).ok_or("Sign-in failed")?;
    Ok(Some((profile, token)))
}

/// Forget everything: memory and Credential Manager.
pub fn logout() {
    LOGOUT_GEN.fetch_add(1, Ordering::SeqCst);
    *SESSION.lock().unwrap() = None;
    *PENDING.lock().unwrap() = None;
    if let Ok(entry) = keyring_entry() {
        let _ = entry.delete_credential();
    }
}
