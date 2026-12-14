package com.github.ob_yekt.simpleskills.prayer.grimoire;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.TooltipDisplay;

/** Registro do Grimório das Crônicas do Abyss. */
public final class GrimoireItems {
    public static Item SPELL_GRIMOIRE;

    private GrimoireItems() {}

    public static void register() {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "spell_grimoire"));
        SPELL_GRIMOIRE = Registry.register(BuiltInRegistries.ITEM, key, new SpellGrimoireItem(new Item.Properties()
                .setId(key)
                .component(DataComponents.CONTAINER, ItemContainerContents.EMPTY)
                // As runas encaixadas já aparecem na descrição do item; esconde a lista genérica do CONTAINER.
                .component(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT.withHidden(DataComponents.CONTAINER, true))));

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(entries -> entries.accept(SPELL_GRIMOIRE));
    }
}
