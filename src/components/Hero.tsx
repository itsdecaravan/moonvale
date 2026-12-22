// The banner at the top of the home page: the Moonvale scene (moon over a blocky valley).
// Colours come from the theme variables, so the scene changes with the theme.

const B = 40; // block width
const back = [7, 6, 6, 5, 5, 4, 4, 3, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 6, 6, 5, 5, 6, 7];
const front = [4, 4, 3, 3, 2, 2, 2, 1, 1, 1, 1, 2, 2, 3, 3, 4, 4, 3, 3, 2, 2, 3, 4, 4];
const H = 280;
const step = 12;

function skyline(heights: number[]) {
  const pts: string[] = [`0,${H}`];
  heights.forEach((h, i) => {
    const y = H - h * step;
    pts.push(`${i * B},${y}`, `${(i + 1) * B},${y}`);
  });
  pts.push(`${heights.length * B},${H}`);
  return pts.join(" ");
}

const stars = [
  [60, 40], [140, 90], [210, 30], [300, 70], [380, 25], [470, 60], [690, 35], [760, 85],
  [830, 40], [900, 75], [520, 110], [610, 20], [40, 130], [870, 130], [330, 140],
];

export function Hero({ player }: { player: string | null }) {
  return (
    <div className="relative h-[280px] overflow-hidden rounded-2xl ring-1 ring-white/5">
      <svg viewBox={`0 0 960 ${H}`} preserveAspectRatio="xMidYMax slice" className="absolute inset-0 h-full w-full">
        <defs>
          <linearGradient id="hero-sky" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0" style={{ stopColor: "var(--color-night-900)" }} />
            <stop offset="0.6" style={{ stopColor: "var(--color-night-800)" }} />
            <stop offset="1" style={{ stopColor: "var(--color-night-600)" }} />
          </linearGradient>
          <radialGradient id="hero-glow">
            <stop offset="0" stopOpacity="0.16" style={{ stopColor: "var(--color-moon-50)" }} />
            <stop offset="1" stopOpacity="0" style={{ stopColor: "var(--color-moon-50)" }} />
          </radialGradient>
          <mask id="hero-crescent">
            <rect width="960" height={H} fill="#000" />
            <circle cx="720" cy="110" r="70" fill="#fff" />
            <circle cx="752" cy="88" r="62" fill="#000" />
          </mask>
        </defs>
        <rect width="960" height={H} fill="url(#hero-sky)" />
        {stars.map(([x, y], i) => (
          <circle key={i} cx={x} cy={y} r={i % 3 === 0 ? 2 : 1.3} style={{ fill: "var(--color-moon-50)" }} opacity={0.5 + (i % 4) * 0.12} />
        ))}
        <circle cx="720" cy="110" r="140" fill="url(#hero-glow)" />
        <rect width="960" height={H} style={{ fill: "var(--color-moon-50)" }} mask="url(#hero-crescent)" />
        <polygon points={skyline(back)} style={{ fill: "var(--color-night-700)" }} />
        <polygon points={skyline(front)} style={{ fill: "var(--color-night-900)" }} />
        {front.map((h, i) => (
          <rect key={i} x={i * B} y={H - h * step} width={B} height="5" style={{ fill: "var(--color-moss-500)" }} />
        ))}
      </svg>

      <div className="relative flex h-full flex-col justify-center px-10 pb-16">
        <div className="text-sm font-semibold uppercase tracking-[0.3em] text-lantern-200/80">
          {player ? "Welcome back" : "Welcome to Moonvale"}
        </div>
        <h1 className="mt-2 -mb-2 truncate pb-2 text-5xl font-extrabold text-moon-50">{player ?? "Sign in to play"}</h1>
        <p className="mt-3 max-w-sm text-moon-100/70">
          A fast launcher for Minecraft: Java Edition. Pick a version below and press Play.
        </p>
      </div>
    </div>
  );
}
