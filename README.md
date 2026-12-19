# 🌙 Moonvale

A fast, lightweight Minecraft launcher built with **Tauri 2 + Rust + React**.

> Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.

## Getting set up (Windows)

You need these once:

1. **Node.js** (LTS) — https://nodejs.org
2. **Rust** — install with:
   ```powershell
   winget install Rustlang.Rustup
   ```
3. **C++ build tools** (Rust needs them to compile on Windows):
   ```powershell
   winget install Microsoft.VisualStudio.2022.BuildTools --override "--wait --passive --add Microsoft.VisualStudio.Workload.VCTools --includeRecommended"
   ```
4. Restart your terminal, then in this folder:
   ```powershell
   npm install
   ```

## Running it

| Command | What it does |
|---|---|
| `npm run tauri dev` | Opens the real app window with hot reload. First run compiles Rust and takes a few minutes. |
| `npm run dev` | UI only, in your browser at http://localhost:1420 (no Rust needed — uses fake data) |
| `npm run tauri build` | Builds the installer into `src-tauri/target/release/bundle/` |

## Project layout

```
src/                    React UI (what you see)
  App.tsx               Main layout + app state
  components/           Sidebar, Hero banner, Play bar
  pages/                Home, Settings, Cosmetics, placeholders
  lib/launcher.ts       Typed calls into Rust (+ fake data for browser preview)
  lib/themes.ts         The colour themes picked in Settings
  index.css             Tailwind + Moonvale colours (one block per theme)
src-tauri/              Rust backend (the heavy lifting)
  src/lib.rs            Commands React can call: get_versions, launch_game
  src/moonvale.rs       Moonvale account, playtime coins, cosmetics mod
  resources/            The built cosmetics mod (bundled into the launcher)
mod/                    The in-game cosmetics mod (Fabric, Java), see mod/README.md
  tauri.conf.json       Window size, app name, icons
```

## Roadmap

- [x] Main page with Moonvale theme
- [ ] Real version list from Mojang's manifest
- [ ] Download game files + Java runtime, launch in offline mode
- [ ] Microsoft login
- [x] Themes
- [x] Cosmetics: capes, hats and wings bought with playtime coins (Minecraft 1.21.11)
- [ ] Settings: Java args, game folder
- [ ] Mods from Modrinth (Fabric)
- [ ] Installer + auto-updates
