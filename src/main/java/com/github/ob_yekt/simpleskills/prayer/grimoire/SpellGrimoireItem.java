package com.github.ob_yekt.simpleskills.prayer.grimoire;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * Grimório das Crônicas do Abyss: segurado na mão principal, folheia e conjura as magias de Prayer
 * equipadas nos 8 espaços da roda. Tem dois encaixes de runa (Carmesim e Angelical/Celestial),
 * guardados no próprio item; os controles ficam no cliente (GrimoireClient).
 */
public final class SpellGrimoireItem extends Item {
    public SpellGrimoireItem(Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay tooltipDisplay,
                                Consumer<Component> tooltipAdder, TooltipFlag flag) {
        tooltipAdder.accept(Component.translatable("item.simpleskills.spell_grimoire.desc")
                .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC));
        boolean crimson = GrimoireRunes.has(stack, GrimoireRunes.CRIMSON);
        boolean celestial = GrimoireRunes.has(stack, GrimoireRunes.CELESTIAL);
        tooltipAdder.accept(Component.translatable("item.simpleskills.spell_grimoire.rune_crimson",
                        Component.translatable(crimson ? "item.simpleskills.spell_grimoire.socket_on"
                                : "item.simpleskills.spell_grimoire.socket_off"))
                .withStyle(crimson ? ChatFormatting.RED : ChatFormatting.DARK_GRAY));
        tooltipAdder.accept(Component.translatable("item.simpleskills.spell_grimoire.rune_celestial",
                        Component.translatable(celestial ? "item.simpleskills.spell_grimoire.socket_on"
                                : "item.simpleskills.spell_grimoire.socket_off"))
                .withStyle(celestial ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY));
        tooltipAdder.accept(Component.translatable("item.simpleskills.spell_grimoire.controls")
                .withStyle(ChatFormatting.GRAY));
    }

    /** Só funciona na mão principal: se acabar na secundária (tecla de troca, comando), volta ao inventário. */
    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, EquipmentSlot slot) {
        if (slot != EquipmentSlot.OFFHAND || !(owner instanceof ServerPlayer player)) return;
        ItemStack grimoire = stack.copy();
        player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        GrimoireRunes.returnToInventory(player, grimoire);
    }

    /** Destruído no chão (cacto, explosão): as runas encaixadas caem em vez de sumir. */
    @Override
    public void onDestroyed(ItemEntity itemEntity) {
        ItemUtils.onContainerDestroyed(itemEntity, GrimoireRunes.contents(itemEntity.getItem()).nonEmptyItemCopyStream());
    }
}
