# Moonvale

Minecraft: Java Edition launcher ("Moonvale Client") built by two friends. Stack: **Tauri 2**, **Rust** backend, **React 19 + TypeScript + Tailwind CSS v4** frontend, Vite.

## Who we are
- Two developers learning as we go. One of us knows Java (Paper plugins) and some Python; Rust and React are new.
- Explain Rust concepts (ownership, borrowing, `Result`, async) in plain language when they come up.

## Architecture rules
- **Rust does the heavy work**: network downloads, file I/O, spawning Java, auth. React only displays state and calls commands.
- Every Rust command is exposed in `src-tauri/src/lib.rs` and registered in `generate_handler!`.
- React never calls `invoke` directly — add a typed wrapper in `src/lib/launcher.ts`, with fake data for when `isTauri()` is false so `npm run dev` works in a browser.
- Rust structs crossing to JS use `#[serde(rename_all = "camelCase")]`.
- Commands that can fail return `Result<T, String>`.

## Style
- Colours come from the `@theme` block in `src/index.css` (night / moss / lantern / moon). Don't hard-code hex values in components (the Hero SVG is the one exception).
- Dark theme only. "Forest night": dark pine greens, moonlight cream text, lantern-amber accents. Flat colours: no glows, no gradient buttons.
- In-game menus are rounded and draw through `Ui.java`; its pictures come from `mod/tools/make_ui_assets.py` (needs the Fredoka and Barlow npm packages, dev only).
- Components in `src/components/`, full screens in `src/pages/`.

## Hard rules
- **No cracked / non-premium account support.** Playing always needs a Microsoft sign-in, in development builds too. Mojang refuses API access to apps that can skip it. To try the mod without the launcher, sign in with the official launcher.
- Don't put "Minecraft" in the product name; don't use Mojang assets/logos.
- Mods come from the Modrinth API.

## Security & privacy (this repo is open source)
- **Never store tokens in plain files, localStorage, logs or the repo.** Microsoft/Minecraft tokens go in the OS credential store (Windows Credential Manager via the `keyring` crate) and stay in Rust — the UI only ever sees username/UUID.
- Never log tokens or put them in error messages. The launch log must not contain the access token (pass it only as a game argument).
- The Azure client ID is public by design and may be committed; no client *secret* is used (device-code / public-client flow).
- No telemetry and no third-party requests with user data (no skin/avatar APIs that receive usernames) unless the user opts in.
- Keep the Tauri CSP strict (`tauri.conf.json`) and only grant capabilities that are used.
- Verify every download's SHA-1 when Mojang provides one.
- Before pushing auth or networking changes, run a code review and a security review.

## Commands
- `npm run tauri dev` — run the app
- `npm run dev` — UI only in browser
- `npm run build` — type-check + build frontend
- `cargo check` (inside `src-tauri/`) — check Rust compiles
- `npx tauri build` — Windows installer (NSIS, per-user, adds a Start menu shortcut). Set `MOONVALE_SERVER` first so the address is built in, and if the project folder path is long, set `CARGO_TARGET_DIR` to a short folder (Windows' 260-character path limit breaks the linker). The setup .exe lands in `<target>/release/bundle/nsis/`. It isn't code-signed, so SmartScreen warns on first run.

## Cosmetics
- The Moonvale server address is never in this repo. It comes from `~/.moonvale/moonvale-server.txt`, or from `MOONVALE_SERVER` at build time.
- The Moonvale account token lives in keyring (`gg.moonvale.launcher` / `moonvale-account-token`) and stays in Rust.
- The in-game mod lives in `mod/`. After changing it, rebuild it and copy the jar to `src-tauri/resources/` (see mod/README.md).
- Themes: add a `[data-theme="…"]` block in `src/index.css` and an entry in `src/lib/themes.ts`. Components only use the theme colour names.

## Mods page
- `src-tauri/src/modrinth.rs` + `src/pages/Mods.tsx`. Mods go in `~/.moonvale/user-mods/<version>/` (loaded with `-Dfabric.addMods`), resource packs in `game/resourcepacks/`, shaders in `game/shaderpacks/`. What Moonvale installed is listed in `~/.moonvale/installed.json`.
- Required dependencies install automatically. FPS boost skips any performance mod the player already installed, so Fabric never sees two copies.
- Icons are fetched in Rust (only from cdn.modrinth.com) and returned as data: URLs, so the CSP stays as it is.
- Test without the UI: `cargo run --example mods -- 1.21.11 iris`

## Roadmap (next up first)
1. Fetch real version list from `https://piston-meta.mojang.com/mc/game/version_manifest_v2.json`
2. Download client jar, libraries, assets, Java runtime; launch the game
3. Microsoft login (Azure app registration + Minecraft API access request)
4. ~~Modrinth mods~~ (done: Mods page)
5. Installer + auto-update
