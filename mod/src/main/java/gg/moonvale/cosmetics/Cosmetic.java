package gg.moonvale.cosmetics;

import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;

import java.util.List;

/** One downloaded cosmetic: its texture (registered with the game) and, for hats and wings, its cubes. */
public final class Cosmetic {
    public final String kind;
    public final Identifier texture;
    public final List<CosmeticModel.Quad> quads;
    /** For capes: the game draws it itself, like a Mojang cape (and on elytras too). */
    public final ClientAsset.Texture asset;
    private volatile boolean ready;

    Cosmetic(String kind, Identifier texture, List<CosmeticModel.Quad> quads) {
        this.kind = kind;
        this.texture = texture;
        this.quads = quads;
        this.asset = new ClientAsset.DownloadedTexture(texture, "moonvale");
    }

    void markReady() { ready = true; }

    public boolean ready() { return ready; }
}
