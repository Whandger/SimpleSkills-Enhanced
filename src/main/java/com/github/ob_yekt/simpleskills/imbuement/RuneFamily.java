package com.github.ob_yekt.simpleskills.imbuement;

import java.util.Locale;

/** Element families of the Runic Imbuement system. Each family has its own colour and engraving glyph. */
public enum RuneFamily {
    // Colours measured on the reference GIF: the glow of each letter, then its bright body.
    FIRE(0xEB8A35, 0xF5A33D, false),
    FROST(0x82D2DA, 0x8BE1E6, false),
    ARCANE(0xB05CFF, 0xCB93FF, false),
    NATURE(0x67C95E, 0x6ED164, false),
    LIGHTNING(0xF0DC64, 0xFAF074, false),
    BLOOD(0xE0263A, 0xEC6A78, true),
    DIVINE(0xF0D982, 0xF8E888, true),
    VOID(0x8A4DFF, 0xAD83FF, true),
    SOUL(0x4FE3D6, 0x8DEDE4, true);

    private final int color;
    private final int core;
    private final boolean special;

    RuneFamily(int color, int core, boolean special) {
        this.color = color;
        this.core = core;
        this.special = special;
    }

    /** RGB colour (no alpha) used by icons, engravings, HUD and particles. */
    public int color() { return color; }

    /** The bright body of a lit letter, as measured on the reference. */
    public int core() { return core; }

    /** Special families are boss / region exclusives with a single, stronger rune each. */
    public boolean special() { return special; }

    public String id() { return name().toLowerCase(Locale.ROOT); }

    public static RuneFamily byId(String id) {
        if (id == null) return null;
        for (RuneFamily family : values()) if (family.id().equals(id.toLowerCase(Locale.ROOT))) return family;
        return null;
    }
}
