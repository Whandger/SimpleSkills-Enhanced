package com.github.ob_yekt.simpleskills.abyss.client;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.abyss.entity.CrimsonMimicEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

/**
 * Renders the 3D crystalline Crimson Mimic itself, oriented flush against the side, top, or bottom
 * of its host Red Crystal Block while camouflaged so the spider genuinely resembles a living crystal formation.
 */
public final class CrimsonMimicRenderer
        extends MobRenderer<CrimsonMimicEntity, CrimsonMimicRenderState, CrimsonMimicModel> {
    private static final Identifier SPIDER_TEXTURE = Identifier.fromNamespaceAndPath(
            Simpleskills.MOD_ID, "textures/entity/abyss/crimson_mimic.png");

    public CrimsonMimicRenderer(EntityRendererProvider.Context context) {
        super(context, new CrimsonMimicModel(context.bakeLayer(CrimsonMimicModel.LAYER_LOCATION)), 0.50F);
        this.addLayer(new CrimsonMimicEmissiveLayer(this));
    }

    @Override
    public CrimsonMimicRenderState createRenderState() {
        return new CrimsonMimicRenderState();
    }

    @Override
    public void extractRenderState(CrimsonMimicEntity entity, CrimsonMimicRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.mimicState = entity.getMimicState();
        state.stateTick = entity.getStateTick();
        state.revealProgress = entity.getRevealProgress(partialTick);
        state.fissureGlow = entity.getFissureGlow(partialTick);
        state.attachFace = entity.getAttachFace();
        // Suppress floor shadow while clinging to side walls or ceilings
        state.shadowRadius = (state.revealProgress < 0.25F && state.attachFace != Direction.UP) ? 0.0F : 0.48F;
    }

    @Override
    protected void setupRotations(CrimsonMimicRenderState state, PoseStack poseStack, float bodyRot, float scale) {
        // When camouflaged on a wall or ceiling, rotate the actual 3D spider flush against the crystal face!
        if (state.revealProgress < 0.5F && state.attachFace != Direction.UP) {
            poseStack.translate(0.0F, 0.45F, 0.0F);
            switch (state.attachFace) {
                case DOWN -> poseStack.rotateDegrees(Axis.XP, 180.0F);
                case NORTH -> poseStack.rotateDegrees(Axis.XP, -90.0F);
                case SOUTH -> poseStack.rotateDegrees(Axis.XP, 90.0F);
                case EAST -> poseStack.rotateDegrees(Axis.ZP, -90.0F);
                case WEST -> poseStack.rotateDegrees(Axis.ZP, 90.0F);
                case UP -> {}
            }
            poseStack.translate(0.0F, -0.45F, 0.0F);
            return;
        }
        super.setupRotations(state, poseStack, bodyRot, scale);
    }

    @Override
    protected int getBlockLightLevel(CrimsonMimicEntity entity, BlockPos pos) {
        // Match real large_red_crystal_bud (13) while camouflaged, and red_crystal_cluster (15) while telegraphing/pouncing
        int minLight = (entity.getMimicState() == CrimsonMimicEntity.STATE_PREPARING
                || entity.getMimicState() == CrimsonMimicEntity.STATE_POUNCING) ? 15 : 13;
        return Math.max(super.getBlockLightLevel(entity, pos), minLight);
    }

    @Override
    public Identifier getTextureLocation(CrimsonMimicRenderState state) {
        return SPIDER_TEXTURE;
    }
}
