package com.github.ob_yekt.simpleskills.managers;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.requirements.SkillRequirement;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Manages lore application for items, including requirements for tools, armor, weapons, and prayer sacrifices.
 * Consolidated functionality from LoreApplier into a single class for simplicity.
 * Modified to be server-side only, avoiding custom components and client-side dependencies.
 */
public class LoreManager {
    private static final String LORE_PREFIX = "Requires";
    private static final String TO_USE = " to use";

    // Record to hold tier name and its color (as integer RGB)
    public record TierInfo(String name, int color) {}

    public static void initialize() {
        // No component registration needed, as we avoid custom components
    }

    /**
     * Applies skill-related lore to the given item stack.
     * Checks for tool, armor, weapon, enchantment, and prayer sacrifice requirements.
     */
    public static void applySkillLore(ItemStack stack) {
        applyLoreToStack(stack);
    }

    public static void applyLoreToStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }

        if (!isItemRequirementsInTooltipsEnabled()) {
            return;
        }

        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        List<SkillRequirement> requirements = getItemRequirements(itemId);
        if (requirements.isEmpty()) {
            return;
        }

        ItemLore currentLoreComponent = stack.getOrDefault(DataComponents.LORE, new ItemLore(List.of()));
        List<Component> currentLore = currentLoreComponent.lines();
        List<Component> generatedRequirements = new ArrayList<>();

        // Some items serve two professions (for example, an axe is both a Woodcutting
        // tool and a Slaying weapon), so preserve every relevant requirement in the lore.
        for (SkillRequirement requirement : requirements) {
            String skillName = requirement.getSkill().getId().substring(0, 1).toUpperCase()
                    + requirement.getSkill().getId().substring(1).toLowerCase();
            String prestigePart = requirement.getRequiredPrestige() > 0
                    ? String.format(" and Prestige ★%d", requirement.getRequiredPrestige()) : "";
            String loreText = String.format("Requires %d %s%s%s", requirement.getLevel(), skillName,
                    prestigePart, TO_USE);
            generatedRequirements.add(Component.literal(loreText).withStyle(ChatFormatting.GRAY));
        }

        boolean requirementsAlreadyMatch = currentLore.stream()
                .filter(line -> line.getString().startsWith(LORE_PREFIX))
                .map(Component::getString)
                .toList()
                .equals(generatedRequirements.stream().map(Component::getString).toList());
        if (requirementsAlreadyMatch) {
            return;
        }

        List<Component> updatedLore = new ArrayList<>(generatedRequirements);
        currentLore.stream()
                .filter(line -> !line.getString().startsWith(LORE_PREFIX))
                .forEach(updatedLore::add);
        stack.set(DataComponents.LORE, new ItemLore(updatedLore));
        Simpleskills.LOGGER.debug("Applied skill requirement lore to item: {}", itemId);
    }

    /**
     * Applies lore to all stacks in the given inventory.
     */
    public static void applyLoreToInventory(Container inventory) {
        if (inventory == null) {
            return;
        }
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            applyLoreToStack(stack);
        }
    }

    /**
     * Gets every profession requirement associated with an item. Tools can also be weapons,
     * and shields have their own Defense requirement rather than being treated as tools.
     */
    private static List<SkillRequirement> getItemRequirements(String itemId) {
        List<SkillRequirement> requirements = new ArrayList<>();
        addRequirement(requirements, ConfigManager.getToolRequirement(itemId));
        addRequirement(requirements, ConfigManager.getShieldRequirement(itemId));
        addRequirement(requirements, ConfigManager.getArmorRequirement(itemId));
        addRequirement(requirements, ConfigManager.getWeaponRequirement(itemId));
        return requirements;
    }

    private static void addRequirement(List<SkillRequirement> requirements, SkillRequirement candidate) {
        if (candidate == null) return;
        boolean duplicate = requirements.stream().anyMatch(existing ->
                existing.getSkill() == candidate.getSkill()
                        && existing.getLevel() == candidate.getLevel()
                        && existing.getRequiredPrestige() == candidate.getRequiredPrestige());
        if (!duplicate) requirements.add(candidate);
    }

    /**
     * Returns the tier name and color based on the skill level.
     * @param level The skill level.
     * @return TierInfo containing the tier name and its RGB color as an integer.
     */
    public static TierInfo getTierName(int level) {
        if (level >= 99) return new TierInfo("Grandmaster", 0xFF8000); // #ff8000 (RGB: 255, 128, 0)
        else if (level >= 75) return new TierInfo("Expert", 0xA335EE); // #a335ee (RGB: 163, 53, 238)
        else if (level >= 50) return new TierInfo("Artisan", 0x0070DD); // #0070dd (RGB: 0, 112, 221)
        else if (level >= 25) return new TierInfo("Journeyman", 0x1EFF00); // #1eff00 (RGB: 30, 255, 0)
        else return new TierInfo("Novice", 0x9D9D9D); // #9d9d9d (RGB: 157, 157, 157)
    }

    /**
     * Checks if the display of item requirements in tooltips is enabled.
     * This is controlled by a config option.
     * @return True if the item requirements should be displayed, false otherwise.
     */
    private static boolean isItemRequirementsInTooltipsEnabled() {
        return ConfigManager.getFeatureConfig().get("item_requirements_in_tooltips_enabled").getAsBoolean();
    }
}
