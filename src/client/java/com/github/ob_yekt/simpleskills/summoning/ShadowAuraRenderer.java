package com.github.ob_yekt.simpleskills.summoning;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The Shadow Aura left by a slain creature: a dark silhouette of that creature (its real model, drawn in the
 * Void style) hovering over a rotating rune circle. Each synced phase gets its own animation: rise, idle
 * breathing, failure shake, the success cinematic (glow, circle expands, the shadow rises, turns to face the
 * player, then collapses into energy) and the dissipation when all attempts fail or the aura expires.
 */
public final class ShadowAuraRenderer extends EntityRenderer<ShadowAuraEntity, ShadowAuraRenderer.State> {
    private static final float MAX_HEIGHT = 2.6F;
    private static final float MAX_WIDTH = 2.4F;

    public ShadowAuraRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public boolean shouldRender(ShadowAuraEntity entity, Frustum frustum, double x, double y, double z, float partialTick) {
        // The silhouette can be larger than the aura's small hitbox.
        return entity.distanceToSqr(x, y, z) < 64.0D * 64.0D;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(ShadowAuraEntity entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.phase = entity.phase();
        state.phaseAge = entity.phaseAge(partialTick);
        state.tierColor = entity.tier().color();
        state.mimicState = null;
        state.mimic = null;
        state.renderScale = 1.0F;
        state.silhouetteHeight = 1.2F;

        Anim anim = animate(state.phase, state.phaseAge, state.ageInTicks);
        state.anim = anim;

        // Facing: fixed yaw normally, the absorbing player during the success cinematic.
        float yaw = entity.getYRot();
        if (state.phase == ShadowAuraEntity.PHASE_SUCCESS && state.phaseAge >= 35.0F) {
            Entity target = entity.level().getEntity(entity.absorberId());
            if (target == null) target = Minecraft.getInstance().player;
            if (target != null) {
                Vec3 d = target.position().subtract(entity.position());
                float face = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90.0F;
                float turn = Mth.clamp((state.phaseAge - 35.0F) / 12.0F, 0.0F, 1.0F);
                yaw = Mth.rotLerp(turn, yaw, face);
            }
        }

        EntityType<?> type = entity.mobType().orElse(null);
        Entity mimic = type == null ? null : ShadowMimics.get(type);
        if (mimic != null) {
            try {
                float w = Math.max(0.3F, mimic.getBbWidth());
                float h = Math.max(0.3F, mimic.getBbHeight());
                float fit = Math.min(1.0F, Math.min(MAX_HEIGHT / h, MAX_WIDTH / w));
                state.renderScale = fit;
                state.silhouetteHeight = h * fit;
                ShadowMimics.setStaticPose(mimic, state.x, state.y, state.z, yaw, entity.tickCount);
                EntityRenderState inner = ShadowMimics.extract(mimic, partialTick);
                ShadowMimics.setInWater(inner, ShadowMimics.displayInWater(type));
                ShadowMimics.applyShadow(inner, ShadowAppearance.SPECTRAL, anim.alpha, anim.flash, ShadowAppearanceVisuals.AURA_GHOST);
                state.mimicState = inner;
                state.mimic = mimic;
            } catch (Throwable t) {
                state.mimicState = null;
                ShadowMimics.reportFailure(type, t);
            }
        }

        // Two-line label while the aura can be interacted with: "SHADOW AURA" / "Elite Shadow Wolf (Level 24)".
        state.nameTag = null;
        state.labelLines = null;
        double distSq = state.distanceToCameraSq;
        boolean interactable = state.phase == ShadowAuraEntity.PHASE_IDLE || state.phase == ShadowAuraEntity.PHASE_RISING
                || state.phase == ShadowAuraEntity.PHASE_FAILED;
        if (interactable && distSq < 12.0D * 12.0D && type != null) {
            Component title = Component.translatable("summoning.simpleskills.aura.title")
                    .withStyle(net.minecraft.ChatFormatting.BOLD).withColor(0xC27BFF);
            Component subtitle = Component.translatable("summoning.simpleskills.aura.subtitle",
                    Component.translatable(entity.tier().translationKey())
                            .withColor(net.minecraft.util.ARGB.srgbLerp(0.35F, state.tierColor, 0xFFFFFFFF) & 0xFFFFFF),
                    Component.translatable("summoning.simpleskills.shadow_name", type.getDescription()),
                    entity.shadowLevel());
            MobProfile profile = MobPowerEvaluator.evaluate(type, entity.maxHealth(), entity.attack(),
                    entity.tier(), entity.mobLevel());
            Component stats = Component.translatable("summoning.simpleskills.aura.stats",
                    ShadowUi.fmt(entity.maxHealth()), ShadowUi.grouped(Math.round(profile.power())))
                    .withColor(0xE7D8FF);
            state.labelLines = java.util.List.of(title, subtitle, stats);
            state.nameTagAttachment = new Vec3(0.0D, state.silhouetteHeight + 0.35D + anim.lift, 0.0D);
            float fadeIn = state.phase == ShadowAuraEntity.PHASE_RISING
                    ? Mth.clamp(state.phaseAge / ShadowAuraEntity.RISING_TICKS, 0.0F, 1.0F) : 1.0F;
            state.labelAlpha = Math.round(255 * fadeIn);
        }
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        Anim anim = state.anim;
        float t = state.ageInTicks;

        // Ground: dark rune circle with glowing cyan runes, plus a faint counter-rotating inner ring.
        float baseRadius = Math.max(0.9F, state.silhouetteHeight * 0.55F);
        float glow = 0.85F + 0.15F * Mth.sin(t * 0.13F);
        ShadowCircle.submit(pose, collector, ShadowAppearanceVisuals.AURA_CIRCLE, 0.03F, baseRadius * anim.circleScale, t * 1.6F,
                argb(anim.circleAlpha * glow, 0xFFFFFF));
        ShadowCircle.submit(pose, collector, 0.035F, baseRadius * 0.55F * anim.circleScale, -t * 3.0F,
                argb(anim.circleAlpha * 0.45F, 0x7FE8FF));

        if (state.mimicState != null && state.mimic != null && anim.alpha > 0.01F && anim.scale > 0.01F) {
            pose.pushPose();
            pose.translate(anim.shakeX, anim.lift, 0.0F);
            float s = state.renderScale * anim.scale;
            pose.scale(s, s * anim.stretchY, s);
            EntityRenderer renderer = ShadowMimics.rendererFor(state.mimic);
            renderer.submit(state.mimicState, pose, collector, camera);
            pose.popPose();
        }

        // Energy core during the absorption phase.
        if (anim.coreAlpha > 0.01F) {
            pose.pushPose();
            pose.translate(0.0F, anim.lift + state.silhouetteHeight * 0.5F, 0.0F);
            pose.mulPose(new org.joml.Matrix4f().rotation(Axis.XP.rotationDegrees(90.0F)));
            ShadowCircle.submit(pose, collector, 0.0F, 0.35F + anim.coreAlpha * 0.4F, t * 12.0F,
                    argb(anim.coreAlpha, 0xE8D0FF));
            pose.popPose();
        }
        if (state.labelLines != null) {
            ShadowLabels.submit(pose, collector, camera, state.nameTagAttachment, state.labelLines, state.lightCoords,
                    ShadowLabels.Icon.LEFT_OF_LAST, 10, state.labelAlpha);
        }
        super.submit(state, pose, collector, camera);
    }

    private static int argb(float alpha, int rgb) {
        return (Math.round(Mth.clamp(alpha, 0.0F, 1.0F) * 255.0F) << 24) | (rgb & 0xFFFFFF);
    }

    /** Pure function of the synced phase and its age: identical on every client. */
    static Anim animate(int phase, float age, float ticks) {
        Anim a = new Anim();
        float bob = Mth.sin(ticks * 0.08F) * 0.06F;
        switch (phase) {
            case ShadowAuraEntity.PHASE_RISING -> {
                float p = Mth.clamp(age / ShadowAuraEntity.RISING_TICKS, 0.0F, 1.0F);
                a.alpha = 0.85F * p;
                a.lift = (p - 1.0F) * 0.9F + 0.15F;
                a.circleScale = 0.3F + 0.7F * p;
                a.circleAlpha = p;
                a.flash = (1.0F - p) * 0.4F;
            }
            case ShadowAuraEntity.PHASE_FAILED -> {
                float p = Mth.clamp(age / ShadowAuraEntity.FAILED_TICKS, 0.0F, 1.0F);
                float damp = 1.0F - p;
                a.alpha = 0.85F - 0.35F * damp;
                a.lift = 0.15F + bob;
                a.shakeX = Mth.sin(age * 2.8F) * 0.12F * damp;
                a.circleScale = 1.0F - 0.15F * damp;
                a.circleAlpha = 1.0F - 0.5F * damp;
                a.flash = 0.0F;
            }
            case ShadowAuraEntity.PHASE_SUCCESS -> {
                // 0-15 glow + circle expands, 15-35 particles converge / the shadow rises,
                // 35-66 it turns toward the player, 66-100 it becomes energy and is absorbed.
                a.alpha = 0.9F;
                a.circleScale = 1.0F + 0.8F * Mth.clamp(age / 15.0F, 0.0F, 1.0F);
                a.circleAlpha = 1.0F;
                a.flash = 0.35F * Mth.clamp(age / 15.0F, 0.0F, 1.0F);
                a.lift = 0.15F + 0.75F * smooth(Mth.clamp((age - 15.0F) / 20.0F, 0.0F, 1.0F));
                if (age >= 35.0F) a.flash = 0.35F + 0.25F * Mth.clamp((age - 35.0F) / 31.0F, 0.0F, 1.0F);
                if (age >= 66.0F) {
                    float p = Mth.clamp((age - 66.0F) / 18.0F, 0.0F, 1.0F);
                    a.flash = 0.6F + 0.4F * p;
                    a.scale = 1.0F - p;
                    a.stretchY = 1.0F + p * 0.8F;
                    a.coreAlpha = p < 1.0F ? p : Math.max(0.0F, 1.0F - (age - 84.0F) / 10.0F);
                    a.circleAlpha = Math.max(0.0F, 1.0F - (age - 66.0F) / 34.0F);
                }
            }
            case ShadowAuraEntity.PHASE_DISSIPATE -> {
                float p = Mth.clamp(age / ShadowAuraEntity.DISSIPATE_TICKS, 0.0F, 1.0F);
                a.alpha = 0.85F * (1.0F - p);
                a.lift = 0.15F - 0.5F * p * p;
                a.shakeX = Mth.sin(age * 1.9F) * 0.05F * (1.0F - p);
                a.scale = 1.0F + 0.25F * p;
                a.stretchY = 1.0F - 0.55F * p;
                a.circleScale = 1.0F + 0.6F * p;
                a.circleAlpha = 1.0F - p;
            }
            default -> {
                a.alpha = 0.82F + 0.06F * Mth.sin(ticks * 0.11F);
                a.lift = 0.15F + bob;
                a.scale = 1.0F + 0.015F * Mth.sin(ticks * 0.09F);
            }
        }
        return a;
    }

    private static float smooth(float t) {
        return t * t * (3.0F - 2.0F * t);
    }

    static final class Anim {
        float alpha = 0.85F;
        float flash;
        float lift = 0.15F;
        float shakeX;
        float scale = 1.0F;
        float stretchY = 1.0F;
        float circleScale = 1.0F;
        float circleAlpha = 1.0F;
        float coreAlpha;
    }

    public static final class State extends EntityRenderState {
        public int phase;
        public float phaseAge;
        public int tierColor;
        public float renderScale = 1.0F;
        public float silhouetteHeight = 1.2F;
        Anim anim = new Anim();
        public @Nullable EntityRenderState mimicState;
        public @Nullable Entity mimic;
        public java.util.@Nullable List<Component> labelLines;
        public int labelAlpha = 255;
    }
}
