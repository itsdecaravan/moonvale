export function Settings({ ramMb, onRamChange }: { ramMb: number; onRamChange: (mb: number) => void }) {
  return (
    <div className="max-w-xl space-y-6">
      <h1 className="text-2xl font-bold text-moon-50">Settings</h1>

      <div className="rounded-xl bg-night-800/70 p-5 ring-1 ring-white/5">
        <div className="flex items-baseline justify-between">
          <label htmlFor="ram" className="font-semibold text-moon-50">
            Memory (RAM)
          </label>
          <span className="font-mono text-glow-200">{(ramMb / 1024).toFixed(1)} GB</span>
        </div>
        <input
          id="ram"
          type="range"
          min={1024}
          max={16384}
          step={512}
          value={ramMb}
          onChange={(e) => onRamChange(Number(e.target.value))}
          className="mt-4 w-full accent-glow-300"
        />
        <p className="mt-2 text-sm text-moon-100/50">
          4 GB is plenty for vanilla. Big modpacks may want 6–8 GB.
        </p>
      </div>
    </div>
  );
}
