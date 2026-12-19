//! Building the Java command line and starting Minecraft.

use crate::install::{self, Installed};
use crate::paths;
use crate::versions;
use md5::{Digest, Md5};
use serde_json::Value;
use std::collections::HashMap;
use std::process::{Command, Stdio};

/// Who is playing. Offline for now; Microsoft login will fill in a real token + UUID.
pub struct Account {
    pub username: String,
    pub uuid: String,
    pub access_token: String,
    pub user_type: String, // "msa" for Microsoft accounts, "legacy" for offline
}

impl Account {
    /// A signed-in Microsoft account. The token goes only onto the game's command line.
    pub fn microsoft(profile: crate::auth::Profile, access_token: String) -> Self {
        Account { username: profile.name, uuid: profile.uuid, access_token, user_type: "msa".into() }
    }

    /// Offline account. Uses the same UUID formula as vanilla Minecraft so worlds keep your data.
    pub fn offline(username: &str) -> Self {
        let mut hash: [u8; 16] = Md5::digest(format!("OfflinePlayer:{username}")).into();
        hash[6] = (hash[6] & 0x0f) | 0x30; // UUID version 3
        hash[8] = (hash[8] & 0x3f) | 0x80; // IETF variant
        Account {
            username: username.to_string(),
            uuid: hex::encode(hash),
            access_token: "0".into(),
            user_type: "legacy".into(),
        }
    }
}

/// Tuned JVM flags: G1 garbage collector settings that reduce lag spikes
/// (based on the widely used "Aikar's flags", adjusted for the client).
fn tuned_jvm_flags(ram_mb: u32) -> Vec<String> {
    let mut flags = vec![
        format!("-Xmx{ram_mb}M"),
        format!("-Xms{}M", (ram_mb / 2).max(512)),
        "-XX:+UnlockExperimentalVMOptions".into(),
        "-XX:+UseG1GC".into(),
        "-XX:G1NewSizePercent=20".into(),
        "-XX:G1ReservePercent=20".into(),
        "-XX:MaxGCPauseMillis=50".into(),
        "-XX:G1HeapRegionSize=32M".into(),
        "-XX:+ParallelRefProcEnabled".into(),
        "-XX:+DisableExplicitGC".into(),
        "-XX:+AlwaysPreTouch".into(),
        "-XX:+PerfDisableSharedMem".into(),
    ];
    // AlwaysPreTouch makes startup slower with huge heaps; only use it for modest sizes.
    if ram_mb > 8192 {
        flags.retain(|f| f != "-XX:+AlwaysPreTouch");
    }
    flags
}

/// Turn a list of new-style arguments (strings, or {rules, value} objects) into plain strings.
fn flatten_args(list: &[Value]) -> Vec<String> {
    let mut out = Vec::new();
    for item in list {
        match item {
            Value::String(s) => out.push(s.clone()),
            Value::Object(obj) => {
                let rules: Option<Vec<versions::Rule>> =
                    obj.get("rules").and_then(|r| serde_json::from_value(r.clone()).ok());
                if !versions::rules_allow(&rules) {
                    continue;
                }
                match obj.get("value") {
                    Some(Value::String(s)) => out.push(s.clone()),
                    Some(Value::Array(a)) => out.extend(a.iter().filter_map(|v| v.as_str().map(String::from))),
                    _ => {}
                }
            }
            _ => {}
        }
    }
    out
}

fn fill(template: &str, vars: &HashMap<&str, String>) -> String {
    let mut s = template.to_string();
    for (key, value) in vars {
        s = s.replace(&format!("${{{key}}}"), value);
    }
    s
}

pub fn launch(installed: &Installed, account: &Account, ram_mb: u32) -> Result<std::process::Child, String> {
    let v = &installed.version;
    let game_dir = paths::game();
    let natives = paths::natives_dir(&v.id);
    std::fs::create_dir_all(&game_dir).map_err(|e| e.to_string())?;
    std::fs::create_dir_all(&natives).map_err(|e| e.to_string())?;
    std::fs::create_dir_all(paths::logs()).map_err(|e| e.to_string())?;

    let classpath = install::classpath(v)
        .iter()
        .map(|p| p.display().to_string())
        .collect::<Vec<_>>()
        .join(";");

    let vars: HashMap<&str, String> = HashMap::from([
        ("auth_player_name", account.username.clone()),
        ("auth_uuid", account.uuid.clone()),
        ("auth_access_token", account.access_token.clone()),
        ("auth_session", account.access_token.clone()),
        ("auth_xuid", "0".into()),
        ("clientid", "0".into()),
        ("user_type", account.user_type.clone()),
        ("user_properties", "{}".into()),
        ("version_name", v.id.clone()),
        ("version_type", v.kind.clone()),
        ("game_directory", game_dir.display().to_string()),
        ("assets_root", paths::assets().display().to_string()),
        ("game_assets", paths::assets().display().to_string()),
        ("assets_index_name", v.asset_index.id.clone()),
        ("natives_directory", natives.display().to_string()),
        ("library_directory", paths::libraries().display().to_string()),
        ("classpath_separator", ";".into()),
        ("classpath", classpath),
        ("launcher_name", "Moonvale".into()),
        ("launcher_version", env!("CARGO_PKG_VERSION").into()),
    ]);

    let (jvm_args, game_args) = match (&v.arguments, &v.minecraft_arguments) {
        (Some(a), _) => (flatten_args(&a.jvm), flatten_args(&a.game)),
        (None, Some(old)) => (
            vec![
                "-Djava.library.path=${natives_directory}".into(),
                "-cp".into(),
                "${classpath}".into(),
            ],
            old.split_whitespace().map(String::from).collect(),
        ),
        (None, None) => return Err("this version has no launch arguments".into()),
    };

    let mut args = tuned_jvm_flags(ram_mb);
    args.extend(jvm_args.iter().map(|a| fill(a, &vars)));
    args.push(v.main_class.clone());
    args.extend(game_args.iter().map(|a| fill(a, &vars)));

    // Keep the game's console output in a log file, useful when something goes wrong.
    let log = std::fs::File::create(paths::logs().join("latest-launch.log")).map_err(|e| e.to_string())?;
    let log_err = log.try_clone().map_err(|e| e.to_string())?;

    let child = Command::new(&installed.java)
        .args(&args)
        .current_dir(&game_dir)
        .stdout(Stdio::from(log))
        .stderr(Stdio::from(log_err))
        .spawn()
        .map_err(|e| format!("couldn't start Java: {e}"))?;
    Ok(child)
}
