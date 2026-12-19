package gg.moonvale.cosmetics;

import java.util.UUID;

/** Added to the game's player render state, so the cosmetics layer knows whose cosmetics to draw. */
public interface MoonvaleRenderState {
    CosmeticStore.Worn moonvale$worn();

    void moonvale$setWorn(CosmeticStore.Worn worn);

    UUID moonvale$uuid();

    void moonvale$setUuid(UUID uuid);

    boolean moonvale$onGround();

    void moonvale$setOnGround(boolean onGround);
}
