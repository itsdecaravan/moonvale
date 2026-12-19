// Small line icons for the sidebar. All drawn on a 24×24 grid with the same stroke,
// in the current text colour, so they match each other and follow the theme.

const paths = {
  home: "M3 10.5 12 3l9 7.5M5 9v12h5v-6h4v6h5V9",
  versions: "M12 3 2 8l10 5 10-5-10-5zM2 13l10 5 10-5M2 17.5l10 5 10-5",
  mods: "M21 8 12 3 3 8v8l9 5 9-5V8zM3 8l9 5 9-5M12 13v8",
  cosmetics: "M9 3 4 5.5 2 10l3 1.5 1.5-1.5V21h11V10l1.5 1.5L22 10l-2-4.5L15 3c0 1.7-1.3 3-3 3S9 4.7 9 3z",
  settings: "M4 6h9M17 6h3M4 12h3M11 12h9M4 18h11M19 18h1M15 4v4M9 10v4M17 16v4",
} as const;

export type IconName = keyof typeof paths;

export function Icon({ name, className = "h-5 w-5" }: { name: IconName; className?: string }) {
  return (
    <svg
      viewBox="0 0 24 24"
      className={className}
      fill="none"
      stroke="currentColor"
      strokeWidth={1.75}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d={paths[name]} />
    </svg>
  );
}
