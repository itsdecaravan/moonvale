package gg.moonvale.cosmetics.mixin;

import gg.moonvale.cosmetics.CosmeticLayer;
import gg.moonvale.cosmetics.CosmeticStore;
import gg.moonvale.cosmetics.MoonvaleCosmetics;
import gg.moonvale.cosmetics.MoonvaleMark;
import gg.moonvale.cosmetics.MoonvaleRenderState;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
    /** Add our hats & wings layer to every player renderer. */
    @Inject(method = "<init>", at = @At("TAIL"))
    private void moonvale$addLayer(EntityRendererProvider.Context context, boolean slim, CallbackInfo ci) {
        if (MoonvaleCosmetics.store() == null) return;
        AvatarRenderer<?> self = (AvatarRenderer<?>) (Object) this;
        ((LivingEntityRendererAccessor) self).moonvale$addLayer(new CosmeticLayer(self));
    }

    /** Look up what this player wears; put a Moonvale cape into their skin so the game draws it like any cape. */
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
    private void moonvale$extract(Avatar avatar, AvatarRenderState state, float partialTick, CallbackInfo ci) {
        CosmeticStore store = MoonvaleCosmetics.store();
        if (store == null || !(state instanceof MoonvaleRenderState ms)) return;
        CosmeticStore.Worn worn = store.worn(avatar.getUUID());
        ms.moonvale$setUuid(avatar.getUUID());
        ms.moonvale$setWorn(worn);
        ms.moonvale$setOnGround(avatar.onGround());
        if (MoonvaleCosmetics.SHOWCASE && state.nameTag == null) { // see your own name tag while testing
            state.nameTag = avatar.getDisplayName();
            state.nameTagAttachment = avatar.getAttachments().getNullable(net.minecraft.world.entity.EntityAttachment.NAME_TAG, 0, avatar.getYRot(partialTick));
        }
        if (worn.member() && state.nameTag != null) state.nameTag = MoonvaleMark.withMark(state.nameTag);
        if (worn.cape() != null) {
            PlayerSkin s = state.skin;
            state.skin = new PlayerSkin(s.body(), worn.cape().asset, worn.cape().asset, s.model(), s.secure());
        }
    }
}
