package com.github.ob_yekt.simpleskills.cooking;

import com.github.ob_yekt.simpleskills.abyss.AbyssPredatorMobs;
import com.github.ob_yekt.simpleskills.fishing.FishingItems;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Supported raw ingredients, their cooked result, fallback profession XP, and cook-time scale. */
public final class FryingPanRecipes {
    public record Recipe(Item cookedItem, int fallbackXp, int cookTimeMultiplier) {
        public Recipe(Item cookedItem, int fallbackXp) {
            this(cookedItem, fallbackXp, 1);
        }
    }

    private static final Map<Item, Recipe> RECIPES = new HashMap<>();

    private FryingPanRecipes() {}

    public static void registerDefaults() {
        RECIPES.clear();

        register(Items.BEEF, Items.COOKED_BEEF, 185);
        register(Items.PORKCHOP, Items.COOKED_PORKCHOP, 185);
        register(Items.MUTTON, Items.COOKED_MUTTON, 185);
        register(Items.CHICKEN, Items.COOKED_CHICKEN, 185);
        register(Items.RABBIT, Items.COOKED_RABBIT, 285);
        register(Items.COD, Items.COOKED_COD, 195);
        register(Items.SALMON, Items.COOKED_SALMON, 200);
        register(Items.EGG, FryingPanContent.FRIED_EGG, 125);

        // Abyssal predator meat: dense subterranean flesh requiring 3x cooking time per side.
        register(AbyssPredatorMobs.RAW_BURROWER_MEAT, AbyssPredatorMobs.COOKED_BURROWER_MEAT, 420, 3);

        // Fish species added by the Rune Legacy Fishing profession.
        register(FishingItems.RAW_TROUT, FishingItems.COOKED_TROUT, 160);
        register(FishingItems.RAW_BASS, FishingItems.COOKED_BASS, 160);
        register(FishingItems.RAW_CATFISH, FishingItems.COOKED_CATFISH, 175);
        register(FishingItems.RAW_PIKE, FishingItems.COOKED_PIKE, 160);
        register(FishingItems.RAW_CARP, FishingItems.COOKED_CARP, 160);
        register(FishingItems.RAW_TUNA, FishingItems.COOKED_TUNA, 185);
        register(FishingItems.RAW_SWORDFISH, FishingItems.COOKED_SWORDFISH, 185);
        register(FishingItems.RAW_MAHI_MAHI, FishingItems.COOKED_MAHI_MAHI, 185);
        register(FishingItems.RAW_REEF_SHARK, FishingItems.COOKED_REEF_SHARK, 185);
        register(FishingItems.RAW_GREAT_WHITE_SHARK, FishingItems.COOKED_GREAT_WHITE_SHARK, 210);
        register(FishingItems.RAW_WHALE_SHARK, FishingItems.COOKED_WHALE_SHARK, 210);
    }

    private static void register(Item raw, Item cooked, int fallbackXp) {
        register(raw, cooked, fallbackXp, 1);
    }

    private static void register(Item raw, Item cooked, int fallbackXp, int cookTimeMultiplier) {
        if (raw != null && cooked != null) {
            RECIPES.put(raw, new Recipe(cooked, fallbackXp, Math.max(1, cookTimeMultiplier)));
        }
    }

    public static Recipe get(Item rawItem) {
        return rawItem == null ? null : RECIPES.get(rawItem);
    }
}
