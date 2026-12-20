//! Test the Mods page backend without the UI:
//!   cargo run --example mods -- 1.21.11 iris
//! Searches Modrinth, installs the project (and what it needs), lists it, then removes it all again.

use moonvale_lib::modrinth::{self, Kind};

#[tokio::main]
async fn main() -> Result<(), String> {
    let mut args = std::env::args().skip(1);
    let version = args.next().unwrap_or_else(|| "1.21.11".into());
    let project = args.next().unwrap_or_else(|| "iris".into());

    for kind in [Kind::Mod, Kind::Resourcepack, Kind::Shader] {
        let r = modrinth::search("", kind, &version, "relevance", 0).await?;
        let json = serde_json::to_value(&r).unwrap();
        println!("{kind:?}: {} results, first: {}", json["total"], json["hits"][0]["title"]);
    }
    let page = serde_json::to_value(modrinth::project(&project, &version).await?).unwrap();
    println!("project page: {} kind={} compatible={}", page["project"]["title"], page["kind"], page["compatible"]);
    if let Some(icon) = page["project"]["iconUrl"].as_str() {
        let data = modrinth::icon(icon).await?;
        println!("icon: {} chars, {}", data.len(), &data[..30]);
    }
    println!("bad icon host refused: {}", modrinth::icon("https://example.com/a.png").await.is_err());

    let list = modrinth::install(&project, &version).await?;
    for e in serde_json::to_value(&list).unwrap().as_array().unwrap() {
        println!("installed: {} {} dep={} file={}", e["title"], e["versionNumber"], e["dependency"], e["filename"]);
    }
    println!("for launch: {:?}", modrinth::user_mods(&version));
    if project == "iris" {
        println!("removing Sodium while Iris needs it: {:?}", modrinth::remove(Kind::Mod, &version, "sodium").await.err());
    }

    for e in serde_json::to_value(&list).unwrap().as_array().unwrap() {
        let kind: Kind = serde_json::from_value(e["kind"].clone()).unwrap();
        modrinth::remove(kind, &version, e["projectId"].as_str().unwrap()).await?;
    }
    println!("after remove: {} left, for launch: {:?}", modrinth::installed(&version)?.len(), modrinth::user_mods(&version));
    Ok(())
}
