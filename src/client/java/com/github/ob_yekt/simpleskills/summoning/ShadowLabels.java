package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

/**
 * Multi-line world labels drawn like vanilla name tags (same billboard, background and see-through pass), with an
 * optional emblem: above the lines (summon name plate) or left of the last line (Shadow Aura label).
 */
public final class ShadowLabels {
    public static final Identifier CREST = Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "textures/entity/summoning/crest.png");
    private static final int LINE = 10;

    public enum Icon { NONE, ABOVE, LEFT_OF_LAST }

    private ShadowLabels() {}

    /** Lines are listed top to bottom; the last one sits where a vanilla name tag would. */
    public static void submit(PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, Vec3 attachment,
                              List<Component> lines, int lightCoords, Icon icon, int iconSize, int iconAlpha) {
        int n = lines.size();
        for (int i = 0; i < n; i++) {
            collector.submitNameTag(pose, attachment, (i - (n - 1)) * LINE, lines.get(i), true, lightCoords, camera);
        }
        if (icon == Icon.NONE || n == 0 || iconAlpha <= 4) return;
        float x0;
        float y0;
        if (icon == Icon.ABOVE) {
            x0 = -iconSize / 2.0F;
            y0 = -(n - 1) * LINE - 3 - iconSize;
        } else {
            int width = Minecraft.getInstance().font.width(lines.get(n - 1));
            x0 = -width / 2.0F - 3 - iconSize;
            y0 = 4 - iconSize / 2.0F;
        }
        float x1 = x0 + iconSize;
        float y1 = y0 + iconSize;
        pose.pushPose();
        pose.translate(attachment.x, attachment.y + 0.5, attachment.z);
        pose.rotate(camera.orientation);
        pose.scale(0.025F, -0.025F, 0.025F);
        collector.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(CREST), (p, vc) -> {
            Matrix4fc m = p.pose();
            int a = Math.max(0, Math.min(255, iconAlpha));
            // Both windings: visible whatever the culling state of the render type.
            vertex(m, p, vc, x0, y1, 0.0F, 1.0F, a);
            vertex(m, p, vc, x1, y1, 1.0F, 1.0F, a);
            vertex(m, p, vc, x1, y0, 1.0F, 0.0F, a);
            vertex(m, p, vc, x0, y0, 0.0F, 0.0F, a);
            vertex(m, p, vc, x0, y0, 0.0F, 0.0F, a);
            vertex(m, p, vc, x1, y0, 1.0F, 0.0F, a);
            vertex(m, p, vc, x1, y1, 1.0F, 1.0F, a);
            vertex(m, p, vc, x0, y1, 0.0F, 1.0F, a);
        });
        pose.popPose();
    }

    private static void vertex(Matrix4fc m, PoseStack.Pose p, VertexConsumer vc, float x, float y, float u, float v, int a) {
        vc.addVertex(m, x, y, -0.01F).setColor(255, 255, 255, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(p, 0.0F, 0.0F, -1.0F);
    }

    static @Nullable Vec3 above(float height) {
        return new Vec3(0.0D, height, 0.0D);
    }
}
