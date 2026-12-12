package com.github.ob_yekt.simpleskills.abyss;

import com.github.ob_yekt.simpleskills.mixin.DEFENSE.AbstractArrowDamageAccessor;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import org.jetbrains.annotations.Nullable;

/**
 * Abyssal Bow crafted from Abyssal Wood Sticks and Crystalline Silk dropped by the Crimson Mimic.
 * Fires faster, higher-damage crimson-infused arrows that inflict Crimson Blight on hit.
 */
public final class AbyssalBowItem extends BowItem {
    public static final String ARROW_TAG = "simpleskills_abyssal_bow_arrow";

    public AbyssalBowItem(Properties properties) {
        super(properties);
    }

    @Override
    protected void shootProjectile(LivingEntity shooter, Projectile projectile, int index,
                                   float power, float uncertainty, float angle,
                                   @Nullable LivingEntity targetOverride) {
        super.shootProjectile(shooter, projectile, index, power * 1.18F, uncertainty * 0.75F, angle, targetOverride);
        if (projectile instanceof AbstractArrow arrow) {
            double current = ((AbstractArrowDamageAccessor) arrow).simpleskills$getBaseDamage();
            arrow.setBaseDamage(current * 1.45D + 1.5D);
            arrow.addTag(ARROW_TAG);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltipAdder, TooltipFlag flag) {
        tooltipAdder.accept(Component.translatable("item.simpleskills.abyssal_bow.tooltip.damage")
                .withStyle(ChatFormatting.GOLD));
        tooltipAdder.accept(Component.translatable("item.simpleskills.abyssal_bow.tooltip.blight")
                .withStyle(ChatFormatting.DARK_RED));
    }
}
