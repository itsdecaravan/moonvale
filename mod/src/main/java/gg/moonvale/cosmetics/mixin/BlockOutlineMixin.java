package gg.moonvale.cosmetics.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import gg.moonvale.cosmetics.MoonvaleSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.BlockOutlineRenderState;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Moonvale's block outline: your colour, thickness and glow, and optionally a tint over the whole block.
 * When it's off in the menu, the game draws its normal outline.
 */
@Mixin(LevelRenderer.class)
public abstract class BlockOutlineMixin {
    @Inject(method = "renderBlockOutline", at = @At("HEAD"), cancellable = true)
    private void moonvale$outline(MultiBufferSource.BufferSource buffers, PoseStack pose, boolean translucentPass,
                                  LevelRenderState level, CallbackInfo ci) {
        MoonvaleSettings s = MoonvaleSettings.get();
        BlockOutlineRenderState o = level.blockOutlineRenderState;
        if (!s.outlineOn || o == null) return;
        ci.cancel();
        if (o.isTranslucent() != translucentPass) return;

        Vec3 cam = level.cameraRenderState.pos;
        double x = o.pos().getX() - cam.x, y = o.pos().getY() - cam.y, z = o.pos().getZ() - cam.z;
        int rgb = s.outlineRgb();
        // the game's normal outline is 2.5 px at 1080p and grows with the window; keep that scaling
        float width = Minecraft.getInstance().getWindow().getAppropriateLineWidth() / 2.5f * s.outlinePx;

        if (s.outlineFill && s.fillOpacity > 0) {
            VertexConsumer fill = buffers.getBuffer(RenderTypes.debugFilledBox());
            int color = argb(s.fillOpacity * 255 / 100, rgb);
            for (AABB box : o.shape().toAabbs()) {
                box(pose, fill, box.inflate(0.002).move(x, y, z), color);
            }
        }
        if (s.outlineGlow > 0) {
            // two soft, wider lines under the main one
            VertexConsumer glow = buffers.getBuffer(RenderTypes.linesTranslucent());
            ShapeRenderer.renderShape(pose, glow, o.shape(), x, y, z, argb(s.outlineGlow * 40 / 100, rgb), width * 4f);
            ShapeRenderer.renderShape(pose, glow, o.shape(), x, y, z, argb(s.outlineGlow * 90 / 100, rgb), width * 2.2f);
        }
        VertexConsumer lines = buffers.getBuffer(RenderTypes.lines());
        ShapeRenderer.renderShape(pose, lines, o.shape(), x, y, z, argb(255, rgb), width);
        buffers.endLastBatch();
    }

    private static int argb(int alpha, int rgb) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
    }

    /** Six faces, wound so each one faces outward (back faces are culled). */
    private static void box(PoseStack pose, VertexConsumer vc, AABB b, int c) {
        PoseStack.Pose p = pose.last();
        float x0 = (float) b.minX, y0 = (float) b.minY, z0 = (float) b.minZ;
        float x1 = (float) b.maxX, y1 = (float) b.maxY, z1 = (float) b.maxZ;
        quad(vc, p, c, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1); // bottom
        quad(vc, p, c, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0); // top
        quad(vc, p, c, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0); // north
        quad(vc, p, c, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1); // south
        quad(vc, p, c, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0); // west
        quad(vc, p, c, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1); // east
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose p, int c,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        vc.addVertex(p, ax, ay, az).setColor(c);
        vc.addVertex(p, bx, by, bz).setColor(c);
        vc.addVertex(p, cx, cy, cz).setColor(c);
        vc.addVertex(p, dx, dy, dz).setColor(c);
    }
}
