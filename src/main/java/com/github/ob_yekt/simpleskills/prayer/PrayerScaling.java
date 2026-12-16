package com.github.ob_yekt.simpleskills.prayer;

import java.util.Set;

/**
 * Números de Prayer que dependem do nível: dano/cura, recarga, XP por magia,
 * duração e poder dos buffs, e raio das magias de área. Servidor, visual e
 * menu K leem daqui para não divergirem.
 */
public final class PrayerScaling {
    /** Divine Protection (resistência) para em Resistência IV, para não virar imunidade total. */
    public static final int DIVINE_PROTECTION_MAX_POWER = 3;

    /** Fator sobre a XP ponderada pelo cooldown para magias utilitárias/não ofensivas. */
    public static final double NON_COMBAT_XP_FACTOR = 0.5;

    /** Magias que não miram mob (buffs, curas, utilidade). */
    private static final Set<String> NON_OFFENSIVE = Set.of(
            "light_orb", "divine_healing", "sacred_healing", "sanctuary", "purification",
            "divine_protection", "dark_pact", "shadowstep", "shadow_mend");

    private PrayerScaling() {}

    /** Dano e cura: +0,6% por nível acima do 1. */
    public static float damageScale(int prayerLevel) {
        return 1.0f + Math.max(0, prayerLevel - 1) * 0.006f;
    }

    /** Multiplicador de recarga: -0,35% por nível acima do 1, piso de 65%. */
    public static double cooldownMultiplier(int prayerLevel) {
        return Math.max(0.65, 1.0 - (prayerLevel - 1) * 0.0035);
    }

    /**
     * Recarga. Nas magias do Invocador o nível passado é o de Summoning; a Legião das Sombras vai de 5 min
     * no nível 1 até 1 min no nível 99, em linha reta.
     */
    public static int cooldownTicks(PrayerAbility ability, int prayerLevel) {
        if (ability == PrayerAbility.SHADOW_LEGION) {
            int level = Math.max(1, Math.min(99, prayerLevel));
            return 6000 - Math.round((level - 1) * (6000 - 1200) / 98.0F);
        }
        return Math.max(20, (int) (ability.baseCooldownTicks() * cooldownMultiplier(prayerLevel)));
    }

    /**
     * XP total de uma conjuração, ponderada pela recarga efetivamente aplicada: 60 ticks (3 segundos)
     * equivalem a 1x da XP-base. Magias utilitárias continuam recebendo metade da recompensa.
     * Magias ofensivas usam esse valor como orçamento e só o concedem quando acertam criaturas.
     */
    public static int castXp(PrayerAbility ability, int prayerLevel) {
        return castXp(ability, prayerLevel, cooldownTicks(ability, prayerLevel));
    }

    /**
     * @param effectiveCooldownTicks cooldown final aplicado pelo servidor, já incluindo perks
     *                               como Arcane Mastery
     */
    public static int castXp(PrayerAbility ability, int prayerLevel, int effectiveCooldownTicks) {
        int level = Math.max(1, Math.min(99, prayerLevel));
        double base = 360.0 + ability.requiredLevel() * 2.0 + level * 6.0;
        double cooldownFactor = Math.max(20, effectiveCooldownTicks) / 60.0;
        double activityFactor = NON_OFFENSIVE.contains(ability.id()) ? NON_COMBAT_XP_FACTOR : 1.0;
        return Math.max(1, (int) Math.round(base * cooldownFactor * activityFactor));
    }

    /** Non-offensive abilities earn their smaller reward when a real utility effect is applied. */
    public static boolean grantsPrayerXpOnCast(PrayerAbility ability) {
        return ability != null && !ability.usesSummoningLevel() && NON_OFFENSIVE.contains(ability.id());
    }

    /**
     * Portion of a spell's XP budget assigned to one successful impact.
     * Multi-hit spells pass 1 / numberOfImpacts; area spells call this once for each mob hit,
     * so hitting additional mobs rewards additional XP without rewarding empty casts.
     */
    public static double hitXp(PrayerAbility ability, int prayerLevel, int effectiveCooldownTicks, float hitShare) {
        if (ability == null || ability.usesSummoningLevel() || NON_OFFENSIVE.contains(ability.id())
                || !Float.isFinite(hitShare) || hitShare <= 0.0F) {
            return 0.0;
        }
        return castXp(ability, prayerLevel, effectiveCooldownTicks) * Math.min(1.0F, hitShare);
    }

    /** Duração de qualquer buff do Prayer: +2,31% por nível acima do 1 (≈ +67% no nível 30). */
    public static int buffDurationTicks(int baseTicks, int prayerLevel) {
        return (int) Math.round(baseTicks * (1.0 + Math.max(0, prayerLevel - 1) * 0.0231));
    }

    /** Poder de efeito dos buffs: sobe 1 a cada 20 níveis (I de 1 a 19, II de 20 a 39, III de 40 a 59...). */
    public static int buffPower(int prayerLevel) {
        return Math.min(4, Math.max(1, prayerLevel) / 20);
    }

    /** XP de Summoning por conjuração das magias do Invocador (o XP de combate das sombras vem à parte). */
    public static int summonerCastXp(PrayerAbility ability, int summoningLevel) {
        return ability == PrayerAbility.SHADOW_LEGION ? 200 + summoningLevel * 4 : 40 + summoningLevel;
    }

    /** Raio das magias de área (mantém os raios de antes; só muda o nível em que aparecem). */
    public static double areaRadius(PrayerAbility ability) {
        return switch (ability.id()) {
            case "meteor", "thunderstorm", "absolute_zero", "storm_judgment",
                 "celestial_wrath", "apocalypse", "astral_alignment" -> 11.0;
            default -> ability.requiredLevel() >= 30 ? 6.0 : 4.0;
        };
    }
}
