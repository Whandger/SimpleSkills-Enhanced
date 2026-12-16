package com.github.ob_yekt.simpleskills.crafting;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.entity.player.Player;

/**
 * Magic Defense: a crafted-armor attribute that cuts the damage of spells (Harpies, Wisps, the Seraphim, the
 * Fallen King, wild creatures' magic, other players' spells...).
 *
 * <p>The attribute rests at 1.0 and armor adds to it with {@code ADD_MULTIPLIED_BASE}, so the item tooltip shows
 * it as a percentage ("+8% Magic Defense") like vanilla percentage attributes. The actual reduction is
 * {@code value - 1}, capped at {@link #MAX_REDUCTION}.
 */
public final class MagicDefense {
    public static final Holder<Attribute> ATTRIBUTE = Registry.registerForHolder(BuiltInRegistries.ATTRIBUTE,
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "magic_defense"),
            new RangedAttribute("attribute.name.simpleskills.magic_defense", 1.0D, 1.0D, 2.0D).setSyncable(true));

    /** Total reduction from all worn pieces never goes past this, matching the other crafted resistances. */
    public static final double MAX_REDUCTION = 0.60D;

    private MagicDefense() {}

    /** Loads the class so the attribute is registered during mod initialization. */
    public static void register() {}

    /** Spells cast by someone: every indirect-magic hit, and direct magic damage that has an attacker. */
    public static boolean isMagic(DamageSource source) {
        if (source == null) return false;
        return source.is(DamageTypes.INDIRECT_MAGIC) || (source.is(DamageTypes.MAGIC) && source.getEntity() != null);
    }

    public static double reduction(Player player) {
        if (player == null || !player.getAttributes().hasAttribute(ATTRIBUTE)) return 0.0D;
        return Math.max(0.0D, Math.min(MAX_REDUCTION, player.getAttributeValue(ATTRIBUTE) - 1.0D));
    }
}
