// Bridge between the React UI and the Rust backend (src-tauri/src/lib.rs).
// Every Rust command gets a typed wrapper here so components never call `invoke` directly.
//
// When the UI runs in a normal browser (`npm run dev`) there is no Rust side,
// so each wrapper falls back to fake data. That lets you work on the UI without compiling Rust.

import { invoke, isTauri } from "@tauri-apps/api/core";
import { listen, type UnlistenFn } from "@tauri-apps/api/event";

export type GameVersion = {
  id: string;
  kind: "release" | "snapshot";
};

export type LaunchOptions = {
  version: string;
  ramMb: number;
  username: string;
};

export type Progress = {
  stage: string;
  done: number;
  total: number;
};

export async function getVersions(includeSnapshots = false): Promise<GameVersion[]> {
  if (!isTauri()) {
    return [
      { id: "1.21.11", kind: "release" },
      { id: "1.21.4", kind: "release" },
      { id: "1.20.1", kind: "release" },
      { id: "1.8.9", kind: "release" },
    ];
  }
  return invoke<GameVersion[]>("get_versions", { includeSnapshots });
}

export async function launchGame(options: LaunchOptions): Promise<string> {
  if (!isTauri()) {
    await new Promise((r) => setTimeout(r, 1200));
    return `(browser preview) Would launch ${options.version} as ${options.username}`;
  }
  return invoke<string>("launch_game", { options });
}

/** Listen for download/install progress. Returns a function that stops listening. */
export async function onProgress(cb: (p: Progress) => void): Promise<UnlistenFn> {
  if (!isTauri()) return () => {};
  return listen<Progress>("install-progress", (e) => cb(e.payload));
}
