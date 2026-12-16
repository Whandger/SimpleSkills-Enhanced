package com.github.ob_yekt.simpleskills.summoning;

import java.util.Locale;

/** Rarity band of a creature, derived from its Mob Power Score and boss/elite classification. */
public enum ShadowTier {
    COMMON(0xFFB9B4C7),
    UNCOMMON(0xFF7FD48A),
    RARE(0xFF6FA8FF),
    ELITE(0xFFC58BFF),
    BOSS(0xFFFF8A5C);

    private final int color;

    ShadowTier(int color) {
        this.color = color;
    }

    public int color() {
        return color;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String translationKey() {
        return "summoning.simpleskills.tier." + id();
    }

    public static ShadowTier byId(String id) {
        if (id != null) {
            for (ShadowTier tier : values()) {
                if (tier.id().equalsIgnoreCase(id)) return tier;
            }
        }
        return COMMON;
    }
}
