package gg.moonvale.cosmetics.hud;

import gg.moonvale.cosmetics.MoonvaleScreen;
import gg.moonvale.cosmetics.MoonvaleSettings;
import gg.moonvale.cosmetics.Ui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.Locale;

import static gg.moonvale.cosmetics.Ui.*;

/**
 * The HUD editor (Right Shift). Your HUD pieces show with a frame: drag to move, scroll to resize.
 * Point at one for its gear (settings) and minus (remove). The rail on the right opens the list of HUD
 * pieces to add, and the Moonvale mods menu.
 */
public class HudEditorScreen extends Screen {
    private static final int RAIL = 32, LIST_W = 176, TILE_W = 78, TILE_H = 36, ICON = 12, SNAP = 4;
    private static final int FRAME = 0x66F0F7EE;

    private static boolean listOpen = false;

    private final MoonvaleSettings s = MoonvaleSettings.get();
    private HudElement dragging, editing, pointed;
    private double grabX, grabY;
    private boolean snapX, snapY;
    private Ui.Field search;
    private int railY;
    private int popX, popY, popW, popH;

    public HudEditorScreen() {
        super(Component.literal("Moonvale HUD editor"));
    }

    @Override
    protected void init() {
        String query = search != null ? search.getValue() : "";
        search = null;
        int rx = width - RAIL;
        railY = height / 2 - 26;
        addRenderableWidget(new RailButton(rx + 4, railY + 4, "grid", "HUDs", () -> {
            listOpen = !listOpen;
            rebuildWidgets();
        }, () -> listOpen));
        addRenderableWidget(new RailButton(rx + 4, railY + 28, "moon", "Mods", () ->
                minecraft.setScreen(new MoonvaleScreen(this)), () -> false));

        if (listOpen) {
            int lx = rx - LIST_W - 2;
            search = new Ui.Field(lx + 8, 28, LIST_W - 16, 17, "Search HUDs", "Search HUDs", true);
            search.setMaxLength(20);
            search.setValue(query);
            search.setResponder(t -> layoutTiles());
            addRenderableWidget(search);
            for (HudElement e : Huds.ALL) addRenderableWidget(new Tile(e));
            layoutTiles();
        }

        if (editing != null) {
            Huds.pos(editing);
            int[] r = Huds.rect(editing, font, width, height);
            popW = 132;
            popH = 66;
            popX = Math.max(4, Math.min(width - RAIL - popW - 4, r[0]));
            popY = r[1] + r[3] + 14 + popH < height ? r[1] + r[3] + 14 : Math.max(4, r[1] - popH - 4);
            MoonvaleSettings.HudPos p = Huds.pos(editing);
            int x = popX + 9, w = popW - 18, y = popY + 21;
            addRenderableWidget(new MoonvaleScreen.Toggle(x, y, w, "Background", () -> p.background, () -> p.background = !p.background, () -> true));
            addRenderableWidget(new MoonvaleScreen.Slider(x, y + 18, w, "Size", 50, 200, p.scale * 100,
                    v -> Math.round(v / 10) * 10 + "%", v -> p.scale = Math.round(v / 10) / 10f, () -> true));
        }
    }

    private void layoutTiles() {
        if (search == null) return;
        String q = search.getValue().trim().toLowerCase(Locale.ROOT);
        int lx = width - RAIL - LIST_W - 2, top = 64, i = 0;
        for (var child : children()) {
            if (!(child instanceof Tile t)) continue;
            boolean show = q.isEmpty() || t.e.name.toLowerCase(Locale.ROOT).contains(q);
            int y = top + (i / 2) * (TILE_H + 4);
            t.visible = show && y + TILE_H <= height - 14;
            if (show) {
                t.setX(lx + 8 + (i % 2) * (TILE_W + 4));
                t.setY(y);
                i++;
            }
        }
    }

    // ---------- drawing ----------

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, 0x40000000);
        if (dragging != null) {
            if (snapX) g.fill(width / 2, 0, width / 2 + 1, height, GOLD);
            if (snapY) g.fill(0, height / 2, width, height / 2 + 1, GOLD);
        }
        // the HUD pieces with their frames, under the panels
        pointed = dragging != null ? dragging : overPanel(mouseX, mouseY) ? null : hudAt(mouseX, mouseY);
        HudElement hot = pointed != null ? pointed : editing;
        for (HudElement e : Huds.ALL) {
            MoonvaleSettings.HudPos p = Huds.pos(e);
            if (!p.on) continue;
            int[] r = Huds.rect(e, font, width, height);
            Huds.draw(g, e, font, r[0], r[1], p.scale, p.background);
            Ui.ring(g, r[0] - 1, r[1] - 1, r[2] + 2, r[3] + 2, Math.round(6 * p.scale) + 1, e == hot || e == editing ? GOLD : FRAME);
        }
        if (hot != null) { // name and buttons, on top of the other pieces
            int[] r = Huds.rect(hot, font, width, height), b = buttons(r);
            if (editing == null && dragging == null) {
                String n = hot.name + "  " + Math.round(Huds.pos(hot).scale * 100) + "%";
                int nw = Ui.width(n) + 10, nx = Math.max(2, Math.min(width - nw - 2, r[0] + (r[2] - nw) / 2));
                int ny = r[1] + r[3] + 22 <= height ? r[1] + r[3] + 9 : r[1] - 16;
                framed(g, nx, ny, nw, 13, 5, PANEL, BORDER);
                text(g, n, nx + 5, ny + 4, TEXT);
            }
            boolean onGear = overGear(hot, mouseX, mouseY), onMinus = overMinus(hot, mouseX, mouseY);
            box(g, b[0], b[2], ICON, ICON, 6, onGear ? GOLD : RAISED);
            icon(g, "gear", 8, b[0] + 2, b[2] + 2, onGear ? DARK : TEXT);
            box(g, b[1], b[2], ICON, ICON, 6, onMinus ? RED : RAISED);
            icon(g, "minus", 8, b[1] + 2, b[2] + 2, TEXT);
        }
        framed(g, width - RAIL, railY, RAIL - 4, 52, 10, PANEL, BORDER);
        if (listOpen) framed(g, width - RAIL - LIST_W - 2, 6, LIST_W, height - 12, 10, PANEL, BORDER);
        if (editing != null) framed(g, popX, popY, popW, popH, 8, PANEL, BORDER);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        if (listOpen) {
            int lx = width - RAIL - LIST_W - 2;
            title(g, "HUDs", lx + 9, 13, TEXT);
            text(g, "Click to add, then drag it", lx + 9, 51, MUTED);
        }
        if (editing != null) text(g, editing.name, popX + 9, popY + 8, GOLD);
        for (var child : children()) {
            if (child instanceof RailButton b && b.isHovered()) {
                int w = Ui.width(b.name) + 12, x = width - RAIL - w - 4;
                if (!listOpen) {
                    box(g, x, b.getY() + 3, w, 14, 6, PANEL);
                    text(g, b.name, x + 6, b.getY() + 7, TEXT);
                }
            }
        }
        boolean none = Huds.ALL.stream().noneMatch(e -> Huds.pos(e).on);
        String hint = none ? "Open HUDs on the right to add one" : "Drag to move, scroll to resize, Esc to close";
        int hw = Ui.width(hint) + 16, hx = listOpen ? 6 : (width - hw) / 2;
        box(g, hx, 6, hw, 16, 8, PANEL);
        text(g, hint, hx + 8, 11, LABEL);
    }

    // ---------- mouse ----------

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** The two round buttons sit on the piece's bottom corners, half outside it. {gear x, minus x, y} */
    private int[] buttons(int[] r) {
        int gear = Math.max(0, r[0] - 6), minus = Math.min(width - ICON, r[0] + r[2] - ICON + 6);
        return new int[] {gear, Math.max(gear + ICON + 1, minus), Math.min(height - ICON, r[1] + r[3] - 5)};
    }

    private boolean overGear(HudElement e, double mx, double my) {
        int[] b = buttons(Huds.rect(e, font, width, height));
        return inside(mx, my, b[0], b[2], ICON, ICON);
    }

    private boolean overMinus(HudElement e, double mx, double my) {
        int[] b = buttons(Huds.rect(e, font, width, height));
        return inside(mx, my, b[1], b[2], ICON, ICON);
    }

    /** The piece the mouse is on. The one that already shows its buttons goes first, so they stay clickable. */
    private HudElement hudAt(double mx, double my) {
        HudElement shown = pointed != null ? pointed : editing;
        if (shown != null && Huds.pos(shown).on && (overGear(shown, mx, my) || overMinus(shown, mx, my))) return shown;
        HudElement hit = null;
        for (HudElement e : Huds.ALL) {
            if (!Huds.pos(e).on) continue;
            int[] r = Huds.rect(e, font, width, height);
            if (inside(mx, my, r[0], r[1], r[2], r[3])) hit = e; // the last one is drawn on top
        }
        return hit;
    }

    private boolean overPanel(double mx, double my) {
        if (inside(mx, my, width - RAIL, railY, RAIL - 4, 52)) return true;
        if (listOpen && inside(mx, my, width - RAIL - LIST_W - 2, 6, LIST_W, height - 12)) return true;
        return editing != null && inside(mx, my, popX, popY, popW, popH);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent ev, boolean doubleClick) {
        if (super.mouseClicked(ev, doubleClick)) return true;
        double mx = ev.x(), my = ev.y();
        if (overPanel(mx, my)) return true;
        HudElement e = hudAt(mx, my);
        if (e != null && ev.button() == 0) {
            if (overMinus(e, mx, my)) {
                Huds.pos(e).on = false;
                if (editing == e) editing = null;
                rebuildWidgets();
            } else if (overGear(e, mx, my)) {
                editing = editing == e ? null : e;
                rebuildWidgets();
            } else {
                int[] r = Huds.rect(e, font, width, height);
                dragging = e;
                grabX = mx - r[0];
                grabY = my - r[1];
            }
            return true;
        }
        if (editing != null) { // click on empty space closes the settings popup
            editing = null;
            rebuildWidgets();
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent ev, double dx, double dy) {
        if (dragging == null) return super.mouseDragged(ev, dx, dy);
        int[] r = Huds.rect(dragging, font, width, height);
        double x = ev.x() - grabX, y = ev.y() - grabY;
        // snap to the screen's centre lines and edges
        snapX = Math.abs(x + r[2] / 2.0 - width / 2.0) < SNAP;
        snapY = Math.abs(y + r[3] / 2.0 - height / 2.0) < SNAP;
        if (snapX) x = width / 2.0 - r[2] / 2.0;
        if (snapY) y = height / 2.0 - r[3] / 2.0;
        if (x < SNAP) x = 0;
        if (y < SNAP) y = 0;
        if (x + r[2] > width - SNAP) x = width - r[2];
        if (y + r[3] > height - SNAP) y = height - r[3];
        MoonvaleSettings.HudPos p = Huds.pos(dragging);
        p.x = (float) Math.max(0, Math.min(1, x / width));
        p.y = (float) Math.max(0, Math.min(1, y / height));
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent ev) {
        if (dragging != null) {
            dragging = null;
            snapX = snapY = false;
            if (editing != null) rebuildWidgets(); // move the popup with the piece
            return true;
        }
        return super.mouseReleased(ev);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (!overPanel(mx, my)) {
            HudElement e = hudAt(mx, my);
            if (e != null && sy != 0) {
                MoonvaleSettings.HudPos p = Huds.pos(e);
                p.scale = Math.round(Math.max(0.5f, Math.min(2f, p.scale + (sy > 0 ? 0.1f : -0.1f))) * 10) / 10f;
                if (editing == e) rebuildWidgets();
                return true;
            }
        }
        return super.mouseScrolled(mx, my, sx, sy);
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

    private static final class RailButton extends MoonvaleScreen.Flat {
        private final String pic, name;
        private final Runnable action;
        private final java.util.function.BooleanSupplier lit;

        RailButton(int x, int y, String pic, String name, Runnable action, java.util.function.BooleanSupplier lit) {
            super(x, y, 20, 20, name);
            this.pic = pic;
            this.name = name;
            this.action = action;
            this.lit = lit;
        }

        @Override
        public void onPress(InputWithModifiers input) {
            action.run();
        }

        @Override
        protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float delta) {
            boolean on = lit.getAsBoolean();
            if (on || isHoveredOrFocused()) box(g, getX(), getY(), 20, 20, 7, on ? GOLD : RAISED);
            icon(g, pic, 14, getX() + 3, getY() + 3, on ? DARK : TEXT);
        }
    }

    /** A HUD piece in the add list, with a small preview. Click to add it or take it away. */
    private final class Tile extends MoonvaleScreen.Flat {
        final HudElement e;

        Tile(HudElement e) {
            super(0, 0, TILE_W, TILE_H, e.name);
            this.e = e;
        }

        @Override
        public void onPress(InputWithModifiers input) {
            MoonvaleSettings.HudPos p = Huds.pos(e);
            p.on = !p.on;
            if (p.on) Huds.place(e, font, HudEditorScreen.this.width, HudEditorScreen.this.height);
            if (!p.on && editing == e) {
                editing = null;
                rebuildWidgets();
            }
        }

        @Override
        protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float delta) {
            boolean on = Huds.pos(e).on;
            int x = getX(), y = getY();
            framed(g, x, y, TILE_W, TILE_H, 7, isHoveredOrFocused() ? CARD_HOVER : CARD, on ? GOLD : isHoveredOrFocused() ? CARD_HOVER : CARD);
            int w = e.width(font), h = e.height(font);
            float sc = Math.min(1f, Math.min((TILE_W - 10f) / w, (TILE_H - 19f) / h));
            int pw = Math.round(w * sc), ph = Math.round(h * sc);
            Huds.draw(g, e, font, x + (TILE_W - pw) / 2, y + 4 + (TILE_H - 19 - ph) / 2, sc, true);
            centered(g, fit(e.name, TILE_W - 8), x + TILE_W / 2, y + TILE_H - 11, on ? GOLD : LABEL);
        }
    }
}
