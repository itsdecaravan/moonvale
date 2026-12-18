import type { GameVersion, Progress } from "../lib/launcher";

type Props = {
  username: string;
  signedIn: boolean;
  fpsBoost: boolean;
  onFpsBoostChange: (v: boolean) => void;
  onAccountClick: () => void;
  versions: GameVersion[];
  selected: string;
  onSelect: (id: string) => void;
  onPlay: () => void;
  launching: boolean;
  status: string;
  progress: Progress | null;
};

export function PlayBar({ username, signedIn, fpsBoost, onFpsBoostChange, onAccountClick, versions, selected, onSelect, onPlay, launching, status, progress }: Props) {
  const pct = progress && progress.total > 0 ? Math.round((progress.done / progress.total) * 100) : null;

  return (
    <div className="relative border-t border-white/5 bg-night-900/90 backdrop-blur">
      {launching && (
        <div className="absolute inset-x-0 top-0 h-1 bg-night-700">
          <div
            className="h-full bg-lantern-300 transition-[width] duration-200"
            style={{ width: `${pct ?? 5}%` }}
          />
        </div>
      )}

      <div className="flex items-center gap-4 px-6 py-4">
        <button
          onClick={onAccountClick}
          title={signedIn ? "Account settings" : "Sign in"}
          className="flex items-center gap-3 rounded-lg p-1 pr-3 text-left transition hover:bg-white/5"
        >
          <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-night-700 text-lg font-bold text-lantern-200">
            {username.charAt(0).toUpperCase() || "?"}
          </div>
          <div>
            <div className="text-sm font-semibold text-moon-50">{username}</div>
            <div className="text-xs text-moon-100/50">{signedIn ? "Microsoft account" : "Not signed in"}</div>
          </div>
        </button>

        <div className="mx-4 min-w-0 flex-1 truncate text-sm text-moon-100/60">
          {launching && progress ? (
            <>
              {progress.stage}
              {pct !== null && (
                <span className="ml-2 font-mono text-lantern-200">
                  {progress.done}/{progress.total} · {pct}%
                </span>
              )}
            </>
          ) : (
            status
          )}
        </div>

        <button
          onClick={() => onFpsBoostChange(!fpsBoost)}
          disabled={launching}
          title="Fabric + Sodium, Lithium and FerriteCore"
          className={
            "rounded-lg border px-3 py-2.5 text-sm font-semibold transition " +
            (fpsBoost
              ? "border-lantern-400/60 bg-lantern-400/15 text-lantern-200"
              : "border-white/10 bg-night-800 text-moon-100/50 hover:text-moon-100")
          }
        >
          ⚡ FPS boost {fpsBoost ? "on" : "off"}
        </button>

        <select
          value={selected}
          onChange={(e) => onSelect(e.target.value)}
          disabled={launching}
          className="max-w-40 rounded-lg border border-white/10 bg-night-800 px-3 py-2.5 text-sm text-moon-100 outline-none focus:border-lantern-400"
        >
          {versions.map((v) => (
            <option key={v.id} value={v.id}>
              {v.id}
              {v.kind === "snapshot" ? " (snapshot)" : ""}
            </option>
          ))}
        </select>

        <button
          onClick={onPlay}
          disabled={launching || !selected}
          className="rounded-xl bg-lantern-300 hover:bg-lantern-200 px-12 py-3 text-lg font-extrabold tracking-wider text-night-950 transition hover:brightness-110 active:scale-[0.98] disabled:cursor-wait disabled:opacity-60"
        >
          {launching ? "LAUNCHING…" : "PLAY"}
        </button>
      </div>
    </div>
  );
}
