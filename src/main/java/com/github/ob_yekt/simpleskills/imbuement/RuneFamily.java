package com.github.ob_yekt.simpleskills.imbuement;

import java.util.Locale;

/** Element families of the Runic Imbuement system. Each family has its own colour and engraving glyph. */
public enum RuneFamily {
    FIRE(0xFF6A2B, false),
    FROST(0x7FD8FF, false),
    ARCANE(0xB05CFF, false),
    NATURE(0x6FD45A, false),
    LIGHTNING(0xFFE14D, false),
    BLOOD(0xE0263A, true),
    DIVINE(0xFFE7A0, true),
    VOID(0x8A4DFF, true),
    SOUL(0x4FE3D6, true);

    private final int color;
    private final boolean special;

    RuneFamily(int color, boolean special) {
        this.color = color;
        this.special = special;
    }

    /** RGB colour (no alpha) used by icons, engravings, HUD and particles. */
    public int color() { return color; }

    /** Special families are boss / region exclusives with a single, stronger rune each. */
    public boolean special() { return special; }

    public String id() { return name().toLowerCase(Locale.ROOT); }

    public static RuneFamily byId(String id) {
        if (id == null) return null;
        for (RuneFamily family : values()) if (family.id().equals(id.toLowerCase(Locale.ROOT))) return family;
        return null;
    }
}
