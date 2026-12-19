//! Test the installer + launcher without the UI:
//!   cargo run --example smoke -- 1.21.11 Steve [fps]
//! Downloads everything for that version into ~/.moonvale and starts the game offline.

use moonvale_lib::{install, launch};

#[tokio::main]
async fn main() -> Result<(), String> {
    let mut args = std::env::args().skip(1);
    let version = args.next().unwrap_or_else(|| "1.21.11".into());
    let username = args.next().unwrap_or_else(|| "MoonvaleDev".into());
    let fps_boost = args.next().as_deref() == Some("fps");

    let started = std::time::Instant::now();
    let last = std::sync::Mutex::new(String::new());
    let installed = install::install(&version, fps_boost, true, &|p: install::Progress| {
        // print each stage once, then every 10%
        let key = format!("{} {}", p.stage, if p.total > 0 { p.done * 10 / p.total } else { 0 });
        let mut last = last.lock().unwrap();
        if *last != key {
            println!("[{:>5.1}s] {} {}/{}", started.elapsed().as_secs_f32(), p.stage, p.done, p.total);
            *last = key;
        }
    })
    .await?;
    println!("installed in {:.1}s, java: {}", started.elapsed().as_secs_f32(), installed.java.display());
    println!("mods: {:?}", installed.mods);

    let pid = launch::launch(&installed, &launch::Account::offline(&username), 4096)?.id();
    println!("Minecraft started, pid {pid}");
    Ok(())
}
