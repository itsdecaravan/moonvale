// Moonvale backend. Everything heavy lives here in Rust:
// downloading game files, launching Minecraft, Microsoft login, mods.
//
// Each `#[tauri::command]` function can be called from React via `invoke("name", args)`.
// The typed wrappers for them are in `src/lib/launcher.ts`.

pub mod auth;
pub mod fabric;
pub mod install;
pub mod launch;
pub mod modrinth;
pub mod moonvale;
pub mod net;
pub mod paths;
pub mod versions;

use serde::Deserialize;
use std::sync::atomic::{AtomicBool, Ordering};
use tauri::Emitter;

/// Stops someone double-clicking Play and starting two installs at once.
static BUSY: AtomicBool = AtomicBool::new(false);

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct LaunchOptions {
    version: String,
    ram_mb: u32,
    username: String,
    /// Fabric + Sodium, Lithium, FerriteCore
    #[serde(default)]
    fps_boost: bool,
}

/// Real Minecraft versions from Mojang (1.8 and newer).
#[tauri::command]
async fn get_versions(include_snapshots: bool) -> Result<Vec<versions::GameVersion>, String> {
    versions::list(include_snapshots).await
}

/// Download whatever is missing, then start Minecraft.
/// Sends "install-progress" events to the UI while it works.
#[tauri::command]
async fn launch_game(app: tauri::AppHandle, options: LaunchOptions) -> Result<String, String> {
    if options.ram_mb < 1024 {
        return Err("Give Minecraft at least 1 GB of RAM".into());
    }
    if BUSY.swap(true, Ordering::SeqCst) {
        return Err("Already launching".into());
    }

    let result = async {
        // Thousands of files finish during an install; only tell the UI when the
        // stage or the whole-number percentage changes, so it doesn't redraw 5000 times.
        let last = std::sync::Mutex::new((String::new(), usize::MAX));
        let emit = |p: install::Progress| {
            let pct = if p.total == 0 { 0 } else { p.done * 100 / p.total };
            let mut last = last.lock().unwrap();
            if last.0 != p.stage || last.1 != pct || p.done == p.total {
                *last = (p.stage.clone(), pct);
                let _ = app.emit("install-progress", p);
            }
        };
        let account = pick_account(&options.username).await?;
        let installed = install::install(&options.version, options.fps_boost, true, &emit).await?;
        let child = launch::launch(&installed, &account, options.ram_mb)?;
        moonvale::track_game(child); // counts playtime for coins while the game is open
        let own = match installed.user_mods {
            0 => String::new(),
            1 => " · 1 of your mods".to_string(),
            n => format!(" · {n} of your mods"),
        };
        let cosmetics = if installed.cosmetics { format!(" · cosmetics on{own}") } else { own };
        Ok(match (&installed.mods, options.fps_boost) {
            (Some(mods), _) if !mods.is_empty() => {
                format!("Minecraft {} is starting with FPS boost ({}){cosmetics}", options.version, mods.join(", "))
            }
            (Some(_), true) => format!("Minecraft {} is starting on Fabric (no performance mods for it yet){cosmetics}", options.version),
            (Some(_), false) => format!("Minecraft {} is starting{cosmetics}", options.version),
            (None, true) => format!("Minecraft {} is starting (FPS boost needs 1.14 or newer)", options.version),
            (None, false) => format!("Minecraft {} is starting", options.version),
        })
    }
    .await;

    BUSY.store(false, Ordering::SeqCst);
    result
}

/// Signed in with Microsoft → that account.
/// Not signed in → offline account, but ONLY in development builds (`npm run tauri dev`).
/// Release builds refuse: Moonvale doesn't support playing without owning the game.
async fn pick_account(offline_name: &str) -> Result<launch::Account, String> {
    if let Some((profile, token)) = auth::launch_credentials().await? {
        return Ok(launch::Account::microsoft(profile, token));
    }
    if !cfg!(debug_assertions) {
        return Err("Sign in with Microsoft to play".into());
    }
    let name = offline_name.trim();
    if !(3..=16).contains(&name.len()) || !name.chars().all(|c| c.is_ascii_alphanumeric() || c == '_') {
        return Err("Username must be 3–16 letters, numbers or _".into());
    }
    Ok(launch::Account::offline(name))
}

/// Step 1 of sign-in: get the code the player types at microsoft.com/link.
#[tauri::command]
async fn login_start() -> Result<auth::LoginCode, String> {
    auth::start_login().await
}

/// Step 2: wait for the player to finish on Microsoft's site. Returns name + UUID only.
#[tauri::command]
async fn login_finish() -> Result<auth::Profile, String> {
    auth::finish_login().await
}

#[tauri::command]
fn login_cancel() {
    auth::cancel_login();
}

/// Opens microsoft.com/link in the player's browser. The address is fixed in Rust,
/// so the UI can't use this to open anything else.
#[tauri::command]
fn open_login_page() -> Result<(), String> {
    std::process::Command::new("explorer")
        .arg(auth::LOGIN_PAGE)
        .spawn()
        .map(|_| ())
        .map_err(|_| "Couldn't open your browser".to_string())
}

/// Who is signed in (restores the saved sign-in on startup). `None` = nobody.
#[tauri::command]
async fn get_account() -> Result<Option<auth::Profile>, String> {
    auth::current_profile().await
}

#[tauri::command]
fn logout() {
    auth::logout();
}

/// True in `npm run tauri dev`, where offline play is allowed for testing.
#[tauri::command]
fn offline_allowed() -> bool {
    cfg!(debug_assertions)
}

// ---------- Moonvale account & cosmetics ----------

/// Is cosmetics set up, who is signed in, coins and owned cosmetics.
#[tauri::command]
async fn moonvale_status() -> moonvale::Status {
    moonvale::status().await
}

#[tauri::command]
async fn moonvale_login(username: String, password: String) -> Result<moonvale::Status, String> {
    moonvale::login(username.trim(), &password).await
}

#[tauri::command]
async fn moonvale_logout() {
    moonvale::logout().await;
}

/// `id: null` takes that kind of cosmetic off.
#[tauri::command]
async fn moonvale_equip(kind: String, id: Option<i64>) -> Result<serde_json::Value, String> {
    moonvale::equip(&kind, id).await
}

#[tauri::command]
async fn moonvale_preview(path: String) -> Result<String, String> {
    moonvale::preview(&path).await
}

/// Links the signed-in Microsoft account's Minecraft profile. Returns the Minecraft name.
#[tauri::command]
async fn moonvale_link() -> Result<String, String> {
    moonvale::link_minecraft().await
}

/// Opens the Moonvale shop in the browser (address from the launcher's own config, never from the UI).
#[tauri::command]
fn open_shop() -> Result<(), String> {
    let url = format!("{}/shop", moonvale::server().ok_or("Cosmetics aren't set up in this launcher")?);
    std::process::Command::new("explorer").arg(url).spawn().map(|_| ()).map_err(|_| "Couldn't open your browser".to_string())
}

// ---------- Mods page (Modrinth) ----------

#[tauri::command]
async fn modrinth_search(
    query: String,
    kind: modrinth::Kind,
    game_version: String,
    sort: String,
    offset: u32,
) -> Result<modrinth::SearchResult, String> {
    modrinth::search(&query, kind, &game_version, &sort, offset).await
}

#[tauri::command]
async fn modrinth_project(id: String, game_version: String) -> Result<modrinth::ProjectPage, String> {
    modrinth::project(&id, &game_version).await
}

/// Installs the project (and the mods it needs). Returns everything installed for this version.
#[tauri::command]
async fn modrinth_install(project_id: String, game_version: String) -> Result<Vec<modrinth::Entry>, String> {
    modrinth::install(&project_id, &game_version).await
}

#[tauri::command]
async fn modrinth_remove(kind: modrinth::Kind, game_version: String, project_id: String) -> Result<Vec<modrinth::Entry>, String> {
    modrinth::remove(kind, &game_version, &project_id).await
}

#[tauri::command]
fn modrinth_installed(game_version: String) -> Result<Vec<modrinth::Entry>, String> {
    modrinth::installed(&game_version)
}

#[tauri::command]
async fn modrinth_icon(url: String) -> Result<String, String> {
    modrinth::icon(&url).await
}

/// Opens the project on modrinth.com. The address is built in Rust from a checked slug.
#[tauri::command]
fn open_modrinth(kind: modrinth::Kind, slug: String) -> Result<(), String> {
    let url = modrinth::page_url(kind, &slug)?;
    std::process::Command::new("explorer").arg(url).spawn().map(|_| ()).map_err(|_| "Couldn't open your browser".to_string())
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .setup(|app| {
            moonvale::start_heartbeat(app.handle().clone());
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            get_versions,
            launch_game,
            login_start,
            login_finish,
            login_cancel,
            open_login_page,
            get_account,
            logout,
            offline_allowed,
            moonvale_status,
            moonvale_login,
            moonvale_logout,
            moonvale_equip,
            moonvale_preview,
            moonvale_link,
            open_shop,
            modrinth_search,
            modrinth_project,
            modrinth_install,
            modrinth_remove,
            modrinth_installed,
            modrinth_icon,
            open_modrinth
        ])
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}
