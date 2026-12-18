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

use std::path::{Component, Path, PathBuf};

pub fn root() -> PathBuf {
    dirs::home_dir().expect("no home folder").join(".moonvale")
}

pub fn versions() -> PathBuf { root().join("versions") }
pub fn libraries() -> PathBuf { root().join("libraries") }
pub fn assets() -> PathBuf { root().join("assets") }
pub fn runtime() -> PathBuf { root().join("runtime") }
pub fn game() -> PathBuf { root().join("game") }
pub fn logs() -> PathBuf { root().join("logs") }

/// Join a path that came from a download manifest onto one of our folders,
/// refusing anything that could escape it (`..`, `C:\`, `\\server`).
pub fn safe_join(base: &Path, rel: &str) -> Result<PathBuf, String> {
    let rel_path = Path::new(rel);
    if rel.is_empty() || !rel_path.components().all(|c| matches!(c, Component::Normal(_))) {
        return Err(format!("refusing unsafe path from manifest: {rel}"));
    }
    Ok(base.join(rel_path))
}

pub fn version_dir(id: &str) -> PathBuf { versions().join(id) }
pub fn natives_dir(id: &str) -> PathBuf { version_dir(id).join("natives") }
