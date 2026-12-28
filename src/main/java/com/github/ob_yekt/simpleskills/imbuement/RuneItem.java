package com.github.ob_yekt.simpleskills.imbuement;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** A collectible rune. It does nothing on its own: it is engraved into a sword at the Rune Table. */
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
        RunicTuning tuning = RunicTuning.display();
        tooltipAdder.accept(Component.translatable("tooltip.simpleskills.rune.rarity", RuneTooltips.rarity(type))
                .withStyle(ChatFormatting.GRAY));
        tooltipAdder.accept(Component.translatable("tooltip.simpleskills.rune.family", RuneTooltips.family(type))
                .withStyle(ChatFormatting.GRAY));
        tooltipAdder.accept(Component.translatable("tooltip.simpleskills.rune.equipment",
                        RuneTooltips.equipment(tuning.equipment(type)).copy().withStyle(ChatFormatting.WHITE))
                .withStyle(ChatFormatting.GRAY));
        tooltipAdder.accept(Component.translatable("tooltip.simpleskills.rune.ability",
                        RuneTooltips.abilityName(type).copy().withStyle(style -> style.withColor(type.family().color())))
                .withStyle(ChatFormatting.GRAY));
        // The description names how long the effect lasts, from the same numbers the server uses.
        RuneTooltips.labelled(tooltipAdder, "tooltip.simpleskills.rune.effect",
                Component.translatable(type.translationKey() + ".desc",
                        RuneTooltips.seconds(tuning.durationSeconds(type))).getString(),
                ChatFormatting.GRAY, ChatFormatting.DARK_GRAY, RuneTooltips.WRAP);
        tooltipAdder.accept(Component.translatable("tooltip.simpleskills.rune.base_cooldown",
                        RuneTooltips.seconds(tuning.baseCooldownSeconds(type)))
                .withStyle(ChatFormatting.DARK_AQUA));
        tooltipAdder.accept(Component.translatable("tooltip.simpleskills.rune.complexity",
                        RuneTooltips.complexity(tuning.complexity(type)))
                .withStyle(ChatFormatting.GRAY));
        tooltipAdder.accept(Component.translatable("tooltip.simpleskills.rune.how_to")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    static String formatSeconds(double seconds) {
        return seconds == Math.floor(seconds) ? Integer.toString((int) seconds)
                : String.format(java.util.Locale.ROOT, "%.1f", seconds);
    }
}
