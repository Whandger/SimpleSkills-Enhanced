package com.github.ob_yekt.simpleskills.aetherial.item;

import com.github.ob_yekt.simpleskills.aetherial.entity.SeraphicLightSlashEntity;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * Seraphic Blade — Divine radiant sword forged from Seraphic Feathers and Celestial Quartz.
 * Every strike spawns a visible golden-white Light Slash that cuts through the mob a second time
 * (extra Holy hit!) while illuminating the surrounding area with warm yellow ColorLight.
 */
public final class SeraphicBladeItem extends Item {
    public SeraphicBladeItem(Properties properties) {
        super(properties
                .sword(ToolMaterial.NETHERITE, 5.0F, -2.2F)
                .durability(2400)
                .rarity(Rarity.EPIC)
                .fireResistant());
    }

    @Override
    public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        super.hurtEnemy(stack, target, attacker);
        if (attacker.level() instanceof ServerLevel server && target.isAlive()) {
            // Fully randomized 3D slash angle & position across the mob on every strike!
            var rng = server.getRandom();
            float randYaw = rng.nextFloat() * 360.0F;
            float randPitch = (rng.nextFloat() - 0.5F) * 1.15F;
            float randRoll = rng.nextFloat() * (float) (Math.PI * 2.0D);
            double spread = Math.max(0.32D, target.getBbWidth() * 0.48D);
            net.minecraft.world.phys.Vec3 offset = new net.minecraft.world.phys.Vec3(
                    (rng.nextDouble() - 0.5D) * spread,
                    target.getBbHeight() * (0.22D + rng.nextDouble() * 0.62D),
                    (rng.nextDouble() - 0.5D) * spread
            );
            SeraphicLightSlashEntity slash = new SeraphicLightSlashEntity(
                    server, attacker, target, randYaw, randPitch, randRoll, offset, 8.5F);
            server.addFreshEntity(slash);
            server.playSound(null, target.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.PLAYERS, 0.75F, 1.75F);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay tooltipDisplay,
                                Consumer<Component> tooltipAdder, TooltipFlag flag) {
        tooltipAdder.accept(Component.translatable("item.simpleskills.seraphic_blade.desc")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
        tooltipAdder.accept(Component.translatable("item.simpleskills.seraphic_blade.bonus")
                .withStyle(ChatFormatting.YELLOW));
    }
}
