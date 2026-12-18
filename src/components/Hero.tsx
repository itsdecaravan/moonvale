// The banner at the top of the home page: the Moonvale scene (moon over a blocky valley).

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

export function Hero() {
  return (
    <div className="relative h-[280px] overflow-hidden rounded-2xl ring-1 ring-white/5">
      <svg viewBox={`0 0 960 ${H}`} preserveAspectRatio="xMidYMax slice" className="absolute inset-0 h-full w-full">
        <defs>
          <linearGradient id="hero-sky" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0" stopColor="#0a0f2c" />
            <stop offset="0.6" stopColor="#241a5e" />
            <stop offset="1" stopColor="#5b3a9e" />
          </linearGradient>
          <radialGradient id="hero-glow">
            <stop offset="0" stopColor="#c9b8ff" stopOpacity="0.45" />
            <stop offset="1" stopColor="#9f87ff" stopOpacity="0" />
          </radialGradient>
          <mask id="hero-crescent">
            <rect width="960" height={H} fill="#000" />
            <circle cx="720" cy="110" r="70" fill="#fff" />
            <circle cx="752" cy="88" r="62" fill="#000" />
          </mask>
        </defs>
        <rect width="960" height={H} fill="url(#hero-sky)" />
        {stars.map(([x, y], i) => (
          <circle key={i} cx={x} cy={y} r={i % 3 === 0 ? 2 : 1.3} fill="#fff" opacity={0.5 + (i % 4) * 0.12} />
        ))}
        <circle cx="720" cy="110" r="140" fill="url(#hero-glow)" />
        <rect width="960" height={H} fill="#fffaf0" mask="url(#hero-crescent)" />
        <polygon points={skyline(back)} fill="#2b1f66" />
        <polygon points={skyline(front)} fill="#160f3d" />
        {front.map((h, i) => (
          <rect key={i} x={i * B} y={H - h * step} width={B} height="5" fill="#9f87ff" />
        ))}
      </svg>

      <div className="relative flex h-full flex-col justify-center px-10 pb-16">
        <div className="text-sm font-semibold uppercase tracking-[0.3em] text-glow-200/80">Welcome back</div>
        <h1 className="mt-2 text-5xl font-extrabold text-moon-50 drop-shadow-lg">Moonvale</h1>
        <p className="mt-3 max-w-sm text-moon-100/70">
          A fast, lightweight Minecraft client. Pick a version below and press Play.
        </p>
      </div>
    </div>
  );
}
