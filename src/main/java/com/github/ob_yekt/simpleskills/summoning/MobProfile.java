package com.github.ob_yekt.simpleskills.summoning;

/**
 * Power evaluation of one creature.
 *
 * @param power      Mob Power Score (weighted max health + weighted attack + boss/elite bonus)
 * @param difficulty power normalized into [0, 1): power / (power + half point)
 */
public record MobProfile(double power, double difficulty, double maxHealth, double attack,
                         ShadowTier tier, boolean boss, boolean elite, int mobLevel, boolean wildVariant) {
}
