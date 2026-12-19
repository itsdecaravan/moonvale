import { useEffect, useState } from "react";
import { Sidebar, type Page } from "./components/Sidebar";
import { PlayBar } from "./components/PlayBar";
import { Home } from "./pages/Home";
import { Settings } from "./pages/Settings";
import { Cosmetics } from "./pages/Cosmetics";
import { ComingSoon } from "./pages/ComingSoon";
import {
  getAccount,
  getVersions,
  launchGame,
  offlineAllowed as fetchOfflineAllowed,
  onProgress,
  type GameVersion,
  type Profile,
  type Progress,
} from "./lib/launcher";
import { isTheme, type ThemeId } from "./lib/themes";

/** useState that remembers its value between launches (in localStorage). */
function useStored<T>(key: string, initial: T) {
  const [value, setValue] = useState<T>(() => {
    const raw = localStorage.getItem(key);
    if (raw === null) return initial;
    try {
      return JSON.parse(raw) as T;
    } catch {
      return initial; // a corrupted value shouldn't crash the whole launcher
    }
  });
  useEffect(() => localStorage.setItem(key, JSON.stringify(value)), [key, value]);
  return [value, setValue] as const;
}

export default function App() {
  const [page, setPage] = useState<Page>("home");
  const [versions, setVersions] = useState<GameVersion[]>([]);
  const [selected, setSelected] = useStored("version", "");
  const [ramMb, setRamMb] = useStored("ramMb", 4096);
  const [username, setUsername] = useStored("username", "Player");
  const [showSnapshots, setShowSnapshots] = useStored("showSnapshots", false);
  const [fpsBoost, setFpsBoost] = useStored("fpsBoost", true);
  const [theme, setTheme] = useStored<ThemeId>("theme", "forest");

  useEffect(() => {
    document.documentElement.dataset.theme = isTheme(theme) ? theme : "forest";
  }, [theme]);
  const [launching, setLaunching] = useState(false);
  const [progress, setProgress] = useState<Progress | null>(null);
  const [status, setStatus] = useState("Loading versions…");
  const [account, setAccount] = useState<Profile | null>(null);
  const [offlineAllowed, setOfflineAllowed] = useState(false);

  // Restore the saved Microsoft sign-in (if any) when the launcher opens.
  useEffect(() => {
    fetchOfflineAllowed().then(setOfflineAllowed);
    getAccount()
      .then(setAccount)
      .catch((e) => setStatus(String(e)));
  }, []);

  useEffect(() => {
    getVersions(showSnapshots)
      .then((list) => {
        setVersions(list);
        setSelected((cur) => (list.some((v) => v.id === cur) ? cur : (list[0]?.id ?? "")));
        setStatus("Ready");
      })
      .catch((e) => setStatus(`Could not load versions: ${e}`));
  }, [showSnapshots, setSelected]);

  useEffect(() => {
    const stop = onProgress(setProgress);
    return () => {
      stop.then((fn) => fn());
    };
  }, []);

  async function play() {
    setLaunching(true);
    setProgress(null);
    try {
      setStatus(await launchGame({ version: selected, ramMb, username, fpsBoost }));
    } catch (e) {
      setStatus(`Launch failed: ${e}`);
    } finally {
      setLaunching(false);
    }
  }

  return (
    <div className="flex h-full">
      <Sidebar page={page} onNavigate={setPage} />
      <div className="flex min-w-0 flex-1 flex-col">
        <main className="flex-1 overflow-y-auto p-6">
          {page === "home" && <Home player={account?.name ?? (offlineAllowed ? username : null)} />}
          {page === "settings" && (
            <Settings
              account={account}
              onAccountChange={setAccount}
              offlineAllowed={offlineAllowed}
              ramMb={ramMb}
              onRamChange={setRamMb}
              username={username}
              onUsernameChange={setUsername}
              fpsBoost={fpsBoost}
              onFpsBoostChange={setFpsBoost}
              showSnapshots={showSnapshots}
              onShowSnapshotsChange={setShowSnapshots}
              theme={isTheme(theme) ? theme : "forest"}
              onThemeChange={setTheme}
            />
          )}
          {page === "cosmetics" && <Cosmetics signedInMicrosoft={account !== null} />}
          {page === "versions" && (
            <ComingSoon title="Versions" text="Install and manage Minecraft versions and Fabric profiles here." />
          )}
          {page === "mods" && (
            <ComingSoon title="Mods" text="Browse and install mods from Modrinth — coming soon." />
          )}
        </main>
        <PlayBar
          username={account?.name ?? (offlineAllowed ? username : "Sign in")}
          signedIn={account !== null}
          fpsBoost={fpsBoost}
          onFpsBoostChange={setFpsBoost}
          onAccountClick={() => setPage("settings")}
          versions={versions}
          selected={selected}
          onSelect={setSelected}
          onPlay={play}
          launching={launching}
          status={status}
          progress={progress}
        />
      </div>
    </div>
  );
}
