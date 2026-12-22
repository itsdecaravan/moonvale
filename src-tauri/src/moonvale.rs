//! Moonvale account: cosmetics, playtime coins and linking a Minecraft account.
//!
//! The Moonvale server's address is NOT in this (open-source) code. It comes from
//! `~/.moonvale/moonvale-server.txt`, or from `MOONVALE_SERVER` when the launcher is built.
//! Without one, cosmetics are simply switched off.
//!
//! The Moonvale sign-in token is kept in Windows Credential Manager, like the Microsoft one,
//! and is never logged or shown to the UI.

use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use std::sync::atomic::{AtomicUsize, Ordering};
use std::time::Duration;
use tauri::Emitter;

use crate::{auth, paths};

const KEYRING_SERVICE: &str = "gg.moonvale.launcher";
const KEYRING_USER: &str = "moonvale-account-token";
const HEARTBEAT: Duration = Duration::from_secs(60);

/// Minecraft versions the cosmetics mod is built for.
pub const COSMETICS_VERSIONS: &[&str] = &["1.21.11"];
/// The in-game cosmetics mod (built from `/mod`, see mod/README.md).
const COSMETICS_JAR: &[u8] = include_bytes!("../resources/moonvale-cosmetics.jar");

/// How many Minecraft windows Moonvale started that are still open.
static GAMES_RUNNING: AtomicUsize = AtomicUsize::new(0);

/// The Moonvale server address, e.g. `https://moonvale.example.com`. `None` = cosmetics off.
pub fn server() -> Option<String> {
    let from_file = std::fs::read_to_string(paths::root().join("moonvale-server.txt")).ok();
    let raw = from_file.as_deref().or(option_env!("MOONVALE_SERVER"))?.trim().trim_end_matches('/');
    let ok_local = ["http://127.0.0.1:", "http://localhost:"].iter().any(|p| raw.starts_with(p));
    let ok = (raw.starts_with("https://") || ok_local)
        && raw.len() < 200
        && raw.chars().all(|c| c.is_ascii_alphanumeric() || ":/.-_".contains(c));
    ok.then(|| raw.to_string())
}

fn need_server() -> Result<String, String> {
    server().ok_or_else(|| "Cosmetics aren't set up in this launcher (no Moonvale server address).".into())
}

fn keyring_entry() -> Result<keyring::Entry, String> {
    keyring::Entry::new(KEYRING_SERVICE, KEYRING_USER).map_err(|_| "Windows Credential Manager is unavailable".into())
}

fn token() -> Option<String> {
    keyring_entry().ok()?.get_password().ok()
}

/// Call the Moonvale API. Errors come back as the server's own plain-English message.
async fn api(method: reqwest::Method, path: &str, body: Option<Value>, with_token: bool) -> Result<Value, String> {
    let url = format!("{}{path}", need_server()?);
    let mut req = crate::net::client().request(method, url).timeout(Duration::from_secs(15));
    if with_token {
        let t = token().ok_or("Sign in to your Moonvale account first.")?;
        req = req.bearer_auth(t);
    }
    if let Some(b) = body {
        req = req.json(&b);
    }
    let resp = req.send().await.map_err(|_| "Couldn't reach the Moonvale server.".to_string())?;
    let status = resp.status();
    let value: Value = resp.json().await.unwrap_or(Value::Null);
    if status.is_success() {
        return Ok(value);
    }
    if status == reqwest::StatusCode::UNAUTHORIZED && with_token {
        forget_token(); // expired or revoked: sign in again
    }
    Err(value.get("error").and_then(Value::as_str).unwrap_or("The Moonvale server said no.").chars().take(200).collect())
}

fn forget_token() {
    if let Ok(e) = keyring_entry() {
        let _ = e.delete_credential();
    }
}

#[derive(Serialize)]
pub struct Status {
    /// false = this launcher has no Moonvale server address, so hide cosmetics
    pub available: bool,
    /// the account, coins, owned cosmetics etc. (`None` = not signed in)
    pub me: Option<Value>,
}

pub async fn status() -> Status {
    if server().is_none() {
        return Status { available: false, me: None };
    }
    if token().is_none() {
        return Status { available: true, me: None };
    }
    Status { available: true, me: api(reqwest::Method::GET, "/api/me", None, true).await.ok() }
}

pub async fn login(username: &str, password: &str) -> Result<Status, String> {
    let v = api(reqwest::Method::POST, "/api/login", Some(json!({"username": username, "password": password})), false).await?;
    let t = v.get("token").and_then(Value::as_str).ok_or("The Moonvale server sent a bad reply.")?;
    keyring_entry()?.set_password(t).map_err(|_| "Couldn't save the sign-in to Windows Credential Manager".to_string())?;
    Ok(status().await)
}

pub async fn logout() {
    if token().is_some() {
        let _ = api(reqwest::Method::POST, "/api/logout", None, true).await;
    }
    forget_token();
}

pub async fn equip(kind: &str, id: Option<i64>) -> Result<Value, String> {
    if !["cape", "hat", "wings"].contains(&kind) {
        return Err("Unknown cosmetic type".into());
    }
    api(reqwest::Method::POST, "/api/equip", Some(json!({"kind": kind, "id": id})), true).await
}

/// Shop picture as a `data:` URL (the launcher's security policy only allows its own and data: images).
pub async fn preview(path: &str) -> Result<String, String> {
    let ok = path.starts_with("/media/cosmetics/")
        && path.ends_with("-preview.png")
        && path.chars().all(|c| c.is_ascii_alphanumeric() || "/-_.".contains(c))
        && !path.contains("..");
    if !ok {
        return Err("bad preview path".into());
    }
    let bytes = crate::net::client()
        .get(format!("{}{path}", need_server()?))
        .timeout(Duration::from_secs(15))
        .send()
        .await
        .and_then(|r| r.error_for_status())
        .map_err(|_| "Couldn't load the picture".to_string())?
        .bytes()
        .await
        .map_err(|_| "Couldn't load the picture".to_string())?;
    if bytes.len() > 2_000_000 || !bytes.starts_with(b"\x89PNG") {
        return Err("Couldn't load the picture".into());
    }
    use base64::Engine;
    Ok(format!("data:image/png;base64,{}", base64::engine::general_purpose::STANDARD.encode(&bytes)))
}

#[derive(Deserialize)]
struct Linked {
    name: String,
}

/// Prove to the Moonvale server that this player owns their Minecraft account.
/// The launcher tells Mojang "I'm joining server <random id>" with the Microsoft sign-in;
/// the Moonvale server then asks Mojang to confirm it. No password or token ever goes to Moonvale.
pub async fn link_minecraft() -> Result<String, String> {
    let (profile, mc_token) = auth::launch_credentials()
        .await?
        .ok_or("Sign in with Microsoft first, then link your Minecraft account.")?;
    let start = api(reqwest::Method::POST, "/api/link/start", None, true).await?;
    let server_id = start.get("server_id").and_then(Value::as_str).ok_or("The Moonvale server sent a bad reply.")?;
    let joined = crate::net::client()
        .post("https://sessionserver.mojang.com/session/minecraft/join")
        .timeout(Duration::from_secs(15))
        .json(&json!({
            "accessToken": mc_token,
            "selectedProfile": profile.uuid.replace('-', ""),
            "serverId": server_id,
        }))
        .send()
        .await
        .map_err(|_| "Couldn't reach Mojang.".to_string())?;
    if !joined.status().is_success() {
        return Err("Mojang didn't accept the sign-in. Sign out of Microsoft and in again, then retry.".into());
    }
    let v = api(reqwest::Method::POST, "/api/link/finish", Some(json!({"name": profile.name})), true).await?;
    let linked: Linked = serde_json::from_value(v).map_err(|_| "The Moonvale server sent a bad reply.".to_string())?;
    Ok(linked.name)
}

// ---------- in-game mod ----------

/// If the Moonvale mod (in-game menu + cosmetics) supports this version, write it and return its path,
/// plus the JVM argument that turns cosmetics on (`None` when this launcher has no server).
pub fn cosmetics_mod(mc_version: &str) -> Result<Option<(std::path::PathBuf, Option<String>)>, String> {
    if !COSMETICS_VERSIONS.contains(&mc_version) || COSMETICS_JAR.is_empty() {
        return Ok(None);
    }
    let dir = paths::safe_join(&paths::root().join("moonvale-mod"), mc_version)?;
    std::fs::create_dir_all(&dir).map_err(|e| e.to_string())?;
    let jar = dir.join("moonvale-cosmetics.jar");
    if std::fs::read(&jar).ok().as_deref() != Some(COSMETICS_JAR) {
        std::fs::write(&jar, COSMETICS_JAR).map_err(|e| format!("couldn't write the cosmetics mod: {e}"))?;
    }
    // Without a server the mod still loads (for the in-game menu); cosmetics just stay off.
    Ok(Some((jar, server().map(|srv| format!("-Dmoonvale.server={srv}")))))
}

// ---------- playtime coins ----------

/// Call when Minecraft starts. Counts the game as running until the process exits.
pub fn track_game(mut child: std::process::Child) {
    GAMES_RUNNING.fetch_add(1, Ordering::SeqCst);
    std::thread::spawn(move || {
        let _ = child.wait();
        GAMES_RUNNING.fetch_sub(1, Ordering::SeqCst);
    });
}

/// Runs for the life of the launcher: while a game is open, tell the server once a minute.
/// The server decides how many coins that's worth (and caps it per day).
pub fn start_heartbeat(app: tauri::AppHandle) {
    tauri::async_runtime::spawn(async move {
        let mut was_running = false;
        loop {
            let running = GAMES_RUNNING.load(Ordering::SeqCst) > 0;
            if running && server().is_some() && token().is_some() {
                if let Ok(v) = api(reqwest::Method::POST, "/api/playtime", None, true).await {
                    let _ = app.emit("moonvale-coins", v);
                }
            }
            if was_running && !running {
                let _ = app.emit("moonvale-refresh", ());
            }
            was_running = running;
            tokio::time::sleep(if running { HEARTBEAT } else { Duration::from_secs(5) }).await;
        }
    });
}
