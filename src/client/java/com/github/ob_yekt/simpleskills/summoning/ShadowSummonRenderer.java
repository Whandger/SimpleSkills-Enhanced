package com.github.ob_yekt.simpleskills.summoning;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.jspecify.annotations.Nullable;

/**
 * Renders a summoned shadow by borrowing the original creature's renderer through its client mimic: same
 * model, same animations, drawn with the owner's chosen appearance. During the first second the shadow
 * rises out of a rune circle.
 */
public final class ShadowSummonRenderer extends EntityRenderer<ShadowSummonEntity, ShadowSummonRenderer.State> {

    public ShadowSummonRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    protected boolean shouldShowName(ShadowSummonEntity entity, double distanceToCameraSq) {
        return entity.hasCustomName() && distanceToCameraSq < 14.0D * 14.0D;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(ShadowSummonEntity entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.scale = entity.renderScale();
        state.appearance = entity.appearance();
        state.summonAge = entity.summonAge(partialTick);
        state.mimicState = null;
        state.mimic = null;

        float rise = Mth.clamp(state.summonAge / ShadowSummonEntity.SUMMON_ANIMATION_TICKS, 0.0F, 1.0F);
        state.rise = rise;
        float dying = entity.deathTime > 0 ? Mth.clamp((entity.deathTime + partialTick) / 20.0F, 0.0F, 1.0F) : 0.0F;
        float flash = (1.0F - rise) * 0.8F + (entity.hurtTime > 0 ? 0.25F : 0.0F) + dying * 0.6F;

        EntityType<?> type = entity.mimicType().orElse(null);
        state.nameTag = null;
        state.plateLines = null;
        if (type == null) return;
        // Name plate: crest, "Owner: <player>" and "Shadow Wolf [Lvl 24]".
        if (entity.isAlive() && rise > 0.6F && state.distanceToCameraSq < 16.0D * 16.0D) {
            Component owner = Component.translatable("summoning.simpleskills.plate.owner", entity.ownerName()).withColor(0xB98CFF);
            Component name = Component.translatable("summoning.simpleskills.plate.name",
                    Component.translatable("summoning.simpleskills.shadow_name", type.getDescription()), entity.shadowLevel());
            state.plateLines = List.of(owner, name);
            state.nameTagAttachment = new Vec3(0.0D, state.boundingBoxHeight + 0.05D, 0.0D);
        }
        Entity mimic = ShadowMimics.get(type);
        if (mimic == null) return;
        try {
            ShadowMimics.copyPose(mimic, entity);
            EntityRenderState inner = ShadowMimics.extract(mimic, partialTick);
            ShadowMimics.copyAnimation(inner, entity, partialTick);
            ShadowMimics.setInWater(inner, entity.isInWater());
            float alpha = rise * (1.0F - dying);
            state.styled = ShadowMimics.applyShadow(inner, state.appearance, alpha, Math.min(1.0F, flash));
            state.mimicState = inner;
            state.mimic = mimic;
        } catch (Throwable t) {
            state.mimicState = null;
            ShadowMimics.reportFailure(type, t);
        }
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        ShadowAppearanceVisuals visuals = ShadowAppearanceVisuals.of(state.appearance);
        // Rune circle while rising, fading out once the shadow stands.
        if (state.rise < 1.0F) {
            float circleAlpha = state.rise < 0.8F ? 1.0F : (1.0F - state.rise) / 0.2F;
            float radius = Math.max(0.8F, state.boundingBoxWidth * 1.2F) * (0.6F + 0.4F * state.rise);
            ShadowCircle.submit(pose, collector, 0.02F, radius, state.ageInTicks * 6.0F,
                    (Math.round(220 * circleAlpha) << 24) | (visuals.overlayTint() & 0xFFFFFF));
        }

        if (state.mimicState != null && state.mimic != null) {
            pose.pushPose();
            // Emerging from the ground: start sunk below the circle and rise.
            float sink = (1.0F - easeOut(state.rise)) * state.boundingBoxHeight;
            pose.translate(0.0F, -sink, 0.0F);
            pose.scale(state.scale, state.scale, state.scale);
            EntityRenderer renderer = ShadowMimics.rendererFor(state.mimic);
            renderer.submit(state.mimicState, pose, collector, camera);
            pose.popPose();
        }
        if (state.plateLines != null) {
            ShadowLabels.submit(pose, collector, camera, state.nameTagAttachment, state.plateLines, state.lightCoords,
                    ShadowLabels.Icon.ABOVE, 14, 255);
        }
        super.submit(state, pose, collector, camera);
    }

    private static float easeOut(float t) {
        float inv = 1.0F - t;
        return 1.0F - inv * inv * inv;
    }

    public static final class State extends EntityRenderState {
        public float scale = 1.0F;
        public float summonAge;
        public float rise = 1.0F;
        public boolean styled;
        public ShadowAppearance appearance = ShadowAppearance.VOID;
        public @Nullable EntityRenderState mimicState;
        public @Nullable Entity mimic;
        public @Nullable List<Component> plateLines;
    }
}
