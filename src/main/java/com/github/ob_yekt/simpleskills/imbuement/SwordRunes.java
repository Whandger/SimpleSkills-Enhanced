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
    /**
     * Engraving quality per slot, {@code "perfect||stable|..."}. Swords engraved before qualities existed
     * have no entry, and their runes count as {@link EngravingQuality#STABLE}.
     */
    private static final String DATA_QUALITY = "simpleskills_runic_quality";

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

    /** How many runes the sword can hold at once, from its existing equipment rarity. */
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

    /** How many of the {@link #MAX_SLOTS} places on the blade hold a rune. */
    public static int engravedCount(ItemStack stack) {
        int used = 0;
        for (RuneType type : slots(stack)) if (type != null) used++;
        return used;
    }

    /** True when at least one rune is engraved and the sword can still use it. */
    public static boolean hasRunes(ItemStack stack) {
        return !filledSlots(stack).isEmpty();
    }

    /**
     * Places on the blade that hold a usable rune, from the hilt to the tip. Every sword has five places;
     * its rarity says how many runes it can hold at once. If the rarity ever drops, only the first runes
     * (from the hilt) stay usable.
     */
    public static List<Integer> filledSlots(ItemStack stack) {
        List<Integer> filled = new ArrayList<>();
        int capacity = slotCount(stack);
        if (capacity <= 0) return filled;
        List<RuneType> slots = slots(stack);
        for (int i = 0; i < MAX_SLOTS && filled.size() < capacity; i++) if (slots.get(i) != null) filled.add(i);
        return filled;
    }

    /** True when a rune can be engraved at {@code position}: replacing one, or a free place within capacity. */
    public static boolean canEngraveAt(ItemStack stack, int position) {
        if (!isEligibleSword(stack) || position < 0 || position >= MAX_SLOTS) return false;
        int capacity = slotCount(stack);
        if (capacity <= 0) return false;
        if (slots(stack).get(position) != null) return true;
        return engravedCount(stack) < capacity;
    }

    /** Number of engraved runes per family among the usable ones (for Rune Resonance). */
    public static Map<RuneFamily, Integer> familyCounts(ItemStack stack) {
        Map<RuneFamily, Integer> counts = new EnumMap<>(RuneFamily.class);
        List<RuneType> slots = slots(stack);
        for (int index : filledSlots(stack)) {
            RuneType type = slots.get(index);
            if (type != null) counts.merge(type.family(), 1, Integer::sum);
        }
        return counts;
    }

    /** Stable id used to remember which rune is selected on this sword. */
    public static String swordId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        return tag(stack).getStringOr(DATA_ID, "");
    }

    /** Stable key identifying one engraved rune on one sword, so duplicate runes keep separate cooldowns. */
    public static String cooldownKey(ItemStack stack, int slot) {
        if (stack == null || stack.isEmpty() || slot < 0 || slot >= MAX_SLOTS) return "";
        return cooldownKey(swordId(stack), slot, slots(stack).get(slot));
    }

    /** Same as {@link #cooldownKey(ItemStack, int)} when the sword id and rune type are already known. */
    public static String cooldownKey(String swordId, int slot, RuneType type) {
        if (slot < 0 || slot >= MAX_SLOTS || type == null) return "";
        if (swordId != null && !swordId.isEmpty()) return swordId + "#" + slot + "#" + type.id();
        return type.id() + "#" + slot;
    }

    /** Engraving quality of the rune in {@code slot}, or {@code null} when the slot is empty. */
    public static EngravingQuality quality(ItemStack stack, int slot) {
        if (slot < 0 || slot >= MAX_SLOTS || slots(stack).get(slot) == null) return null;
        return qualities(stack).get(slot);
    }

    /** Quality per slot (STABLE for runes engraved before qualities existed, null for empty slots). */
    public static List<EngravingQuality> qualities(ItemStack stack) {
        List<EngravingQuality> result = new ArrayList<>(Collections.nCopies(MAX_SLOTS, (EngravingQuality) null));
        if (stack == null || stack.isEmpty()) return result;
        List<RuneType> slots = slots(stack);
        String[] parts = tag(stack).getStringOr(DATA_QUALITY, "").split("\\|", -1);
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (slots.get(i) == null) continue;
            EngravingQuality quality = i < parts.length ? EngravingQuality.byId(parts[i]) : null;
            result.set(i, quality != null ? quality : EngravingQuality.STABLE);
        }
        return result;
    }

    /** Writes {@code type} into {@code slot} as a Stable engraving. Server only. */
    public static void engrave(ItemStack stack, int slot, RuneType type) {
        engrave(stack, slot, type, EngravingQuality.STABLE);
    }

    /**
     * Writes {@code type} into {@code slot} with its engraving quality. Whatever rune was there is destroyed
     * for good: it never goes back to an inventory. Server only.
     */
    public static void engrave(ItemStack stack, int slot, RuneType type, EngravingQuality quality) {
        if (stack == null || stack.isEmpty() || slot < 0 || slot >= MAX_SLOTS || type == null) return;
        List<RuneType> slots = slots(stack);
        List<EngravingQuality> qualities = qualities(stack);
        slots.set(slot, type);
        qualities.set(slot, quality == null ? EngravingQuality.STABLE : quality);
        write(stack, slots, qualities);
    }

    /**
     * Destroys the rune in {@code slot} for good and frees the place. Returns the rune that was there, or
     * {@code null} when the place was already empty. Server only.
     */
    public static RuneType shatter(ItemStack stack, int slot) {
        if (stack == null || stack.isEmpty() || slot < 0 || slot >= MAX_SLOTS) return null;
        List<RuneType> slots = slots(stack);
        RuneType old = slots.get(slot);
        if (old == null) return null;
        List<EngravingQuality> qualities = qualities(stack);
        slots.set(slot, null);
        qualities.set(slot, null);
        write(stack, slots, qualities);
        return old;
    }

    private static void write(ItemStack stack, List<RuneType> slots, List<EngravingQuality> qualities) {
        StringBuilder runes = new StringBuilder();
        StringBuilder grades = new StringBuilder();
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (i > 0) {
                runes.append('|');
                grades.append('|');
            }
            RuneType value = slots.get(i);
            if (value != null) {
                runes.append(value.id());
                EngravingQuality quality = qualities.get(i);
                grades.append((quality == null ? EngravingQuality.STABLE : quality).id());
            }
        }
        String runeValue = runes.toString();
        String qualityValue = grades.toString();
        boolean needsId = swordId(stack).isEmpty();
        String newId = needsId ? UUID.randomUUID().toString() : null;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {
            data.putString(DATA_SLOTS, runeValue);
            data.putString(DATA_QUALITY, qualityValue);
            if (newId != null) data.putString(DATA_ID, newId);
        });
    }
}
