package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.jspecify.annotations.Nullable;

/**
 * Client-only "mimic" entities: one never-ticked, never-added instance per creature type, used purely to
 * produce that creature's render state. This is how one generic system draws any mob model (vanilla or
 * modded) as a shadow without per-mob code. Types that cannot be instantiated fall back gracefully.
 */
public final class ShadowMimics {
    private static final Map<EntityType<?>, Entity> CACHE = new HashMap<>();
    private static final Set<EntityType<?>> FAILED = new HashSet<>();
    private static final Set<EntityType<?>> REPORTED = new HashSet<>();
    /**
     * Mimics are never added to the level, but 26.3 renderers read the entity id while extracting
     * (held-item models seed on it) and throw for an unassigned id. Negative ids never collide with
     * the positive ids the server assigns.
     */
    private static final int MIMIC_ID_BASE = -1_000_000;
    private static ClientLevel cachedLevel;

    private ShadowMimics() {}

    public static @Nullable Entity get(EntityType<?> type) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return null;
        if (level != cachedLevel) {
            CACHE.clear();
            FAILED.clear();
            cachedLevel = level;
        }
        if (FAILED.contains(type)) return null;
        Entity cached = CACHE.get(type);
        if (cached != null) return cached;
        try {
            // ignoreChecks: a preview must exist even where the creature could not spawn (e.g. Peaceful).
            Entity created = type.create(level, new EntitySpawnRequest(EntitySpawnReason.LOAD, true));
            if (created == null) {
                Simpleskills.LOGGER.warn("Summoning: {} has no client instance; it is shown without a model", type);
                FAILED.add(type);
                return null;
            }
            created.setId(MIMIC_ID_BASE - CACHE.size());
            created.setSilent(true);
            CACHE.put(type, created);
            return created;
        } catch (Throwable t) {
            Simpleskills.LOGGER.warn("Summoning: cannot create a preview of {} ({}); using fallback", type, t.toString());
            FAILED.add(type);
            return null;
        }
    }

    /**
     * Mimics never touch the level, so their own water state is always "dry" and fish render lying on their
     * side. Shadows in water, and every static display of a water creature, must look submerged.
     */
    public static void setInWater(EntityRenderState state, boolean inWater) {
        if (state instanceof LivingEntityRenderState living) living.isInWater = inWater;
    }

    /** Static displays (grimoire, aura, extraction) show water creatures swimming, not stranded. */
    public static boolean displayInWater(EntityType<?> type) {
        return SummoningTags.movement(type).aquatic();
    }

    public static void clear() {
        CACHE.clear();
        FAILED.clear();
        REPORTED.clear();
        cachedLevel = null;
    }

    /** Logs a rendering failure once per creature type instead of hiding it. */
    public static void reportFailure(EntityType<?> type, Throwable t) {
        if (REPORTED.add(type)) {
            Simpleskills.LOGGER.error("Summoning: cannot draw the shadow of {}", type, t);
        }
    }

    /** Places the mimic exactly where (and how) the given entity is, so the extracted state animates like it. */
    public static void copyPose(Entity mimic, Entity source) {
        mimic.setPos(source.getX(), source.getY(), source.getZ());
        mimic.xo = source.xo;
        mimic.yo = source.yo;
        mimic.zo = source.zo;
        mimic.xOld = source.xOld;
        mimic.yOld = source.yOld;
        mimic.zOld = source.zOld;
        mimic.setYRot(source.getYRot());
        mimic.yRotO = source.yRotO;
        mimic.setXRot(source.getXRot());
        mimic.xRotO = source.xRotO;
        mimic.tickCount = source.tickCount;
        mimic.setOnGround(source.onGround());
        if (mimic instanceof LivingEntity living && source instanceof LivingEntity src) {
            living.yBodyRot = src.yBodyRot;
            living.yBodyRotO = src.yBodyRotO;
            living.yHeadRot = src.yHeadRot;
            living.yHeadRotO = src.yHeadRotO;
        }
        if (mimic instanceof Mob mob && source instanceof Mob src) {
            mob.setAggressive(src.isAggressive());
        }
    }

    /** Static pose for auras and previews. */
    public static void setStaticPose(Entity mimic, double x, double y, double z, float yaw, int tickCount) {
        mimic.setPos(x, y, z);
        mimic.xo = x;
        mimic.yo = y;
        mimic.zo = z;
        mimic.xOld = x;
        mimic.yOld = y;
        mimic.zOld = z;
        mimic.setYRot(yaw);
        mimic.yRotO = yaw;
        mimic.setXRot(0.0F);
        mimic.xRotO = 0.0F;
        mimic.tickCount = tickCount;
        if (mimic instanceof LivingEntity living) {
            living.yBodyRot = yaw;
            living.yBodyRotO = yaw;
            living.yHeadRot = yaw;
            living.yHeadRotO = yaw;
        }
        if (mimic instanceof Mob mob) mob.setAggressive(false);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static EntityRenderState extract(Entity mimic, float partialTick) {
        EntityRenderer renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(mimic);
        return renderer.createRenderState(mimic, partialTick);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static EntityRenderer<?, ?> rendererFor(Entity mimic) {
        return (EntityRenderer) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(mimic);
    }

    /** Copies the live animation values of a summoned shadow onto the mimic's extracted state. */
    public static void copyAnimation(EntityRenderState state, LivingEntity source, float partialTick) {
        if (state instanceof LivingEntityRenderState living) {
            living.walkAnimationPos = source.walkAnimation.position(partialTick);
            living.walkAnimationSpeed = source.walkAnimation.speed(partialTick);
            living.deathTime = source.deathTime > 0 ? source.deathTime + partialTick : 0.0F;
            living.hasRedOverlay = source.hurtTime > 0 || source.deathTime > 0;
        }
        if (state instanceof ArmedEntityRenderState armed) {
            armed.swingAnimation = source.getSwingAnimation(partialTick);
        }
    }

    /**
     * Turns an extracted state into a shadow: hides the normal body pass (the appearance layer redraws it)
     * and attaches the appearance data. Returns false when the renderer has no living layers (fallback).
     */
    /** Same as {@link #applyShadow(EntityRenderState, ShadowAppearance, float, float)} with explicit visuals. */
    public static boolean applyShadow(EntityRenderState state, ShadowAppearance appearance, float alpha, float flash,
                                      ShadowAppearanceVisuals visuals) {
        boolean styled = applyShadow(state, appearance, alpha, flash);
        state.setData(ShadowRenderData.VISUALS, visuals);
        return styled;
    }

    public static boolean applyShadow(EntityRenderState state, ShadowAppearance appearance, float alpha, float flash) {
        state.nameTag = null;
        state.shadowPieces.clear();
        state.setData(ShadowRenderData.APPEARANCE, appearance);
        state.setData(ShadowRenderData.ALPHA, alpha);
        state.setData(ShadowRenderData.FLASH, flash);
        if (state instanceof LivingEntityRenderState living) {
            living.isInvisible = true;
            living.isInvisibleToPlayer = true;
            return true;
        }
        return false;
    }
}
