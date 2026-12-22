package gg.moonvale.cosmetics.hud;

import gg.moonvale.cosmetics.Ui;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.function.Supplier;

/** A one-line HUD: a gold label and a value, like "FPS 144". */
public class TextHud extends HudElement {
    static final int BG = 0xB314221C, SHADOW = 0x99000000;

    private final String label;
    private final Supplier<String> value;

    public TextHud(String id, String name, float x, float y, String label, Supplier<String> value) {
        super(id, name, x, y);
        this.label = label;
        this.value = value;
    }

    private String value() {
        try {
            String v = value.get();
            return v == null ? "-" : v;
        } catch (RuntimeException e) {
            return "-"; // e.g. no world loaded yet
        }
    }

    @Override
    public int width(Font f) {
        int w = Ui.width(value());
        if (!label.isEmpty()) w += Ui.width(label) + 4;
        return w + 12;
    }

    @Override
    public int height(Font f) {
        return 15;
    }

    @Override
    public void draw(GuiGraphics g, Font f, boolean background) {
        if (background) Ui.box(g, 0, 0, width(f), 15, 6, BG);
        int x = 6;
        if (!label.isEmpty()) {
            word(g, label, x, Ui.GOLD, background);
            x += Ui.width(label) + 4;
        }
        word(g, value(), x, Ui.TEXT, background);
    }

    /** Without a background the text gets a shadow, so it stays readable on a bright sky. */
    private static void word(GuiGraphics g, String t, int x, int color, boolean background) {
        if (!background) Ui.text(g, t, x + 1, 6, SHADOW);
        Ui.text(g, t, x, 5, color);
    }
}
