import { useEffect, useState } from "react";
import { Sidebar, type Page } from "./components/Sidebar";
import { PlayBar } from "./components/PlayBar";
import { Home } from "./pages/Home";
import { Settings } from "./pages/Settings";
import { ComingSoon } from "./pages/ComingSoon";
import { getVersions, launchGame, type GameVersion } from "./lib/launcher";

export default function App() {
  const [page, setPage] = useState<Page>("home");
  const [versions, setVersions] = useState<GameVersion[]>([]);
  const [selected, setSelected] = useState("");
  const [ramMb, setRamMb] = useState(() => Number(localStorage.getItem("ramMb")) || 4096);
  const [launching, setLaunching] = useState(false);
  const [status, setStatus] = useState("Ready");

  useEffect(() => {
    getVersions()
      .then((list) => {
        setVersions(list);
        setSelected(list[0]?.id ?? "");
      })
      .catch((e) => setStatus(`Could not load versions: ${e}`));
  }, []);

  useEffect(() => localStorage.setItem("ramMb", String(ramMb)), [ramMb]);

  async function play() {
    setLaunching(true);
    setStatus(`Launching ${selected}…`);
    try {
      setStatus(await launchGame({ version: selected, ramMb }));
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
          {page === "home" && <Home />}
          {page === "settings" && <Settings ramMb={ramMb} onRamChange={setRamMb} />}
          {page === "versions" && (
            <ComingSoon title="Versions" text="Install and manage Minecraft versions and Fabric profiles here." />
          )}
          {page === "mods" && (
            <ComingSoon title="Mods" text="Browse and install mods from Modrinth — coming soon." />
          )}
        </main>
        <PlayBar
          versions={versions}
          selected={selected}
          onSelect={setSelected}
          onPlay={play}
          launching={launching}
          status={status}
        />
      </div>
    </div>
  );
}
