package com.github.ob_yekt.simpleskills.summoning;

import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** A loot bag of one rarity: right-click to open it and receive a roll of that rarity's resources. */
public final class LootBagItem extends Item {
    private final ShadowTier tier;

    public LootBagItem(ShadowTier tier, Properties properties) {
        super(properties);
        this.tier = tier;
    }

    public ShadowTier tier() {
        return tier;
    }

    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withColor(tier.color() & 0xFFFFFF);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltipAdder, TooltipFlag flag) {
        tooltipAdder.accept(Component.translatable("item.simpleskills.loot_bag.desc",
                Component.translatable(tier.translationKey())).withStyle(ChatFormatting.GRAY));
        tooltipAdder.accept(Component.translatable("item.simpleskills.loot_bag.contents", LootBags.rolls(tier))
                .withColor(tier.color() & 0xFFFFFF));
        for (LootBags.Odds odds : LootBags.odds(tier)) {
            String range = odds.min() == odds.max() ? String.valueOf(odds.min()) : odds.min() + "-" + odds.max();
            tooltipAdder.accept(Component.literal(" " + percent(odds.chance()) + " ").withStyle(ChatFormatting.YELLOW)
                    .append(Component.literal(range + "× ").withStyle(ChatFormatting.WHITE))
                    .append(odds.item().getName(new ItemStack(odds.item())).copy().withStyle(ChatFormatting.GRAY)));
        }
        tooltipAdder.accept(Component.translatable("item.simpleskills.loot_bag.hint").withStyle(ChatFormatting.DARK_GRAY));
    }

    private static String percent(double chance) {
        double value = chance * 100.0;
        String text = value >= 10.0 ? String.format(Locale.ROOT, "%.0f%%", value) : String.format(Locale.ROOT, "%.1f%%", value);
        return " ".repeat(Math.max(0, 4 - text.length())) + text;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }
        ItemStack bag = player.getItemInHand(hand);
        List<ItemStack> loot = LootBags.roll(tier, server.getRandom());
        if (!player.getAbilities().instabuild) bag.shrink(1);

        MutableComponent summary = Component.empty();
        for (int i = 0; i < loot.size(); i++) {
            ItemStack stack = loot.get(i);
            if (i > 0) summary.append(Component.literal(", ").withStyle(ChatFormatting.GRAY));
            summary.append(Component.literal(stack.getCount() + "× ").withStyle(ChatFormatting.WHITE))
                    .append(stack.getHoverName());
            give(serverPlayer, stack);
        }
        List<ItemStack> shown = new java.util.ArrayList<>();
        for (ItemStack stack : loot) shown.add(stack.copy());
        ServerPlayNetworking.send(serverPlayer, new LootBagOpenPayload(tier.ordinal(), shown));
        serverPlayer.sendSystemMessage(Component.translatable("item.simpleskills.loot_bag.opened",
                getName(bag.isEmpty() ? new ItemStack(this) : bag), summary));

        server.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BUNDLE_DROP_CONTENTS,
                SoundSource.PLAYERS, 1.0F, 1.0F);
        if (tier == ShadowTier.BOSS) {
            com.github.ob_yekt.simpleskills.advancements.RuneLegacyAdvancements.onBossLootBagOpened(serverPlayer);
        }
        return InteractionResult.SUCCESS_SERVER;
    }

    /** Hands the rolled stack over in max-size pieces; what does not fit drops at the player's feet. */
    private static void give(ServerPlayer player, ItemStack stack) {
        int max = Math.max(1, stack.getMaxStackSize());
        int remaining = stack.getCount();
        while (remaining > 0) {
            ItemStack piece = stack.copyWithCount(Math.min(max, remaining));
            remaining -= piece.getCount();
            if (!player.getInventory().add(piece) && !piece.isEmpty()) {
                player.drop(piece, false, Prediction.SERVER_ONLY);
            }
        }
    }
}
