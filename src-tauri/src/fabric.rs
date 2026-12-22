//! "FPS boost": run the game on the Fabric mod loader with performance mods from Modrinth.
//!
//! - Fabric's own loader profile (from meta.fabricmc.net) is merged into Mojang's version JSON:
//!   its libraries go first on the classpath and its main class replaces Minecraft's.
//! - Sodium (rendering), Lithium (game logic) and FerriteCore (memory) are downloaded into
//!   `~/.moonvale/mods/<version>/`, NOT the player's own `mods` folder, and Fabric is pointed
//!   at that folder with `-Dfabric.addMods`. So different versions never mix mods.
//! - Every file is checked against the SHA-1 that Fabric / Modrinth publish.

use crate::net::{self, Download};
use crate::paths;
use crate::versions::{Arguments, Artifact, LibDownloads, Library, VersionJson};
use serde::Deserialize;
use serde_json::Value;
use std::collections::HashSet;
use std::path::PathBuf;

const FABRIC_META: &str = "https://meta.fabricmc.net/v2/versions/loader";
const MODRINTH: &str = "https://api.modrinth.com/v2/project";

/// Modrinth project slug + the name we show the player.
const PERFORMANCE_MODS: &[(&str, &str)] = &[("sodium", "Sodium"), ("lithium", "Lithium"), ("ferrite-core", "FerriteCore")];

#[derive(Deserialize)]
struct LoaderEntry {
    loader: LoaderInfo,
}

#[derive(Deserialize)]
struct LoaderInfo {
    version: String,
    stable: bool,
}

#[derive(Deserialize, serde::Serialize)]
struct FabricProfile {
    #[serde(rename = "mainClass")]
    main_class: String,
    #[serde(default)]
    arguments: FabricArgs,
    libraries: Vec<FabricLibrary>,
}

#[derive(Deserialize, serde::Serialize, Default)]
struct FabricArgs {
    #[serde(default)]
    game: Vec<Value>,
    #[serde(default)]
    jvm: Vec<Value>,
}

#[derive(Deserialize, serde::Serialize)]
struct FabricLibrary {
    name: String, // maven coordinates, e.g. "net.fabricmc:fabric-loader:0.20.1"
    url: String,  // maven repository
    sha1: Option<String>,
    size: Option<u64>,
}

#[derive(Deserialize)]
struct ModrinthVersion {
    version_type: String,
    files: Vec<ModrinthFile>,
}

#[derive(Deserialize)]
struct ModrinthFile {
    url: String,
    filename: String,
    primary: bool,
    size: u64,
    hashes: ModrinthHashes,
}

#[derive(Deserialize)]
struct ModrinthHashes {
    sha1: String,
}

/// Turn the version into a Fabric version with performance mods.
/// Returns the names of the mods that will load, or `None` if Fabric doesn't support this version
/// (then the game simply starts without the boost).
pub async fn apply(
    version: &mut VersionJson,
    performance: bool,
    extra: Option<(PathBuf, Option<String>)>,
    user_mods: Option<(PathBuf, HashSet<String>)>,
    progress: &(dyn Fn(usize, usize) + Send + Sync),
) -> Result<Option<Vec<String>>, String> {
    let Some(profile) = loader_profile(&version.id).await? else { return Ok(None) };

    // 1. Fabric's libraries first; drop vanilla copies of the same library (Fabric needs its newer ASM etc.)
    let mut fabric_libs = Vec::new();
    let mut fabric_names = HashSet::new();
    for lib in &profile.libraries {
        let (key, path) = maven_path(&lib.name)?;
        let url = format!("{}/{}", lib.url.trim_end_matches('/'), path);
        let sha1 = match &lib.sha1 {
            Some(s) => s.clone(),
            // Some entries (e.g. intermediary) have no checksum in the profile; the maven has a .sha1 file.
            None => maven_sha1(&url).await?,
        };
        fabric_names.insert(key);
        fabric_libs.push(Library {
            name: lib.name.clone(),
            downloads: Some(LibDownloads {
                artifact: Some(Artifact {
                    url,
                    path: Some(path),
                    sha1,
                    size: lib.size.unwrap_or_default(),
                }),
                classifiers: None,
            }),
            rules: None,
            natives: None,
        });
    }
    version.libraries.retain(|l| maven_key(&l.name).is_none_or(|k| !fabric_names.contains(&k)));
    fabric_libs.append(&mut version.libraries);
    version.libraries = fabric_libs;

    // 2. Fabric's main class and extra arguments
    version.main_class = profile.main_class;
    let args = version.arguments.get_or_insert_with(|| Arguments { game: vec![], jvm: vec![] });
    args.jvm.extend(profile.arguments.jvm);
    args.game.extend(profile.arguments.game);

    // 3. Performance mods, plus Moonvale's cosmetics mod. Fabric reads `fabric.addMods` once,
    //    so every folder/jar goes into one setting, separated by `;`.
    let mut add = Vec::new();
    let mut names = Vec::new();
    if performance {
        let mods_dir = paths::safe_join(&paths::root().join("mods"), &version.id)?;
        let skip = user_mods.as_ref().map(|(_, slugs)| slugs.clone()).unwrap_or_default();
        names = install_mods(&version.id, &mods_dir, &skip, progress).await?;
        add.push(mods_dir.display().to_string());
    }
    // The player's own mods from the Mods page
    if let Some((dir, _)) = &user_mods {
        add.push(dir.display().to_string());
    }
    if let Some((jar, jvm_arg)) = extra {
        add.push(jar.display().to_string());
        if let Some(arg) = jvm_arg {
            args.jvm.push(Value::String(arg));
        }
    }
    if !add.is_empty() {
        args.jvm.push(Value::String(format!("-Dfabric.addMods={}", add.join(";"))));
    }
    Ok(Some(names))
}

/// Fabric's loader profile for this Minecraft version (cached for offline play).
async fn loader_profile(mc: &str) -> Result<Option<FabricProfile>, String> {
    let cache = paths::version_dir(mc).join("fabric-profile.json");
    let online = async {
        let loaders: Vec<LoaderEntry> = net::get_json(&format!("{FABRIC_META}/{mc}")).await?;
        let Some(loader) = loaders.into_iter().find(|l| l.loader.stable) else { return Ok(None) };
        let profile: FabricProfile =
            net::get_json(&format!("{FABRIC_META}/{mc}/{}/profile/json", loader.loader.version)).await?;
        Ok::<_, String>(Some(profile))
    };
    match online.await {
        Ok(Some(profile)) => {
            if let Ok(json) = serde_json::to_vec(&profile) {
                let _ = tokio::fs::create_dir_all(paths::version_dir(mc)).await;
                let _ = tokio::fs::write(&cache, json).await;
            }
            Ok(Some(profile))
        }
        Ok(None) => Ok(None),
        // Offline: use the profile saved last time, if there is one.
        Err(e) => match tokio::fs::read(&cache).await {
            Ok(bytes) => serde_json::from_slice(&bytes).map(Some).map_err(|_| e),
            Err(_) => Err(e),
        },
    }
}

/// Download the newest matching build of each performance mod and remove outdated ones.
async fn install_mods(
    mc: &str,
    dir: &PathBuf,
    skip: &HashSet<String>,
    progress: &(dyn Fn(usize, usize) + Send + Sync),
) -> Result<Vec<String>, String> {
    let mut downloads = Vec::new();
    let mut names = Vec::new();
    let mut lookup_failed = false;

    // Delete our copy of any mod the player installed on the Mods page, even when offline:
    // Fabric loads every jar in this folder, and two copies of a mod stop it from starting.
    if !skip.is_empty() {
        if let Ok(mut entries) = tokio::fs::read_dir(dir).await {
            while let Ok(Some(e)) = entries.next_entry().await {
                let name = e.file_name().to_string_lossy().to_lowercase().replace('-', "");
                let ours = PERFORMANCE_MODS.iter().map(|(slug, _)| *slug).filter(|slug| skip.contains(*slug));
                if ours.into_iter().any(|slug| name.starts_with(&slug.replace('-', ""))) {
                    let _ = tokio::fs::remove_file(e.path()).await;
                }
            }
        }
    }
    for (slug, name) in PERFORMANCE_MODS {
        // The player installed it themselves on the Mods page: a second copy would stop Fabric.
        if skip.contains(*slug) {
            continue;
        }
        let url = format!(
            "{MODRINTH}/{slug}/version?loaders=%5B%22fabric%22%5D&game_versions=%5B%22{}%22%5D",
            urlencode(mc)
        );
        let versions: Vec<ModrinthVersion> = match net::get_json(&url).await {
            Ok(v) => v,
            Err(_) => {
                lookup_failed = true;
                continue;
            }
        };
        // newest first; prefer a full release over a beta
        let pick = versions.iter().find(|v| v.version_type == "release").or(versions.first());
        let Some(file) = pick.and_then(|v| v.files.iter().find(|f| f.primary).or(v.files.first())) else {
            continue; // this mod has no build for this version yet
        };
        if !file.filename.ends_with(".jar") {
            continue;
        }
        downloads.push(Download {
            url: file.url.clone(),
            path: paths::safe_join(dir, &file.filename)?,
            sha1: Some(file.hashes.sha1.clone()),
            size: Some(file.size),
        });
        names.push(name.to_string());
    }

    // Offline: keep whatever was downloaded last time.
    if lookup_failed && downloads.is_empty() {
        let mut existing = Vec::new();
        if let Ok(mut entries) = tokio::fs::read_dir(dir).await {
            while let Ok(Some(e)) = entries.next_entry().await {
                if e.path().extension().is_some_and(|x| x == "jar") {
                    existing.push(e.file_name().to_string_lossy().into_owned());
                }
            }
        }
        return Ok(existing);
    }

    // Remove old versions: two copies of the same mod make Fabric refuse to start.
    // Skipped if any lookup failed, so a mod we couldn't check isn't deleted by mistake.
    let wanted: HashSet<PathBuf> = downloads.iter().map(|d| d.path.clone()).collect();
    if lookup_failed {
        // keep everything
    } else if let Ok(mut entries) = tokio::fs::read_dir(dir).await {
        while let Ok(Some(e)) = entries.next_entry().await {
            if !wanted.contains(&e.path()) {
                let _ = tokio::fs::remove_file(e.path()).await;
            }
        }
    }
    net::fetch_all(downloads, progress).await?;
    Ok(names)
}

/// "group:artifact:version[:classifier]" → ("group:artifact", "group/path/artifact/version/artifact-version.jar")
fn maven_path(coords: &str) -> Result<(String, String), String> {
    let parts: Vec<&str> = coords.split(':').collect();
    let ok = |s: &str| !s.is_empty() && s.chars().all(|c| c.is_ascii_alphanumeric() || "._-+".contains(c)) && s != "." && s != "..";
    if !(3..=4).contains(&parts.len()) || !parts.iter().all(|p| ok(p)) {
        return Err(format!("unexpected library name from Fabric: {coords}"));
    }
    let (group, artifact, version) = (parts[0], parts[1], parts[2]);
    let file = match parts.get(3) {
        Some(classifier) => format!("{artifact}-{version}-{classifier}.jar"),
        None => format!("{artifact}-{version}.jar"),
    };
    Ok((format!("{group}:{artifact}"), format!("{}/{artifact}/{version}/{file}", group.replace('.', "/"))))
}

async fn maven_sha1(jar_url: &str) -> Result<String, String> {
    let text = net::client()
        .get(format!("{jar_url}.sha1"))
        .send()
        .await
        .and_then(|r| r.error_for_status())
        .map_err(|_| "Couldn't reach Fabric's download server".to_string())?
        .text()
        .await
        .map_err(|_| "Couldn't reach Fabric's download server".to_string())?;
    let sha1 = text.split_whitespace().next().unwrap_or_default().to_ascii_lowercase();
    if sha1.len() != 40 || !sha1.chars().all(|c| c.is_ascii_hexdigit()) {
        return Err("Fabric's download server sent a bad checksum".into());
    }
    Ok(sha1)
}

fn maven_key(coords: &str) -> Option<String> {
    let mut it = coords.split(':');
    Some(format!("{}:{}", it.next()?, it.next()?))
}

/// Version ids are letters, digits, dots, dashes and spaces ("1.21.11", "25w14a", "1.14 Pre-Release 1").
fn urlencode(s: &str) -> String {
    s.replace(' ', "%20")
}
