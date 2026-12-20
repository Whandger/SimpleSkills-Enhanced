package com.github.ob_yekt.simpleskills.imbuement;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * The Rune Table: right click with a sword to lay it on the table, right click again to engrave it,
 * Shift + right click to take it back. Breaking the table drops the sword.
 */
public final class RunicTableBlock extends BaseEntityBlock {
    public RunicTableBlock(Properties properties) {
        super(properties);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RunicTableBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        // Placing, opening and taking the sword back are handled by RunicImbuement before this runs;
        // reaching here means the table is empty and the hand holds no sword.
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            if (level.getBlockEntity(pos) instanceof RunicTableBlockEntity table && table.hasSword()) {
                RunicImbuement.openTable(serverPlayer, pos);
            } else {
                serverPlayer.sendSystemMessage(Component.translatable("message.simpleskills.runic.table_place")
                        .withStyle(ChatFormatting.GRAY), true);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 1.0;
        double cz = pos.getZ() + 0.5;
        // Enchanting glyphs drift up from the faces and fly into the top, like an enchanting table.
        for (int i = 0; i < 2; i++) {
            if (random.nextInt(2) != 0) continue;
            double angle = random.nextDouble() * Math.PI * 2.0;
            double radius = 1.2 + random.nextDouble() * 0.6;
            level.addParticle(ParticleTypes.ENCHANT, cx, cy + 0.6, cz,
                    Math.cos(angle) * radius, random.nextDouble() * 0.8 - 0.6, Math.sin(angle) * radius);
        }
        if (random.nextInt(4) == 0) {
            level.addParticle(ParticleTypes.END_ROD,
                    cx + (random.nextDouble() - 0.5) * 0.7, cy + 0.05, cz + (random.nextDouble() - 0.5) * 0.7,
                    0.0, 0.015 + random.nextDouble() * 0.02, 0.0);
        }
        if (random.nextInt(6) == 0) {
            level.addParticle(ParticleTypes.SMALL_FLAME,
                    pos.getX() + (random.nextBoolean() ? 0.08 : 0.92), pos.getY() + 0.85,
                    pos.getZ() + (random.nextBoolean() ? 0.08 : 0.92), 0.0, 0.01, 0.0);
        }
    }
}
