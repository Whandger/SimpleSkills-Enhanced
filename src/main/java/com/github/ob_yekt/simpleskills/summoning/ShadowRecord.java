package com.github.ob_yekt.simpleskills.summoning;

/**
 * One captured shadow in a player's collection, as stored in the {@code player_shadows} table.
 *
 * @param mobId         entity type id of the original creature (e.g. {@code minecraft:wolf})
 * @param appearance    selected {@link ShadowAppearance} id
 * @param power         Mob Power Score of the strongest specimen captured
 * @param maxHealth     max health of that specimen, used to scale the summon
 * @param attack        attack damage of that specimen (0 for creatures without an attack)
 * @param tier          {@link ShadowTier} id
 * @param capturedLevel Summoning level when the shadow was first extracted
 * @param capturedAt    epoch millis of the first extraction
 * @param kills         enemies defeated by this shadow while summoned
 * @param rank          duplicate extractions absorbed into this shadow (each one empowers it)
 */
public record ShadowRecord(String mobId, String appearance, double power, double maxHealth, double attack,
                           String tier, int capturedLevel, long capturedAt, int kills, int rank) {

    public ShadowRecord withAppearance(String newAppearance) {
        return new ShadowRecord(mobId, newAppearance, power, maxHealth, attack, tier, capturedLevel, capturedAt, kills, rank);
    }
}
