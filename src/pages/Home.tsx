import { Hero } from "../components/Hero";

// Placeholder news. Later this can be loaded from your website or a JSON file on GitHub.
const news = [
  { tag: "New", title: "⚡ FPS boost", body: "One click runs the game with Sodium, Lithium and FerriteCore. Toggle it next to Play." },
  { tag: "Coming soon", title: "Microsoft login", body: "Built and tested — switching on as soon as Mojang approves Moonvale." },
  { tag: "Community", title: "Join the Discord", body: "Report bugs, suggest features and hang out with the team." },
];

export function Home({ player }: { player: string | null }) {
  return (
    <div className="space-y-6">
      <Hero player={player} />
      <section>
        <h2 className="mb-3 text-sm font-semibold uppercase tracking-widest text-moon-100/50">News</h2>
        <div className="grid grid-cols-3 gap-4">
          {news.map((n) => (
            <article
              key={n.title}
              className="rounded-xl bg-night-800/70 p-5 ring-1 ring-white/5 transition hover:ring-lantern-400/40"
            >
              <span className="rounded-md bg-lantern-400/20 px-2 py-0.5 text-xs font-semibold text-lantern-200">{n.tag}</span>
              <h3 className="mt-3 font-bold text-moon-50">{n.title}</h3>
              <p className="mt-1 text-sm text-moon-100/60">{n.body}</p>
            </article>
          ))}
        </div>
      </section>
    </div>
  );
}
