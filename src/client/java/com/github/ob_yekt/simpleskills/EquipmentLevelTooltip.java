package com.github.ob_yekt.simpleskills;

import com.github.ob_yekt.simpleskills.managers.ConfigManager;
import com.github.ob_yekt.simpleskills.managers.EquipmentLevelManager;
import com.github.ob_yekt.simpleskills.requirements.SkillRequirement;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Dynamic player-specific requirements and penalties for the equipment DEBUFF mode. */
public final class EquipmentLevelTooltip {
    private EquipmentLevelTooltip() {}

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            if (stack == null || stack.isEmpty() || !ConfigManager.isEquipmentDebuffMode()) return;

            // Drop static requirement lore from older item stacks before adding the live,
            // correctly categorized requirement for this player's equipment mode.
            lines.removeIf(line -> line.getString().startsWith("Requires "));

            String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            SkillRequirement tool = ConfigManager.getToolRequirement(itemId);
            SkillRequirement shield = ConfigManager.getShieldRequirement(itemId);
            SkillRequirement armor = ConfigManager.getArmorRequirement(itemId);
            SkillRequirement weapon = ConfigManager.getWeaponRequirement(itemId);

            List<RequirementLine> requirements = new ArrayList<>();
            if (tool != null) {
                requirements.add(new RequirementLine(tool, tool.getSkill().getDisplayName() + " Speed"));
            }
            if (shield != null) {
                requirements.add(new RequirementLine(shield, "Block Effectiveness"));
            }
            if (armor != null) {
                requirements.add(new RequirementLine(armor,
                        armor.getSkill() == Skills.DEFENSE ? "Armor Effectiveness" : "Special Armor"));
            }
            if (weapon != null) {
                requirements.add(new RequirementLine(weapon, "Damage"));
            }
            if (requirements.isEmpty()) return;

            for (RequirementLine entry : requirements) {
                SkillRequirement requirement = entry.requirement();
                int current = GatheringSpeed.getClientSkillLevel(requirement.getSkill());
                lines.add(Component.literal("Recommended: " + requirement.getSkill().getDisplayName()
                        + " Level " + requirement.getLevel() + " (Current: " + current + ")")
                        .withStyle(ChatFormatting.GRAY));

                float penalty = entry.effectLabel().equals("Special Armor")
                        ? 0.0F : EquipmentLevelManager.getPenaltyPercent(current, requirement.getLevel());
                if (penalty > 0.0F) {
                    lines.add(Component.literal(entry.effectLabel() + ": -"
                            + String.format(Locale.ROOT, "%.1f", penalty) + "%")
                            .withStyle(ChatFormatting.RED));
                }

                if (requirement.getRequiredPrestige() > 0) {
                    lines.add(Component.literal("Still requires Prestige ★" + requirement.getRequiredPrestige())
                            .withStyle(ChatFormatting.DARK_RED));
                }

                if (entry.effectLabel().equals("Armor Effectiveness")
                        || entry.effectLabel().equals("Special Armor")) {
                    int gap = requirement.getLevel() - current;
                    int threshold = ConfigManager.getArmorSlownessLevelGap();
                    if (gap >= threshold) {
                        int amplifier = Math.min(ConfigManager.getArmorSlownessMaxAmplifier(), gap / threshold - 1);
                        lines.add(Component.literal("Slowness " + roman(amplifier + 1))
                                .withStyle(ChatFormatting.RED));
                    }
                }
            }
        });
    }

    private static String roman(int level) {
        return switch (level) { case 1 -> "I"; case 2 -> "II"; case 3 -> "III"; default -> Integer.toString(level); };
    }

    private record RequirementLine(SkillRequirement requirement, String effectLabel) {}
}
