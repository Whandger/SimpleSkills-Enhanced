package com.github.ob_yekt.simpleskills.prayer;

import com.github.ob_yekt.simpleskills.prayer.eletro.PrayerSparkVfx;
import com.github.ob_yekt.simpleskills.prayer.fx.PrayerVfxStyles;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;

/**
 * Renderer das magias de Oração. O desenho de cada magia fica no estilo visual travado na entidade
 * (Old Skills / New Skill, ver {@link PrayerVfxStyles}); aqui só se extrai o estado e se despacha.
 */
public final class PrayerVfxRenderer extends EntityRenderer<PrayerVfxEntity, PrayerVfxRenderer.State> {
    public PrayerVfxRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0;
    }

    @Override
    public boolean shouldRender(PrayerVfxEntity entity, net.minecraft.client.renderer.culling.Frustum frustum,
                               double x, double y, double z, float partialTick) {
        return true;
    }

    @Override public State createRenderState() { return new State(); }

    @Override
    public void extractRenderState(PrayerVfxEntity entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.style = entity.style();
        state.end = entity.endOffset(partialTick);
        state.hand = entity.handOffset(partialTick);
        // Relógio de animação: nos projéteis reais o voo dura distância / velocidade, não um tempo fixo.
        state.age = entity.animAge(partialTick);
        state.duration = entity.maxLife();
        state.seed = entity.getUUID().getLeastSignificantBits() ^ entity.getUUID().getMostSignificantBits();
        state.visualStyle = PrayerVfxStyles.of(entity);
        PrayerSoundtrack.update(entity, abilityOf(state.style), state.hand, state.end, state.age, state.duration);
    }

    public static PrayerAbility abilityOf(int style) {
        return switch (style) {
            case 0 -> PrayerAbility.LIGHTNING_BOLT;
            case 1 -> PrayerAbility.DIVINE_HEALING;
            case 2 -> PrayerAbility.METEOR;
            default -> PrayerVisualEffects.abilityForStyle(style);
        };
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.style == PrayerVisualEffects.STYLE_CRIMSON_SPARK) {
            // Barreira do Colosso Carmesim: o mesmo Spark, pintado de vermelho (não é magia do jogador).
            float age = state.age;
            collector.submitCustomGeometry(pose, RenderTypes.lightning(), (matrix, vertices) ->
                    PrayerSparkVfx.drawCrimson(matrix.pose(), vertices, state.hand, state.end, age, state.duration));
            return;
        }
        PrayerAbility ability = abilityOf(state.style);
        if (ability != null) state.visualStyle.style().submit(state, ability, pose, collector, camera);
    }

    public static final class State extends EntityRenderState {
        public int style, duration;
        public float age;
        public long seed;
        public Vec3 end = Vec3.ZERO;
        public Vec3 hand = Vec3.ZERO;
        public PrayerVfxStyles visualStyle = PrayerVfxStyles.DEFAULT;
    }
}
