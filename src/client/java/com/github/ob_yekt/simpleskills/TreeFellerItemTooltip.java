package com.github.ob_yekt.simpleskills;

import com.github.ob_yekt.simpleskills.managers.ConfigManager;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/** Adds the current Tree Feller performance preview to axe tooltips. */
public final class TreeFellerItemTooltip {
    private TreeFellerItemTooltip() {}

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            if (stack == null || stack.isEmpty() || !stack.is(ItemTags.AXES)) return;
            // When whole-tree hardness is disabled, the Tree Feller behaves like the
            // classic instant-felling ability. Hide all performance text tied to that mode.
            if (!ConfigManager.isTreeFellerCountingAllTreeBlocksEnabled()) return;

            int level = GatheringSpeed.getClientWoodcuttingLevel();
            float speed = TreeFeller.getSpeedBonusPercent(level, stack);

            lines.add(Component.translatable(
                    "tooltip.simpleskills.tree_feller.speed",
                    String.format(Locale.ROOT, "%.0f", speed)
            ).withStyle(ChatFormatting.GOLD));
            lines.add(Component.translatable(
                    "tooltip.simpleskills.tree_feller.counting"
            ).withStyle(ChatFormatting.GRAY));

            if (!TreeFeller.isUnlocked(level)) {
                lines.add(Component.translatable(
                        "tooltip.simpleskills.tree_feller.locked"
                ).withStyle(ChatFormatting.DARK_GRAY));
            }
        });
    }
}
