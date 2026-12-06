package com.github.ob_yekt.simpleskills;

import com.github.ob_yekt.simpleskills.managers.ConfigManager;
import com.github.ob_yekt.simpleskills.managers.XPManager;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;

/** Grants a small amount of Defense XP for travelling on foot while wearing armor. */
public final class DefenseWalkingXPManager {
    private static final int AWARD_INTERVAL_TICKS = 100; // Batch XP every five seconds.
    private static final double MAX_VALID_STEP_PER_TICK = 0.8D;
    private static final Map<UUID, MovementProgress> PROGRESS = new HashMap<>();

    private DefenseWalkingXPManager() {}

    private static final class MovementProgress {
        private Vec3 lastPosition;
        private net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> lastDimension;
        private double pendingXp;

        private MovementProgress(ServerPlayer player) {
            this.lastPosition = player.position();
            this.lastDimension = player.level().dimension();
        }
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Set<UUID> onlinePlayers = new HashSet<>();
            double xpPer100BlocksPerArmorPiece = getXpPer100BlocksPerArmorPiece();
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                UUID uuid = player.getUUID();
                onlinePlayers.add(uuid);

                MovementProgress progress = PROGRESS.computeIfAbsent(uuid,
                        ignored -> new MovementProgress(player));
                Vec3 currentPosition = player.position();
                boolean sameDimension = progress.lastDimension.equals(player.level().dimension());

                if (!sameDimension) {
                    progress.lastPosition = currentPosition;
                    progress.lastDimension = player.level().dimension();
                    continue;
                }

                double dx = currentPosition.x - progress.lastPosition.x;
                double dz = currentPosition.z - progress.lastPosition.z;
                double horizontalDistance = Math.sqrt(dx * dx + dz * dz);
                progress.lastPosition = currentPosition;

                int armorPieces = countArmorPieces(player);
                if (isEligibleToGainWalkingXp(player, armorPieces)
                        && horizontalDistance > 0.01D
                        && horizontalDistance <= MAX_VALID_STEP_PER_TICK) {
                    progress.pendingXp += horizontalDistance
                            * (xpPer100BlocksPerArmorPiece / 100.0D)
                            * armorPieces;
                }

                if (player.tickCount % AWARD_INTERVAL_TICKS == 0) {
                    awardPendingXp(player, progress);
                }
            }

            PROGRESS.keySet().removeIf(uuid -> !onlinePlayers.contains(uuid));
        });
    }

    private static boolean isEligibleToGainWalkingXp(ServerPlayer player, int armorPieces) {
        return player.isAlive()
                && !player.isCreative()
                && !player.isSpectator()
                && player.onGround()
                && !player.isFallFlying()
                && !player.isPassenger()
                && player.getVehicle() == null
                && armorPieces > 0;
    }

    private static int countArmorPieces(ServerPlayer player) {
        int count = 0;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.isArmor() && !player.getItemBySlot(slot).isEmpty()) {
                count++;
            }
        }
        return count;
    }

    private static double getXpPer100BlocksPerArmorPiece() {
        return ConfigManager.getDefenseWalkingXpPer100BlocksPerArmorPiece();
    }

    private static void awardPendingXp(ServerPlayer player, MovementProgress progress) {
        if (XPManager.getSkillLevel(player.getStringUUID(), Skills.DEFENSE) >= XPManager.getMaxLevel()) {
            progress.pendingXp = 0.0D;
            return;
        }

        int xp = (int) Math.floor(progress.pendingXp);
        if (xp <= 0) return;

        progress.pendingXp -= xp;
        XPManager.addXPWithoutGainNotification(player, Skills.DEFENSE, xp);
    }
}
