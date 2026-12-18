import icon from "../assets/moonvale-icon.png";

export type Page = "home" | "versions" | "mods" | "settings";

const items: { id: Page; label: string; glyph: string }[] = [
  { id: "home", label: "Home", glyph: "☾" },
  { id: "versions", label: "Versions", glyph: "◫" },
  { id: "mods", label: "Mods", glyph: "✦" },
  { id: "settings", label: "Settings", glyph: "⚙" },
];

export function Sidebar({ page, onNavigate }: { page: Page; onNavigate: (p: Page) => void }) {
  return (
    <aside className="flex w-56 shrink-0 flex-col border-r border-white/5 bg-night-900/80 px-3 py-5">
      <div className="mb-8 flex items-center gap-3 px-2">
        <img src={icon} alt="" className="h-10 w-10 rounded-xl shadow-lg shadow-glow-400/20" />
        <div>
          <div className="text-lg font-bold tracking-wide text-moon-50">Moonvale</div>
          <div className="text-xs text-glow-300/70">Client</div>
        </div>
      </div>

      <nav className="flex flex-col gap-1">
        {items.map((item) => {
          const active = item.id === page;
          return (
            <button
              key={item.id}
              onClick={() => onNavigate(item.id)}
              className={
                "flex items-center gap-3 rounded-lg px-3 py-2.5 text-left text-sm font-medium transition " +
                (active
                  ? "bg-glow-400/20 text-moon-50 ring-1 ring-glow-400/40"
                  : "text-moon-100/60 hover:bg-white/5 hover:text-moon-100")
              }
            >
              <span className="w-5 text-center text-base">{item.glyph}</span>
              {item.label}
            </button>
          );
        })}
      </nav>

      <div className="mt-auto px-2 text-xs text-moon-100/30">v0.1.0 · early build</div>
    </aside>
  );
}
