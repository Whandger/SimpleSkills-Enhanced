package com.github.ob_yekt.simpleskills.abyss.client;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.abyss.entity.TheBurrowerEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

public final class TheBurrowerRenderer
        extends MobRenderer<TheBurrowerEntity, TheBurrowerRenderState, TheBurrowerModel> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            Simpleskills.MOD_ID, "textures/entity/abyss/the_burrower.png");

    public TheBurrowerRenderer(EntityRendererProvider.Context context) {
        super(context, new TheBurrowerModel(context.bakeLayer(TheBurrowerModel.LAYER_LOCATION)), 0.78F);
        this.addLayer(new TheBurrowerEmissiveLayer(this));
    }

    @Override
    public TheBurrowerRenderState createRenderState() {
        return new TheBurrowerRenderState();
    }

    @Override
    public void extractRenderState(TheBurrowerEntity entity, TheBurrowerRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.burrowState = entity.getBurrowState();
        state.attackTick = entity.getAttackTick();
        state.burrowDepth = entity.getBurrowDepth(partialTick);
    }

    @Override
    public Identifier getTextureLocation(TheBurrowerRenderState state) {
        return TEXTURE;
    }
}
