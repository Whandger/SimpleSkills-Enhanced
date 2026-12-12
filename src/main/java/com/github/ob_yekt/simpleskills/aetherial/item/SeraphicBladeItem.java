package com.github.ob_yekt.simpleskills.aetherial.item;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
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
 * Seraphic Blade — Holy weapon forged from Seraphic Feathers and Celestial Quartz.
 * Deals bonus radiant Holy magic damage on every strike with golden celestial sparks.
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
            // Bonus radiant Holy magic damage + celestial spark burst
            target.damageCooldownTime = 0;
            target.hurtServer(server, attacker.damageSources().indirectMagic(attacker, attacker), 5.0F);
            server.sendParticles(ParticleTypes.END_ROD,
                    target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                    8, 0.35, 0.35, 0.35, 0.09);
            server.playSound(null, target.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.PLAYERS, 0.7F, 1.55F);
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
