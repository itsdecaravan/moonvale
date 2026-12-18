// Moonvale backend. Everything heavy lives here in Rust:
// downloading game files, launching Minecraft, Microsoft login, mods.
//
// Each `#[tauri::command]` function can be called from React via `invoke("name", args)`.
// The typed wrappers for them are in `src/lib/launcher.ts`.

use serde::{Deserialize, Serialize};

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct GameVersion {
    id: String,
    kind: String, // "release" or "snapshot"
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct LaunchOptions {
    version: String,
    ram_mb: u32,
}

/// List the Minecraft versions the player can pick.
///
/// TODO: download Mojang's version manifest instead of this fixed list:
/// https://piston-meta.mojang.com/mc/game/version_manifest_v2.json
#[tauri::command]
fn get_versions() -> Vec<GameVersion> {
    ["1.21.11", "1.21.4", "1.20.1", "1.8.9"]
        .iter()
        .map(|id| GameVersion { id: id.to_string(), kind: "release".into() })
        .collect()
}

/// Start Minecraft.
///
/// TODO, in order:
/// 1. Read the version JSON from the manifest
/// 2. Download the client jar, libraries and assets into the Moonvale data folder
/// 3. Download the right Java runtime for that version
/// 4. Build the java command line (classpath, -Xmx, game args) and spawn it
#[tauri::command]
fn launch_game(options: LaunchOptions) -> Result<String, String> {
    if options.ram_mb < 1024 {
        return Err("Give Minecraft at least 1 GB of RAM".into());
    }
    Ok(format!(
        "Launching isn't built yet — would start {} with {} MB RAM",
        options.version, options.ram_mb
    ))
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_opener::init())
        .invoke_handler(tauri::generate_handler![get_versions, launch_game])
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}
