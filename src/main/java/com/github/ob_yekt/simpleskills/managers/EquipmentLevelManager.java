package com.github.ob_yekt.simpleskills.managers;

import com.github.ob_yekt.simpleskills.GatheringSpeed;
import com.github.ob_yekt.simpleskills.requirements.SkillRequirement;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.ItemStack;

/**
 * Central calculation for the optional equipment-level DEBUFF mode.
 *
 * The same percentage is used by real gameplay effects and the client tooltip:
 * missing skill levels * configured percentage, capped by the configured maximum.
 */
public final class EquipmentLevelManager {
    private static final long PROJECTILE_PENALTY_LIFETIME_TICKS = 20L * 60L;
    private static final Map<UUID, ProjectilePenalty> PROJECTILE_PENALTIES = new ConcurrentHashMap<>();

    private EquipmentLevelManager() {}

    private record ProjectilePenalty(float multiplier, long expiresAt) {}

    public static float getPenaltyPercent(Player player, SkillRequirement requirement) {
        if (player == null || requirement == null || !ConfigManager.isEquipmentDebuffMode()) {
            return 0.0F;
        }
        return getPenaltyPercent(GatheringSpeed.getSkillLevel(player, requirement.getSkill()), requirement.getLevel());
    }

    public static float getPenaltyPercent(int currentLevel, int requiredLevel) {
        if (!ConfigManager.isEquipmentDebuffMode() || requiredLevel <= currentLevel) {
            return 0.0F;
        }
        float perLevel = ConfigManager.getEquipmentDebuffPerMissingLevelPercent();
        float maximum = ConfigManager.getMaximumEquipmentDebuffPercent();
        return Math.min(maximum, Math.max(0, requiredLevel - currentLevel) * perLevel);
    }

    public static float getToolSpeedMultiplier(Player player, ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty()) return 1.0F;
        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        SkillRequirement requirement = ConfigManager.getToolRequirement(itemId);
        if (requirement == null) return 1.0F;
        return 1.0F - getPenaltyPercent(player, requirement) / 100.0F;
    }

    public static float getWeaponDamageMultiplier(Player player, ItemStack weapon) {
        if (player == null || weapon == null || weapon.isEmpty()) return 1.0F;
        String itemId = BuiltInRegistries.ITEM.getKey(weapon.getItem()).toString();
        SkillRequirement requirement = ConfigManager.getWeaponRequirement(itemId);
        return 1.0F - getPenaltyPercent(player, requirement) / 100.0F;
    }

    public static float getShieldBlockMultiplier(Player player, ItemStack shield) {
        if (player == null || shield == null || shield.isEmpty()) return 1.0F;
        String itemId = BuiltInRegistries.ITEM.getKey(shield.getItem()).toString();
        SkillRequirement requirement = ConfigManager.getShieldRequirement(itemId);
        if (requirement == null) return 1.0F;
        return 1.0F - getPenaltyPercent(player, requirement) / 100.0F;
    }

    /**
     * Returns the amount to subtract from the entity's live armor attribute because of
     * under-level armor pieces. The adjustment is applied at attribute-read time, so the
     * HUD armor icons and vanilla damage calculation both see the reduced Armor value.
     *
     * Only contributions coming from worn armor pieces are reduced; unrelated Armor
     * bonuses granted by skills or other systems remain intact.
     */
    public static double getArmorAttributeAdjustment(LivingEntity entity, Holder<Attribute> attribute) {
        if (!(entity instanceof Player player) || !ConfigManager.isEquipmentDebuffMode()) return 0.0D;

        double reduction = 0.0D;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (!slot.isArmor()) continue;
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.isEmpty()) continue;

            ItemAttributeModifiers modifiers = stack.getOrDefault(
                    DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            double contribution = modifiers.compute(attribute, 0.0D, slot);
            if (contribution <= 0.0D) continue;

            String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            SkillRequirement requirement = ConfigManager.getArmorRequirement(itemId);
            float penalty = getPenaltyPercent(player, requirement);
            reduction += contribution * (penalty / 100.0D);
        }

        return -Math.max(0.0D, reduction);
    }

    /** Returns the Slowness amplifier, or -1 when equipped armor is not far enough above its profession requirement. */
    public static int getArmorSlownessAmplifier(ServerPlayer player) {
        if (player == null || !ConfigManager.isEquipmentDebuffMode()) return -1;

        int largestGap = 0;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (!slot.isArmor()) continue;
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.isEmpty()) continue;

            String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            SkillRequirement requirement = ConfigManager.getArmorRequirement(itemId);
            if (requirement == null) continue;
            int current = GatheringSpeed.getSkillLevel(player, requirement.getSkill());
            largestGap = Math.max(largestGap, requirement.getLevel() - current);
        }

        int gapStep = ConfigManager.getArmorSlownessLevelGap();
        if (largestGap < gapStep) return -1;
        int amplifier = (largestGap / gapStep) - 1;
        return Math.min(ConfigManager.getArmorSlownessMaxAmplifier(), amplifier);
    }

    /** Captures the weapon's current requirement penalty on a projectile at firing time. */
    public static void registerProjectilePenalty(Projectile projectile, ServerPlayer shooter, ItemStack weapon) {
        if (projectile == null || shooter == null || weapon == null || weapon.isEmpty()) return;
        if (!ConfigManager.isEquipmentDebuffMode()) return;

        float multiplier = getWeaponDamageMultiplier(shooter, weapon);
        if (multiplier >= 0.9999F) return;

        long now = projectile.level().getGameTime();
        PROJECTILE_PENALTIES.putIfAbsent(projectile.getUUID(),
                new ProjectilePenalty(multiplier, now + PROJECTILE_PENALTY_LIFETIME_TICKS));
        if (PROJECTILE_PENALTIES.size() > 512) {
            PROJECTILE_PENALTIES.entrySet().removeIf(entry -> entry.getValue().expiresAt() < now);
        }
    }

    public static float getProjectileDamageMultiplier(Projectile projectile) {
        if (projectile == null || !ConfigManager.isEquipmentDebuffMode()) return 1.0F;
        ProjectilePenalty penalty = PROJECTILE_PENALTIES.get(projectile.getUUID());
        if (penalty == null) return 1.0F;
        if (penalty.expiresAt() < projectile.level().getGameTime()) {
            PROJECTILE_PENALTIES.remove(projectile.getUUID(), penalty);
            return 1.0F;
        }
        return penalty.multiplier();
    }
}
