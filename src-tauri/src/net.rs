//! Networking helpers: one shared HTTP client, JSON fetching, and fast parallel file downloads.

use futures::{stream, StreamExt};
use serde::de::DeserializeOwned;
use sha1::{Digest, Sha1};
use std::collections::HashSet;
use std::path::PathBuf;
use std::sync::OnceLock;
use std::time::Duration;

/// How many files download at the same time. Assets are thousands of tiny files,
/// so doing many at once is much faster than one by one.
const PARALLEL_DOWNLOADS: usize = 32;

pub fn client() -> &'static reqwest::Client {
    static CLIENT: OnceLock<reqwest::Client> = OnceLock::new();
    CLIENT.get_or_init(|| {
        reqwest::Client::builder()
            .user_agent(concat!("Moonvale/", env!("CARGO_PKG_VERSION")))
            // Without timeouts one stalled connection would hang Play forever.
            .connect_timeout(Duration::from_secs(10))
            .read_timeout(Duration::from_secs(30))
            .build()
            .expect("failed to build HTTP client")
    })
}

pub async fn get_json<T: DeserializeOwned>(url: &str) -> Result<T, String> {
    client()
        .get(url)
        .send()
        .await
        .and_then(|r| r.error_for_status())
        .map_err(|e| format!("request to {url} failed: {e}"))?
        .json::<T>()
        .await
        .map_err(|e| format!("bad JSON from {url}: {e}"))
}

/// One file we want on disk.
#[derive(Clone, Debug)]
pub struct Download {
    pub url: String,
    pub path: PathBuf,
    pub sha1: Option<String>,
    pub size: Option<u64>,
}

/// Is this file already on disk with the right contents?
/// Size is checked first (cheap). If we know the SHA-1, the file is re-hashed too,
/// so a file Mojang updated with the same size still gets replaced.
/// Exception: assets are named after their own hash, so a matching name already proves the content.
async fn already_have(d: &Download) -> bool {
    let Ok(meta) = tokio::fs::metadata(&d.path).await else { return false };
    if d.size.is_some_and(|s| meta.len() != s) {
        return false;
    }
    let Some(expected) = &d.sha1 else { return true };
    let content_addressed = d.path.file_name().is_some_and(|n| n.eq_ignore_ascii_case(expected.as_str()));
    if content_addressed {
        return true;
    }
    match tokio::fs::read(&d.path).await {
        Ok(bytes) => hex::encode(Sha1::digest(&bytes)).eq_ignore_ascii_case(expected),
        Err(_) => false,
    }
}

async fn fetch_once(d: &Download) -> Result<(), String> {
    let bytes = client()
        .get(&d.url)
        .send()
        .await
        .and_then(|r| r.error_for_status())
        .map_err(|e| format!("download {} failed: {e}", d.url))?
        .bytes()
        .await
        .map_err(|e| format!("download {} failed: {e}", d.url))?;

    if let Some(expected) = &d.sha1 {
        let actual = hex::encode(Sha1::digest(&bytes));
        if !actual.eq_ignore_ascii_case(expected) {
            return Err(format!("{} is corrupted (hash mismatch)", d.url));
        }
    }

    if let Some(parent) = d.path.parent() {
        tokio::fs::create_dir_all(parent).await.map_err(|e| e.to_string())?;
    }
    // Write to a temp file first so a crash never leaves half a file behind.
    // Append ".part" to the full name: `with_extension` would give java.dll and
    // java.exe the same temp file, and parallel downloads would corrupt each other.
    let mut tmp = d.path.clone().into_os_string();
    tmp.push(".part");
    let tmp = std::path::PathBuf::from(tmp);
    tokio::fs::write(&tmp, &bytes).await.map_err(|e| e.to_string())?;
    tokio::fs::rename(&tmp, &d.path).await.map_err(|e| e.to_string())?;
    Ok(())
}

async fn fetch(d: &Download) -> Result<(), String> {
    let mut last = String::new();
    for _ in 0..3 {
        match fetch_once(d).await {
            Ok(()) => return Ok(()),
            Err(e) => last = e,
        }
    }
    Err(last)
}

/// Download everything in `items` that's missing, many at a time.
/// `on_progress(done, total)` is called as files finish.
pub async fn fetch_all(
    items: Vec<Download>,
    on_progress: &(dyn Fn(usize, usize) + Send + Sync),
) -> Result<(), String> {
    // Many asset names share one hash (= one file). Downloading the same path twice at
    // once would make both writers fight over the same temp file, so keep one per path.
    let mut seen = HashSet::new();
    let unique: Vec<Download> = items.into_iter().filter(|d| seen.insert(d.path.clone())).collect();

    // Check what's already on disk in parallel (hashing big files one by one would be slow).
    let needed: Vec<Download> = stream::iter(unique)
        .map(|d| async move { if already_have(&d).await { None } else { Some(d) } })
        .buffer_unordered(PARALLEL_DOWNLOADS)
        .filter_map(|d| async move { d })
        .collect()
        .await;
    let total = needed.len();
    on_progress(0, total);
    if total == 0 {
        return Ok(());
    }

    let mut results = stream::iter(needed)
        .map(|d| async move { fetch(&d).await })
        .buffer_unordered(PARALLEL_DOWNLOADS);

    let mut done = 0;
    while let Some(result) = results.next().await {
        result?;
        done += 1;
        on_progress(done, total);
    }
    Ok(())
}
