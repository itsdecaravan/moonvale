// Moonvale backend. Everything heavy lives here in Rust:
// downloading game files, launching Minecraft, Microsoft login, mods.
//
// Each `#[tauri::command]` function can be called from React via `invoke("name", args)`.
// The typed wrappers for them are in `src/lib/launcher.ts`.

pub mod install;
pub mod launch;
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
    let name = options.username.trim();
    if !(3..=16).contains(&name.len()) || !name.chars().all(|c| c.is_ascii_alphanumeric() || c == '_') {
        return Err("Username must be 3–16 letters, numbers or _".into());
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
        let installed = install::install(&options.version, &emit).await?;
        let account = launch::Account::offline(name);
        launch::launch(&installed, &account, options.ram_mb)?;
        Ok(format!("Minecraft {} is starting", options.version))
    }
    .await;

    BUSY.store(false, Ordering::SeqCst);
    result
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .invoke_handler(tauri::generate_handler![get_versions, launch_game])
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}
