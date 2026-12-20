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

// ---------- Moonvale account & cosmetics ----------

export type CosmeticKind = "cape" | "hat" | "wings";

export type OwnedCosmetic = {
  id: number;
  kind: CosmeticKind;
  name: string;
  version: string;
  source: "shop" | "gift";
  equipped: boolean;
  /** server path of the shop picture; load it with cosmeticPreview() */
  preview: string;
};

export type MoonvaleMe = {
  username: string;
  coins: number;
  minecraft: { uuid: string; name: string } | null;
  owned: OwnedCosmetic[];
  today_minutes: number;
  today_coins: number;
};

export type MoonvaleStatus = {
  /** false: this launcher has no Moonvale server address, so cosmetics are off */
  available: boolean;
  me: MoonvaleMe | null;
};

export type CoinUpdate = {
  earned: number;
  coins: number;
  today_minutes: number;
  today_coins: number;
  daily_cap: number;
};

const fakeMe: MoonvaleMe = {
  username: "enys",
  coins: 240,
  minecraft: { uuid: "00000000-0000-0000-0000-000000000000", name: "Steve" },
  owned: [
    { id: 1, kind: "cape", name: "Moonrise", version: "a", source: "shop", equipped: true, preview: "" },
    { id: 2, kind: "hat", name: "Witch Hat", version: "a", source: "gift", equipped: false, preview: "" },
  ],
  today_minutes: 42,
  today_coins: 42,
};

export async function moonvaleStatus(): Promise<MoonvaleStatus> {
  if (!isTauri()) return { available: true, me: fakeMe };
  return invoke<MoonvaleStatus>("moonvale_status");
}

export async function moonvaleLogin(username: string, password: string): Promise<MoonvaleStatus> {
  if (!isTauri()) return { available: true, me: { ...fakeMe, username } };
  return invoke<MoonvaleStatus>("moonvale_login", { username, password });
}

export async function moonvaleLogout(): Promise<void> {
  if (isTauri()) await invoke("moonvale_logout");
}

/** id = null takes that kind of cosmetic off. Returns the updated account. */
export async function moonvaleEquip(kind: CosmeticKind, id: number | null): Promise<MoonvaleMe> {
  if (!isTauri()) {
    return { ...fakeMe, owned: fakeMe.owned.map((o) => (o.kind === kind ? { ...o, equipped: o.id === id } : o)) };
  }
  const me = await invoke<Omit<MoonvaleMe, "username">>("moonvale_equip", { kind, id });
  return { username: "", ...me };
}

export async function cosmeticPreview(path: string): Promise<string> {
  if (!isTauri() || !path) return "";
  return invoke<string>("moonvale_preview", { path });
}

/** Proves Minecraft ownership via Mojang. Returns the linked Minecraft name. */
export async function moonvaleLink(): Promise<string> {
  if (!isTauri()) return "Steve";
  return invoke<string>("moonvale_link");
}

export async function openShop(): Promise<void> {
  if (isTauri()) await invoke("open_shop");
}

export async function onCoins(cb: (c: CoinUpdate) => void): Promise<UnlistenFn> {
  if (!isTauri()) return () => {};
  return listen<CoinUpdate>("moonvale-coins", (e) => cb(e.payload));
}

/** Fired when the game closes, so the screen can refresh coins. */
export async function onMoonvaleRefresh(cb: () => void): Promise<UnlistenFn> {
  if (!isTauri()) return () => {};
  return listen("moonvale-refresh", () => cb());
}

// ---------- Mods page (Modrinth) ----------
// Searches and downloads run in Rust. Requests to Modrinth carry only the search text,
// the content type and the game version.

export type ContentKind = "mod" | "resourcepack" | "shader";
export type ModSort = "relevance" | "downloads" | "follows" | "updated";

export type ModHit = {
  projectId: string;
  slug: string;
  title: string;
  description: string;
  author: string;
  categories: string[];
  downloads: number;
  follows: number;
  iconUrl: string | null;
  dateModified: string;
};

export type ModSearch = { hits: ModHit[]; total: number };

export type ModProject = {
  project: {
    id: string;
    slug: string;
    title: string;
    description: string;
    projectType: string;
    categories: string[];
    downloads: number;
    followers: number;
    updated: string;
    iconUrl: string | null;
  };
  /** null: a modpack, data pack or plugin, which Moonvale can't install */
  kind: ContentKind | null;
  /** version number that would be installed for this game version, or null if there's none */
  compatible: string | null;
};

export type InstalledItem = {
  kind: ContentKind;
  gameVersion: string | null;
  projectId: string;
  slug: string;
  title: string;
  versionNumber: string;
  filename: string;
  /** installed because another mod needs it */
  dependency: boolean;
  iconUrl: string | null;
};

const fakeHits: ModHit[] = [
  ["sodium", "Sodium", "Modern rendering engine that greatly improves frame rates.", "jellysquid3", 98_000_000],
  ["iris", "Iris Shaders", "A shaders mod for Fabric that works with Sodium.", "coderbot", 61_000_000],
  ["fabric-api", "Fabric API", "Lightweight and modular API that most Fabric mods need.", "modmuss50", 120_000_000],
  ["modmenu", "Mod Menu", "Adds a mod menu to view the list of mods you have installed.", "Prospector", 70_000_000],
].map(([slug, title, description, author, downloads]) => ({
  projectId: slug as string,
  slug: slug as string,
  title: title as string,
  description: description as string,
  author: author as string,
  categories: ["optimization", "fabric"],
  downloads: downloads as number,
  follows: Math.round((downloads as number) / 3000),
  iconUrl: null,
  dateModified: "2026-12-01T10:00:00Z",
}));
let fakeInstalled: InstalledItem[] = [];

export async function modrinthSearch(
  query: string,
  kind: ContentKind,
  gameVersion: string,
  sort: ModSort,
  offset = 0,
): Promise<ModSearch> {
  if (!isTauri()) {
    await fakeDelay(300);
    const q = query.toLowerCase();
    const hits = fakeHits.filter((h) => h.title.toLowerCase().includes(q));
    return { hits: offset ? [] : hits, total: hits.length };
  }
  return invoke<ModSearch>("modrinth_search", { query, kind, gameVersion, sort, offset });
}

export async function modrinthProject(id: string, gameVersion: string): Promise<ModProject> {
  if (!isTauri()) {
    await fakeDelay(300);
    const h = fakeHits.find((x) => x.projectId === id) ?? fakeHits[0];
    return {
      project: { ...h, id: h.projectId, projectType: "mod", followers: h.follows, updated: h.dateModified },
      kind: "mod",
      compatible: "1.0.0",
    };
  }
  return invoke<ModProject>("modrinth_project", { id, gameVersion });
}

/** Installs the project and the mods it needs. Returns everything installed for this game version. */
export async function modrinthInstall(projectId: string, gameVersion: string): Promise<InstalledItem[]> {
  if (!isTauri()) {
    await fakeDelay(800);
    const h = fakeHits.find((x) => x.projectId === projectId) ?? fakeHits[0];
    fakeInstalled = [
      ...fakeInstalled.filter((i) => i.projectId !== projectId),
      { kind: "mod", gameVersion, projectId, slug: h.slug, title: h.title, versionNumber: "1.0.0", filename: `${h.slug}.jar`, dependency: false, iconUrl: null },
    ];
    return fakeInstalled;
  }
  return invoke<InstalledItem[]>("modrinth_install", { projectId, gameVersion });
}

export async function modrinthRemove(kind: ContentKind, gameVersion: string, projectId: string): Promise<InstalledItem[]> {
  if (!isTauri()) {
    fakeInstalled = fakeInstalled.filter((i) => i.projectId !== projectId);
    return fakeInstalled;
  }
  return invoke<InstalledItem[]>("modrinth_remove", { kind, gameVersion, projectId });
}

export async function modrinthInstalled(gameVersion: string): Promise<InstalledItem[]> {
  if (!isTauri()) return fakeInstalled;
  return invoke<InstalledItem[]>("modrinth_installed", { gameVersion });
}

const iconCache = new Map<string, Promise<string>>();

/** Project icon as a data: URL (fetched in Rust, so the CSP stays strict). "" if it can't load. */
export function modrinthIcon(url: string | null): Promise<string> {
  if (!isTauri() || !url) return Promise.resolve("");
  let p = iconCache.get(url);
  if (!p) {
    p = invoke<string>("modrinth_icon", { url }).catch(() => "");
    iconCache.set(url, p);
  }
  return p;
}

export async function openModrinth(kind: ContentKind, slug: string): Promise<void> {
  if (isTauri()) await invoke("open_modrinth", { kind, slug });
}
