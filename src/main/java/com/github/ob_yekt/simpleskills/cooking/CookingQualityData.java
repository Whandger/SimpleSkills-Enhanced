package com.github.ob_yekt.simpleskills.cooking;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

/**
 * Structured, persistent Cooking metadata stored in {@link DataComponents#CUSTOM_DATA}
 * so the Food Pouch and priority sorter read true Cooking quality rather than lore/names.
 */
public final class CookingQualityData {
    private static final String KEY_QUALITY = "simpleskills_cooking_quality";
    private static final String KEY_PERFECT = "simpleskills_cooking_perfect";
    private static final String KEY_LEVEL = "simpleskills_cooking_level";

    private CookingQualityData() {}

    public static void write(ItemStack stack, FryingPanQuality quality, boolean perfect, int cookingLevel) {
        if (stack.isEmpty() || quality == null) return;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putString(KEY_QUALITY, quality.id());
            tag.putBoolean(KEY_PERFECT, perfect);
            tag.putInt(KEY_LEVEL, Math.max(0, Math.min(99, cookingLevel)));
        });
    }

    @Nullable
    public static FryingPanQuality getQuality(ItemStack stack) {
        if (stack.isEmpty()) return null;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        CompoundTag tag = data.copyTag();
        String id = tag.getStringOr(KEY_QUALITY, "");
        return id.isBlank() ? null : FryingPanQuality.byId(id);
    }

    public static boolean isPerfect(ItemStack stack) {
        if (stack.isEmpty()) return false;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return false;
        return data.copyTag().getBooleanOr(KEY_PERFECT, false);
    }

    public static int getCookingLevel(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return 0;
        return data.copyTag().getIntOr(KEY_LEVEL, 0);
    }
}
