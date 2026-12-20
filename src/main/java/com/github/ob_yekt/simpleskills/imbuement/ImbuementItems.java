package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.Simpleskills;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Registers the 25 runes. */
public final class ImbuementItems {
    private static final Map<RuneType, Item> RUNES = new EnumMap<>(RuneType.class);
    private static boolean registered;

    private ImbuementItems() {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        for (RuneType type : RuneType.values()) {
            ResourceKey<Item> key = key(type.itemPath());
            RUNES.put(type, Registry.register(BuiltInRegistries.ITEM, key,
                    new RuneItem(new Item.Properties().setId(key), type)));
        }
    }

    public static Item rune(RuneType type) {
        return RUNES.get(type);
    }

    /** Rune carried by a stack, or {@code null}. */
    public static RuneType runeOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        return stack.getItem() instanceof RuneItem rune ? rune.runeType() : null;
    }

    public static List<Item> creativeItems() {
        List<Item> items = new ArrayList<>();
        if (RunicTableContent.RUNIC_TABLE_ITEM != null) items.add(RunicTableContent.RUNIC_TABLE_ITEM);
        for (RuneType type : RuneType.values()) {
            Item item = RUNES.get(type);
            if (item != null) items.add(item);
        }
        return items;
    }

    private static ResourceKey<Item> key(String path) {
        return ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, path));
    }
}
