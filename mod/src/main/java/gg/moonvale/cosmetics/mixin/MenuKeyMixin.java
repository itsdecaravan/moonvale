package gg.moonvale.cosmetics.mixin;

import gg.moonvale.cosmetics.MoonvaleKeys;
import gg.moonvale.cosmetics.hud.HudEditorScreen;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Opens the Moonvale HUD editor when its key is pressed in game. */
@Mixin(Minecraft.class)
public abstract class MenuKeyMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void moonvale$menuKey(CallbackInfo ci) {
        Minecraft mc = (Minecraft) (Object) this;
        while (MoonvaleKeys.MENU.consumeClick()) {
            if (mc.screen == null && mc.player != null) mc.setScreen(new HudEditorScreen());
        }
    }
}
