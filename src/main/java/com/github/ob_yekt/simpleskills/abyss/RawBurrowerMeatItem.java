package com.github.ob_yekt.simpleskills.abyss;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/**
 * Raw Burrower Meat: inedible while raw — eating it restores zero hunger/saturation
 * and inflicts Crimson Blight III. Must be cooked to unlock its rich nutrition.
 */
public final class RawBurrowerMeatItem extends Item {
    private static final int RAW_BLIGHT_DURATION_TICKS = 200; // 10 seconds
    private static final int RAW_BLIGHT_AMPLIFIER = 2;        // Level III

    public RawBurrowerMeatItem(Properties properties) {
        super(properties);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        ItemStack result = super.finishUsingItem(stack, level, entity);
        if (!level.isClientSide() && entity != null) {
            Holder<MobEffect> blight = BuiltInRegistries.MOB_EFFECT.get(CrimsonBlightEffect.ID).orElse(null);
            if (blight != null) {
                entity.addEffect(new MobEffectInstance(
                        blight, RAW_BLIGHT_DURATION_TICKS, RAW_BLIGHT_AMPLIFIER, false, true));
            }
        }
        return result;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltipAdder, TooltipFlag flag) {
        tooltipAdder.accept(Component.translatable("item.simpleskills.raw_burrower_meat.tooltip")
                .withStyle(ChatFormatting.RED));
    }
}
