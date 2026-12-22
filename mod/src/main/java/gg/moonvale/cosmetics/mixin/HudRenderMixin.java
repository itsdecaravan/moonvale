package gg.moonvale.cosmetics.mixin;

import gg.moonvale.cosmetics.hud.HudEditorScreen;
import gg.moonvale.cosmetics.hud.Huds;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the Moonvale HUD pieces after the game's own HUD. F1 hides them too. */
@Mixin(Gui.class)
public abstract class HudRenderMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void moonvale$hud(GuiGraphics g, DeltaTracker delta, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) return;
        if (mc.screen instanceof HudEditorScreen) return; // the editor draws them itself
        Huds.renderAll(g);
    }
}
