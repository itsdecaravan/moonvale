//! Where Moonvale keeps its files: `C:\Users\<you>\.moonvale\`
//!
//! ```text
//! .moonvale/
//!   versions/<id>/<id>.json, <id>.jar, natives/
//!   libraries/        shared Java libraries
//!   assets/           sounds, textures, language files
//!   runtime/<name>/   Java downloaded from Mojang (players don't need Java installed)
//!   game/             the game folder (saves, options, resource packs)
//!   logs/             launch logs, handy for debugging
//! ```

use std::path::PathBuf;

pub fn root() -> PathBuf {
    dirs::home_dir().expect("no home folder").join(".moonvale")
}

pub fn versions() -> PathBuf { root().join("versions") }
pub fn libraries() -> PathBuf { root().join("libraries") }
pub fn assets() -> PathBuf { root().join("assets") }
pub fn runtime() -> PathBuf { root().join("runtime") }
pub fn game() -> PathBuf { root().join("game") }
pub fn logs() -> PathBuf { root().join("logs") }

pub fn version_dir(id: &str) -> PathBuf { versions().join(id) }
pub fn natives_dir(id: &str) -> PathBuf { version_dir(id).join("natives") }
