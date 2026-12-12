package com.github.ob_yekt.simpleskills.abyss;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.mixin.ModelPartAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.joml.Matrix4fc;

/**
 * Renders physical Abyssal crimson crystals (using the real red crystal textures) rooted directly
 * onto the live posed body cubes of any affected mob or player, growing noticeably larger and denser
 * as Crimson Blight level increases (Level I -> Level II -> Level III).
 */
public final class CrimsonBlightLayer<S extends LivingEntityRenderState, M extends EntityModel<S>>
        extends RenderLayer<S, M> {
    private static final Identifier MEDIUM_BUD_TEXTURE = Identifier.fromNamespaceAndPath(
            Simpleskills.MOD_ID, "textures/block/medium_red_crystal_bud.png");
    private static final Identifier LARGE_BUD_TEXTURE = Identifier.fromNamespaceAndPath(
            Simpleskills.MOD_ID, "textures/block/large_red_crystal_bud.png");
    private static final Identifier CLUSTER_TEXTURE = Identifier.fromNamespaceAndPath(
            Simpleskills.MOD_ID, "textures/block/red_crystal_cluster.png");

    // Skip thin outer skin-layer overlays (player jacket/pants/sleeves/hat/cloak) so crystals root on core limbs
    private static final Set<String> SKIPPED_OVERLAY_PARTS = Set.of(
            "hat", "jacket", "left_sleeve", "right_sleeve", "left_pants", "right_pants",
            "cloak", "ear", "ears"
    );

    public CrimsonBlightLayer(RenderLayerParent<S, M> parent, EntityModelSet modelSet) {
        super(parent);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
                       S state, float yRot, float xRot) {
        if (state.isInvisible || !(state instanceof CrimsonBlightRenderState blightState)) {
            return;
        }
        int amplifier = blightState.simpleskills$getCrimsonBlightLevel();
        if (amplifier < 0) return;

        int tier = Mth.clamp(amplifier, 0, 2); // 0 = Level I, 1 = Level II, 2 = Level III
        ModelPart root = this.getParentModel().root();
        if (root == null) return;

        int blockLight = Math.max((packedLight >> 4) & 0xF, 13);
        int skyLight = (packedLight >> 20) & 0xF;
        int crystalLight = LightCoordsUtil.pack(blockLight, skyLight);

        int[] partCounter = {0};
        float pulse = 0.65F + 0.35F * Mth.sin(state.ageInTicks * 0.22F);
        visitAndGrowCrystals(root, "root", poseStack, collector, crystalLight, tier, pulse, partCounter);
    }

    private static void visitAndGrowCrystals(ModelPart part, String name, PoseStack poseStack,
                                             SubmitNodeCollector collector, int crystalLight,
                                             int tier, float pulse, int[] partCounter) {
        if (!part.visible || SKIPPED_OVERLAY_PARTS.contains(name)) return;

        poseStack.pushPose();
        part.translateAndRotate(poseStack);

        ModelPartAccessor acc = (ModelPartAccessor) (Object) part;
        if (!part.skipDraw) {
            List<ModelPart.Cube> cubes = acc.simpleskills$getCubes();
            if (!cubes.isEmpty()) {
                int partIdx = partCounter[0]++;
                ModelPart.Cube anchor = pickLargestCube(cubes);
                if (anchor != null) {
                    growCrystalsOnCube(anchor, partIdx, poseStack, collector, crystalLight, tier, pulse);
                }
            }
        }

        for (Map.Entry<String, ModelPart> entry : acc.simpleskills$getChildren().entrySet()) {
            visitAndGrowCrystals(entry.getValue(), entry.getKey(), poseStack, collector, crystalLight,
                    tier, pulse, partCounter);
        }

        poseStack.popPose();
    }

    private static ModelPart.Cube pickLargestCube(List<ModelPart.Cube> cubes) {
        ModelPart.Cube best = null;
        float bestVol = 0.0F;
        for (ModelPart.Cube c : cubes) {
            float vol = Math.abs((c.maxX - c.minX) * (c.maxY - c.minY) * (c.maxZ - c.minZ));
            if (vol > bestVol) {
                bestVol = vol;
                best = c;
            }
        }
        return bestVol >= 8.0F ? best : null;
    }

    private static Identifier textureFor(int tier, int index) {
        return switch (tier) {
            case 0 -> (index == 0) ? LARGE_BUD_TEXTURE : MEDIUM_BUD_TEXTURE;
            case 1 -> (index % 2 == 0) ? CLUSTER_TEXTURE : LARGE_BUD_TEXTURE;
            default -> CLUSTER_TEXTURE;
        };
    }

    private static void growCrystalsOnCube(ModelPart.Cube cube, int partIdx, PoseStack poseStack,
                                           SubmitNodeCollector collector, int crystalLight,
                                           int tier, float pulse) {
        float x0 = cube.minX / 16.0F;
        float x1 = cube.maxX / 16.0F;
        float y0 = cube.minY / 16.0F;
        float y1 = cube.maxY / 16.0F;
        float z0 = cube.minZ / 16.0F;
        float z1 = cube.maxZ / 16.0F;

        float sx = Math.max(0.06F, x1 - x0);
        float sy = Math.max(0.06F, y1 - y0);
        float sz = Math.max(0.06F, z1 - z0);
        float cx = (x0 + x1) * 0.5F;
        float cy = (y0 + y1) * 0.5F;
        float cz = (z0 + z1) * 0.5F;
        boolean largePart = (sx * sy * sz) >= 0.08F;

        // Higher debuff level -> both more clusters AND visibly larger crystals!
        int clusterCount = switch (tier) {
            case 0 -> largePart ? 2 : 1;
            case 1 -> largePart ? 3 : 2;
            default -> largePart ? 4 : 3;
        };

        float tierScale = switch (tier) {
            case 0 -> 1.00F; // Level I: medium sharp crystals sticking cleanly out of the mob
            case 1 -> 1.42F; // Level II: clearly bigger crystal growths
            default -> 1.88F; // Level III: massive jagged crimson clusters encasing the mob
        };
        float baseScale = Mth.clamp((sx + sy + sz) * 0.22F, 0.24F, 0.46F) * tierScale;

        // Embed base slightly inside the cube surface so crystals are physically rooted on the mob texture (no floating)
        float embed = 0.030F;
        float glowStrength = (0.28F + tier * 0.14F) * pulse;
        int glowR = Mth.clamp(Math.round(165 * glowStrength), 25, 190);
        int glowG = Mth.clamp(Math.round(28 * glowStrength), 5, 45);
        int glowB = Mth.clamp(Math.round(45 * glowStrength), 10, 65);

        for (int i = 0; i < clusterCount; i++) {
            int hash = (partIdx * 31 + i * 17) & 0xFF;
            int face = (partIdx + i) % 5; // 0:+X, 1:-X, 2:+Z, 3:-Z, 4:-Y (top in entity model space)

            float u = ((hash & 7) / 7.0F - 0.5F) * 0.52F;
            float v = (((hash >> 3) & 7) / 7.0F - 0.5F) * 0.52F;
            float cScale = baseScale * (0.85F + ((hash >> 6) / 3.0F) * 0.32F);
            Identifier texture = textureFor(tier, i);

            poseStack.pushPose();
            switch (face) {
                case 0 -> { // +X side face
                    poseStack.translate(x1 - embed, cy + u * sy, cz + v * sz);
                    poseStack.rotateDegrees(Axis.ZP, -90.0F);
                }
                case 1 -> { // -X side face
                    poseStack.translate(x0 + embed, cy + u * sy, cz + v * sz);
                    poseStack.rotateDegrees(Axis.ZP, 90.0F);
                }
                case 2 -> { // +Z back face
                    poseStack.translate(cx + u * sx, cy + v * sy, z1 - embed);
                    poseStack.rotateDegrees(Axis.XP, 90.0F);
                }
                case 3 -> { // -Z front face
                    poseStack.translate(cx + u * sx, cy + v * sy, z0 + embed);
                    poseStack.rotateDegrees(Axis.XP, -90.0F);
                }
                default -> { // -Y top face (in Minecraft entity model space, -Y is UP)
                    poseStack.translate(cx + u * sx, y0 + embed, cz + v * sz);
                    poseStack.rotateDegrees(Axis.XP, 180.0F);
                }
            }
            poseStack.rotateDegrees(Axis.YP, (hash % 12) * 30.0F);
            poseStack.scale(cScale, cScale * 1.15F, cScale);

            collector.order(1).submitCustomGeometry(poseStack, RenderTypes.entityCutout(texture),
                    (pose, vc) -> emitClusterBlades(pose, vc, crystalLight, 255, 255, 255, 255));

            collector.order(2).submitCustomGeometry(poseStack, RenderTypes.eyes(texture),
                    (pose, vc) -> emitClusterBlades(pose, vc, 0x00F000F0, glowR, glowG, glowB, 255));

            poseStack.popPose();
        }
    }

    /** Two perpendicular crossed crystal blades rooted at Y = 0 growing outward toward +Y. */
    private static void emitClusterBlades(PoseStack.Pose pose, VertexConsumer vc, int light,
                                          int r, int g, int b, int a) {
        float half = 0.50F;
        Matrix4fc m = pose.pose();
        addDoubleQuad(m, pose, vc, -half, 0.0F, -half, half, 1.0F, half, light, r, g, b, a);
        addDoubleQuad(m, pose, vc, -half, 0.0F, half, half, 1.0F, -half, light, r, g, b, a);
    }

    private static void addDoubleQuad(Matrix4fc m, PoseStack.Pose pose, VertexConsumer vc,
                                      float x0, float y0, float z0, float x1, float y1, float z1,
                                      int light, int r, int g, int b, int a) {
        vc.addVertex(m, x0, y1, z0).setColor(r, g, b, a).setUv(0.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
        vc.addVertex(m, x0, y0, z0).setColor(r, g, b, a).setUv(0.0F, 1.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
        vc.addVertex(m, x1, y0, z1).setColor(r, g, b, a).setUv(1.0F, 1.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
        vc.addVertex(m, x1, y1, z1).setColor(r, g, b, a).setUv(1.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);

        vc.addVertex(m, x1, y1, z1).setColor(r, g, b, a).setUv(1.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
        vc.addVertex(m, x1, y0, z1).setColor(r, g, b, a).setUv(1.0F, 1.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
        vc.addVertex(m, x0, y0, z0).setColor(r, g, b, a).setUv(0.0F, 1.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
        vc.addVertex(m, x0, y1, z0).setColor(r, g, b, a).setUv(0.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
