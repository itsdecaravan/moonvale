// Launcher colour themes. Each one swaps the colour variables from index.css,
// so every component follows without changes.

export type ThemeId = "forest" | "lake" | "ember" | "frost" | "amethyst";

export const themes: { id: ThemeId; name: string; text: string }[] = [
  { id: "forest", name: "Forest Night", text: "Pine greens and lantern light" },
  { id: "lake", name: "Midnight Lake", text: "Deep blues and still water" },
  { id: "ember", name: "Ember Hollow", text: "Warm wood and campfire" },
  { id: "frost", name: "Frost", text: "Cold slate and ice" },
  { id: "amethyst", name: "Amethyst Dusk", text: "Violet sky after sunset" },
];

export const isTheme = (v: unknown): v is ThemeId => themes.some((t) => t.id === v);
