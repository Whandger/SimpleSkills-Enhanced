package com.github.ob_yekt.simpleskills.summoning;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import org.joml.Matrix4fc;

/** Flat, rotating rune circle drawn on the ground under auras and rising summons. */
public final class ShadowCircle {
    private ShadowCircle() {}

    /**
     * @param radius   circle radius in blocks
     * @param rotation degrees
     * @param argb     tint (alpha included)
     */
    public static void submit(PoseStack pose, SubmitNodeCollector collector, float y, float radius, float rotation, int argb) {
        submit(pose, collector, ShadowAppearanceVisuals.CIRCLE, y, radius, rotation, argb);
    }

    /** Same, with another circle texture (the aura's cyan rune circle). */
    public static void submit(PoseStack pose, SubmitNodeCollector collector, net.minecraft.resources.Identifier texture, float y,
                              float radius, float rotation, int argb) {
        int a = (argb >>> 24) & 0xFF;
        if (a <= 2 || radius <= 0.01F) return;
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        pose.pushPose();
        pose.translate(0.0F, y, 0.0F);
        pose.mulPose(new org.joml.Matrix4f().rotation(Axis.YP.rotationDegrees(rotation)));
        collector.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(texture), (p, vc) -> {
            Matrix4fc m = p.pose();
            quad(m, p, vc, radius, r, g, b, a);
        });
        pose.popPose();
    }

    private static void quad(Matrix4fc m, PoseStack.Pose p, VertexConsumer vc, float s, int r, int g, int b, int a) {
        int light = LightCoordsUtil.FULL_BRIGHT;
        // Upward face
        vertex(m, p, vc, -s, -s, 0.0F, 0.0F, r, g, b, a, light, 1.0F);
        vertex(m, p, vc, -s, s, 0.0F, 1.0F, r, g, b, a, light, 1.0F);
        vertex(m, p, vc, s, s, 1.0F, 1.0F, r, g, b, a, light, 1.0F);
        vertex(m, p, vc, s, -s, 1.0F, 0.0F, r, g, b, a, light, 1.0F);
        // Downward face (visible from below / through slabs)
        vertex(m, p, vc, s, -s, 1.0F, 0.0F, r, g, b, a, light, -1.0F);
        vertex(m, p, vc, s, s, 1.0F, 1.0F, r, g, b, a, light, -1.0F);
        vertex(m, p, vc, -s, s, 0.0F, 1.0F, r, g, b, a, light, -1.0F);
        vertex(m, p, vc, -s, -s, 0.0F, 0.0F, r, g, b, a, light, -1.0F);
    }

    private static void vertex(Matrix4fc m, PoseStack.Pose p, VertexConsumer vc, float x, float z, float u, float v,
                               int r, int g, int b, int a, int light, float ny) {
        vc.addVertex(m, x, 0.0F, z).setColor(r, g, b, a).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0.0F, ny, 0.0F);
    }
}
