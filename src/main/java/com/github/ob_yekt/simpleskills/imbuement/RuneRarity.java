package com.github.ob_yekt.simpleskills.imbuement;

import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.world.item.Rarity;

/** Drop rarity of a rune. Rarer runes roll less often inside their family pool. */
public enum RuneRarity {
    COMMON(ChatFormatting.WHITE, Rarity.COMMON),
    UNCOMMON(ChatFormatting.GREEN, Rarity.UNCOMMON),
    RARE(ChatFormatting.AQUA, Rarity.RARE),
    EPIC(ChatFormatting.LIGHT_PURPLE, Rarity.EPIC),
    LEGENDARY(ChatFormatting.GOLD, Rarity.EPIC),
    MYTHIC(ChatFormatting.RED, Rarity.EPIC);

    private final ChatFormatting chatColor;
    private final Rarity itemRarity;

    RuneRarity(ChatFormatting chatColor, Rarity itemRarity) {
        this.chatColor = chatColor;
        this.itemRarity = itemRarity;
    }

    public ChatFormatting chatColor() { return chatColor; }
    public Rarity itemRarity() { return itemRarity; }
    public String id() { return name().toLowerCase(Locale.ROOT); }
}
