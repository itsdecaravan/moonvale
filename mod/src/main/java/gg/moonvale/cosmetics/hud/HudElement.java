package gg.moonvale.cosmetics.hud;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** One piece of the HUD that can be added, moved and resized in the HUD editor. */
public abstract class HudElement {
    public final String id;
    public final String name;
    /** where it goes the first time, as a fraction of the screen */
    final float defaultX, defaultY;

    protected HudElement(String id, String name, float defaultX, float defaultY) {
        this.id = id;
        this.name = name;
        this.defaultX = defaultX;
        this.defaultY = defaultY;
    }

    public abstract int width(Font font);

    public abstract int height(Font font);

    /** Draw at (0, 0); the caller has already moved and scaled the pose. */
    public abstract void draw(GuiGraphics g, Font font, boolean background);
}
