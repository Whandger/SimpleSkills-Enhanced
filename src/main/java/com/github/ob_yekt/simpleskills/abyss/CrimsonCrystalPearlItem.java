package com.github.ob_yekt.simpleskills.abyss;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Crystal Ender Pearl dropped by The Watcher:
 * instantly teleports the player straight along their gaze vector with no gravity drop or fall damage.
 */
public final class CrimsonCrystalPearlItem extends Item {
    private static final double MAX_TELEPORT_RANGE = 34.0D;
    private static final int COOLDOWN_TICKS = 30;

    public CrimsonCrystalPearlItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(stack)) {
            return InteractionResult.FAIL;
        }

        Vec3 eyePos = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 endPos = eyePos.add(look.scale(MAX_TELEPORT_RANGE));

        BlockHitResult hit = level.clip(new ClipContext(
                eyePos, endPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));

        Vec3 target;
        if (hit.getType() == HitResult.Type.BLOCK) {
            Direction face = hit.getDirection();
            BlockPos adj = hit.getBlockPos().relative(face);
            if (face == Direction.UP) {
                target = new Vec3(hit.getLocation().x, hit.getBlockPos().getY() + 1.0D, hit.getLocation().z);
            } else if (face == Direction.DOWN) {
                target = new Vec3(hit.getLocation().x, hit.getBlockPos().getY() - 2.0D, hit.getLocation().z);
            } else {
                target = Vec3.atBottomCenterOf(adj);
            }
        } else {
            // Look straight into open cavern air -> blink straight along look ray without dropping
            target = endPos.subtract(0.0D, player.getEyeHeight() * 0.5D, 0.0D);
        }

        target = adjustSafeLanding(level, target, look);
        if (target == null) {
            return InteractionResult.FAIL;
        }

        if (level instanceof ServerLevel serverLevel) {
            // Origin particles
            serverLevel.sendParticles(ParticleTypes.CRIMSON_SPORE,
                    player.getX(), player.getY() + 1.0D, player.getZ(),
                    16, 0.35D, 0.65D, 0.35D, 0.03D);
            serverLevel.sendParticles(ParticleTypes.PORTAL,
                    player.getX(), player.getY() + 1.0D, player.getZ(),
                    18, 0.30D, 0.60D, 0.30D, 0.12D);

            serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.85F, 1.25F);

            player.stopRiding();
            player.resetFallDistance();
            if (player instanceof ServerPlayer sp) {
                sp.teleportTo(target.x, target.y, target.z);
            } else {
                player.setPos(target.x, target.y, target.z);
            }
            player.setDeltaMovement(Vec3.ZERO);
            player.syncVelocity = true;
            player.resetFallDistance();

            // Destination particles & chime
            serverLevel.sendParticles(ParticleTypes.CRIMSON_SPORE,
                    target.x, target.y + 1.0D, target.z,
                    20, 0.40D, 0.70D, 0.40D, 0.03D);
            serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL,
                    target.x, target.y + 1.0D, target.z,
                    16, 0.30D, 0.55D, 0.30D, 0.08D);
            serverLevel.playSound(null, target.x, target.y, target.z,
                    SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9F, 1.35F);
            serverLevel.playSound(null, target.x, target.y, target.z,
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85F, 1.15F);

            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            player.getCooldowns().addCooldown(stack, COOLDOWN_TICKS);
        }

        player.swing(hand, stack.getInteractAnimation(), false);
        return InteractionResult.SUCCESS;
    }

    private static Vec3 adjustSafeLanding(Level level, Vec3 candidate, Vec3 look) {
        BlockPos base = BlockPos.containing(candidate);
        // Check candidate, +1Y, -1Y, or step slightly back along look ray if obstructed
        int[] yOffsets = {0, 1, -1, 2};
        for (int dy : yOffsets) {
            BlockPos feet = base.offset(0, dy, 0);
            if (isClear(level, feet) && isClear(level, feet.above())) {
                return new Vec3(candidate.x, feet.getY(), candidate.z);
            }
        }
        Vec3 steppedBack = candidate.subtract(look.scale(1.2D));
        BlockPos backFeet = BlockPos.containing(steppedBack);
        if (isClear(level, backFeet) && isClear(level, backFeet.above())) {
            return new Vec3(steppedBack.x, backFeet.getY(), steppedBack.z);
        }
        return null;
    }

    private static boolean isClear(Level level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltipAdder, TooltipFlag flag) {
        tooltipAdder.accept(Component.translatable("item.simpleskills.crimson_crystal_pearl.tooltip")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
    }
}
