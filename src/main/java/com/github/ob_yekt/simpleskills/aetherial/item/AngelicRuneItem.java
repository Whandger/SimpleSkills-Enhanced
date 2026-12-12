package com.github.ob_yekt.simpleskills.aetherial.item;

import com.github.ob_yekt.simpleskills.managers.DatabaseManager;
import com.github.ob_yekt.simpleskills.prayer.PrayerManager;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import org.jetbrains.annotations.Nullable;

/**
 * Angelic Runestone: rare drop from the Aetherial Harpy (30% chance).
 * Permanently unlocks the Harpy's Holy spells (Holy Convergence & Spears of Light)
 * and the "Divine Power" title, and acts as an enhanced Holy Prayer focus while held.
 */
public final class AngelicRuneItem extends Item {
    public AngelicRuneItem(Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public void appendHoverText(ItemStack stack,
                                TooltipContext context,
                                TooltipDisplay tooltipDisplay,
                                Consumer<Component> tooltipAdder,
                                TooltipFlag flag) {
        tooltipAdder.accept(Component.translatable("item.simpleskills.angelic_rune.desc")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
        tooltipAdder.accept(Component.translatable("item.simpleskills.angelic_rune.unlock")
                .withStyle(ChatFormatting.YELLOW));
        tooltipAdder.accept(Component.translatable("item.simpleskills.angelic_rune.use")
                .withStyle(ChatFormatting.GRAY));
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, @Nullable EquipmentSlot slot) {
        if (entity instanceof ServerPlayer serverPlayer && (serverPlayer.tickCount & 7) == 0) {
            grantAngelicUnlockIfNeeded(serverPlayer);
        }
    }

    /** Permanently unlocks the Angelic Holy spells and Divine Power title once obtained. */
    public static boolean grantAngelicUnlockIfNeeded(ServerPlayer player) {
        if (player == null) return false;
        DatabaseManager db = DatabaseManager.getInstance();
        if (!db.unlockAngelicRune(player.getStringUUID())) return false;

        player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE,
                SoundSource.PLAYERS, 0.9F, 1.15F);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                SoundSource.PLAYERS, 0.85F, 1.35F);
        player.sendSystemMessage(Component.translatable("message.simpleskills.angelic_rune.unlocked")
                .withStyle(ChatFormatting.GOLD));
        PrayerManager.refreshMenu(player);
        return true;
    }

    public static boolean isHeldBy(Player player) {
        return player.getMainHandItem().getItem() instanceof AngelicRuneItem
                || player.getOffhandItem().getItem() instanceof AngelicRuneItem;
    }
}
