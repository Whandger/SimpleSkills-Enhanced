package com.github.ob_yekt.simpleskills.summoning;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

/** The single place where a creature's power is evaluated. Uses MAX health, never remaining health. */
public final class MobPowerEvaluator {
    /** Hostile creatures without a melee attack attribute (e.g. Ghast) still count as dangerous. */
    private static final double RANGED_FALLBACK_ATTACK = 4.0;

    private MobPowerEvaluator() {}

    /** True when this entity may drop a Shadow Aura at all. */
    public static boolean isEligible(LivingEntity entity) {
        if (!(entity instanceof Mob)) return false;               // players, armor stands
        if (entity instanceof Player) return false;
        if (entity instanceof ShadowSummonEntity) return false;   // shadows never drop auras
        return !entity.getType().builtInRegistryHolder().is(SummoningTags.EXCLUDED);
    }

    public static MobProfile evaluate(LivingEntity entity) {
        double maxHealth = Math.max(1.0, entity.getMaxHealth());
        double attack = 0.0;
        AttributeInstance attackAttr = entity.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attackAttr != null) attack = Math.max(0.0, attackAttr.getValue());
        if (attack <= 0.0 && entity instanceof Enemy) attack = RANGED_FALLBACK_ATTACK;
        return evaluate(entity.getType(), maxHealth, attack);
    }

    public static MobProfile evaluate(EntityType<?> type, double maxHealth, double attack) {
        boolean boss = type.builtInRegistryHolder().is(SummoningTags.BOSSES);
        boolean elite = !boss && (type.builtInRegistryHolder().is(SummoningTags.ELITES) || maxHealth >= SummoningConfig.eliteHealthThreshold);
        if (boss) attack = Math.max(attack, SummoningConfig.powerBossMinAttack);

        double power = maxHealth * SummoningConfig.powerHealthWeight
                + attack * SummoningConfig.powerAttackWeight
                + (boss ? SummoningConfig.powerBossBonus : elite ? SummoningConfig.powerEliteBonus : 0.0);
        power = Math.max(1.0, power);
        double difficulty = power / (power + Math.max(1.0, SummoningConfig.powerHalfPoint));

        ShadowTier tier;
        if (boss) tier = ShadowTier.BOSS;
        else if (elite || power >= 200) tier = ShadowTier.ELITE;
        else if (power >= 80) tier = ShadowTier.RARE;
        else if (power >= 30) tier = ShadowTier.UNCOMMON;
        else tier = ShadowTier.COMMON;
        return new MobProfile(power, difficulty, maxHealth, attack, tier, boss, elite);
    }

    /** Rebuilds a profile from the values stored with a captured shadow. */
    public static MobProfile fromRecord(EntityType<?> type, ShadowRecord record) {
        return evaluate(type, record.maxHealth(), record.attack());
    }
}
