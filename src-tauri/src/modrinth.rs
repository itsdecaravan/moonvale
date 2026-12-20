//! The Mods page: search Modrinth, show a project, install with one click.
//!
//! Where installed files go:
//! ```text
//! mods           → ~/.moonvale/user-mods/<version>/   one folder per game version, loaded with Fabric
//! resource packs → ~/.moonvale/game/resourcepacks/
//! shaders        → ~/.moonvale/game/shaderpacks/      need the Iris mod
//! ```
//! Everything Moonvale installed is listed in `~/.moonvale/installed.json`. The Installed tab
//! reads it, and an update uses it to delete the old file (two copies of one mod stop Fabric).
//!
//! Requests to Modrinth only carry the search text, the content type and the game version.
//! Every download is checked against the SHA-1 Modrinth publishes.

use crate::net::{self, Download};
use crate::paths;
use serde::de::DeserializeOwned;
use serde::{Deserialize, Serialize};
use std::collections::{HashMap, HashSet, VecDeque};
use std::path::PathBuf;
use std::sync::Mutex;
use std::time::Duration;

const API: &str = "https://api.modrinth.com/v2";

/// Installs and removals edit the same list file, so only one runs at a time.
static LOCK: tokio::sync::Mutex<()> = tokio::sync::Mutex::const_new(());

#[derive(Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Debug)]
#[serde(rename_all = "lowercase")]
pub enum Kind {
    Mod,
    Resourcepack,
    Shader,
}

impl Kind {
    fn from_project_type(s: &str) -> Option<Kind> {
        match s {
            "mod" => Some(Kind::Mod),
            "resourcepack" => Some(Kind::Resourcepack),
            "shader" => Some(Kind::Shader),
            _ => None,
        }
    }

    /// Modrinth's name for it, used in search filters and in modrinth.com links.
    fn name(self) -> &'static str {
        match self {
            Kind::Mod => "mod",
            Kind::Resourcepack => "resourcepack",
            Kind::Shader => "shader",
        }
    }

    fn extension(self) -> &'static str {
        match self {
            Kind::Mod => ".jar",
            Kind::Resourcepack | Kind::Shader => ".zip",
        }
    }

    fn dir(self, game_version: &str) -> Result<PathBuf, String> {
        match self {
            Kind::Mod => paths::safe_join(&paths::root().join("user-mods"), game_version),
            Kind::Resourcepack => Ok(paths::game().join("resourcepacks")),
            Kind::Shader => Ok(paths::game().join("shaderpacks")),
        }
    }
}

// ---------- search ----------

#[derive(Deserialize, Serialize)]
#[serde(rename_all(serialize = "camelCase"))]
pub struct Hit {
    project_id: String,
    slug: String,
    title: String,
    #[serde(default)]
    description: String,
    #[serde(default)]
    author: String,
    #[serde(default)]
    categories: Vec<String>,
    #[serde(default)]
    downloads: u64,
    #[serde(default)]
    follows: u64,
    icon_url: Option<String>,
    #[serde(default)]
    date_modified: String,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
pub struct SearchResult {
    hits: Vec<Hit>,
    total: u64,
}

pub async fn search(query: &str, kind: Kind, game_version: &str, sort: &str, offset: u32) -> Result<SearchResult, String> {
    check_version(game_version)?;
    if !["relevance", "downloads", "follows", "updated"].contains(&sort) {
        return Err("Unknown sort order".into());
    }
    let mut facets = vec![vec![format!("project_type:{}", kind.name())], vec![format!("versions:{game_version}")]];
    // Only what Moonvale can run: Fabric mods, and shaders that work with Iris.
    match kind {
        Kind::Mod => facets.push(vec!["categories:fabric".to_string()]),
        Kind::Shader => facets.push(vec!["categories:iris".to_string()]),
        Kind::Resourcepack => {}
    }
    let facets = serde_json::to_string(&facets).map_err(|e| e.to_string())?;
    let query: String = query.trim().chars().take(100).collect();
    let offset = offset.min(10_000).to_string();

    #[derive(Deserialize)]
    struct Raw {
        hits: Vec<Hit>,
        total_hits: u64,
    }
    let raw: Raw = get(
        &format!("{API}/search"),
        &[("query", &query), ("facets", &facets), ("index", sort), ("offset", &offset), ("limit", "20")],
    )
    .await?;
    Ok(SearchResult { hits: raw.hits, total: raw.total_hits })
}

// ---------- project page ----------

#[derive(Deserialize, Serialize)]
#[serde(rename_all(serialize = "camelCase"))]
pub struct Project {
    id: String,
    slug: String,
    title: String,
    #[serde(default)]
    description: String,
    project_type: String,
    #[serde(default)]
    categories: Vec<String>,
    #[serde(default)]
    downloads: u64,
    #[serde(default)]
    followers: u64,
    #[serde(default)]
    updated: String,
    icon_url: Option<String>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
pub struct ProjectPage {
    project: Project,
    /// `None`: a modpack, data pack or plugin, which Moonvale can't install
    kind: Option<Kind>,
    /// The version number that would be installed for this game version, if there is one
    compatible: Option<String>,
}

pub async fn project(id: &str, game_version: &str) -> Result<ProjectPage, String> {
    check_id(id)?;
    check_version(game_version)?;
    let project: Project = get(&format!("{API}/project/{id}"), &[]).await?;
    let kind = Kind::from_project_type(&project.project_type);
    let compatible = match kind {
        Some(kind) => pick_version(&project.id, kind, game_version).await?.map(|(v, _)| v.version_number),
        None => None,
    };
    Ok(ProjectPage { project, kind, compatible })
}

#[derive(Deserialize)]
struct Version {
    version_number: String,
    version_type: String,
    files: Vec<VersionFile>,
    #[serde(default)]
    dependencies: Vec<Dependency>,
}

#[derive(Deserialize, Clone)]
struct VersionFile {
    url: String,
    filename: String,
    primary: bool,
    size: u64,
    hashes: Hashes,
}

#[derive(Deserialize, Clone)]
struct Hashes {
    sha1: String,
}

#[derive(Deserialize)]
struct Dependency {
    project_id: Option<String>,
    dependency_type: String,
}

/// Newest build for this game version (a full release if there is one) and its file.
async fn pick_version(project_id: &str, kind: Kind, game_version: &str) -> Result<Option<(Version, VersionFile)>, String> {
    let game_versions = serde_json::to_string(&[game_version]).map_err(|e| e.to_string())?;
    let loaders = match kind {
        Kind::Mod => Some(r#"["fabric"]"#),
        Kind::Shader => Some(r#"["iris"]"#),
        Kind::Resourcepack => None,
    };
    let mut query = vec![("game_versions", game_versions.as_str())];
    if let Some(l) = loaders {
        query.push(("loaders", l));
    }
    let versions: Vec<Version> = get(&format!("{API}/project/{project_id}/version"), &query).await?;
    let usable = |v: &Version| {
        v.files
            .iter()
            .find(|f| f.primary && f.filename.ends_with(kind.extension()))
            .or_else(|| v.files.iter().find(|f| f.filename.ends_with(kind.extension())))
            .cloned()
    };
    // Modrinth lists newest first
    let pick = versions
        .iter()
        .position(|v| v.version_type == "release" && usable(v).is_some())
        .or_else(|| versions.iter().position(|v| usable(v).is_some()));
    Ok(pick.map(|i| {
        let v = versions.into_iter().nth(i).expect("index from position");
        let f = usable(&v).expect("checked above");
        (v, f)
    }))
}

// ---------- installed list ----------

#[derive(Serialize, Deserialize, Clone)]
#[serde(rename_all = "camelCase")]
pub struct Entry {
    kind: Kind,
    /// Mods only: the game version folder it's in. Packs work across versions.
    game_version: Option<String>,
    project_id: String,
    slug: String,
    title: String,
    version_number: String,
    filename: String,
    /// Installed because another mod needs it
    dependency: bool,
    /// Project ids of the installed mods that need this one
    #[serde(default)]
    needed_by: Vec<String>,
    icon_url: Option<String>,
}

impl Entry {
    fn matches(&self, kind: Kind, game_version: &str, project_id: &str) -> bool {
        self.kind == kind
            && (self.project_id == project_id || self.slug == project_id)
            && (kind != Kind::Mod || self.game_version.as_deref() == Some(game_version))
    }

    fn path(&self) -> Result<PathBuf, String> {
        let dir = self.kind.dir(self.game_version.as_deref().unwrap_or(""))?;
        paths::safe_join(&dir, &self.filename)
    }

    fn visible_for(&self, game_version: &str) -> bool {
        self.kind != Kind::Mod || self.game_version.as_deref() == Some(game_version)
    }
}

fn manifest_path() -> PathBuf {
    paths::root().join("installed.json")
}

fn load() -> Vec<Entry> {
    std::fs::read(manifest_path())
        .ok()
        .and_then(|b| serde_json::from_slice(&b).ok())
        .unwrap_or_default()
}

fn save(entries: &[Entry]) -> Result<(), String> {
    let json = serde_json::to_vec_pretty(entries).map_err(|e| e.to_string())?;
    let path = manifest_path();
    std::fs::create_dir_all(paths::root()).map_err(|e| e.to_string())?;
    let tmp = path.with_extension("json.part");
    std::fs::write(&tmp, json).map_err(|e| e.to_string())?;
    std::fs::rename(&tmp, &path).map_err(|e| e.to_string())
}

/// What Moonvale installed that this game version can use (files that were deleted by hand are left out).
pub fn installed(game_version: &str) -> Result<Vec<Entry>, String> {
    check_version(game_version)?;
    Ok(load()
        .into_iter()
        .filter(|e| e.visible_for(game_version) && e.path().is_ok_and(|p| p.is_file()))
        .collect())
}

/// For the launch: the folder of the player's own mods for this version, and the Modrinth slugs
/// in it (so FPS boost doesn't add a second copy of Sodium). `None` = no mods installed.
pub fn user_mods(game_version: &str) -> Option<(PathBuf, HashSet<String>)> {
    let mods: Vec<Entry> = installed(game_version).ok()?.into_iter().filter(|e| e.kind == Kind::Mod).collect();
    if mods.is_empty() {
        return None;
    }
    let dir = Kind::Mod.dir(game_version).ok()?;
    Some((dir, mods.into_iter().map(|e| e.slug).collect()))
}

// ---------- install / remove ----------

/// Install a project and, for mods, the mods it requires. Returns the new installed list.
/// If anything fails, the projects this call added are removed again, so a mod is never
/// left behind without the mods it needs.
pub async fn install(project_id: &str, game_version: &str) -> Result<Vec<Entry>, String> {
    check_id(project_id)?;
    check_version(game_version)?;
    let _guard = LOCK.lock().await;
    let mut entries = load();
    let mut added = Vec::new();
    if let Err(e) = install_all(&mut entries, &mut added, project_id, game_version).await {
        for (kind, id) in &added {
            if let Some(pos) = entries.iter().position(|x| x.matches(*kind, game_version, id)) {
                if let Ok(path) = entries[pos].path() {
                    let _ = std::fs::remove_file(path);
                }
                entries.remove(pos);
            }
        }
        let _ = save(&entries);
        return Err(e);
    }
    installed(game_version)
}

/// The install itself. `added` collects the projects that weren't installed before.
async fn install_all(
    entries: &mut Vec<Entry>,
    added: &mut Vec<(Kind, String)>,
    project_id: &str,
    game_version: &str,
) -> Result<(), String> {
    // (project, the project that needs it)
    let mut queue: VecDeque<(String, Option<String>)> = VecDeque::from([(project_id.to_string(), None)]);
    let mut seen = HashSet::new();
    while let Some((id, parent)) = queue.pop_front() {
        let is_dependency = parent.is_some();
        if seen.len() >= 40 {
            break;
        }
        check_id(&id)?;
        let project: Project = get(&format!("{API}/project/{id}"), &[]).await?;
        check_id(&project.id)?;
        check_id(&project.slug)?;
        if !seen.insert(project.id.clone()) {
            continue;
        }
        let Some(kind) = Kind::from_project_type(&project.project_type) else {
            if is_dependency {
                continue;
            }
            return Err("Moonvale can install mods, resource packs and shaders, but not this type yet".into());
        };
        // A dependency that's already installed stays as it is; just note who needs it.
        if let Some(parent) = &parent {
            if let Some(e) = entries.iter_mut().find(|e| e.matches(kind, game_version, &project.id)) {
                if !e.needed_by.contains(parent) {
                    e.needed_by.push(parent.clone());
                }
                save(entries)?;
                continue;
            }
        }
        let Some((version, file)) = pick_version(&project.id, kind, game_version).await? else {
            return Err(if is_dependency {
                format!("It needs {}, which has no Fabric build for {game_version}", project.title)
            } else {
                format!("{} has no build for {game_version}", project.title)
            });
        };

        let dir = kind.dir(game_version)?;
        let path = paths::safe_join(&dir, &file.filename).map_err(|_| "Modrinth sent a bad file name".to_string())?;
        net::fetch_all(
            vec![Download { url: file.url.clone(), path: path.clone(), sha1: Some(file.hashes.sha1.clone()), size: Some(file.size) }],
            &|_, _| {},
        )
        .await
        .map_err(|_| format!("Couldn't download {}", project.title))?;

        // An update: delete the old file, or Fabric would find two copies of the mod.
        let mut needed_by = Vec::new();
        if let Some(pos) = entries.iter().position(|e| e.matches(kind, game_version, &project.id)) {
            let old = entries[pos].path()?;
            if old != path && old.exists() && std::fs::remove_file(&old).is_err() {
                let _ = std::fs::remove_file(&path);
                return Err("Close Minecraft first, then try again".into());
            }
            needed_by = entries.remove(pos).needed_by;
        } else {
            added.push((kind, project.id.clone()));
        }
        if let Some(parent) = &parent {
            if !needed_by.contains(parent) {
                needed_by.push(parent.clone());
            }
        }
        entries.push(Entry {
            kind,
            game_version: (kind == Kind::Mod).then(|| game_version.to_string()),
            project_id: project.id.clone(),
            slug: project.slug.clone(),
            title: project.title.clone(),
            version_number: version.version_number.clone(),
            filename: file.filename.clone(),
            dependency: is_dependency,
            needed_by,
            icon_url: project.icon_url.clone(),
        });
        save(entries)?;

        if kind == Kind::Mod {
            for dep in &version.dependencies {
                if dep.dependency_type == "required" {
                    if let Some(p) = &dep.project_id {
                        queue.push_back((p.clone(), Some(project.id.clone())));
                    }
                }
            }
        }
    }
    Ok(())
}

pub async fn remove(kind: Kind, game_version: &str, project_id: &str) -> Result<Vec<Entry>, String> {
    check_id(project_id)?;
    check_version(game_version)?;
    let _guard = LOCK.lock().await;
    let mut entries = load();
    if let Some(pos) = entries.iter().position(|e| e.matches(kind, game_version, project_id)) {
        // Don't break a mod that still needs this one.
        let target = &entries[pos];
        if let Some(user) = entries.iter().find(|e| {
            e.visible_for(game_version) && target.needed_by.contains(&e.project_id) && e.path().is_ok_and(|p| p.is_file())
        }) {
            return Err(format!("{} needs {}. Remove {} first.", user.title, target.title, user.title));
        }
        let path = target.path()?;
        if path.exists() && std::fs::remove_file(&path).is_err() {
            return Err("Close Minecraft first, then try again".into());
        }
        entries.remove(pos);
        save(&entries)?;
    }
    installed(game_version)
}

// ---------- pictures and links ----------

/// Project icons, fetched here so the window's CSP doesn't have to allow Modrinth's CDN.
/// Only https://cdn.modrinth.com is allowed. Returns a data: URL.
pub async fn icon(url: &str) -> Result<String, String> {
    static CACHE: Mutex<Option<HashMap<String, String>>> = Mutex::new(None);
    let parsed = reqwest::Url::parse(url).map_err(|_| "bad icon address".to_string())?;
    if parsed.scheme() != "https" || parsed.host_str() != Some("cdn.modrinth.com") || parsed.port().is_some() {
        return Err("bad icon address".into());
    }
    if let Some(hit) = CACHE.lock().unwrap().as_ref().and_then(|c| c.get(url).cloned()) {
        return Ok(hit);
    }
    let bytes = net::client()
        .get(parsed)
        .timeout(Duration::from_secs(15))
        .send()
        .await
        .and_then(|r| r.error_for_status())
        .map_err(|_| "Couldn't load the icon".to_string())?
        .bytes()
        .await
        .map_err(|_| "Couldn't load the icon".to_string())?;
    // Only plain image formats (no SVG: it can carry scripts).
    let mime = if bytes.starts_with(b"\x89PNG") {
        "image/png"
    } else if bytes.starts_with(&[0xFF, 0xD8]) {
        "image/jpeg"
    } else if bytes.starts_with(b"GIF8") {
        "image/gif"
    } else if bytes.len() > 12 && &bytes[..4] == b"RIFF" && &bytes[8..12] == b"WEBP" {
        "image/webp"
    } else {
        return Err("Unsupported icon".into());
    };
    if bytes.len() > 1_000_000 {
        return Err("Icon too big".into());
    }
    use base64::Engine;
    let data = format!("data:{mime};base64,{}", base64::engine::general_purpose::STANDARD.encode(&bytes));
    let mut cache = CACHE.lock().unwrap();
    let cache = cache.get_or_insert_with(HashMap::new);
    if cache.len() > 400 {
        cache.clear();
    }
    cache.insert(url.to_string(), data.clone());
    Ok(data)
}

/// The project's page on modrinth.com. Only the kind and a checked slug come from the UI.
pub fn page_url(kind: Kind, slug: &str) -> Result<String, String> {
    check_id(slug)?;
    Ok(format!("https://modrinth.com/{}/{slug}", kind.name()))
}

// ---------- helpers ----------

async fn get<T: DeserializeOwned>(url: &str, query: &[(&str, &str)]) -> Result<T, String> {
    net::client()
        .get(url)
        .query(query)
        .timeout(Duration::from_secs(20))
        .send()
        .await
        .and_then(|r| r.error_for_status())
        .map_err(|e| {
            if e.status().is_some_and(|s| s.as_u16() == 404) {
                "Modrinth doesn't have that project".to_string()
            } else {
                "Couldn't reach Modrinth".to_string()
            }
        })?
        .json()
        .await
        .map_err(|_| "Modrinth sent something unexpected".to_string())
}

/// Modrinth project ids and slugs: letters, digits, - and _.
fn check_id(s: &str) -> Result<(), String> {
    let ok = (1..=64).contains(&s.len()) && s.chars().all(|c| c.is_ascii_alphanumeric() || c == '-' || c == '_');
    if ok { Ok(()) } else { Err("bad project id".into()) }
}

/// Game versions look like "1.21.11", "25w14a" or "1.14 Pre-Release 1".
fn check_version(s: &str) -> Result<(), String> {
    let ok = (1..=40).contains(&s.len())
        && s.chars().all(|c| c.is_ascii_alphanumeric() || ".-_ ".contains(c))
        && !s.chars().all(|c| c == '.')
        && !s.starts_with(' ')
        && !s.ends_with(' ');
    if ok { Ok(()) } else { Err("bad game version".into()) }
}
