package com.github.ob_yekt.simpleskills.imbuement;

import java.util.Locale;
import net.minecraft.world.item.ItemStack;

/**
 * Kinds of equipment a rune may be engraved on. Only swords take runes for now; the other kinds are
 * listed so runes, the configuration and the tooltips can name them later without a rewrite.
 */
public enum RuneEquipment {
    SWORDS(true),
    AXES(false),
    BOWS(false),
    ARMOR(false),
    SHIELDS(false);

    private final boolean supported;

    RuneEquipment(boolean supported) {
        this.supported = supported;
    }

    /** True when this kind can actually be engraved in this version. */
    public boolean supported() { return supported; }

    public String id() { return name().toLowerCase(Locale.ROOT); }

    public String translationKey() { return "rune_equipment.simpleskills." + id(); }

    public static RuneEquipment byId(String id) {
        if (id == null) return null;
        for (RuneEquipment value : values()) if (value.id().equalsIgnoreCase(id.trim())) return value;
        return null;
    }

    /** The engravable kind of this stack, or null when nothing can be engraved on it. */
    public static RuneEquipment of(ItemStack stack) {
        if (SwordRunes.isEligibleSword(stack)) return SWORDS;
        return null;
    }
}
