package com.github.ob_yekt.simpleskills.managers;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.requirements.SkillRequirement;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

/** Keeps armor safe when server-side profession requirements change or an invalid item is equipped. */
public final class EquipmentArmorEnforcement {
    private EquipmentArmorEnforcement() {}

    private static final Set<UUID> PENDING_VALIDATIONS = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final ConcurrentLinkedQueue<PendingReturn> PENDING_RETURNS = new ConcurrentLinkedQueue<>();

    private record PendingReturn(UUID playerId, ItemStack stack, Component reason) {}

    /**
     * Runs equipment enforcement after the current inventory/menu transaction has finished.
     * This prevents an item returned during a slot click or menu close from being overwritten
     * by the same transaction's remaining inventory updates.
     */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (UUID playerId : new HashSet<>(PENDING_VALIDATIONS)) {
                ServerPlayer player = server.getPlayerList().getPlayer(playerId);
                if (player != null && PENDING_VALIDATIONS.remove(playerId)) {
                    validateEquippedArmor(player);
                }
            }

            // Process only the entries that existed at the start of this pass. If a player
            // disconnects before delivery, keep the item queued for their next login.
            int queuedReturns = PENDING_RETURNS.size();
            for (int i = 0; i < queuedReturns; i++) {
                PendingReturn pending = PENDING_RETURNS.poll();
                if (pending == null) break;
                ServerPlayer player = server.getPlayerList().getPlayer(pending.playerId());
                if (player != null) {
                    returnToInventoryOrDrop(player, pending.stack(), pending.reason());
                } else {
                    PENDING_RETURNS.offer(pending);
                }
            }
        });
    }

    /** Queue equipped-armor validation until after the active menu has completed closing. */
    public static void scheduleValidation(ServerPlayer player) {
        if (player != null) PENDING_VALIDATIONS.add(player.getUUID());
    }

    /** Queue an item rejected during setItemSlot until the inventory click has fully completed. */
    public static void scheduleReturnToInventoryOrDrop(ServerPlayer player, ItemStack stack, Component reason) {
        if (player == null || stack == null || stack.isEmpty()) return;
        PENDING_RETURNS.add(new PendingReturn(player.getUUID(), stack.copy(), reason));
    }

    /** Revalidates every armor slot against the current server-owned requirements. */
    public static void validateEquippedArmor(ServerPlayer player) {
        if (player == null || !player.isAlive()) return;

        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (!slot.isArmor()) continue;

            ItemStack equipped = player.getItemBySlot(slot);
            if (equipped.isEmpty()) continue;

            Identifier itemId = BuiltInRegistries.ITEM.getKey(equipped.getItem());
            SkillRequirement requirement = ConfigManager.getArmorRequirement(itemId.toString());
            if (requirement == null) continue;

            Component failureReason = null;
            int currentLevel = XPManager.getSkillLevel(player.getStringUUID(), requirement.getSkill());
            if (ConfigManager.isEquipmentLevelRestrictionMode() && currentLevel < requirement.getLevel()) {
                failureReason = levelReason(requirement);
            }

            if (failureReason == null && requirement.getRequiredPrestige() > 0) {
                try {
                    int currentPrestige = DatabaseManager.getInstance().getPrestige(player.getStringUUID());
                    if (currentPrestige < requirement.getRequiredPrestige()) {
                        failureReason = prestigeReason(requirement.getRequiredPrestige());
                    }
                } catch (DatabaseManager.DatabaseException exception) {
                    // Never remove equipment just because the database is temporarily unavailable.
                    Simpleskills.LOGGER.warn("Could not validate armor prestige for {}: {}",
                            player.getName().getString(), exception.getMessage());
                    // Keep enforcing a known profession-level failure even if Prestige storage
                    // is temporarily unavailable. If level was valid, leave the armor untouched.
                    if (failureReason == null) continue;
                }
            }

            if (failureReason == null) continue;

            ItemStack rejectedArmor = equipped.copy();
            player.setItemSlot(slot, ItemStack.EMPTY);
            returnToInventoryOrDrop(player, rejectedArmor, failureReason);

            Simpleskills.LOGGER.info("Removed armor {} from {}: {}",
                    itemId, player.getName().getString(), failureReason.getString());
        }
    }

    public static Component levelReason(SkillRequirement requirement) {
        return Component.translatable("message.simpleskills.armor_requirement.reason_level",
                requirement.getSkill().getDisplayName(), requirement.getLevel());
    }

    public static Component prestigeReason(int requiredPrestige) {
        return Component.translatable("message.simpleskills.armor_requirement.reason_prestige", requiredPrestige);
    }

    /**
     * Returns rejected armor only after the originating inventory transaction has completed.
     * Inventory.add mutates the supplied stack to its actual remainder, allowing us to drop
     * precisely what did not fit and report the real outcome to the player.
     */
    public static void returnToInventoryOrDrop(ServerPlayer player, ItemStack rejectedArmor, Component reason) {
        if (player == null || rejectedArmor == null || rejectedArmor.isEmpty()) return;

        ItemStack remaining = rejectedArmor.copy();
        player.getInventory().add(remaining);
        boolean dropped = !remaining.isEmpty();

        if (dropped) {
            player.drop(remaining.copy(), false, Prediction.SERVER_ONLY);
        }

        // Force the currently open menu to send the updated inventory slots immediately.
        // When the player inventory is closed, containerMenu is inventoryMenu; when another
        // container is open, its player-inventory slots are still part of the active menu.
        if (player.containerMenu != null) {
            player.containerMenu.broadcastFullState();
        }

        if (dropped) {
            player.sendSystemMessage(Component.translatable(
                    "message.simpleskills.armor_requirement.dropped",
                    rejectedArmor.getHoverName(), reason).withStyle(ChatFormatting.RED), false);
        } else {
            player.sendSystemMessage(Component.translatable(
                    "message.simpleskills.armor_requirement.returned",
                    rejectedArmor.getHoverName(), reason).withStyle(ChatFormatting.YELLOW), false);
        }
    }
}
