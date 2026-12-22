package gg.moonvale.cosmetics;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

import static gg.moonvale.cosmetics.Ui.*;

/**
 * The in-game Moonvale menu (Right Shift). A centred panel with a search box, category tabs and a
 * grid of mod cards. Each card has a switch, and a gear that opens the mod's settings.
 * The world stays visible behind it. Esc goes back from a settings page, and closes the menu.
 */
public class MoonvaleScreen extends Screen {
    private static final int PAD = 12, HEADER_H = 32, SWATCH = 14;
    private static final int CARD_W = 104, CARD_H = 60, GAP = 6;

    private enum Kind { OUTLINE, COSMETICS, SOON }

    private record Mod(String name, String category, String icon, Kind kind, String about) {}

    private static final String[] CATEGORIES = {"All", "Visual", "World", "Cosmetics"};
    private static final List<Mod> MODS = List.of(
            new Mod("Block Outline", "Visual", "outline", Kind.OUTLINE, "Colour, thickness, glow and fill for the box around the block you look at"),
            new Mod("Cosmetics", "Cosmetics", "cape", Kind.COSMETICS, "Moonvale capes, hats and wings. Pick yours in the Moonvale launcher."),
            new Mod("Player Outline", "Visual", "person", Kind.SOON, "A glowing outline around your own character"),
            new Mod("Auras", "Cosmetics", "aura", Kind.SOON, "Streaks of light that circle your character"),
            new Mod("Atmosphere", "World", "sky", Kind.SOON, "Sky colours, haze, aurora and stardust"));

    // what's open; static so the menu reopens where you left it
    private static boolean settingsOpen = false;
    private static String category = "All";

    private final MoonvaleSettings s = MoonvaleSettings.get();
    private int px, py, pw, ph, cardW;
    private Ui.Field search;
    private final List<Card> cards = new ArrayList<>();
    private final List<Gear> gears = new ArrayList<>();
    private int colourLabelY, previewX, previewY, previewS;
    private Ui.Field hex;

    /** where Esc on the grid goes back to (the HUD editor), or null to close */
    private final Screen parent;

    public MoonvaleScreen(Screen parent) {
        super(Component.literal("Moonvale"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        pw = Math.min(width - 16, 3 * CARD_W + 2 * GAP + 2 * PAD);
        ph = Math.min(height - 16, 204);
        cardW = Math.min(CARD_W, (pw - 2 * PAD - 2 * GAP) / 3); // always three in a row, also in a small window
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        cards.clear();
        gears.clear();
        hex = null;
        String query = search != null ? search.getValue() : ""; // keep the search when the window is resized
        search = null;
        if (settingsOpen) initSettings();
        else initGrid(query);
    }

    // ---------- the grid of mods ----------

    private void initGrid(String query) {
        search = new Ui.Field(px + pw - PAD - 110, py + 9, 110, 17, "Search mods", "Search mods", true);
        search.setMaxLength(30);
        search.setValue(query);
        search.setResponder(t -> layoutCards());
        addRenderableWidget(search);

        int tx = px + PAD;
        for (String c : CATEGORIES) {
            Tab t = new Tab(tx, py + HEADER_H, c);
            addRenderableWidget(t);
            tx += t.getWidth() + 4;
        }
        // gears first, so a click on a gear isn't taken by the card under it
        for (Mod m : MODS) {
            if (m.kind == Kind.OUTLINE) gears.add(addRenderableWidget(new Gear(m)));
        }
        for (Mod m : MODS) {
            Gear gear = gears.stream().filter(x -> x.mod == m).findFirst().orElse(null);
            cards.add(addRenderableWidget(new Card(m, gear)));
        }
        layoutCards();
    }

    /** Place the cards that match the tab and search, in rows. */
    private void layoutCards() {
        String q = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        int cols = 3;
        int top = py + HEADER_H + 22, i = 0;
        for (Card c : cards) {
            boolean show = (category.equals("All") || c.mod.category.equals(category))
                    && (q.isEmpty() || c.mod.name.toLowerCase(Locale.ROOT).contains(q));
            c.visible = show && top + (i / cols) * (CARD_H + GAP) + CARD_H <= py + ph - 18;
            if (show) {
                c.setX(px + PAD + (i % cols) * (cardW + GAP));
                c.setY(top + (i / cols) * (CARD_H + GAP));
                i++;
            }
        }
        for (Gear g : gears) {
            Card owner = cards.stream().filter(c -> c.mod == g.mod).findFirst().orElse(null);
            g.visible = owner != null && owner.visible;
            if (owner != null) {
                g.setX(owner.getX() + cardW - 20);
                g.setY(owner.getY() + 6);
            }
        }
    }

    // ---------- the Block Outline settings page ----------

    private void initSettings() {
        addRenderableWidget(new Back(px + PAD - 3, py + 9));
        previewS = Math.min(118, ph - HEADER_H - 30);
        previewX = px + PAD;
        previewY = py + HEADER_H + 4;
        int x = px + PAD + previewS + 14, w = px + pw - PAD - x;
        int y = py + HEADER_H + 2;

        addRenderableWidget(new Toggle(x, y, w, "Enabled", () -> s.outlineOn, () -> s.outlineOn = !s.outlineOn, () -> true));
        y += 17;
        colourLabelY = y + 2;
        y += 13;
        int n = MoonvaleSettings.CUSTOM + 1;
        int gap = Math.max(2, (w - n * SWATCH) / (n - 1));
        for (int i = 0; i < n; i++) addRenderableWidget(new Swatch(x + i * (SWATCH + gap), y, i));
        y += SWATCH + 6;
        if (s.outlineColor == MoonvaleSettings.CUSTOM) {
            hex = new Ui.Field(x + 24, y - 1, 62, 15, "Hex colour", "#55FFFF", false);
            hex.setMaxLength(7);
            hex.setFilter(t -> t.matches("#?[0-9A-Fa-f]{0,6}"));
            hex.setValue(String.format("#%06X", s.customColor));
            hex.setResponder(t -> {
                String h = t.startsWith("#") ? t.substring(1) : t;
                if (h.length() == 6) s.customColor = Integer.parseInt(h, 16);
            });
            addRenderableWidget(hex);
            y += 19;
        }
        BooleanSupplier on = () -> s.outlineOn;
        addRenderableWidget(new Slider(x, y, w, "Thickness", 1, 8, s.outlinePx,
                v -> Math.round(v) + " px", v -> s.outlinePx = (int) Math.round(v), on));
        y += 21;
        addRenderableWidget(new Slider(x, y, w, "Glow", 0, 100, s.outlineGlow,
                v -> Math.round(v) + "%", v -> s.outlineGlow = (int) Math.round(v), on));
        y += 21;
        addRenderableWidget(new Toggle(x, y, w, "Fill", () -> s.outlineFill, () -> s.outlineFill = !s.outlineFill, on));
        y += 17;
        addRenderableWidget(new Slider(x, y, w, "Fill opacity", 5, 60, s.fillOpacity,
                v -> Math.round(v) + "%", v -> s.fillOpacity = (int) Math.round(v), () -> s.outlineOn && s.outlineFill));
    }

    // ---------- drawing ----------

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        // A light dim, no blur: the world stays visible so outline changes show live.
        g.fill(0, 0, width, height, DIM);
        framed(g, px, py, pw, ph, 10, PANEL, BORDER);
        if (settingsOpen) box(g, previewX, previewY, previewS, previewS, 8, FIELD);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        int foot = py + ph - 13;
        if (settingsOpen) {
            title(g, "Block outline", px + PAD + 16, py + 12, TEXT);
            Preview.draw(g, previewX, previewY, previewS, previewS, s);
            int x = px + PAD + previewS + 14;
            text(g, "Colour", x, colourLabelY, s.outlineOn ? TEXT : MUTED);
            String name = s.outlineColorName();
            text(g, name, px + pw - PAD - Ui.width(name), colourLabelY, s.outlineOn ? GOLD : MUTED);
            if (hex != null) text(g, "Hex", x, hex.getY() + 5, LABEL);
            text(g, "Esc to go back", px + PAD, foot, MUTED);
        } else {
            icon(g, "moon", 14, px + PAD, py + 10, GOLD);
            title(g, "Moonvale", px + PAD + 19, py + 12, TEXT);
            // the line at the bottom explains the mod under the mouse
            String line = parent != null ? "Esc to go back" : "Esc to close";
            boolean any = false;
            for (Card c : cards) {
                any |= c.visible;
                if (c.visible && c.isHoveredOrFocused()) line = c.mod.about;
            }
            if (!any) text(g, "No mods match.", px + PAD, py + HEADER_H + 28, MUTED);
            text(g, fit(line, pw - 2 * PAD), px + PAD, foot, MUTED);
        }
    }

    @Override
    public void onClose() {
        if (settingsOpen) {
            settingsOpen = false;
            rebuildWidgets();
        } else {
            minecraft.setScreen(parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        s.save();
    }

    // ---------- widgets ----------

    /** Base for our flat buttons: no vanilla sprite, plain narration. */
    public abstract static class Flat extends AbstractButton {
        public Flat(int x, int y, int w, int h, String label) {
            super(x, y, w, h, Component.literal(label));
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }

    private class Tab extends Flat {
        private final String name;

        Tab(int x, int y, String name) {
            super(x, y, Ui.width(name) + 14, 16, name);
            this.name = name;
        }

        @Override
        public void onPress(InputWithModifiers input) {
            category = name;
            layoutCards();
        }

        @Override
        protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float delta) {
            boolean open = category.equals(name);
            if (open || isHoveredOrFocused()) box(g, getX(), getY(), width, height, 7, open ? RAISED : CARD);
            centered(g, name, getX() + width / 2, getY() + 5, open ? TEXT : LABEL);
        }
    }

    private class Card extends Flat {
        final Mod mod;
        /** drawn here, because the gear button itself is under the card */
        private final Gear gear;

        Card(Mod mod, Gear gear) {
            super(0, 0, cardW, CARD_H, mod.name);
            this.mod = mod;
            this.gear = gear;
        }

        private boolean on() {
            return switch (mod.kind) {
                case OUTLINE -> s.outlineOn;
                case COSMETICS -> MoonvaleCosmetics.store() != null;
                case SOON -> false;
            };
        }

        @Override
        public void onPress(InputWithModifiers input) {
            if (mod.kind == Kind.OUTLINE) s.outlineOn = !s.outlineOn;
        }

        @Override
        protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float delta) {
            boolean soon = mod.kind == Kind.SOON, lit = !soon && on();
            int x = getX(), y = getY();
            box(g, x, y, cardW, CARD_H, 8, isHoveredOrFocused() && !soon ? CARD_HOVER : CARD);
            box(g, x + 7, y + 7, 22, 22, 6, lit ? GOLD : RAISED);
            icon(g, mod.icon, 14, x + 11, y + 11, lit ? DARK : soon ? MUTED : TEXT);
            text(g, fit(mod.name, cardW - 14), x + 7, y + 34, soon ? LABEL : TEXT);
            if (gear != null) {
                boolean hot = gear.isHoveredOrFocused();
                if (hot) box(g, gear.getX(), gear.getY(), 14, 14, 5, RAISED);
                icon(g, "gear", 8, gear.getX() + 3, gear.getY() + 3, hot ? GOLD : LABEL);
            }
            text(g, soon ? "Coming soon" : lit ? "On" : "Off", x + 7, y + 46, lit ? GOLD : MUTED);
            // Cosmetics are picked in the launcher, so that card has no switch
            if (mod.kind == Kind.OUTLINE) toggle(g, x + cardW - 28, y + 42, lit, true);
        }
    }

    /** The settings gear in a card's corner. The card draws it. */
    private class Gear extends Flat {
        final Mod mod;

        Gear(Mod mod) {
            super(0, 0, 14, 14, "Settings");
            this.mod = mod;
        }

        @Override
        public void onPress(InputWithModifiers input) {
            settingsOpen = true;
            rebuildWidgets();
        }

        @Override
        protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float delta) {}
    }

    private class Back extends Flat {
        Back(int x, int y) {
            super(x, y, 15, 15, "Back");
        }

        @Override
        public void onPress(InputWithModifiers input) {
            onClose();
        }

        @Override
        protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float delta) {
            if (isHoveredOrFocused()) box(g, getX(), getY(), 15, 15, 5, RAISED);
            icon(g, "back", 8, getX() + 3, getY() + 3, isHoveredOrFocused() ? GOLD : TEXT);
        }
    }

    /** A row with a label and a switch. */
    public static class Toggle extends Flat {
        private final String label;
        private final BooleanSupplier on, enabled;
        private final Runnable flip;

        public Toggle(int x, int y, int w, String label, BooleanSupplier on, Runnable flip, BooleanSupplier enabled) {
            super(x, y, w, 14, label);
            this.label = label;
            this.on = on;
            this.flip = flip;
            this.enabled = enabled;
        }

        @Override
        public void onPress(InputWithModifiers input) {
            if (enabled.getAsBoolean()) flip.run();
        }

        @Override
        protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float delta) {
            boolean en = enabled.getAsBoolean(), isOn = on.getAsBoolean();
            if (en && isHoveredOrFocused()) box(g, getX() - 4, getY() - 1, width + 8, height + 2, 5, CARD);
            text(g, label, getX(), getY() + 4, en ? TEXT : MUTED);
            toggle(g, getX() + width - 21, getY() + 1, isOn, en);
        }
    }

    /** One colour square. The last one is the custom colour, shown with a +. */
    private class Swatch extends Flat {
        private final int index;

        Swatch(int x, int y, int index) {
            super(x, y, SWATCH, SWATCH, index == MoonvaleSettings.CUSTOM ? "Custom" : MoonvaleSettings.COLOR_NAMES[index]);
            this.index = index;
        }

        @Override
        public void onPress(InputWithModifiers input) {
            if (!s.outlineOn) return;
            boolean wasCustom = s.outlineColor == MoonvaleSettings.CUSTOM;
            s.outlineColor = index;
            // the hex box appears or goes away, so lay the page out again
            if (wasCustom != (index == MoonvaleSettings.CUSTOM)) rebuildWidgets();
        }

        @Override
        protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float delta) {
            boolean chosen = s.outlineColor == index, custom = index == MoonvaleSettings.CUSTOM;
            int x = getX(), y = getY();
            int a = s.outlineOn ? 0xFF000000 : 0x66000000;
            if (chosen) {
                box(g, x - 2, y - 2, SWATCH + 4, SWATCH + 4, 10, s.outlineOn ? GOLD : MUTED);
                box(g, x - 1, y - 1, SWATCH + 2, SWATCH + 2, 8, PANEL);
            } else if (isHoveredOrFocused() && s.outlineOn) {
                box(g, x - 1, y - 1, SWATCH + 2, SWATCH + 2, 8, LABEL);
            }
            int rgb = custom ? (chosen ? s.customColor : RAISED & 0xFFFFFF) : MoonvaleSettings.COLORS[index];
            if (rgb == 0) { // a grey edge, so black shows on the dark panel
                box(g, x, y, SWATCH, SWATCH, 7, a | 0x4A5A52);
                box(g, x + 1, y + 1, SWATCH - 2, SWATCH - 2, 6, a);
            } else {
                box(g, x, y, SWATCH, SWATCH, 7, a | rgb);
            }
            if (custom) icon(g, "plus", 8, x + 3, y + 3, chosen && brightness(rgb) > 140 ? DARK : TEXT);
        }
    }

    private static int brightness(int rgb) {
        return (((rgb >> 16) & 255) * 3 + ((rgb >> 8) & 255) * 6 + (rgb & 255)) / 10;
    }

    /** Label and value on one line; a thick track with a square handle under it. */
    public static class Slider extends AbstractSliderButton {
        private final String label;
        private final double min, max;
        private final DoubleFunction<String> format;
        private final DoubleConsumer set;
        private final BooleanSupplier enabled;

        public Slider(int x, int y, int w, String label, double min, double max, double current,
               DoubleFunction<String> format, DoubleConsumer set, BooleanSupplier enabled) {
            super(x, y, w, 20, Component.literal(label), Math.max(0, Math.min(1, (current - min) / (max - min))));
            this.label = label;
            this.min = min;
            this.max = max;
            this.format = format;
            this.set = set;
            this.enabled = enabled;
        }

        private double real() {
            return min + value * (max - min);
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            active = enabled.getAsBoolean();
            text(g, label, getX(), getY() + 2, active ? TEXT : MUTED);
            String v = format.apply(real());
            text(g, v, getX() + width - Ui.width(v), getY() + 2, active ? GOLD : MUTED);
            // Minecraft maps dragging to 4 px in from each side, so the knob uses the same range
            int left = getX() + 4, right = getX() + width - 4, ty = getY() + 13;
            int knob = left + (int) (value * (right - left));
            box(g, getX(), ty, width, 4, 2, RAISED);
            if (active) box(g, getX(), ty, Math.max(4, knob - getX()), 4, 2, GOLD);
            boolean hot = active && isHoveredOrFocused();
            box(g, knob - 4, ty - 2, 8, 8, 4, active ? (hot ? GOLD_HOVER : TEXT) : MUTED);
        }

        @Override
        protected void updateMessage() {
            if (label != null) setMessage(Component.literal(label + ": " + format.apply(real())));
        }

        @Override
        protected void applyValue() {
            set.accept(real());
        }
    }

    /**
     * A spinning block drawn from flat pixels: shaded faces, then the fill tint, glow and outline
     * with the current settings, so changes show even when you aren't looking at a block.
     */
    private static final class Preview {
        private static final float[][] V = {
                {-1, -1, -1}, {1, -1, -1}, {1, 1, -1}, {-1, 1, -1},
                {-1, -1, 1}, {1, -1, 1}, {1, 1, 1}, {-1, 1, 1},
        };
        private static final int[][] FACES = {{3, 2, 6, 7}, {0, 1, 5, 4}, {0, 1, 2, 3}, {4, 5, 6, 7}, {0, 4, 7, 3}, {1, 5, 6, 2}};
        private static final float[][] NORMALS = {{0, 1, 0}, {0, -1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
        private static final int[] SHADES = {0xFF5E8A4E, 0xFF3B2A1E, 0xFF4F6E3C, 0xFF4F6E3C, 0xFF425C33, 0xFF425C33};

        static void draw(GuiGraphics g, int bx, int by, int bw, int bh, MoonvaleSettings s) {
            double a = (System.currentTimeMillis() % 8000L) / 8000.0 * Math.PI * 2;
            double tilt = 0.5;
            int k = Ui.beginPixels(g);
            float size = Math.min(bw, bh) * 0.27f * k;
            float cx = (bx + bw / 2f) * k, cy = (by + bh / 2f) * k;
            float[][] p = new float[8][2];
            for (int i = 0; i < 8; i++) {
                double[] r = rotate(V[i], a, tilt);
                p[i][0] = (float) (cx + r[0] * size);
                p[i][1] = (float) (cy - r[1] * size);
            }
            boolean[] visible = new boolean[6];
            for (int f = 0; f < 6; f++) {
                visible[f] = rotate(NORMALS[f], a, tilt)[2] > 0.01;
                if (visible[f]) fillQuad(g, p, FACES[f], SHADES[f]);
            }
            int rgb = s.outlineRgb();
            if (!s.outlineOn) {
                for (int f = 0; f < 6; f++) if (visible[f]) edges(g, p, FACES[f], 1, 0x66000000);
                Ui.endPixels(g);
                return;
            }
            if (s.outlineFill) {
                int fill = (s.fillOpacity * 255 / 100) << 24 | rgb;
                for (int f = 0; f < 6; f++) if (visible[f]) fillQuad(g, p, FACES[f], fill);
            }
            int t = Math.max(1, Math.round(s.outlinePx * k / 2f));
            if (s.outlineGlow > 0) {
                int glow = Math.max(1, s.outlineGlow * 28 / 100) << 24 | rgb;
                for (int f = 0; f < 6; f++) if (visible[f]) edges(g, p, FACES[f], t + 3 * k, glow);
            }
            for (int f = 0; f < 6; f++) if (visible[f]) edges(g, p, FACES[f], t, 0xFF000000 | rgb);
            Ui.endPixels(g);
        }

        private static double[] rotate(float[] v, double a, double tilt) {
            double x = v[0] * Math.cos(a) + v[2] * Math.sin(a);
            double z = -v[0] * Math.sin(a) + v[2] * Math.cos(a);
            double y = v[1] * Math.cos(tilt) - z * Math.sin(tilt);
            double z2 = v[1] * Math.sin(tilt) + z * Math.cos(tilt);
            return new double[] {x, y, z2};
        }

        /** Scanline fill of a convex quad. */
        private static void fillQuad(GuiGraphics g, float[][] p, int[] q, int color) {
            float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            for (int i : q) {
                minY = Math.min(minY, p[i][1]);
                maxY = Math.max(maxY, p[i][1]);
            }
            for (int row = Math.round(minY); row < Math.round(maxY); row++) {
                float yc = row + 0.5f, lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
                for (int k = 0; k < 4; k++) {
                    float[] a = p[q[k]], b = p[q[(k + 1) % 4]];
                    if ((a[1] <= yc && b[1] > yc) || (b[1] <= yc && a[1] > yc)) {
                        float xi = a[0] + (yc - a[1]) / (b[1] - a[1]) * (b[0] - a[0]);
                        lo = Math.min(lo, xi);
                        hi = Math.max(hi, xi);
                    }
                }
                if (lo <= hi) g.fill(Math.round(lo), row, Math.round(hi), row + 1, color);
            }
        }

        /** The quad's four edges as square pixel dots of the given size. */
        private static void edges(GuiGraphics g, float[][] p, int[] q, int size, int color) {
            for (int k = 0; k < 4; k++) {
                float[] a = p[q[k]], b = p[q[(k + 1) % 4]];
                // wide lines need fewer dots to look solid
                int steps = (int) (Math.max(Math.abs(b[0] - a[0]), Math.abs(b[1] - a[1])) / Math.max(1, size / 4)) + 1;
                int lastX = Integer.MIN_VALUE, lastY = Integer.MIN_VALUE;
                for (int i = 0; i <= steps; i++) {
                    int x = Math.round(a[0] + (b[0] - a[0]) * i / steps) - size / 2;
                    int y = Math.round(a[1] + (b[1] - a[1]) * i / steps) - size / 2;
                    if (x == lastX && y == lastY) continue;
                    g.fill(x, y, x + size, y + size, color);
                    lastX = x;
                    lastY = y;
                }
            }
        }
    }
}
