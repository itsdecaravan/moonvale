//! Installing a version: everything Minecraft needs before it can start.
//! Order: version JSON → client jar + libraries → natives → assets → Java runtime.
//! Files already on disk are skipped, so a second launch is near-instant.

use crate::net::{self, Download};
use crate::paths;
use crate::versions::{self, Library, VersionJson};
use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::collections::{HashMap, HashSet};
use std::path::{Path, PathBuf};

const JAVA_RUNTIMES_URL: &str =
    "https://launchermeta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json";

/// Sent to the UI so it can draw a progress bar.
#[derive(Serialize, Clone, Debug)]
pub struct Progress {
    pub stage: String,
    pub done: usize,
    pub total: usize,
}

pub type OnProgress<'a> = &'a (dyn Fn(Progress) + Send + Sync);

pub struct Installed {
    pub version: VersionJson,
    pub java: PathBuf,
    /// FPS boost: names of the performance mods that will load. `None` = plain vanilla.
    pub mods: Option<Vec<String>>,
    /// true = the Moonvale cosmetics mod is loaded
    pub cosmetics: bool,
    /// how many of the player's own mods (from the Mods page) load
    pub user_mods: usize,
}

pub async fn install(id: &str, fps_boost: bool, with_cosmetics: bool, on_progress: OnProgress<'_>) -> Result<Installed, String> {
    let report = |stage: &str| {
        let stage = stage.to_string();
        move |done: usize, total: usize| on_progress(Progress { stage: stage.clone(), done, total })
    };

    on_progress(Progress { stage: "Reading version info".into(), done: 0, total: 0 });
    let mut version = versions::load(id).await?;

    // 0. FPS boost and/or cosmetics: switch to Fabric (falls back to vanilla if Fabric can't run this version)
    // A problem with the cosmetics mod (e.g. its file is locked by a game that's still open)
    // must never stop the game from starting: just play without cosmetics then.
    let cosmetics = if with_cosmetics { crate::moonvale::cosmetics_mod(&version.id).unwrap_or(None) } else { None };
    let mod_loaded = cosmetics.is_some();
    // cosmetics need a server; the in-game menu doesn't
    let has_cosmetics = cosmetics.as_ref().is_some_and(|(_, server_arg)| server_arg.is_some());
    let user_mods = crate::modrinth::user_mods(&version.id);
    let user_mod_count = user_mods.as_ref().map_or(0, |(_, slugs)| slugs.len());
    let mods = if fps_boost || mod_loaded || user_mods.is_some() {
        // Only our own mod wants Fabric here? Then a Fabric problem (its site is down, or the first
        // start is offline) must not stop the game: go back to plain Minecraft.
        let optional = !fps_boost && user_mods.is_none();
        let plain = version.clone();
        match crate::fabric::apply(&mut version, fps_boost, cosmetics, user_mods, &report("Downloading performance mods")).await {
            Ok(mods) => mods,
            Err(_) if optional => {
                version = plain;
                None
            }
            Err(e) => return Err(e),
        }
    } else {
        None
    };
    let has_cosmetics = has_cosmetics && mods.is_some();
    let user_mods = if mods.is_some() { user_mod_count } else { 0 };

    // 1. client jar + libraries
    let mut files = vec![Download {
        url: version.downloads.client.url.clone(),
        path: client_jar(&version.id),
        sha1: Some(version.downloads.client.sha1.clone()),
        size: Some(version.downloads.client.size),
    }];
    for lib in version.libraries.iter().filter(|l| versions::rules_allow(&l.rules)) {
        if let Some(a) = lib.downloads.as_ref().and_then(|d| d.artifact.as_ref()) {
            files.push(lib_download(a)?);
        }
        if let Some(a) = native_artifact(lib) {
            files.push(lib_download(&a)?);
        }
    }
    net::fetch_all(files, &report("Downloading game files")).await?;

    // 2. old-style natives: unzip DLLs from classifier jars
    extract_natives(&version).await?;

    // 3. assets
    install_assets(&version, &report("Downloading assets")).await?;

    // 4. Java
    let component = version
        .java_version
        .as_ref()
        .map(|j| j.component.clone())
        .unwrap_or_else(|| "jre-legacy".into());
    let java = install_java(&component, &report("Downloading Java")).await?;

    on_progress(Progress { stage: "Ready".into(), done: 1, total: 1 });
    Ok(Installed { version, java, mods, cosmetics: has_cosmetics, user_mods })
}

pub fn client_jar(id: &str) -> PathBuf {
    paths::version_dir(id).join(format!("{id}.jar"))
}

fn lib_download(a: &versions::Artifact) -> Result<Download, String> {
    Ok(Download {
        url: a.url.clone(),
        path: paths::safe_join(&paths::libraries(), a.path.as_deref().unwrap_or_default())?,
        sha1: Some(a.sha1.clone()),
        size: (a.size > 0).then_some(a.size), // 0 = size not published
    })
}

/// For pre-1.19 versions: the jar that holds this library's Windows DLLs.
pub fn native_artifact(lib: &Library) -> Option<versions::Artifact> {
    let key = lib.natives.as_ref()?.get("windows")?.replace("${arch}", "64");
    lib.downloads.as_ref()?.classifiers.as_ref()?.get(&key).cloned()
}

/// Every jar that goes on the Java classpath, in order, ending with the game itself.
pub fn classpath(version: &VersionJson) -> Vec<PathBuf> {
    let mut seen = HashSet::new();
    let mut cp: Vec<PathBuf> = version
        .libraries
        .iter()
        .filter(|l| versions::rules_allow(&l.rules))
        .filter_map(|l| l.downloads.as_ref()?.artifact.as_ref()?.path.clone())
        .filter_map(|p| paths::safe_join(&paths::libraries(), &p).ok())
        .filter(|p| seen.insert(p.clone())) // drop duplicates anywhere in the list, keep order
        .collect();
    cp.push(client_jar(&version.id));
    cp
}

async fn extract_natives(version: &VersionJson) -> Result<(), String> {
    let jars: Vec<PathBuf> = version
        .libraries
        .iter()
        .filter(|l| versions::rules_allow(&l.rules))
        .filter_map(native_artifact)
        .map(|a| paths::safe_join(&paths::libraries(), a.path.as_deref().unwrap_or_default()))
        .collect::<Result<_, _>>()?;
    if jars.is_empty() {
        return Ok(());
    }
    let out = paths::natives_dir(&version.id);
    // unzipping is blocking work, so keep it off the async threads
    tokio::task::spawn_blocking(move || {
        std::fs::create_dir_all(&out).map_err(|e| e.to_string())?;
        for jar in jars {
            unzip_natives(&jar, &out)?;
        }
        Ok(())
    })
    .await
    .map_err(|e| e.to_string())?
}

fn unzip_natives(jar: &Path, out: &Path) -> Result<(), String> {
    let file = std::fs::File::open(jar).map_err(|e| e.to_string())?;
    let mut zip = zip::ZipArchive::new(file).map_err(|e| e.to_string())?;
    for i in 0..zip.len() {
        let mut entry = zip.by_index(i).map_err(|e| e.to_string())?;
        let Some(name) = entry.enclosed_name() else { continue };
        if entry.is_dir() || name.starts_with("META-INF") {
            continue;
        }
        let dest = out.join(name.file_name().unwrap_or_default());
        if dest.exists() {
            continue;
        }
        let mut f = std::fs::File::create(&dest).map_err(|e| e.to_string())?;
        std::io::copy(&mut entry, &mut f).map_err(|e| e.to_string())?;
    }
    Ok(())
}

#[derive(Deserialize)]
struct AssetIndex {
    objects: HashMap<String, AssetObject>,
}

#[derive(Deserialize)]
struct AssetObject {
    hash: String,
    size: u64,
}

async fn install_assets(version: &VersionJson, progress: &(dyn Fn(usize, usize) + Send + Sync)) -> Result<(), String> {
    let idx = &version.asset_index;
    let index_path = paths::safe_join(&paths::assets().join("indexes"), &format!("{}.json", idx.id))?;
    net::fetch_all(
        vec![Download { url: idx.url.clone(), path: index_path.clone(), sha1: Some(idx.sha1.clone()), size: Some(idx.size) }],
        &|_, _| {},
    )
    .await?;

    let text = tokio::fs::read_to_string(&index_path).await.map_err(|e| e.to_string())?;
    let index: AssetIndex = serde_json::from_str(&text).map_err(|e| e.to_string())?;

    let files = index
        .objects
        .into_values()
        .map(|o| {
            // asset names are SHA-1 hashes: 40 hex characters, nothing else
            if o.hash.len() != 40 || !o.hash.chars().all(|c| c.is_ascii_hexdigit()) {
                return Err(format!("bad asset hash in index: {}", o.hash));
            }
            let prefix = &o.hash[..2];
            Ok(Download {
                url: format!("https://resources.download.minecraft.net/{prefix}/{}", o.hash),
                path: paths::assets().join("objects").join(prefix).join(&o.hash),
                sha1: Some(o.hash.clone()),
                size: Some(o.size),
            })
        })
        .collect::<Result<Vec<_>, String>>()?;
    net::fetch_all(files, progress).await
}

/// Download Mojang's own Java build for this version and return the path to `javaw.exe`.
async fn install_java(component: &str, progress: &(dyn Fn(usize, usize) + Send + Sync)) -> Result<PathBuf, String> {
    let root = paths::safe_join(&paths::runtime(), component)?;
    let javaw = root.join("bin").join("javaw.exe");

    // Offline? Use the Java we already downloaded instead of failing.
    let manifest = match fetch_java_manifest(component).await {
        Ok(m) => m,
        Err(_) if javaw.exists() => return Ok(javaw),
        Err(e) => return Err(e),
    };

    let files = manifest["files"]
        .as_object()
        .ok_or("bad Java manifest")?
        .iter()
        .filter(|(_, f)| f["type"] == "file")
        .filter_map(|(rel, f)| {
            let raw = &f["downloads"]["raw"];
            let url = raw["url"].as_str()?.to_string();
            Some(paths::safe_join(&root, rel).map(|path| Download {
                url,
                path,
                sha1: raw["sha1"].as_str().map(String::from),
                size: raw["size"].as_u64(),
            }))
        })
        .collect::<Result<Vec<_>, String>>()?;
    net::fetch_all(files, progress).await?;

    if !javaw.exists() {
        return Err(format!("Java download finished but {} is missing", javaw.display()));
    }
    Ok(javaw)
}

async fn fetch_java_manifest(component: &str) -> Result<Value, String> {
    let all: Value = net::get_json(JAVA_RUNTIMES_URL).await?;
    let manifest_url = all["windows-x64"][component][0]["manifest"]["url"]
        .as_str()
        .ok_or_else(|| format!("Mojang has no Java runtime called {component}"))?;
    net::get_json(manifest_url).await
}
