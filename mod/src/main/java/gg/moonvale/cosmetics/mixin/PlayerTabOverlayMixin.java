package gg.moonvale.cosmetics.mixin;

import gg.moonvale.cosmetics.CosmeticStore;
import gg.moonvale.cosmetics.MoonvaleCosmetics;
import gg.moonvale.cosmetics.MoonvaleMark;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Puts the Moonvale mark before Moonvale players' names in the Tab player list. */
@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayMixin {
    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
    private void moonvale$mark(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
        CosmeticStore store = MoonvaleCosmetics.store();
        if (store == null || info.getProfile() == null) return;
        if (store.worn(info.getProfile().id()).member()) cir.setReturnValue(MoonvaleMark.withMark(cir.getReturnValue()));
    }
}
