package gg.moonvale.cosmetics;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Smooth drawing for the Moonvale menus: rounded boxes, icons and Moonvale's own letters.
 * The shapes come from pictures made by mod/tools/make_ui_assets.py, one per GUI scale, so they
 * are drawn at exactly their size on screen. All positions are normal GUI pixels.
 */
public final class Ui {
    // "Forest night", softened for the game (ARGB)
    public static final int DIM = 0x73060D0A;
    public static final int PANEL = 0xFF14221C;
    public static final int BORDER = 0xFF2D4539;
    public static final int CARD = 0xFF1C2E26;
    public static final int CARD_HOVER = 0xFF243A30;
    public static final int RAISED = 0xFF2C463A;
    public static final int FIELD = 0xFF0F1A15;
    public static final int TEXT = 0xFFF0F7EE;
    public static final int LABEL = 0xFFB9CBBF;
    public static final int MUTED = 0xFF8BA094;
    public static final int GOLD = 0xFFF2BD3A;
    public static final int GOLD_HOVER = 0xFFF8D983;
    public static final int DARK = 0xFF14221C;
    public static final int RED = 0xFFE0705F;

    private static final int[] RADII = {1, 2, 3, 4, 5, 6, 7, 8, 10};

    /** x, y, w, h in the picture; for letters also the offset from the pen and how far to move on. */
    private record Spot(int x, int y, int w, int h, int dx, int dy, float advance) {}

    private record Page(int scale, Identifier id, int w, int h, Map<String, Spot> spots) {}

    private static final Page[] PAGES = new Page[5];
    /** extra zoom of the HUD piece being drawn, so it uses a picture with enough detail */
    private static float zoom = 1f;

    private Ui() {}

    /** The picture filter has to be smooth; DynamicTexture's own one is the blocky kind. */
    private static final class SmoothTexture extends DynamicTexture {
        SmoothTexture(String name, NativeImage image) {
            super(() -> name, image);
            this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        }
    }

    private static Page page() {
        int k = Math.max(1, Math.min(4, (int) Math.ceil(Minecraft.getInstance().getWindow().getGuiScale() * zoom - 0.01)));
        if (PAGES[k] == null) PAGES[k] = load(k);
        return PAGES[k];
    }

    private static Page load(int k) {
        String base = "/moonvale-ui/page" + k;
        try (InputStream png = Ui.class.getResourceAsStream(base + ".png");
             InputStream txt = Ui.class.getResourceAsStream(base + ".txt")) {
            if (png == null || txt == null) throw new IOException("missing " + base);
            Map<String, Spot> spots = new HashMap<>();
            for (String line : new String(txt.readAllBytes(), StandardCharsets.US_ASCII).split("\n")) {
                String[] p = line.trim().split(" ");
                if (p.length < 6) continue;
                boolean letter = p.length >= 9;
                spots.put(p[0] + p[1], new Spot(num(p[2]), num(p[3]), num(p[4]), num(p[5]),
                        letter ? num(p[6]) : 0, letter ? num(p[7]) : 0, letter ? Float.parseFloat(p[8]) : 0));
            }
            NativeImage image = NativeImage.read(png);
            int w = image.getWidth(), h = image.getHeight();
            Identifier id = Identifier.fromNamespaceAndPath("moonvale", "ui/page" + k);
            Minecraft.getInstance().getTextureManager().register(id, new SmoothTexture("Moonvale UI " + k, image));
            return new Page(k, id, w, h, spots);
        } catch (IOException e) {
            throw new IllegalStateException("Moonvale's menu pictures are missing from the mod", e);
        }
    }

    private static int num(String s) {
        return Integer.parseInt(s);
    }

    /** Draw something at another size (the HUD pieces). */
    public static void zoomed(GuiGraphics g, float x, float y, float scale, Runnable draw) {
        float before = zoom;
        zoom = before * scale;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        try {
            draw.run();
        } finally {
            g.pose().popMatrix();
            zoom = before;
        }
    }

    /** Switch to screen pixels, so 1 = the smallest dot the monitor can show. Returns how many fit in a GUI pixel. */
    static int beginPixels(GuiGraphics g) {
        int k = page().scale;
        g.pose().pushMatrix();
        g.pose().scale(1f / k, 1f / k);
        return k;
    }

    static void endPixels(GuiGraphics g) {
        g.pose().popMatrix();
    }

    private static void piece(GuiGraphics g, Page p, int x, int y, int u, int v, int w, int h, int color) {
        g.blit(RenderPipelines.GUI_TEXTURED, p.id, x, y, u, v, w, h, w, h, p.w, p.h, color);
    }

    /** A filled box with round corners. */
    public static void box(GuiGraphics g, int x, int y, int w, int h, int radius, int color) {
        int r = 0;
        for (int c : RADII) if (c <= radius && c * 2 <= Math.min(w, h)) r = c;
        if (r == 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        Page p = page();
        Spot c = p.spots.get("c" + r);
        int k = beginPixels(g);
        int X = x * k, Y = y * k, W = w * k, H = h * k, R = r * k;
        piece(g, p, X, Y, c.x, c.y, R, R, color);
        piece(g, p, X + W - R, Y, c.x + R, c.y, R, R, color);
        piece(g, p, X, Y + H - R, c.x, c.y + R, R, R, color);
        piece(g, p, X + W - R, Y + H - R, c.x + R, c.y + R, R, R, color);
        if (W > 2 * R) g.fill(X + R, Y, X + W - R, Y + H, color);
        if (H > 2 * R) {
            g.fill(X, Y + R, X + R, Y + H - R, color);
            g.fill(X + W - R, Y + R, X + W, Y + H - R, color);
        }
        endPixels(g);
    }

    /** A box with a 1 px line around it. */
    public static void framed(GuiGraphics g, int x, int y, int w, int h, int radius, int fill, int line) {
        box(g, x, y, w, h, radius, line);
        box(g, x + 1, y + 1, w - 2, h - 2, radius - 1, fill);
    }

    /** A 1 px round line with nothing inside it. */
    public static void ring(GuiGraphics g, int x, int y, int w, int h, int radius, int color) {
        int r = 2;
        for (int c : RADII) if (c >= 2 && c <= radius && c * 2 <= Math.min(w, h)) r = c;
        Page p = page();
        Spot c = p.spots.get("r" + r);
        int k = beginPixels(g);
        int X = x * k, Y = y * k, W = w * k, H = h * k, R = r * k;
        piece(g, p, X, Y, c.x, c.y, R, R, color);
        piece(g, p, X + W - R, Y, c.x + R, c.y, R, R, color);
        piece(g, p, X, Y + H - R, c.x, c.y + R, R, R, color);
        piece(g, p, X + W - R, Y + H - R, c.x + R, c.y + R, R, R, color);
        g.fill(X + R, Y, X + W - R, Y + k, color);
        g.fill(X + R, Y + H - k, X + W - R, Y + H, color);
        g.fill(X, Y + R, X + k, Y + H - R, color);
        g.fill(X + W - k, Y + R, X + W, Y + H - R, color);
        endPixels(g);
    }

    /** Icon names are the functions in make_ui_assets.py. Sizes: 8 or 14. */
    public static void icon(GuiGraphics g, String name, int size, int x, int y, int color) {
        Page p = page();
        Spot s = p.spots.get("i" + name + size);
        if (s == null) return;
        int k = beginPixels(g);
        piece(g, p, x * k, y * k, s.x, s.y, s.w, s.h, color);
        endPixels(g);
    }

    // ---------- letters ----------

    private static Spot letter(Page p, char font, char c) {
        Spot s = p.spots.get("g" + font + (int) c);
        return s != null ? s : p.spots.get("g" + font + (int) '?');
    }

    private static float widthPx(Page p, char font, String text) {
        float w = 0;
        for (int i = 0; i < text.length(); i++) w += letter(p, font, text.charAt(i)).advance;
        return w;
    }

    private static int width(char font, String text) {
        Page p = page();
        return (int) Math.ceil(widthPx(p, font, text) / p.scale);
    }

    public static int width(String text) {
        return width('b', text);
    }

    public static int titleWidth(String text) {
        return width('t', text);
    }

    private static void letters(GuiGraphics g, char font, String text, float x, int baseline, int color) {
        Page p = page();
        int k = beginPixels(g);
        float pen = x * k;
        for (int i = 0; i < text.length(); i++) {
            Spot s = letter(p, font, text.charAt(i));
            if (text.charAt(i) != ' ') piece(g, p, Math.round(pen) + s.dx, baseline * k + s.dy, s.x, s.y, s.w, s.h, color);
            pen += s.advance;
        }
        endPixels(g);
    }

    /** Normal text. y is the top of the capital letters, which are about 6 px high. */
    public static void text(GuiGraphics g, String text, int x, int y, int color) {
        letters(g, 'b', text, x, y + 6, color);
    }

    public static void centered(GuiGraphics g, String text, int middle, int y, int color) {
        Page p = page();
        letters(g, 'b', text, middle - widthPx(p, 'b', text) / p.scale / 2f, y + 6, color);
    }

    /** Big rounded letters for page names. */
    public static void title(GuiGraphics g, String text, int x, int y, int color) {
        letters(g, 't', text, x, y + 9, color);
    }

    /** Shorten with "…" if it doesn't fit. */
    public static String fit(String text, int max) {
        if (width(text) <= max) return text;
        String t = text;
        while (!t.isEmpty() && width(t + "\u2026") > max) t = t.substring(0, t.length() - 1);
        return t.stripTrailing() + "\u2026";
    }

    /** The on/off switch, 21 x 12. */
    public static void toggle(GuiGraphics g, int x, int y, boolean on, boolean enabled) {
        box(g, x, y, 21, 12, 6, on && enabled ? GOLD : RAISED);
        box(g, on ? x + 11 : x + 2, y + 2, 8, 8, 4, on && enabled ? DARK : enabled ? LABEL : MUTED);
    }

    /** A text field in our style. The vanilla one still handles typing. */
    public static final class Field extends EditBox {
        private final String placeholder;
        private final boolean searchIcon;

        /** x, y, w, h are the whole rounded box. */
        public Field(int x, int y, int w, int h, String name, String placeholder, boolean searchIcon) {
            super(Minecraft.getInstance().font, x, y, w, h, Component.literal(name));
            this.placeholder = placeholder;
            this.searchIcon = searchIcon;
            setBordered(false);
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            if (!isVisible()) return;
            framed(g, getX(), getY(), width, height, 5, FIELD, isFocused() ? GOLD : BORDER);
            int tx = getX() + 6, ty = getY() + (height - 6) / 2;
            if (searchIcon) {
                Ui.icon(g, "search", 8, tx, getY() + (height - 8) / 2, MUTED);
                tx += 12;
            }
            String v = getValue();
            int room = getX() + width - 6 - tx;
            if (v.isEmpty() && !isFocused()) {
                text(g, fit(placeholder, room), tx, ty, MUTED);
                return;
            }
            int cursor = Math.min(getCursorPosition(), v.length());
            int from = 0; // scroll so the cursor stays inside
            while (from < cursor && Ui.width(v.substring(from, cursor)) > room - 2) from++;
            int to = v.length();
            while (to > cursor && Ui.width(v.substring(from, to)) > room) to--;
            String marked = getHighlighted();
            if (!marked.isEmpty()) {
                int a = v.startsWith(marked, cursor) ? cursor : Math.max(0, cursor - marked.length());
                int s = Math.max(from, a), e = Math.min(to, a + marked.length());
                if (e > s) box(g, tx + Ui.width(v.substring(from, s)), ty - 2, Ui.width(v.substring(s, e)), 10, 2, RAISED);
            }
            text(g, v.substring(from, to), tx, ty, TEXT);
            if (isFocused() && System.currentTimeMillis() / 500 % 2 == 0) {
                int cx = tx + Ui.width(v.substring(from, cursor));
                g.fill(cx, ty - 2, cx + 1, ty + 8, GOLD);
            }
        }
    }
}
