package com.github.ob_yekt.simpleskills.cooking;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** Tool used to strike and flip food in the Cooking profession's frying pan. */
public final class SpatulaItem extends Item {
    public SpatulaItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltipAdder, TooltipFlag flag) {
        tooltipAdder.accept(Component.translatable("item.simpleskills.spatula.hint.flip")
                .withStyle(ChatFormatting.YELLOW));
        tooltipAdder.accept(Component.translatable("item.simpleskills.spatula.hint.collect")
                .withStyle(ChatFormatting.GRAY));
        tooltipAdder.accept(Component.translatable("item.simpleskills.spatula.hint.repeat")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
