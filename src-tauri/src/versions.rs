//! Mojang's version list and the per-version JSON that says what each version needs.

use crate::{net, paths};
use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::collections::HashMap;

const MANIFEST_URL: &str = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";

// ---------- the version list ----------

#[derive(Deserialize)]
struct Manifest {
    versions: Vec<ManifestEntry>,
}

#[derive(Deserialize, Clone)]
pub struct ManifestEntry {
    pub id: String,
    #[serde(rename = "type")]
    pub kind: String,
    pub url: String,
    pub sha1: String,
}

/// What the UI shows in the version picker.
#[derive(Serialize, Clone)]
pub struct GameVersion {
    pub id: String,
    pub kind: String, // "release" or "snapshot"
}

/// Oldest version Moonvale supports. Older ones use an asset layout we don't handle.
const OLDEST_SUPPORTED: &str = "1.8";

pub async fn manifest_entries() -> Result<Vec<ManifestEntry>, String> {
    let m: Manifest = net::get_json(MANIFEST_URL).await?;
    // The list is newest-first; stop once we pass the oldest supported release.
    let mut out = Vec::new();
    for v in m.versions {
        let stop = v.id == OLDEST_SUPPORTED;
        if v.kind == "release" || v.kind == "snapshot" {
            out.push(v);
        }
        if stop {
            break;
        }
    }
    Ok(out)
}

pub async fn list(include_snapshots: bool) -> Result<Vec<GameVersion>, String> {
    Ok(manifest_entries()
        .await?
        .into_iter()
        .filter(|v| include_snapshots || v.kind == "release")
        .map(|v| GameVersion { id: v.id, kind: v.kind })
        .collect())
}

// ---------- one version's details ----------

#[derive(Deserialize, Clone)]
pub struct Artifact {
    pub path: Option<String>,
    pub url: String,
    pub sha1: String,
    pub size: u64,
}

#[derive(Deserialize, Clone)]
pub struct AssetIndexRef {
    pub id: String,
    pub url: String,
    pub sha1: String,
    pub size: u64,
}

#[derive(Deserialize, Clone)]
pub struct OsRule {
    pub name: Option<String>,
    pub arch: Option<String>,
}

#[derive(Deserialize, Clone)]
pub struct Rule {
    pub action: String,
    pub os: Option<OsRule>,
    pub features: Option<HashMap<String, bool>>,
}

#[derive(Deserialize, Clone)]
pub struct LibDownloads {
    pub artifact: Option<Artifact>,
    pub classifiers: Option<HashMap<String, Artifact>>,
}

#[derive(Deserialize, Clone)]
pub struct Library {
    pub name: String,
    pub downloads: Option<LibDownloads>,
    pub rules: Option<Vec<Rule>>,
    /// Old versions (before 1.19) ship native DLLs inside "classifier" jars we must unzip.
    pub natives: Option<HashMap<String, String>>,
}

#[derive(Deserialize, Clone)]
pub struct ClientDownloads {
    pub client: Artifact,
}

#[derive(Deserialize, Clone)]
pub struct JavaVersion {
    pub component: String,
    #[serde(rename = "majorVersion")]
    pub major_version: u32,
}

#[derive(Deserialize, Clone)]
pub struct Arguments {
    #[serde(default)]
    pub game: Vec<Value>,
    #[serde(default)]
    pub jvm: Vec<Value>,
}

#[derive(Deserialize, Clone)]
pub struct VersionJson {
    pub id: String,
    #[serde(rename = "type")]
    pub kind: String,
    #[serde(rename = "mainClass")]
    pub main_class: String,
    #[serde(rename = "assetIndex")]
    pub asset_index: AssetIndexRef,
    pub downloads: ClientDownloads,
    pub libraries: Vec<Library>,
    /// New style (1.13+): lists with rules.
    pub arguments: Option<Arguments>,
    /// Old style (before 1.13): one space-separated string.
    #[serde(rename = "minecraftArguments")]
    pub minecraft_arguments: Option<String>,
    #[serde(rename = "javaVersion")]
    pub java_version: Option<JavaVersion>,
}

/// Download (or read from disk) the JSON for one version.
pub async fn load(id: &str) -> Result<VersionJson, String> {
    let entries = match manifest_entries().await {
        Ok(entries) => entries,
        // Offline: fall back to the copy saved when this version was installed.
        Err(e) => return read_cached(id).await.map_err(|_| e),
    };
    let entry = entries
        .into_iter()
        .find(|v| v.id == id)
        .ok_or_else(|| format!("unknown version {id}"))?;

    let path = cached_path(id);
    net::fetch_all(
        vec![net::Download { url: entry.url, path: path.clone(), sha1: Some(entry.sha1), size: None }],
        &|_, _| {},
    )
    .await?;

    read_cached(id).await
}

fn cached_path(id: &str) -> std::path::PathBuf {
    paths::version_dir(id).join(format!("{id}.json"))
}

/// Only ids that look like real version names may become folder names.
fn valid_id(id: &str) -> bool {
    !id.is_empty() && id != "." && id != ".." && id.chars().all(|c| c.is_ascii_alphanumeric() || "._- ".contains(c))
}

async fn read_cached(id: &str) -> Result<VersionJson, String> {
    if !valid_id(id) {
        return Err(format!("invalid version id {id}"));
    }
    let text = tokio::fs::read_to_string(cached_path(id))
        .await
        .map_err(|_| format!("{id} isn't installed and Moonvale is offline"))?;
    serde_json::from_str(&text).map_err(|e| format!("can't read {id}.json: {e}"))
}

// ---------- rules ----------

/// Does a list of rules allow this thing on this PC? (We're always 64-bit Windows, no special features.)
pub fn rules_allow(rules: &Option<Vec<Rule>>) -> bool {
    let Some(rules) = rules else { return true };
    let mut allowed = false;
    for rule in rules {
        let os_ok = rule.os.as_ref().is_none_or(|os| {
            os.name.as_deref().is_none_or(|n| n == "windows")
                && os.arch.as_deref().is_none_or(|a| a == "x86_64" || a == "amd64")
        });
        // Features are things like "is_demo_user" or "has_custom_resolution": we enable none.
        let features_ok = rule
            .features
            .as_ref()
            .is_none_or(|f| f.values().all(|wanted| !wanted));
        if os_ok && features_ok {
            allowed = rule.action == "allow";
        }
    }
    allowed
}
