package gg.moonvale.cosmetics.mixin;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Developer aid only: with the environment variable MOONVALE_DEV_SHOWCASE=1 the camera switches to
 * third person, swapping between front and back views, so cosmetics can be checked from every side.
 * Does nothing for normal players.
 */
@Mixin(Minecraft.class)
public abstract class ShowcaseMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void moonvale$showcase(CallbackInfo ci) {
        if (!gg.moonvale.cosmetics.MoonvaleCosmetics.SHOWCASE) return;
        Minecraft mc = (Minecraft) (Object) this;
        if (mc.player == null) return;
        mc.options.pauseOnLostFocus = false;
        // 5 s front, 5 s back, with the body turned a little so the sides show too
        CameraType want = (mc.player.tickCount / 100) % 2 == 0 ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK;
        if (mc.options.getCameraType() != want) mc.options.setCameraType(want);
        mc.player.setXRot(12f);
        mc.player.yBodyRot = mc.player.getYRot() + 40f * (float) Math.sin(mc.player.tickCount * 0.05);
        if (mc.player.tickCount % 120 == 60 && mc.player.onGround()) mc.player.jumpFromGround();
    }
}
