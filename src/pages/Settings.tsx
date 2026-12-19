import { AccountCard } from "../components/AccountCard";
import type { Profile } from "../lib/launcher";
import { themes, type ThemeId } from "../lib/themes";

type Props = {
  account: Profile | null;
  onAccountChange: (account: Profile | null) => void;
  offlineAllowed: boolean;
  ramMb: number;
  onRamChange: (mb: number) => void;
  username: string;
  onUsernameChange: (name: string) => void;
  fpsBoost: boolean;
  onFpsBoostChange: (v: boolean) => void;
  showSnapshots: boolean;
  onShowSnapshotsChange: (v: boolean) => void;
  theme: ThemeId;
  onThemeChange: (t: ThemeId) => void;
};

const card = "rounded-xl bg-night-800/70 p-5 ring-1 ring-white/5";
const validName = (n: string) => /^[A-Za-z0-9_]{3,16}$/.test(n);

export function Settings(p: Props) {
  return (
    <div className="max-w-xl space-y-4">
      <h1 className="text-2xl font-bold text-moon-50">Settings</h1>

      <AccountCard account={p.account} onChange={p.onAccountChange} />

      <div className={card}>
        <div className="font-semibold text-moon-50">Theme</div>
        <div className="mt-3 grid grid-cols-2 gap-2">
          {themes.map((t) => {
            const active = t.id === p.theme;
            return (
              <button
                key={t.id}
                onClick={() => p.onThemeChange(t.id)}
                aria-pressed={active}
                className={
                  "flex items-center gap-3 rounded-lg px-3 py-2.5 text-left transition " +
                  (active ? "bg-lantern-400/20 ring-1 ring-lantern-400/50" : "bg-night-900 ring-1 ring-white/5 hover:ring-white/15")
                }
              >
                {/* data-theme here makes the swatch use that theme's colours, not the current one */}
                <span data-theme={t.id} className="flex shrink-0 overflow-hidden rounded-md ring-1 ring-white/10">
                  <span className="h-7 w-3 bg-night-800" />
                  <span className="h-7 w-3 bg-moss-500" />
                  <span className="h-7 w-3 bg-lantern-300" />
                </span>
                <span className="min-w-0">
                  <span className="block text-sm font-medium text-moon-50">{t.name}</span>
                  <span className="block truncate text-xs text-moon-100/50">{t.text}</span>
                </span>
              </button>
            );
          })}
        </div>
      </div>

      {p.offlineAllowed && !p.account && (
        <div className={card}>
          <label htmlFor="username" className="font-semibold text-moon-50">
            Offline username (dev)
          </label>
          <input
            id="username"
            value={p.username}
            maxLength={16}
            onChange={(e) => p.onUsernameChange(e.target.value)}
            className="mt-3 w-full rounded-lg border border-white/10 bg-night-900 px-3 py-2 text-moon-100 outline-none focus:border-lantern-400"
          />
          <p
            className={
              "mt-2 text-sm " +
              (validName(p.username) ? "text-moon-100/50" : "text-red-300")
            }
          >
            3–16 letters, numbers or _. Development builds only — release builds
            require Microsoft sign-in.
          </p>
        </div>
      )}

      <div className={card}>
        <div className="flex items-baseline justify-between">
          <label htmlFor="ram" className="font-semibold text-moon-50">
            Memory (RAM)
          </label>
          <span className="font-mono text-lantern-200">
            {(p.ramMb / 1024).toFixed(1)} GB
          </span>
        </div>
        <input
          id="ram"
          type="range"
          min={1024}
          max={16384}
          step={512}
          value={p.ramMb}
          onChange={(e) => p.onRamChange(Number(e.target.value))}
          className="mt-4 w-full accent-lantern-300"
        />
        <p className="mt-2 text-sm text-moon-100/50">
          4 GB is plenty for vanilla. Big modpacks may want 6–8 GB. Moonvale
          adds tuned garbage-collector flags automatically to cut lag spikes.
        </p>
      </div>

      <label className={card + " flex cursor-pointer items-center justify-between gap-6"}>
        <span>
          <span className="font-semibold text-moon-50">FPS boost</span>
          <span className="block text-sm text-moon-100/50">
            Runs the game on Fabric with Sodium (rendering), Lithium (game logic) and FerriteCore (memory). Often
            doubles FPS. Needs 1.14 or newer — older versions start normally.
          </span>
        </span>
        <input
          type="checkbox"
          checked={p.fpsBoost}
          onChange={(e) => p.onFpsBoostChange(e.target.checked)}
          className="h-5 w-5 shrink-0 accent-lantern-300"
        />
      </label>

      <label
        className={card + " flex cursor-pointer items-center justify-between"}
      >
        <span>
          <span className="font-semibold text-moon-50">Show snapshots</span>
          <span className="block text-sm text-moon-100/50">
            Unstable test versions from Mojang
          </span>
        </span>
        <input
          type="checkbox"
          checked={p.showSnapshots}
          onChange={(e) => p.onShowSnapshotsChange(e.target.checked)}
          className="h-5 w-5 accent-lantern-300"
        />
      </label>
    </div>
  );
}
