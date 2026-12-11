package com.github.ob_yekt.simpleskills.cooking;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.consume_effects.ConsumeEffect;

/**
 * Grants a random positive ~1-minute potion effect to Perfectly Cooked food on the frying pan,
 * scaling effect strength (and duration for single-tier effects) with the player's Cooking level.
 */
public final class CookingPerfectBuffs {
    private static final int BASE_DURATION_TICKS = 20 * 60; // 1 minute (1200 ticks)

    private record BuffEntry(Holder<MobEffect> effect, boolean scalesAmplifier, int maxAmplifier) {}

    private static final List<BuffEntry> POSITIVE_BUFFS = List.of(
            new BuffEntry(MobEffects.STRENGTH, true, 3),
            new BuffEntry(MobEffects.SPEED, true, 3),
            new BuffEntry(MobEffects.HASTE, true, 3),
            new BuffEntry(MobEffects.REGENERATION, true, 3),
            new BuffEntry(MobEffects.RESISTANCE, true, 2), // Capped at Resistance III (60% DR)
            new BuffEntry(MobEffects.ABSORPTION, true, 3),
            new BuffEntry(MobEffects.HEALTH_BOOST, true, 3),
            new BuffEntry(MobEffects.JUMP_BOOST, true, 3),
            new BuffEntry(MobEffects.LUCK, true, 3),
            new BuffEntry(MobEffects.FIRE_RESISTANCE, false, 0),
            new BuffEntry(MobEffects.WATER_BREATHING, false, 0),
            new BuffEntry(MobEffects.NIGHT_VISION, false, 0)
    );

    private CookingPerfectBuffs() {}

    /**
     * Rolls a random positive potion buff scaled by {@code cookingLevel}, attaches it to
     * {@code stack}'s {@link DataComponents#CONSUMABLE}, and adds a formatted tooltip line.
     */
    public static void applyRandomPerfectBuff(ItemStack stack, int cookingLevel, RandomSource random) {
        if (stack.isEmpty()) return;

        int clampedLevel = Mth.clamp(cookingLevel, 0, 99);
        // Tier 0 (Lvl 0-29) -> I, Tier 1 (Lvl 30-59) -> II, Tier 2 (Lvl 60-89) -> III, Tier 3 (Lvl 90-99) -> IV
        int tier = clampedLevel >= 90 ? 3 : (clampedLevel / 30);

        BuffEntry chosen = POSITIVE_BUFFS.get(random.nextInt(POSITIVE_BUFFS.size()));
        int amplifier;
        int durationTicks;

        if (chosen.scalesAmplifier()) {
            amplifier = Math.min(tier, chosen.maxAmplifier());
            // Base 1:00 (1200t); master chefs (90+) or capped Resistance tier get a small bonus duration (1:15 - 1:30)
            int bonusTicks = (tier > chosen.maxAmplifier()) ? 20 * 30 : (tier == 3 ? 20 * 15 : 0);
            durationTicks = BASE_DURATION_TICKS + bonusTicks;
        } else {
            // Single-level effects (Fire Res, Water Breathing, Night Vision) scale duration with Cooking level:
            // 1:00 -> 1:30 -> 2:00 -> 2:30
            amplifier = 0;
            durationTicks = BASE_DURATION_TICKS + tier * (20 * 30);
        }

        MobEffectInstance effectInstance = new MobEffectInstance(chosen.effect(), durationTicks, amplifier);

        Consumable existing = stack.getOrDefault(DataComponents.CONSUMABLE, Consumables.DEFAULT_FOOD);
        List<ConsumeEffect> effects = new ArrayList<>(existing.onConsumeEffects());
        effects.add(new ApplyStatusEffectsConsumeEffect(effectInstance));
        stack.set(DataComponents.CONSUMABLE, new Consumable(
                existing.consumeSeconds(),
                existing.animation(),
                existing.sound(),
                existing.hasConsumeParticles(),
                List.copyOf(effects)
        ));

        appendBuffLore(stack, effectInstance);
    }

    private static void appendBuffLore(ItemStack stack, MobEffectInstance instance) {
        ItemLore current = stack.getOrDefault(DataComponents.LORE, new ItemLore(List.of()));
        List<Component> lines = new ArrayList<>(current.lines());

        MutableComponent effectLabel = instance.getEffect().value().getDisplayName().copy();
        int amp = instance.getAmplifier();
        if (amp > 0) {
            effectLabel.append(" ").append(romanNumeral(amp + 1));
        }
        int totalSeconds = Math.max(1, instance.getDuration() / 20);
        String timeStr = String.format("%d:%02d", totalSeconds / 60, totalSeconds % 60);

        Component buffLine = Component.translatable("tooltip.simpleskills.frying_pan.perfect_buff",
                        effectLabel, timeStr)
                .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GOLD));
        lines.add(buffLine);
        stack.set(DataComponents.LORE, new ItemLore(lines));
    }

    private static String romanNumeral(int number) {
        return switch (number) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> Integer.toString(number);
        };
    }
}
