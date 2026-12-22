package gg.moonvale.cosmetics.mixin;

import gg.moonvale.cosmetics.hud.CpsTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts clicks made in game (not in menus) for the CPS and Keystrokes HUDs. */
@Mixin(MouseHandler.class)
public abstract class MouseClickMixin {
    @Inject(method = "onButton", at = @At("HEAD"))
    private void moonvale$click(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        if (action == 1 && Minecraft.getInstance().screen == null) CpsTracker.click(info.button());
    }
}
