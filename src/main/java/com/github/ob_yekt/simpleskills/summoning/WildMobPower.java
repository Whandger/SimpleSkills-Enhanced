package com.github.ob_yekt.simpleskills.summoning;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Random powers rolled by natural mob variants from Uncommon up (one more per rarity step). The ordinal is the bit
 * in the synced power mask and the icon index in {@code textures/gui/mob_bar.png}, so new powers go at the end.
 */
public enum WildMobPower {
    DASH(Use.ANY),
    VAMPIRISM(Use.ANY),
    FROSTBITE(Use.ANY),
    FIRE_ASPECT(Use.ANY),
    REGENERATION(Use.ANY),
    MAX_HEALTH(Use.ANY),
    JUMP(Use.ANY),
    CELESTIAL_RANGE(Use.MELEE),
    THUNDER(Use.ANY),
    FROST_AREA(Use.ANY),
    MORE_DAMAGE(Use.ANY),
    MORE_DEFENSE(Use.ANY),
    DOUBLE_HIT(Use.MELEE),
    MAGIC(Use.ANY),
    BERSERK(Use.ANY),
    GIANT(Use.ANY),
    MULTI_SHOT(Use.ARCHER),
    TRIPLE_SHOT(Use.ARCHER),
    GROUND_SLAM(Use.MELEE),
    STONE_SKIN(Use.ANY),
    THORNS(Use.ANY),
    VENOM(Use.ANY),
    BLINK(Use.ANY);

    /** Which attackers can roll the power. */
    public enum Use { ANY, MELEE, ARCHER }

    private final Use use;

    WildMobPower(Use use) {
        this.use = use;
    }

    public Use use() {
        return use;
    }

    public int bit() {
        return 1 << ordinal();
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String translationKey() {
        return "summoning.simpleskills.mob_power." + id();
    }

    public boolean in(int mask) {
        return (mask & bit()) != 0;
    }

    public static List<WildMobPower> fromMask(int mask) {
        List<WildMobPower> powers = new ArrayList<>();
        for (WildMobPower power : values()) {
            if (power.in(mask)) powers.add(power);
        }
        return powers;
    }

    /** Powers per rarity: Uncommon 1, Rare 2, Elite 3, Boss 4. */
    public static int countFor(ShadowTier tier) {
        return Math.max(0, tier.ordinal());
    }
}
