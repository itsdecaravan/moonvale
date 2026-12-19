// The Moonvale mark: a crescent moon over blocky hills (same design as the website's icon).
// Drawn with the theme's colours, so it always matches the chosen theme.

export function Logo({ className = "" }: { className?: string }) {
  return (
    <svg viewBox="0 0 64 64" className={className} aria-hidden="true">
      <defs>
        <mask id="logo-crescent">
          <rect width="64" height="64" fill="#fff" />
          <circle cx="40" cy="24" r="15" fill="#000" />
        </mask>
        <clipPath id="logo-round">
          <rect width="64" height="64" rx="14" />
        </clipPath>
      </defs>
      <g clipPath="url(#logo-round)">
        <rect width="64" height="64" style={{ fill: "var(--color-night-800)" }} />
        <circle cx="30" cy="30" r="17" mask="url(#logo-crescent)" style={{ fill: "var(--color-moon-50)" }} />
        <circle cx="49" cy="14" r="2" style={{ fill: "var(--color-lantern-300)" }} />
        <path d="M0 50h12v-4h12v6h14v-8h12v4h14v16H0z" style={{ fill: "var(--color-moss-500)" }} />
        <path d="M0 54h12v-4h12v6h14v-8h12v4h14v12H0z" style={{ fill: "var(--color-night-950)" }} />
      </g>
    </svg>
  );
}
