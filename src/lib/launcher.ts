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
  /** Fabric + Sodium, Lithium and FerriteCore */
  fpsBoost: boolean;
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

// ---------- Microsoft sign-in ----------
// The UI only ever gets the player's name and UUID. Tokens stay in Rust
// (and the saved sign-in lives in Windows Credential Manager).

export type Profile = {
  name: string;
  uuid: string;
};

export type LoginCode = {
  userCode: string;
  verificationUri: string;
  expiresIn: number;
};

const fakeDelay = (ms: number) => new Promise((r) => setTimeout(r, ms));

/** Who is signed in, or null. Restores a saved sign-in on startup. */
export async function getAccount(): Promise<Profile | null> {
  if (!isTauri()) return null;
  return invoke<Profile | null>("get_account");
}

/** Step 1: get the code the player types at microsoft.com/link. */
export async function loginStart(): Promise<LoginCode> {
  if (!isTauri()) {
    await fakeDelay(400);
    return { userCode: "ABCD-1234", verificationUri: "https://www.microsoft.com/link", expiresIn: 900 };
  }
  return invoke<LoginCode>("login_start");
}

/** Step 2: resolves once the player has finished signing in on Microsoft's site. */
export async function loginFinish(): Promise<Profile> {
  if (!isTauri()) {
    await fakeDelay(4000);
    return { name: "PreviewPlayer", uuid: "00000000000000000000000000000000" };
  }
  return invoke<Profile>("login_finish");
}

export async function loginCancel(): Promise<void> {
  if (isTauri()) await invoke("login_cancel");
}

/** Opens microsoft.com/link in the browser (the address is fixed on the Rust side). */
export async function openLoginPage(): Promise<void> {
  if (isTauri()) await invoke("open_login_page");
}

export async function logout(): Promise<void> {
  if (isTauri()) await invoke("logout");
}

/** Offline play is only allowed in development builds. */
export async function offlineAllowed(): Promise<boolean> {
  if (!isTauri()) return true;
  return invoke<boolean>("offline_allowed");
}
