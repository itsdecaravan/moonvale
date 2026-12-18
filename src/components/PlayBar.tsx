import type { GameVersion } from "../lib/launcher";

type Props = {
  versions: GameVersion[];
  selected: string;
  onSelect: (id: string) => void;
  onPlay: () => void;
  launching: boolean;
  status: string;
};

export function PlayBar({ versions, selected, onSelect, onPlay, launching, status }: Props) {
  return (
    <div className="flex items-center gap-4 border-t border-white/5 bg-night-900/90 px-6 py-4 backdrop-blur">
      <div className="flex items-center gap-3">
        <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-night-700 text-lg">☺</div>
        <div>
          <div className="text-sm font-semibold text-moon-50">Not signed in</div>
          <div className="text-xs text-moon-100/50">Offline mode</div>
        </div>
      </div>

      <div className="mx-4 min-w-0 flex-1 truncate text-sm text-moon-100/60">{status}</div>

      <select
        value={selected}
        onChange={(e) => onSelect(e.target.value)}
        className="rounded-lg border border-white/10 bg-night-800 px-3 py-2.5 text-sm text-moon-100 outline-none focus:border-glow-400"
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
        className="rounded-xl bg-gradient-to-b from-glow-300 to-glow-400 px-12 py-3 text-lg font-extrabold tracking-wider text-night-950 shadow-lg shadow-glow-400/30 transition hover:brightness-110 active:scale-[0.98] disabled:cursor-wait disabled:opacity-60"
      >
        {launching ? "LAUNCHING…" : "PLAY"}
      </button>
    </div>
  );
}
