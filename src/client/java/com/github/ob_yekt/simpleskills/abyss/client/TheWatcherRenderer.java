package com.github.ob_yekt.simpleskills.abyss.client;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.abyss.entity.TheWatcherEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

public final class TheWatcherRenderer
        extends MobRenderer<TheWatcherEntity, TheWatcherRenderState, TheWatcherModel> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            Simpleskills.MOD_ID, "textures/entity/abyss/the_watcher.png");

    public TheWatcherRenderer(EntityRendererProvider.Context context) {
        super(context, new TheWatcherModel(context.bakeLayer(TheWatcherModel.LAYER_LOCATION)), 0.52F);
        this.addLayer(new TheWatcherEmissiveLayer(this));
    }

    @Override
    public TheWatcherRenderState createRenderState() {
        return new TheWatcherRenderState();
    }

    @Override
    public void extractRenderState(TheWatcherEntity entity, TheWatcherRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.watcherState = entity.getWatcherState();
        state.stareTicks = entity.getStareTicks();
        state.attackTick = entity.getAttackTick();
        state.crimsonGlow = entity.getCrimsonGlowIntensity(partialTick);
    }

    @Override
    public Identifier getTextureLocation(TheWatcherRenderState state) {
        return TEXTURE;
    }
}
