package gg.moonvale.cosmetics.mixin;

import gg.moonvale.cosmetics.CosmeticStore;
import gg.moonvale.cosmetics.MoonvaleRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.UUID;

@Mixin(AvatarRenderState.class)
public class AvatarRenderStateMixin implements MoonvaleRenderState {
    @Unique private CosmeticStore.Worn moonvale$worn;
    @Unique private UUID moonvale$uuid;
    @Unique private boolean moonvale$onGround = true;

    @Override public CosmeticStore.Worn moonvale$worn() { return moonvale$worn; }
    @Override public void moonvale$setWorn(CosmeticStore.Worn worn) { this.moonvale$worn = worn; }
    @Override public UUID moonvale$uuid() { return moonvale$uuid; }
    @Override public void moonvale$setUuid(UUID uuid) { this.moonvale$uuid = uuid; }
    @Override public boolean moonvale$onGround() { return moonvale$onGround; }
    @Override public void moonvale$setOnGround(boolean onGround) { this.moonvale$onGround = onGround; }
}
