package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.abyss.AbyssalKatanaItems;
import com.github.ob_yekt.simpleskills.crafting.CraftingRarity;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Engraved rune data stored on a sword in {@code minecraft:custom_data}. Because it lives on the stack,
 * it follows the sword through inventories, chests, drops and trades.
 */
public final class SwordRunes {
    public static final int MAX_SLOTS = 5;
    /** Same key the crafting system uses for the equipment rarity. */
    private static final String DATA_RARITY = "simpleskills_crafting_rarity";
    private static final String DATA_SLOTS = "simpleskills_runic_slots";
    private static final String DATA_ID = "simpleskills_runic_id";

    /** Rune slots per crafting rarity ordinal. Filled from the server config (and synced to clients). */
    private static final int[] SLOT_TABLE = {0, 1, 1, 2, 3, 4, 5};

    private SwordRunes() {}

    public static synchronized void setSlotTable(int[] table) {
        if (table == null) return;
        for (int i = 0; i < SLOT_TABLE.length && i < table.length; i++) {
            SLOT_TABLE[i] = Math.max(0, Math.min(MAX_SLOTS, table[i]));
        }
    }

    public static synchronized int[] slotTable() {
        return SLOT_TABLE.clone();
    }

    /** Only swords take runes in this first version. The Katana keeps its own technique. */
    public static boolean isEligibleSword(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(ItemTags.SWORDS)
                && !AbyssalKatanaItems.isKatana(stack.getItem());
    }

    private static CompoundTag tag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? new CompoundTag() : data.copyTag();
    }

    public static CraftingRarity rarity(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        return CraftingRarity.byId(tag(stack).getStringOr(DATA_RARITY, ""));
    }

    /** Number of rune slots granted by the sword's existing equipment rarity. */
    public static int slotCount(ItemStack stack) {
        if (!isEligibleSword(stack)) return 0;
        CraftingRarity rarity = rarity(stack);
        int index = rarity == null ? CraftingRarity.COMMON.ordinal() : rarity.ordinal();
        synchronized (SwordRunes.class) {
            return index >= 0 && index < SLOT_TABLE.length ? SLOT_TABLE[index] : 0;
        }
    }

    /** Engraved runes by slot; empty slots are {@code null}. Size is always {@link #MAX_SLOTS}. */
    public static List<RuneType> slots(ItemStack stack) {
        List<RuneType> slots = new ArrayList<>(Collections.nCopies(MAX_SLOTS, (RuneType) null));
        if (stack == null || stack.isEmpty()) return slots;
        String raw = tag(stack).getStringOr(DATA_SLOTS, "");
        if (raw.isEmpty()) return slots;
        String[] parts = raw.split("\\|", -1);
        for (int i = 0; i < parts.length && i < MAX_SLOTS; i++) slots.set(i, RuneType.byId(parts[i]));
        return slots;
    }

    /** True when at least one rune is engraved in a slot the sword can still use. */
    public static boolean hasRunes(ItemStack stack) {
        int count = slotCount(stack);
        if (count <= 0) return false;
        List<RuneType> slots = slots(stack);
        for (int i = 0; i < count; i++) if (slots.get(i) != null) return true;
        return false;
    }

    /** Slot indexes (inside the sword's current slot count) that hold a rune, in order. */
    public static List<Integer> filledSlots(ItemStack stack) {
        List<Integer> filled = new ArrayList<>();
        int count = slotCount(stack);
        List<RuneType> slots = slots(stack);
        for (int i = 0; i < count; i++) if (slots.get(i) != null) filled.add(i);
        return filled;
    }

    /** Number of engraved runes per family among the usable slots (for Rune Resonance). */
    public static Map<RuneFamily, Integer> familyCounts(ItemStack stack) {
        Map<RuneFamily, Integer> counts = new EnumMap<>(RuneFamily.class);
        int count = slotCount(stack);
        List<RuneType> slots = slots(stack);
        for (int i = 0; i < count; i++) {
            RuneType type = slots.get(i);
            if (type != null) counts.merge(type.family(), 1, Integer::sum);
        }
        return counts;
    }

    /** Stable id used to remember which rune is selected on this sword. */
    public static String swordId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        return tag(stack).getStringOr(DATA_ID, "");
    }

    /** Writes {@code type} into {@code slot}, replacing (destroying) whatever was there. Server only. */
    public static void engrave(ItemStack stack, int slot, RuneType type) {
        if (stack == null || stack.isEmpty() || slot < 0 || slot >= MAX_SLOTS || type == null) return;
        List<RuneType> slots = slots(stack);
        slots.set(slot, type);
        StringBuilder encoded = new StringBuilder();
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (i > 0) encoded.append('|');
            RuneType value = slots.get(i);
            if (value != null) encoded.append(value.id());
        }
        String value = encoded.toString();
        boolean needsId = swordId(stack).isEmpty();
        String newId = needsId ? UUID.randomUUID().toString() : null;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {
            data.putString(DATA_SLOTS, value);
            if (newId != null) data.putString(DATA_ID, newId);
        });
    }
}
