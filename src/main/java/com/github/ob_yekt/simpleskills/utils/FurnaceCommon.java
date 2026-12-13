
package com.github.ob_yekt.simpleskills.utils;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.Skills;
import com.github.ob_yekt.simpleskills.managers.ConfigManager;
import com.github.ob_yekt.simpleskills.managers.XPManager;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.item.ItemStack;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public final class FurnaceCommon {
    private static final String AIR_ID = "minecraft:air";
    private static final Map<CampfireBlockEntity, UUID[]> CAMPFIRE_COOKERS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private FurnaceCommon() {} // Utility class

    /** Runs after every other "may this block break?" listener, so a vetoed break changes nothing. */
    private static final Identifier FURNACE_BREAK_PHASE =
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "furnace_break_credit");

    /**
     * Breaking a furnace drops its output without a player, so the food would lose the "Cooked by" line,
     * the Cooking scaling and the XP that taking it from the output slot gives. Credit the breaker instead.
     */
    public static void registerFurnaceBreakCredit() {
        PlayerBlockBreakEvents.BEFORE.addPhaseOrdering(Event.DEFAULT_PHASE, FURNACE_BREAK_PHASE);
        PlayerBlockBreakEvents.BEFORE.register(FURNACE_BREAK_PHASE, (level, player, pos, state, blockEntity) -> {
            if (player instanceof ServerPlayer serverPlayer
                    && blockEntity instanceof AbstractFurnaceBlockEntity furnace) {
                creditFurnaceOutput(serverPlayer, furnace.getItem(2));
            }
            return true;
        });
    }

    /** Same treatment as FurnaceResultSlot.onTake, on the stack still inside the furnace before it drops. */
    private static void creditFurnaceOutput(ServerPlayer player, ItemStack output) {
        if (!isValidStack(output)) return;
        if (isCookableFoodItem(output)) {
            grantCookingXP(player, output);
            CraftingCommon.applyCookingLore(output, player);
            CraftingCommon.applyCookingScaling(output, player);
        }
        grantSmeltingCraftingXP(player, output);
    }

    public static boolean isValidStack(ItemStack stack) {
        return !stack.isEmpty() && !AIR_ID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }

    public static boolean isCookableFoodItem(ItemStack stack) {
        String itemKey = stack.getItem().getDescriptionId();
        return ConfigManager.getCookingXP(itemKey, Skills.COOKING) > 0
                && stack.get(DataComponents.FOOD) != null;
    }

    public static void grantCookingXP(ServerPlayer player, ItemStack stack) {
        if (!isValidStack(stack)) return;

        String itemKey = stack.getItem().getDescriptionId();
        int xpPerItem = ConfigManager.getCookingXP(itemKey, Skills.COOKING);
        if (xpPerItem <= 0) return;

        int totalXP = xpPerItem * stack.getCount();
        XPManager.addXPWithNotification(player, Skills.COOKING, totalXP);

//        Simpleskills.LOGGER.debug(
//                "Granted {} Cooking XP for {}x {} to player {}",
//                totalXP, stack.getCount(), itemKey, player.getName().getString()
//        );
    }


    /** Records the player who inserted food into a specific campfire slot. */
    public static void recordCampfireCooker(
            CampfireBlockEntity campfire,
            int slot,
            ServerPlayer player
    ) {
        if (campfire == null || player == null || slot < 0) return;

        synchronized (CAMPFIRE_COOKERS) {
            UUID[] owners = CAMPFIRE_COOKERS.computeIfAbsent(
                    campfire,
                    ignored -> new UUID[campfire.getItems().size()]
            );
            if (slot < owners.length) owners[slot] = player.getUUID();
        }
    }

    /**
     * Called immediately before a campfire drops a completed result. It consumes the
     * owner for the slot whose cooking timer has just reached its target.
     */
    public static UUID consumeCompletedCampfireCooker(
            CampfireBlockEntity campfire,
            int[] cookingProgress,
            int[] cookingTime
    ) {
        if (campfire == null || cookingProgress == null || cookingTime == null) return null;

        synchronized (CAMPFIRE_COOKERS) {
            UUID[] owners = CAMPFIRE_COOKERS.get(campfire);
            if (owners == null) return null;

            int count = Math.min(campfire.getItems().size(),
                    Math.min(owners.length, Math.min(cookingProgress.length, cookingTime.length)));
            for (int slot = 0; slot < count; slot++) {
                if (campfire.getItems().get(slot).isEmpty()
                        || cookingTime[slot] <= 0
                        || cookingProgress[slot] < cookingTime[slot]) {
                    continue;
                }

                UUID owner = owners[slot];
                owners[slot] = null;

                boolean anyOwner = false;
                for (UUID candidate : owners) {
                    if (candidate != null) {
                        anyOwner = true;
                        break;
                    }
                }
                if (!anyOwner) CAMPFIRE_COOKERS.remove(campfire);
                return owner;
            }
        }
        return null;
    }

    public static void grantSmeltingCraftingXP(ServerPlayer player, ItemStack stack) {
        if (!isValidStack(stack)) return;

        String itemKey = stack.getItem().getDescriptionId();
        int xpPerItem = ConfigManager.getSmeltingCraftingXP(itemKey, Skills.CRAFTING);
        if (xpPerItem <= 0) return;

        int totalXP = xpPerItem * stack.getCount();
        XPManager.addXPWithNotification(player, Skills.CRAFTING, totalXP);

//        Simpleskills.LOGGER.debug(
//                "Granted {} Crafting XP for {}x {} to player {}",
//                totalXP, stack.getCount(), itemKey, player.getName().getString()
//        );
    }
}