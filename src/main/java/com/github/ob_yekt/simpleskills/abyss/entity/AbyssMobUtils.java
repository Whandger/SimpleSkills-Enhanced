package com.github.ob_yekt.simpleskills.abyss.entity;

import com.github.ob_yekt.simpleskills.abyss.AbyssContent;
import com.github.ob_yekt.simpleskills.abyss.AbyssWorldgen;
import com.github.ob_yekt.simpleskills.abyss.CrimsonBlightEffect;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Shared combat debuff and Abyss natural-spawn helpers for Abyssal predators. */
public final class AbyssMobUtils {
    private AbyssMobUtils() {}

    /** Applies or intensifies Rune Legacy's Crimson Blight debuff on a target. */
    public static void applyCrimsonBlight(LivingEntity target, LivingEntity attacker,
                                          int durationTicks, int baseAmplifier) {
        if (target == null || target.level().isClientSide()) return;
        Holder<MobEffect> effect = BuiltInRegistries.MOB_EFFECT.get(CrimsonBlightEffect.ID).orElse(null);
        if (effect == null) return;
        MobEffectInstance existing = target.getEffect(effect);
        int amp = existing == null
                ? Math.min(2, Math.max(0, baseAmplifier))
                : Math.min(2, Math.max(existing.getAmplifier(), baseAmplifier) + (existing.getDuration() > 40 ? 1 : 0));
        target.addEffect(new MobEffectInstance(effect, durationTicks, amp, false, true), attacker);
    }

    public static boolean isCrimsonCrystalBlock(BlockState state) {
        if (state == null) return false;
        Block b = state.getBlock();
        return b == AbyssContent.RED_CRYSTAL_BLOCK
                || b == AbyssContent.BUDDING_RED_CRYSTAL_BLOCK
                || b == AbyssContent.RED_CRYSTAL_CLUSTER
                || b == AbyssContent.LARGE_RED_CRYSTAL_BUD
                || b == AbyssContent.MEDIUM_RED_CRYSTAL_BUD
                || b == AbyssContent.SMALL_RED_CRYSTAL_BUD
                || b == AbyssContent.CRIMSON_CORRUPTED_STONE
                || b == AbyssContent.HEAVY_CRIMSON_CORRUPTED_STONE;
    }

    public static boolean isAbyssRockOrCrystal(BlockState state) {
        if (state == null) return false;
        Block b = state.getBlock();
        return b == AbyssContent.ABYSSAL_STONE
                || b == AbyssContent.CRACKED_ABYSSAL_STONE
                || isCrimsonCrystalBlock(state);
    }

    public static boolean canSpawnInAbyss(ServerLevelAccessor level, BlockPos pos, EntitySpawnReason reason) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) return false;
        if (EntitySpawnReason.isSpawner(reason) || reason == EntitySpawnReason.SPAWN_ITEM_USE
                || reason == EntitySpawnReason.COMMAND) {
            return true;
        }
        return AbyssWorldgen.isOverworld(level) && AbyssWorldgen.isAbyssY(pos.getY());
    }
}
