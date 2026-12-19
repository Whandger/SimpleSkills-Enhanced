package com.github.ob_yekt.simpleskills.imbuement;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** A collectible rune. It does nothing on its own: it is engraved into a sword with a Rune Scroll. */
public final class RuneItem extends Item {
    private final RuneType type;

    public RuneItem(Properties properties, RuneType type) {
        super(properties.stacksTo(16).rarity(type.rarity().itemRarity()).fireResistant());
        this.type = type;
    }

    public RuneType runeType() {
        return type;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay tooltipDisplay,
                                Consumer<Component> tooltipAdder, TooltipFlag flag) {
        tooltipAdder.accept(Component.translatable("tooltip.simpleskills.rune.family_rarity",
                        Component.translatable("rune_family.simpleskills." + type.family().id()),
                        Component.translatable("rune_rarity.simpleskills." + type.rarity().id())
                                .withStyle(type.rarity().chatColor()))
                .withStyle(style -> style.withColor(type.family().color())));
        tooltipAdder.accept(Component.translatable(type.translationKey() + ".desc").withStyle(ChatFormatting.GRAY));
        tooltipAdder.accept(Component.translatable("tooltip.simpleskills.rune.cooldown",
                        formatSeconds(RunicConfig.ability(type).cooldownSeconds))
                .withStyle(ChatFormatting.DARK_AQUA));
        tooltipAdder.accept(Component.translatable("tooltip.simpleskills.rune.how_to")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    static String formatSeconds(double seconds) {
        return seconds == Math.floor(seconds) ? Integer.toString((int) seconds)
                : String.format(java.util.Locale.ROOT, "%.1f", seconds);
    }
}
