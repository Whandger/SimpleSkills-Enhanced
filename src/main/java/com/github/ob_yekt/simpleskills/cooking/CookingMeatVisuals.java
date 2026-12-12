package com.github.ob_yekt.simpleskills.cooking;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.abyss.AbyssPredatorMobs;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Resolves per-meat, per-doneness custom 26.3 item models (via DataComponents.ITEM_MODEL)
 * for all vanilla meats and Abyssal Burrower meat while preserving the underlying Item type.
 */
public final class CookingMeatVisuals {
    private CookingMeatVisuals() {}

    @Nullable
    public static String meatKey(@Nullable Item item) {
        if (item == null) return null;
        if (item == Items.BEEF || item == Items.COOKED_BEEF) return "beef";
        if (item == Items.PORKCHOP || item == Items.COOKED_PORKCHOP) return "porkchop";
        if (item == Items.CHICKEN || item == Items.COOKED_CHICKEN) return "chicken";
        if (item == Items.MUTTON || item == Items.COOKED_MUTTON) return "mutton";
        if (item == Items.RABBIT || item == Items.COOKED_RABBIT) return "rabbit";
        if (item == AbyssPredatorMobs.RAW_BURROWER_MEAT || item == AbyssPredatorMobs.COOKED_BURROWER_MEAT) {
            return "burrower_meat";
        }
        return null;
    }

    public static String stageKey(FryingPanQuality quality) {
        if (quality == null) return "raw";
        return switch (quality) {
            case RAW -> "raw";
            case RARE, MEDIUM_RARE -> "medium_rare";
            case MEDIUM -> "medium";
            case MEDIUM_WELL, WELL_DONE -> "well_done";
            case BURNT -> "burnt";
        };
    }

    @Nullable
    public static Identifier modelFor(@Nullable Item item, FryingPanQuality quality) {
        String meat = meatKey(item);
        if (meat == null) return null;
        return Identifier.fromNamespaceAndPath(
                Simpleskills.MOD_ID, "cooking/" + meat + "_" + stageKey(quality));
    }

    /** Applies the custom per-meat doneness item model to an ItemStack if applicable. */
    public static void applyDonenessModel(ItemStack stack, @Nullable Item sourceItem, FryingPanQuality quality) {
        if (stack.isEmpty()) return;
        Identifier modelId = modelFor(sourceItem != null ? sourceItem : stack.getItem(), quality);
        if (modelId != null) {
            stack.set(DataComponents.ITEM_MODEL, modelId);
        }
    }

    /** Builds a display ItemStack for the pan renderer & 3D HUD reflecting the live doneness stage. */
    public static ItemStack createDisplayStack(ItemStack baseStack, @Nullable Item rawIngredient,
                                               FryingPanQuality quality) {
        if (baseStack.isEmpty()) return ItemStack.EMPTY;
        ItemStack copy = baseStack.copyWithCount(1);
        applyDonenessModel(copy, rawIngredient != null ? rawIngredient : baseStack.getItem(), quality);
        return copy;
    }
}
