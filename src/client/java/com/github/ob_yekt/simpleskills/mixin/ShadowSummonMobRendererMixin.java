package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.summoning.MobHealthBarRenderer;
import com.github.ob_yekt.simpleskills.summoning.MobPowerEvaluator;
import com.github.ob_yekt.simpleskills.summoning.MobProfile;
import com.github.ob_yekt.simpleskills.summoning.ShadowLabels;
import com.github.ob_yekt.simpleskills.summoning.ShadowMimics;
import com.github.ob_yekt.simpleskills.summoning.ShadowRenderData;
import com.github.ob_yekt.simpleskills.summoning.ShadowSummonAccess;
import com.github.ob_yekt.simpleskills.summoning.SummoningBalance;
import com.github.ob_yekt.simpleskills.summoning.WildMobPowers;
import com.github.ob_yekt.simpleskills.summoning.WorldMobVariantAccess;
import com.github.ob_yekt.simpleskills.summoning.WorldMobScaling;
import com.github.ob_yekt.simpleskills.summoning.ShadowTier;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Styles native mob summons in their own renderer and gives every other eligible mob the stylized plate of
 * {@link MobHealthBarRenderer} (rarity, name, level, health, powers) within {@link #LABEL_RANGE} blocks, only while
 * the camera can see it.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class ShadowSummonMobRendererMixin {
    @org.spongepowered.asm.mixin.Unique private static final double LABEL_RANGE = 20.0D;

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL"))
    private void simpleskills$prepareShadowAndTargetInfo(LivingEntity entity, LivingEntityRenderState state,
                                                          float partialTick, CallbackInfo ci) {
        state.setData(ShadowRenderData.WORLD_LABEL, List.of());
        state.setData(MobHealthBarRenderer.BAR, null);
        if (entity instanceof ShadowSummonAccess shadow && shadow.simpleskills$isShadowSummon()) {
            ShadowMimics.applyShadow(state, shadow.simpleskills$appearance(), 1.0F,
                    entity.hurtTime > 0 ? 0.25F : 0.0F);
            // A shadow inherits its creature's powers, Berserk's red rage included.
            if (entity instanceof Mob shadowMob && WildMobPowers.isBerserk(shadowMob)) state.hasRedOverlay = true;
            state.nameTag = null;
            if (state.distanceToCameraSq < 20.0D * 20.0D) {
                state.setData(ShadowRenderData.WORLD_LABEL, List.of(
                        Component.translatable("summoning.simpleskills.plate.owner", shadow.simpleskills$ownerName())
                                .withColor(0xB98CFF),
                        Component.translatable("summoning.simpleskills.plate.name",
                                Component.translatable("summoning.simpleskills.shadow_name", entity.getType().getDescription()),
                                shadow.simpleskills$shadowLevel()).withColor(0xF1EAFF),
                        healthBar(entity.getHealth(), entity.getMaxHealth())));
            }
            return;
        }
        if (!(entity instanceof Mob mob) || !MobPowerEvaluator.isEligible(entity)) return;
        // Passive creatures are intentionally excluded from World Danger and never receive a floating mob plate.
        if (WorldMobScaling.isPassiveMob(mob)) return;
        // World Danger off: creatures keep their vanilla look and name tag, without the rarity/level bar.
        if (com.github.ob_yekt.simpleskills.WorldThreatHud.isWorldDangerOff()) return;
        // Berserk: the whole creature turns red while the power is active.
        if (WildMobPowers.isBerserk(mob)) state.hasRedOverlay = true;
        boolean wildVariant = entity instanceof WorldMobVariantAccess variant
                && (variant.simpleskills$wildLevel() > 0 || variant.simpleskills$wildTierOrdinal() >= 0);
        // The variant name is part of the label below, so the vanilla tag (seen from afar and through walls) goes.
        if (wildVariant) state.nameTag = null;
        // Mimics (aura ghosts, Grimoire and HUD previews) are never added to the level: they get no label.
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.level.getEntity(entity.getId()) != entity) return;
        if (state.distanceToCameraSq > LABEL_RANGE * LABEL_RANGE || !simpleskills$cameraCanSee(entity)) return;

        MobProfile profile = simpleskills$profile(entity, mob);
        int calculatedLevel = SummoningBalance.shadowLevel(profile.power(), 0);
        int displayedLevel = entity instanceof WorldMobVariantAccess variant && variant.simpleskills$wildLevel() > 0
                ? variant.simpleskills$wildLevel() : calculatedLevel;
        ShadowTier displayedTier = WorldMobScaling.variantTier(mob);
        if (displayedTier == null) displayedTier = profile.tier();
        // A name given by a player stays the title; otherwise the creature's name (the badge shows the rarity).
        Component title = !wildVariant && entity.hasCustomName() && entity.getCustomName() != null
                ? entity.getCustomName().copy()
                : entity.getType().getDescription();
        int powers = entity instanceof WorldMobVariantAccess variant ? variant.simpleskills$wildPowers() : 0;
        state.nameTag = null;
        state.setData(MobHealthBarRenderer.BAR, new MobHealthBarRenderer.Bar(title, displayedTier, displayedLevel,
                entity.getHealth(), entity.getMaxHealth(), powers));
    }

    /**
     * The server's profile of the creature. Max health is synced but attack damage is not, so on the client a
     * variant's attack attribute is still the vanilla one: rebuild it from the variant's level and rarity, the
     * same way the server scaled it, so the Power shown here matches the Shadow Aura it leaves.
     */
    @org.spongepowered.asm.mixin.Unique
    private static MobProfile simpleskills$profile(LivingEntity entity, Mob mob) {
        MobProfile profile = MobPowerEvaluator.evaluate(entity);
        ShadowTier tier = WorldMobScaling.variantTier(mob);
        net.minecraft.world.entity.ai.attributes.AttributeInstance attack =
                entity.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        if (!profile.wildVariant() || tier == null || attack == null || attack.getValue() <= 0.0) return profile;
        return MobPowerEvaluator.evaluate(entity.getType(), profile.maxHealth(),
                attack.getValue() * WorldMobScaling.damageStatMultiplier(profile.mobLevel(), tier),
                tier, profile.mobLevel(), true);
    }

    /** True when no block stands between the camera and the creature's eyes or the top of its hitbox. */
    @org.spongepowered.asm.mixin.Unique
    private static boolean simpleskills$cameraCanSee(LivingEntity entity) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return false;
        Vec3 camera = client.gameRenderer.mainCamera().position();
        Vec3 top = new Vec3(entity.getX(), entity.getBoundingBox().maxY, entity.getZ());
        return simpleskills$clear(client, camera, entity.getEyePosition())
                || simpleskills$clear(client, camera, top);
    }

    @org.spongepowered.asm.mixin.Unique
    private static boolean simpleskills$clear(Minecraft client, Vec3 from, Vec3 to) {
        return client.level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,
                client.getCameraEntity())).getType() == HitResult.Type.MISS;
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("TAIL"))
    private void simpleskills$drawMobStats(LivingEntityRenderState state, PoseStack pose, SubmitNodeCollector collector,
                                            CameraRenderState camera, CallbackInfo ci) {
        MobHealthBarRenderer.Bar bar = state.getData(MobHealthBarRenderer.BAR);
        if (bar != null) {
            MobHealthBarRenderer.submit(pose, collector, camera, state.boundingBoxHeight, state.boundingBoxWidth, bar);
            return;
        }
        List<Component> lines = state.getData(ShadowRenderData.WORLD_LABEL);
        if (lines == null || lines.isEmpty()) return;
        ShadowLabels.submit(pose, collector, camera, new Vec3(0.0D, state.boundingBoxHeight + 0.18D, 0.0D),
                lines, state.lightCoords, ShadowLabels.Icon.NONE, 0, 0);
    }

    private static Component healthBar(float health, float maxHealth) {
        float ratio = maxHealth <= 0.0F ? 0.0F : Mth.clamp(health / maxHealth, 0.0F, 1.0F);
        int filled = Math.round(ratio * 10.0F);
        int color = ratio > 0.5F ? 0x61E786 : ratio > 0.25F ? 0xF1C75B : 0xF16060;
        return Component.translatable("summoning.simpleskills.mob_overlay.health",
                Math.round(health), Math.round(maxHealth)).append(Component.literal("  "))
                .append(Component.literal("■".repeat(filled)).withColor(color))
                .append(Component.literal("■".repeat(10 - filled)).withColor(0x665F70));
    }
}
