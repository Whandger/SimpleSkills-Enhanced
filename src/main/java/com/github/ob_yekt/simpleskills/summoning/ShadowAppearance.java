package com.github.ob_yekt.simpleskills.summoning;

import java.util.Locale;

/**
 * The five shadow appearance styles. Common data only (id, unlock level, particle palette); the
 * client-side rendering parameters live in {@code ShadowAppearanceVisuals}. Every style is applied to
 * the original creature model by one shared render layer, so adding a style never needs per-mob assets.
 */
public enum ShadowAppearance {
    VOID(0xFF8A3CFF, 0xFF1A0B2A),
    SPECTRAL(0xFF63E6FF, 0xFFBDF6FF),
    CRIMSON(0xFFFF3046, 0xFF3A0610),
    GALACTIC(0xFF7B6CFF, 0xFFFF7BE6),
    ASTRAL(0xFFFFD36B, 0xFF6FB7FF);

    private final int primaryColor;
    private final int secondaryColor;

    ShadowAppearance(int primaryColor, int secondaryColor) {
        this.primaryColor = primaryColor;
        this.secondaryColor = secondaryColor;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public int primaryColor() {
        return primaryColor;
    }

    public int secondaryColor() {
        return secondaryColor;
    }

    /** Summoning level required to select this style (configurable in summoning.json). */
    public int unlockLevel() {
        return switch (this) {
            case VOID -> 1;
            case SPECTRAL -> SummoningConfig.milestoneSpectral;
            case CRIMSON -> SummoningConfig.milestoneCrimson;
            case GALACTIC -> SummoningConfig.milestoneGalactic;
            case ASTRAL -> SummoningConfig.milestoneAstral;
        };
    }

    public String translationKey() {
        return "summoning.simpleskills.appearance." + id();
    }

    public static ShadowAppearance byId(String id) {
        if (id != null) {
            for (ShadowAppearance appearance : values()) {
                if (appearance.id().equalsIgnoreCase(id)) return appearance;
            }
        }
        return VOID;
    }

    public static ShadowAppearance byOrdinal(int ordinal) {
        ShadowAppearance[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : VOID;
    }
}
