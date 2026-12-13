package com.github.ob_yekt.simpleskills.aetherial;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Central Summoning Altar at the heart of the Aetherial Colosseum.
 * Inserting a Celestial Catalyst teleports the challenger(s) above the Colosseum roof
 * into a 150x150 Refractor Sky Arena and summons the Celestial Seraphim boss.
 */
public final class SeraphimAltarBlock extends Block {
    public SeraphimAltarBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (!stack.is(AetherialMobs.CELESTIAL_CATALYST)) {
            if (!level.isClientSide() && player instanceof ServerPlayer sp && hand == InteractionHand.MAIN_HAND) {
                sp.sendSystemMessage(Component.translatable("message.simpleskills.seraphim_altar.needs_catalyst")
                        .withStyle(ChatFormatting.GOLD), true);
            }
            return InteractionResult.SUCCESS;
        }
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)
                || !(player instanceof ServerPlayer sp)) {
            return InteractionResult.SUCCESS;
        }

        if (!SeraphimArenaManager.startEncounter(serverLevel, pos, sp)) {
            sp.sendSystemMessage(Component.translatable("message.simpleskills.seraphim_altar.already_active")
                    .withStyle(ChatFormatting.YELLOW), true);
            return InteractionResult.CONSUME;
        }

        if (!sp.isCreative()) {
            stack.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.END_ROD,
                    pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.9,
                    pos.getY() + 1.15,
                    pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.9,
                    0.0, 0.04, 0.0);
        }
    }
}
