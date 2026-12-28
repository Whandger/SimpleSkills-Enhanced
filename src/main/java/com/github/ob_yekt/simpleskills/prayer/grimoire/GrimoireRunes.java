package com.github.ob_yekt.simpleskills.prayer.grimoire;

import com.github.ob_yekt.simpleskills.abyss.item.CrimsonRuneItem;
import com.github.ob_yekt.simpleskills.aetherial.item.AngelicRuneItem;
import com.github.ob_yekt.simpleskills.prayer.PrayerAbility;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * Encaixes de runa do grimório. As runas ficam no componente CONTAINER do próprio item
 * (espaço 0 = Carmesim, espaço 1 = Angelical/Celestial). As flags de CUSTOM_MODEL_DATA
 * acompanham os encaixes e escolhem a capa do item (items/spell_grimoire.json).
 */
public final class GrimoireRunes {
    public static final int CRIMSON = 0, CELESTIAL = 1;

    /** Cada runa dá +25% de dano mágico geral (qualquer escola); as duas juntas, +50%. */
    public static final float RUNE_BONUS = 0.25F;

    private GrimoireRunes() {}

    public static boolean isGrimoire(ItemStack stack) {
        return stack != null && stack.getItem() instanceof SpellGrimoireItem;
    }

    /** Grimório segurado (só na mão principal; ele não fica na secundária); vazio se nenhum. */
    public static ItemStack heldGrimoire(Player player) {
        return isGrimoire(player.getMainHandItem()) ? player.getMainHandItem() : ItemStack.EMPTY;
    }

    /** Devolve um grimório tirado da mão secundária ao inventário; se não couber, cai aos pés do jogador. */
    public static void returnToInventory(ServerPlayer player, ItemStack grimoire) {
        if (grimoire.isEmpty()) return;
        player.getInventory().placeItemBackInInventory(grimoire, Prediction.SERVER_ONLY);
    }

    public static ItemContainerContents contents(ItemStack grimoire) {
        return grimoire.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
    }

    public static ItemStack socketed(ItemStack grimoire, int slot) {
        if (!isGrimoire(grimoire)) return ItemStack.EMPTY;
        List<ItemStack> items = contents(grimoire).itemCopies().toList();
        return slot >= 0 && slot < items.size() ? items.get(slot) : ItemStack.EMPTY;
    }

    public static boolean has(ItemStack grimoire, int slot) {
        return fits(slot, socketed(grimoire, slot));
    }

    /** O item é a runa certa para o encaixe? */
    public static boolean fits(int slot, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return slot == CRIMSON ? stack.getItem() instanceof CrimsonRuneItem
                : slot == CELESTIAL && stack.getItem() instanceof AngelicRuneItem;
    }

    private static void write(ItemStack grimoire, ItemStack crimson, ItemStack celestial) {
        List<ItemStack> items = new ArrayList<>(2);
        items.add(crimson.isEmpty() ? ItemStack.EMPTY : crimson);
        items.add(celestial.isEmpty() ? ItemStack.EMPTY : celestial);
        grimoire.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        if (crimson.isEmpty() && celestial.isEmpty()) {
            grimoire.remove(DataComponents.CUSTOM_MODEL_DATA);
        } else {
            grimoire.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(),
                    List.of(!crimson.isEmpty(), !celestial.isEmpty()), List.of(), List.of()));
        }
    }

    /**
     * Clique no encaixe do menu: encaixa a runa vinda do inventário ou devolve a runa encaixada.
     * Tudo acontece no servidor, na mesma chamada: a runa sai de um lugar e entra no outro, e se o
     * inventário estiver cheio ela cai aos pés do jogador em vez de sumir.
     */
    public static void toggle(ServerPlayer player, int slot) {
        if (slot != CRIMSON && slot != CELESTIAL) return;
        ItemStack grimoire = heldGrimoire(player);
        if (grimoire.isEmpty()) {
            player.sendSystemMessage(Component.translatable("gui.simpleskills.grimoire.hold"), true);
            return;
        }
        ItemStack crimson = socketed(grimoire, CRIMSON);
        ItemStack celestial = socketed(grimoire, CELESTIAL);
        ItemStack current = slot == CRIMSON ? crimson : celestial;

        if (!current.isEmpty()) {
            // Tira do grimório primeiro e devolve logo em seguida (inventário ou chão).
            write(grimoire, slot == CRIMSON ? ItemStack.EMPTY : crimson, slot == CELESTIAL ? ItemStack.EMPTY : celestial);
            player.getInventory().placeItemBackInInventory(current.copy(), Prediction.SERVER_ONLY);
            player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_GENERIC.value(),
                    SoundSource.PLAYERS, 0.7F, 0.8F);
            player.sendSystemMessage(Component.translatable("gui.simpleskills.grimoire.rune_removed",
                    current.getHoverName()), true);
            return;
        }

        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack candidate = inventory.getItem(i);
            if (candidate == grimoire || !fits(slot, candidate)) continue;
            ItemStack rune = candidate.split(1);
            inventory.setChanged();
            write(grimoire, slot == CRIMSON ? rune : crimson, slot == CELESTIAL ? rune : celestial);
            if (has(grimoire, CRIMSON) && has(grimoire, CELESTIAL)) {
                com.github.ob_yekt.simpleskills.advancements.RuneLegacyAdvancements.onGrimoireDualRunes(player);
            }
            player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                    SoundSource.PLAYERS, 0.9F, slot == CRIMSON ? 0.7F : 1.4F);
            player.sendSystemMessage(Component.translatable("gui.simpleskills.grimoire.rune_equipped",
                    rune.getHoverName()), true);
            return;
        }
        player.sendSystemMessage(Component.translatable(slot == CRIMSON
                ? "gui.simpleskills.grimoire.no_crimson" : "gui.simpleskills.grimoire.no_celestial"), true);
    }

    /**
     * Bônus de dano mágico das runas, igual para todas as magias: Carmesim +25% e Angelical +25%
     * (juntas, +50%). Cada tipo conta uma única vez, venha da mão ou do encaixe de um grimório segurado.
     */
    public static float damageBonus(Player player, PrayerAbility ability) {
        ItemStack grimoire = heldGrimoire(player);
        boolean crimson = CrimsonRuneItem.isHeldBy(player) || (!grimoire.isEmpty() && has(grimoire, CRIMSON));
        boolean celestial = AngelicRuneItem.isHeldBy(player) || (!grimoire.isEmpty() && has(grimoire, CELESTIAL));
        return (crimson ? RUNE_BONUS : 0.0F) + (celestial ? RUNE_BONUS : 0.0F);
    }
}
