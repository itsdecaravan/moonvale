package gg.moonvale.cosmetics.hud;

import gg.moonvale.cosmetics.Ui;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** W A S D, the mouse buttons with clicks per second, and the jump bar. Pressed keys light up gold. */
public class KeystrokesHud extends HudElement {
    private static final int K = 20, GAP = 2;
    private static final int OFF = 0xB314221C, ON = 0xF0F2BD3A;

    public KeystrokesHud() {
        super("keystrokes", "Keystrokes", 0.01f, 0.55f);
    }

    @Override
    public int width(Font f) {
        return 3 * K + 2 * GAP;
    }

    @Override
    public int height(Font f) {
        return 2 * K + GAP + GAP + 16 + GAP + 8;
    }

    @Override
    public void draw(GuiGraphics g, Font f, boolean background) {
        var o = Minecraft.getInstance().options;
        key(g, f, K + GAP, 0, K, K, "W", o.keyUp);
        key(g, f, 0, K + GAP, K, K, "A", o.keyLeft);
        key(g, f, K + GAP, K + GAP, K, K, "S", o.keyDown);
        key(g, f, 2 * (K + GAP), K + GAP, K, K, "D", o.keyRight);
        int y = 2 * (K + GAP);
        int half = (width(f) - GAP) / 2;
        key(g, f, 0, y, half, 16, "LMB " + CpsTracker.left(), o.keyAttack);
        key(g, f, half + GAP, y, half, 16, "RMB " + CpsTracker.right(), o.keyUse);
        y += 16 + GAP;
        boolean jump = o.keyJump.isDown();
        Ui.box(g, 0, y, width(f), 8, 4, jump ? ON : OFF);
        Ui.box(g, width(f) / 2 - 8, y + 3, 16, 2, 1, jump ? Ui.DARK : Ui.TEXT);
    }

    private static void key(GuiGraphics g, Font f, int x, int y, int w, int h, String label, KeyMapping key) {
        boolean down = key.isDown();
        Ui.box(g, x, y, w, h, 5, down ? ON : OFF);
        Ui.centered(g, label, x + w / 2, y + (h - 6) / 2, down ? Ui.DARK : Ui.TEXT);
    }
}
