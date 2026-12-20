import { useEffect, useRef, useState } from "react";
import {
  modrinthIcon,
  modrinthInstall,
  modrinthInstalled,
  modrinthProject,
  modrinthRemove,
  modrinthSearch,
  openModrinth,
  type ContentKind,
  type InstalledItem,
  type ModHit,
  type ModProject,
  type ModSort,
} from "../lib/launcher";

const card = "rounded-xl bg-night-800/70 ring-1 ring-white/5";
const input =
  "rounded-lg border border-white/10 bg-night-900 px-3 py-2 text-moon-100 outline-none focus:border-lantern-400";
const primary =
  "rounded-lg bg-lantern-300 px-4 py-1.5 text-sm font-semibold text-night-950 hover:bg-lantern-200 disabled:opacity-50";
const quiet = "rounded-lg px-3 py-1.5 text-sm text-moon-100/80 ring-1 ring-white/10 hover:bg-white/5 disabled:opacity-50";

type Tab = ContentKind | "installed";

const TABS: { id: Tab; label: string }[] = [
  { id: "mod", label: "Mods" },
  { id: "resourcepack", label: "Resource packs" },
  { id: "shader", label: "Shaders" },
  { id: "installed", label: "Installed" },
];

const SORTS: { id: ModSort; label: string }[] = [
  { id: "relevance", label: "Best match" },
  { id: "downloads", label: "Most downloads" },
  { id: "follows", label: "Most followed" },
  { id: "updated", label: "Recently updated" },
];

const KIND_NAMES: Record<ContentKind, string> = { mod: "Mods", resourcepack: "Resource packs", shader: "Shaders" };

const compact = new Intl.NumberFormat("en", { notation: "compact", maximumFractionDigits: 1 });

function ago(iso: string): string {
  const days = Math.floor((Date.now() - new Date(iso).getTime()) / 86_400_000);
  if (!Number.isFinite(days)) return "";
  if (days < 1) return "today";
  if (days === 1) return "yesterday";
  if (days < 30) return `${days} days ago`;
  if (days < 365) return `${Math.floor(days / 30)} months ago`;
  return `${Math.floor(days / 365)} years ago`;
}

function ProjectIcon({ url, size }: { url: string | null; size: string }) {
  const [src, setSrc] = useState("");
  useEffect(() => {
    let live = true;
    setSrc("");
    modrinthIcon(url).then((s) => live && setSrc(s));
    return () => {
      live = false;
    };
  }, [url]);
  return src ? (
    <img src={src} alt="" className={`${size} shrink-0 rounded-lg bg-night-900 object-cover`} />
  ) : (
    <div className={`${size} shrink-0 rounded-lg bg-night-700`} />
  );
}

export function Mods({ gameVersion }: { gameVersion: string }) {
  const [tab, setTab] = useState<Tab>("mod");
  const [openId, setOpenId] = useState<string | null>(null);
  const [installed, setInstalled] = useState<InstalledItem[]>([]);
  const [busy, setBusy] = useState<string | null>(null); // project being installed or removed
  const [error, setError] = useState("");

  useEffect(() => {
    if (!gameVersion) return;
    modrinthInstalled(gameVersion)
      .then(setInstalled)
      .catch((e) => setError(String(e)));
  }, [gameVersion]);

  async function install(projectId: string) {
    setBusy(projectId);
    setError("");
    try {
      setInstalled(await modrinthInstall(projectId, gameVersion));
    } catch (e) {
      setError(String(e));
    } finally {
      setBusy(null);
    }
  }

  async function remove(kind: ContentKind, projectId: string) {
    setBusy(projectId);
    setError("");
    try {
      setInstalled(await modrinthRemove(kind, gameVersion, projectId));
    } catch (e) {
      setError(String(e));
    } finally {
      setBusy(null);
    }
  }

  if (!gameVersion) {
    return <p className="text-moon-100/60">Pick a game version in the bar below first.</p>;
  }

  const actions = { installed, busy, install, remove };

  return (
    <div className="max-w-4xl space-y-4">
      <div className="flex items-baseline justify-between">
        <h1 className="text-2xl font-bold text-moon-50">Mods</h1>
        <span className="text-sm text-moon-100/50">from Modrinth, for {gameVersion}</span>
      </div>

      <div className="flex gap-1 border-b border-white/5">
        {TABS.map((t) => (
          <button
            key={t.id}
            onClick={() => {
              setTab(t.id);
              setOpenId(null);
            }}
            className={
              "-mb-px border-b-2 px-3 py-2 text-sm font-medium transition " +
              (t.id === tab ? "border-lantern-300 text-moon-50" : "border-transparent text-moon-100/60 hover:text-moon-100")
            }
          >
            {t.label}
            {t.id === "installed" && installed.length > 0 && (
              <span className="ml-1.5 text-moon-100/40">{installed.length}</span>
            )}
          </button>
        ))}
      </div>

      {error && <p className="text-sm text-red-300">{error}</p>}

      {openId ? (
        <ProjectPage id={openId} gameVersion={gameVersion} onBack={() => setOpenId(null)} onError={setError} {...actions} />
      ) : tab === "installed" ? (
        <InstalledList onOpen={setOpenId} {...actions} />
      ) : (
        <Browse key={tab} kind={tab} gameVersion={gameVersion} onOpen={setOpenId} onError={setError} {...actions} />
      )}
    </div>
  );
}

type Actions = {
  installed: InstalledItem[];
  busy: string | null;
  install: (projectId: string) => void;
  remove: (kind: ContentKind, projectId: string) => void;
};

function InstallButton({ projectId, kind, ...a }: Actions & { projectId: string; kind: ContentKind }) {
  const have = a.installed.some((i) => i.projectId === projectId);
  if (a.busy === projectId) {
    return (
      <button className={quiet} disabled>
        Working…
      </button>
    );
  }
  return have ? (
    <button className={quiet} disabled={a.busy !== null} onClick={() => a.remove(kind, projectId)}>
      Remove
    </button>
  ) : (
    <button className={primary} disabled={a.busy !== null} onClick={() => a.install(projectId)}>
      Install
    </button>
  );
}

function Browse({
  kind,
  gameVersion,
  onOpen,
  onError,
  ...a
}: Actions & { kind: ContentKind; gameVersion: string; onOpen: (id: string) => void; onError: (e: string) => void }) {
  const [query, setQuery] = useState("");
  const [sort, setSort] = useState<ModSort>("relevance");
  const [hits, setHits] = useState<ModHit[]>([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  // Which search the list is showing, so a late "Show more" answer for an old search is dropped.
  const current = useRef("");

  // Wait until typing pauses before searching.
  useEffect(() => {
    current.current = `${query}|${sort}`;
    let live = true;
    setLoading(true);
    const t = setTimeout(() => {
      modrinthSearch(query, kind, gameVersion, sort)
        .then((r) => {
          if (!live) return;
          setHits(r.hits);
          setTotal(r.total);
        })
        .catch((e) => live && onError(String(e)))
        .finally(() => live && setLoading(false));
    }, 300);
    return () => {
      live = false;
      clearTimeout(t);
    };
  }, [query, kind, gameVersion, sort, onError]);

  async function more() {
    const key = current.current;
    setLoading(true);
    try {
      const r = await modrinthSearch(query, kind, gameVersion, sort, hits.length);
      if (current.current !== key) return;
      setHits((h) => [...h, ...r.hits.filter((x) => !h.some((y) => y.projectId === x.projectId))]);
    } catch (e) {
      onError(String(e));
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="space-y-3">
      <div className="flex gap-2">
        <input
          className={input + " flex-1"}
          placeholder={`Search ${KIND_NAMES[kind].toLowerCase()}`}
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          maxLength={100}
        />
        <select className={input} value={sort} onChange={(e) => setSort(e.target.value as ModSort)}>
          {SORTS.map((s) => (
            <option key={s.id} value={s.id}>
              {s.label}
            </option>
          ))}
        </select>
      </div>

      <p className="text-xs text-moon-100/50">
        {loading && hits.length === 0 ? "Searching…" : `${total.toLocaleString("en")} results`}
        {kind === "shader" && " · Shaders need the Iris mod, which you can install from the Mods tab."}
      </p>

      <div className="space-y-2">
        {hits.map((h) => (
          <div key={h.projectId} className={card + " flex items-center gap-4 p-3"}>
            <button className="flex min-w-0 flex-1 items-center gap-4 text-left" onClick={() => onOpen(h.projectId)}>
              <ProjectIcon url={h.iconUrl} size="h-12 w-12" />
              <div className="min-w-0">
                <div className="truncate font-semibold text-moon-50">
                  {h.title} <span className="font-normal text-moon-100/50">by {h.author}</span>
                </div>
                <div className="line-clamp-1 text-sm text-moon-100/70">{h.description}</div>
                <div className="mt-0.5 text-xs text-moon-100/40">
                  {compact.format(h.downloads)} downloads · updated {ago(h.dateModified)}
                </div>
              </div>
            </button>
            <InstallButton projectId={h.projectId} kind={kind} {...a} />
          </div>
        ))}
      </div>

      {!loading && hits.length === 0 && <p className="text-sm text-moon-100/60">Nothing found for {gameVersion}.</p>}
      {hits.length < total && hits.length > 0 && (
        <button className={quiet + " w-full"} disabled={loading} onClick={more}>
          {loading ? "Loading…" : "Show more"}
        </button>
      )}
    </div>
  );
}

function ProjectPage({
  id,
  gameVersion,
  onBack,
  onError,
  ...a
}: Actions & { id: string; gameVersion: string; onBack: () => void; onError: (e: string) => void }) {
  const [page, setPage] = useState<ModProject | null>(null);

  useEffect(() => {
    let live = true;
    setPage(null);
    modrinthProject(id, gameVersion)
      .then((p) => live && setPage(p))
      .catch((e) => live && onError(String(e)));
    return () => {
      live = false;
    };
  }, [id, gameVersion, onError]);

  if (!page) {
    return (
      <div className="space-y-3">
        <button className={quiet} onClick={onBack}>
          ← Back
        </button>
        <p className="text-moon-100/60">Loading…</p>
      </div>
    );
  }

  const p = page.project;
  const have = a.installed.find((i) => i.projectId === p.id);

  return (
    <div className="space-y-4">
      <button className={quiet} onClick={onBack}>
        ← Back
      </button>
      <div className={card + " space-y-4 p-5"}>
        <div className="flex gap-4">
          <ProjectIcon url={p.iconUrl} size="h-20 w-20" />
          <div className="min-w-0 flex-1">
            <h2 className="text-xl font-bold text-moon-50">{p.title}</h2>
            <p className="mt-1 text-moon-100/80">{p.description}</p>
          </div>
        </div>

        <div className="grid grid-cols-3 gap-3 text-sm">
          <Stat label="Downloads" value={compact.format(p.downloads)} />
          <Stat label="Followers" value={compact.format(p.followers)} />
          <Stat label="Last update" value={ago(p.updated)} />
        </div>

        {p.categories.length > 0 && (
          <div className="flex flex-wrap gap-1.5">
            {p.categories.map((c) => (
              <span key={c} className="rounded-md bg-night-900 px-2 py-0.5 text-xs text-moon-100/70 ring-1 ring-white/5">
                {c}
              </span>
            ))}
          </div>
        )}

        <div className="flex flex-wrap items-center gap-3 border-t border-white/5 pt-4">
          {page.kind === null ? (
            <span className="text-sm text-moon-100/60">Moonvale can't install this type of project yet.</span>
          ) : page.compatible === null ? (
            <span className="text-sm text-moon-100/60">No build for {gameVersion} yet.</span>
          ) : (
            <>
              <InstallButton projectId={p.id} kind={page.kind} {...a} />
              {have && have.versionNumber !== page.compatible && a.busy === null && (
                <button className={primary} onClick={() => a.install(p.id)}>
                  Update to {page.compatible}
                </button>
              )}
              <span className="text-sm text-moon-100/50">
                {have ? `Installed: ${have.versionNumber}` : `Version ${page.compatible} for ${gameVersion}`}
              </span>
            </>
          )}
          {page.kind && (
            <button
              className={quiet + " ml-auto"}
              onClick={() => openModrinth(page.kind!, p.slug).catch((e) => onError(String(e)))}
            >
              Open on Modrinth ↗
            </button>
          )}
        </div>
        {page.kind === "shader" && (
          <p className="text-xs text-moon-100/50">Shaders need the Iris mod. Install it from the Mods tab.</p>
        )}
      </div>
    </div>
  );
}

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-lg bg-night-900 px-3 py-2 ring-1 ring-white/5">
      <div className="text-xs text-moon-100/50">{label}</div>
      <div className="font-semibold text-moon-50">{value}</div>
    </div>
  );
}

function InstalledList({ onOpen, ...a }: Actions & { onOpen: (id: string) => void }) {
  if (a.installed.length === 0) {
    return <p className="text-sm text-moon-100/60">Nothing installed for this version yet.</p>;
  }
  return (
    <div className="space-y-5">
      {(["mod", "resourcepack", "shader"] as ContentKind[]).map((kind) => {
        const items = a.installed.filter((i) => i.kind === kind);
        if (items.length === 0) return null;
        return (
          <section key={kind} className="space-y-2">
            <h2 className="text-sm font-semibold text-moon-100/70">{KIND_NAMES[kind]}</h2>
            {items.map((i) => (
              <div key={i.projectId} className={card + " flex items-center gap-4 p-3"}>
                <button className="flex min-w-0 flex-1 items-center gap-4 text-left" onClick={() => onOpen(i.projectId)}>
                  <ProjectIcon url={i.iconUrl} size="h-10 w-10" />
                  <div className="min-w-0">
                    <div className="truncate font-semibold text-moon-50">{i.title}</div>
                    <div className="truncate text-xs text-moon-100/50">
                      {i.versionNumber}
                      {i.dependency && " · needed by another mod"}
                    </div>
                  </div>
                </button>
                <InstallButton projectId={i.projectId} kind={i.kind} {...a} />
              </div>
            ))}
          </section>
        );
      })}
      {a.installed.some((i) => i.kind !== "mod") && (
        <p className="text-xs text-moon-100/50">
          Resource packs and shaders are shared by all versions. Turn them on in the game's options.
        </p>
      )}
    </div>
  );
}
