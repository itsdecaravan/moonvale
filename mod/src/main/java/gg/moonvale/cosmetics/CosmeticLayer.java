package gg.moonvale.cosmetics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

/**
 * Draws Moonvale hats (on the head) and wings (on the back).
 *
 * Blockbench coordinates → player model coordinates (pixels, y pointing down, face towards -z):
 *   hats:  head box is (4,0,4)–(12,8,12) in Blockbench, neck at y = 0  →  (8 - x, -y, z - 8)
 *   wings: body box is (4,0,6)–(12,12,10), shoulders at y = 12         →  (8 - x, 12 - y, z - 8)
 *
 * Wings are modelled fully spread. Each wing turns around a hinge between the shoulder blades,
 * and parts further from the spine turn a bit more, so the wing curls like a real one.
 */
public class CosmeticLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final float HINGE_X = 1f, HINGE_Y = 3f, HINGE_Z = 2.5f; // model pixels
    private static final float MAX_FOLD = (float) Math.toRadians(72);
    private static final float SPAN = 16f; // pixels from the spine where the curl is at full strength

    public CosmeticLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, AvatarRenderState state, float yRot, float xRot) {
        if (state.isInvisible || !(state instanceof MoonvaleRenderState ms)) return;
        CosmeticStore.Worn worn = ms.moonvale$worn();
        if (worn == null) return;

        if (worn.hat() != null && state.headEquipment.isEmpty()) {
            pose.pushPose();
            getParentModel().head.translateAndRotate(pose);
            nodes.submitCustomGeometry(pose, RenderTypes.entityCutoutNoCull(worn.hat().texture), (p, vc) -> {
                for (CosmeticModel.Quad q : worn.hat().quads) {
                    for (int i = 0; i < 4; i++) {
                        float[] bb = q.corners()[i];
                        vertex(vc, p, 8f - bb[0], -bb[1], bb[2] - 8f, q.uvs()[i], -q.normal()[0], -q.normal()[1], q.normal()[2], light);
                    }
                }
            });
            pose.popPose();
        }

        if (worn.wings() != null && !state.isFallFlying && ms.moonvale$uuid() != null) {
            boolean airborne = !ms.moonvale$onGround() && !state.isPassenger || state.isVisuallySwimming;
            WingMotion.Pose wp = WingMotion.pose(ms.moonvale$uuid(), state.ageInTicks, state.isCrouching, airborne, state.walkAnimationSpeed);
            pose.pushPose();
            getParentModel().body.translateAndRotate(pose);
            nodes.submitCustomGeometry(pose, RenderTypes.entityCutoutNoCull(worn.wings().texture), (p, vc) -> {
                for (CosmeticModel.Quad q : worn.wings().quads) {
                    float side = q.leftSide() ? 1f : -1f; // Blockbench x < 8 → model x > 0
                    for (int i = 0; i < 4; i++) {
                        float[] bb = q.corners()[i];
                        float x = 8f - bb[0], y = 12f - bb[1], z = bb[2] - 8f;
                        float dx = x - side * HINGE_X, dz = z - HINGE_Z;
                        float reach = Mth.clamp(Math.abs(dx) / SPAN, 0f, 1f);
                        float a = side * (wp.fold() * MAX_FOLD + wp.bend() * reach);
                        float cos = Mth.cos(a), sin = Mth.sin(a);
                        float rx = dx * cos - dz * sin, rz = dx * sin + dz * cos;
                        float nx0 = -q.normal()[0], nz0 = q.normal()[2];
                        vertex(vc, p, rx + side * HINGE_X, y, rz + HINGE_Z, q.uvs()[i],
                                nx0 * cos - nz0 * sin, -q.normal()[1], nx0 * sin + nz0 * cos, light);
                    }
                }
            });
            pose.popPose();
        }
    }

    /** x, y, z in model pixels. */
    private static void vertex(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z, float[] uv,
                               float nx, float ny, float nz, int light) {
        vc.addVertex(p, x / 16f, y / 16f, z / 16f)
                .setColor(-1)
                .setUv(uv[0], uv[1])
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(p, nx, ny, nz);
    }
}
