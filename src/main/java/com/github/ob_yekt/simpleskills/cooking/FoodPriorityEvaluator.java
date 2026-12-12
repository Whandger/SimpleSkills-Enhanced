package com.github.ob_yekt.simpleskills.cooking;

import com.github.ob_yekt.simpleskills.abyss.AbyssPredatorMobs;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.consume_effects.ConsumeEffect;

/**
 * Centralized food validation, edibility checks, and priority evaluation for the Food Pouch.
 * Evaluates true Cooking quality metadata, Perfect Cooking bonuses, nutrition, saturation,
 * and consumable status effects — never relying on hardcoded item names or display strings.
 */
public final class FoodPriorityEvaluator {
    private FoodPriorityEvaluator() {}

    /** True for any edible vanilla, Rune Legacy, or modded food (excluding nested Food Pouches). */
    public static boolean isStoreableFood(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.getItem() instanceof FoodPouchItem) return false;
        if (stack.has(DataComponents.FOOD)) return true;
        Consumable consumable = stack.get(DataComponents.CONSUMABLE);
        return consumable != null && consumable.animation() == ItemUseAnimation.EAT;
    }

    /** Respects vanilla hunger and Consumable rules so inedible items are never forced. */
    public static boolean canPlayerEatNow(Player player, ItemStack foodStack) {
        if (player == null || !isStoreableFood(foodStack)) return false;
        if (AbyssPredatorMobs.RAW_BURROWER_MEAT != null && foodStack.is(AbyssPredatorMobs.RAW_BURROWER_MEAT)) {
            return false;
        }
        Consumable consumable = foodStack.get(DataComponents.CONSUMABLE);
        if (consumable != null) {
            return consumable.canConsume(player, foodStack);
        }
        FoodProperties food = foodStack.get(DataComponents.FOOD);
        return food != null && player.canEat(food.canAlwaysEat());
    }

    /**
     * Computes a deterministic benefit score (higher = better food):
     * 1. Perfect Cooking bonus
     * 2. Cooking quality tier (Medium > Medium Well > Well Done > Medium Rare > Rare > Raw > Burnt)
     * 3. Actual nutrition value
     * 4. Actual saturation value
     * 5. Beneficial vs. harmful consumable potion effects (strength, duration, probability)
     */
    public static double evaluateScore(ItemStack stack) {
        if (!isStoreableFood(stack)) return Double.NEGATIVE_INFINITY;

        double score = 0.0D;

        // 1 & 2. Structured Rune Legacy Cooking metadata
        if (CookingQualityData.isPerfect(stack)) {
            score += 200.0D;
        }
        FryingPanQuality quality = CookingQualityData.getQuality(stack);
        if (quality != null) {
            score += switch (quality) {
                case MEDIUM -> 36.0D;
                case MEDIUM_WELL -> 24.0D;
                case WELL_DONE -> 14.0D;
                case MEDIUM_RARE -> 10.0D;
                case RARE -> 2.0D;
                case RAW -> -20.0D;
                case BURNT -> -120.0D;
            };
        } else if (stack.is(FryingPanContent.BURNT_FOOD)) {
            score -= 120.0D;
        }
        if (AbyssPredatorMobs.RAW_BURROWER_MEAT != null && stack.is(AbyssPredatorMobs.RAW_BURROWER_MEAT)) {
            // Raw Burrower Meat restores 0 hunger and inflicts Crimson Blight III: always sort last.
            score -= 500.0D;
        }

        // 3 & 4. Actual FoodProperties (already includes Cooking nutrition/saturation multipliers!)
        FoodProperties food = stack.get(DataComponents.FOOD);
        if (food != null) {
            score += food.nutrition() * 10.0D;
            score += food.saturation() * 8.0D;
            if (food.canAlwaysEat()) {
                score += 6.0D;
            }
        }

        // 5. Consumable status effects (Perfect Cooking buffs, Golden Apples, Rotten Flesh, etc.)
        Consumable consumable = stack.get(DataComponents.CONSUMABLE);
        if (consumable != null) {
            for (ConsumeEffect consumeEffect : consumable.onConsumeEffects()) {
                if (consumeEffect instanceof ApplyStatusEffectsConsumeEffect statusApply) {
                    float prob = Math.max(0.0F, Math.min(1.0F, statusApply.probability()));
                    for (MobEffectInstance inst : statusApply.effects()) {
                        MobEffectCategory cat = inst.getEffect().value().getCategory();
                        double durationSec = Math.min(300.0D, Math.max(1.0D, inst.getDuration() / 20.0D));
                        int amp = Math.max(0, inst.getAmplifier());
                        if (cat == MobEffectCategory.BENEFICIAL) {
                            score += (18.0D + (amp + 1) * 14.0D + durationSec * 0.25D) * prob;
                        } else if (cat == MobEffectCategory.HARMFUL) {
                            score -= (55.0D + (amp + 1) * 20.0D + durationSec * 0.15D) * prob;
                        }
                    }
                }
            }
        }

        return score;
    }

    public static final Comparator<ItemStack> COMPARATOR = (a, b) -> {
        boolean aEmpty = a == null || a.isEmpty();
        boolean bEmpty = b == null || b.isEmpty();
        if (aEmpty && bEmpty) return 0;
        if (aEmpty) return 1;
        if (bEmpty) return -1;

        int cmp = Double.compare(evaluateScore(b), evaluateScore(a));
        if (cmp != 0) return cmp;

        FoodProperties fa = a.get(DataComponents.FOOD);
        FoodProperties fb = b.get(DataComponents.FOOD);
        int nutA = fa != null ? fa.nutrition() : 0;
        int nutB = fb != null ? fb.nutrition() : 0;
        cmp = Integer.compare(nutB, nutA);
        if (cmp != 0) return cmp;

        float satA = fa != null ? fa.saturation() : 0.0F;
        float satB = fb != null ? fb.saturation() : 0.0F;
        cmp = Float.compare(satB, satA);
        if (cmp != 0) return cmp;

        String idA = BuiltInRegistries.ITEM.getKey(a.getItem()).toString();
        String idB = BuiltInRegistries.ITEM.getKey(b.getItem()).toString();
        cmp = idA.compareTo(idB);
        if (cmp != 0) return cmp;

        return Integer.compare(b.getCount(), a.getCount());
    };

    /**
     * Merges identical stackable food items (preserving all components), removes empties,
     * and sorts from highest priority (slot 0) to lowest priority.
     */
    public static List<ItemStack> compactAndSort(List<ItemStack> rawItems, int maxSlots) {
        List<ItemStack> merged = new ArrayList<>();
        for (ItemStack raw : rawItems) {
            if (!isStoreableFood(raw)) continue;
            ItemStack remaining = raw.copy();
            for (ItemStack existing : merged) {
                if (remaining.isEmpty()) break;
                if (ItemStack.isSameItemSameComponents(existing, remaining)) {
                    int space = existing.getMaxStackSize() - existing.getCount();
                    if (space > 0) {
                        int move = Math.min(space, remaining.getCount());
                        existing.grow(move);
                        remaining.shrink(move);
                    }
                }
            }
            while (!remaining.isEmpty() && merged.size() < maxSlots) {
                int split = Math.min(remaining.getCount(), remaining.getMaxStackSize());
                merged.add(remaining.split(split));
            }
        }
        merged.sort(COMPARATOR);
        return merged;
    }

    /** True if the food carries any beneficial status effect when consumed. */
    public static boolean hasBeneficialEffect(ItemStack stack) {
        Consumable consumable = stack.get(DataComponents.CONSUMABLE);
        if (consumable == null) return false;
        for (ConsumeEffect effect : consumable.onConsumeEffects()) {
            if (effect instanceof ApplyStatusEffectsConsumeEffect statusApply) {
                for (MobEffectInstance inst : statusApply.effects()) {
                    if (inst.getEffect().value().getCategory() == MobEffectCategory.BENEFICIAL) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
