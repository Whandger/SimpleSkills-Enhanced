package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialHarpyEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

public final class AetherialHarpyRenderer
        extends MobRenderer<AetherialHarpyEntity, AetherialHarpyRenderState, AetherialHarpyModel> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            Simpleskills.MOD_ID, "textures/entity/aetherial/aetherial_harpy.png");

    public AetherialHarpyRenderer(EntityRendererProvider.Context context) {
        super(context, new AetherialHarpyModel(context.bakeLayer(AetherialHarpyModel.LAYER_LOCATION)), 0.55F);
        this.addLayer(new AetherialHarpyEmissiveLayer(this));
        this.addLayer(new AetherialHarpyAttackLayer(this));
    }

    @Override
    public boolean shouldRender(AetherialHarpyEntity entity, net.minecraft.client.renderer.culling.Frustum frustum,
                                double x, double y, double z, float partialTick) {
        if (entity.attackType() == AetherialHarpyEntity.ATTACK_CONVERGING_LASER) return true;
        return super.shouldRender(entity, frustum, x, y, z, partialTick);
    }

    @Override
    public AetherialHarpyRenderState createRenderState() {
        return new AetherialHarpyRenderState();
    }

    @Override
    public void extractRenderState(AetherialHarpyEntity entity, AetherialHarpyRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.attackType = entity.attackType();
        state.attackTick = entity.attackTick();
        state.partialTick = partialTick;
        state.laserTargetOffset = entity.laserTargetOffset();
    }

    @Override
    public Identifier getTextureLocation(AetherialHarpyRenderState state) {
        return TEXTURE;
    }
}
