import { Icon, type IconName } from "./Icon";
import { Logo } from "./Logo";

export type Page = "home" | "versions" | "mods" | "cosmetics" | "settings";

const items: { id: Page; label: string; icon: IconName }[] = [
  { id: "home", label: "Home", icon: "home" },
  { id: "versions", label: "Versions", icon: "versions" },
  { id: "mods", label: "Mods", icon: "mods" },
  { id: "cosmetics", label: "Cosmetics", icon: "cosmetics" },
  { id: "settings", label: "Settings", icon: "settings" },
];

export function Sidebar({ page, onNavigate }: { page: Page; onNavigate: (p: Page) => void }) {
  return (
    <aside className="flex w-56 shrink-0 flex-col border-r border-white/5 bg-night-900/80 px-3 py-5">
      <div className="mb-8 flex items-center gap-3 px-2">
        <Logo className="h-10 w-10" />
        <div>
          <div className="text-lg font-bold tracking-wide text-moon-50">Moonvale</div>
          <div className="text-xs text-lantern-300/70">Client</div>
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
                  ? "bg-lantern-400/20 text-moon-50 ring-1 ring-lantern-400/40"
                  : "text-moon-100/60 hover:bg-white/5 hover:text-moon-100")
              }
            >
              <Icon name={item.icon} className={"h-[18px] w-[18px] " + (active ? "text-lantern-300" : "")} />
              {item.label}
            </button>
          );
        })}
      </nav>

      <div className="mt-auto px-2 text-xs text-moon-100/30">v0.1.0 · early build</div>
    </aside>
  );
}
