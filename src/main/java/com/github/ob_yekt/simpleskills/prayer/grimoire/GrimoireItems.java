package com.github.ob_yekt.simpleskills.prayer.grimoire;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.ItemStack;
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
    private static final String STARTER_TAG = "simpleskills_starter_grimoire";
    /** Jogadores com até 1 minuto de jogo contam como novos. */
    private static final int STARTER_MAX_PLAY_TICKS = 20 * 60;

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

        // Todo jogador novo começa o mundo com um Grimório (a receita continua valendo para fazer outros).
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            if (player != null) server.execute(() -> giveStarterGrimoire(player));
        });
    }

    /**
     * Entrega o Grimório só na primeira entrada do jogador no mundo. A tag fica salva no jogador; quem já jogava
     * antes desta versão (com tempo de jogo) só recebe a tag, sem ganhar um Grimório de graça.
     */
    private static void giveStarterGrimoire(ServerPlayer player) {
        if (player.entityTags().contains(STARTER_TAG)) return;
        player.addTag(STARTER_TAG);
        int playTicks = player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME));
        if (playTicks > STARTER_MAX_PLAY_TICKS) return;
        ItemStack grimoire = new ItemStack(SPELL_GRIMOIRE);
        if (!player.getInventory().add(grimoire)) player.drop(grimoire, false, net.minecraft.util.Prediction.SERVER_ONLY);
    }
}
