package com.github.ob_yekt.simpleskills.imbuement;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Server state of the Lightning swordsman runes that outlives a single cast: the short window in which a
 * dashing caster cannot be hurt by the creatures they cut through, and Thunder God, which lifts the sword's
 * attack cooldown for a few seconds.
 *
 * <p>Thunder God never touches attribute values: {@link #noAttackCooldown(Player)} is asked by the attack
 * strength itself, so the normal cooldown returns on its own the moment the time runs out, the sword leaves
 * the hand, the player dies or disconnects.
 */
public final class RunicLightningState {
    /** Game time until which damage from living attackers is ignored (Flash Strike, Thunder Execution). */
    private static final Map<UUID, Long> PHASE_UNTIL = new ConcurrentHashMap<>();
    /** Game time at which Thunder God ends. */
    private static final Map<UUID, Long> THUNDER_GOD_UNTIL = new ConcurrentHashMap<>();
    /** Client side: whether the local copy of a player has Thunder God (set by the client entry point). */
    private static volatile Predicate<Player> clientThunderGod = player -> false;

    private RunicLightningState() {}

    static void register() {
        // A dashing swordsman passes through enemies: no contact hits from them while the dash lasts.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(entity instanceof ServerPlayer player && isPhasing(player)
                        && source.getEntity() instanceof LivingEntity attacker && attacker != player));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer player) forget(player.getUUID());
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> forget(handler.player.getUUID()));
    }

    static void clear() {
        PHASE_UNTIL.clear();
        THUNDER_GOD_UNTIL.clear();
    }

    private static void forget(UUID id) {
        PHASE_UNTIL.remove(id);
        THUNDER_GOD_UNTIL.remove(id);
    }

    // ------------------------------------------------------------------ phasing

    static void phase(ServerPlayer player, int ticks) {
        long until = player.level().getGameTime() + Math.max(1, ticks);
        PHASE_UNTIL.merge(player.getUUID(), until, Math::max);
    }

    public static boolean isPhasing(ServerPlayer player) {
        Long until = PHASE_UNTIL.get(player.getUUID());
        return until != null && until > player.level().getGameTime();
    }

    // ------------------------------------------------------------------ Thunder God

    /** Starts Thunder God. Returns false (and changes nothing) while it is already running: no stacking. */
    static boolean startThunderGod(ServerPlayer player, int ticks) {
        if (thunderGodRunning(player)) return false;
        THUNDER_GOD_UNTIL.put(player.getUUID(), player.level().getGameTime() + Math.max(1, ticks));
        return true;
    }

    /** True while the time of Thunder God has not run out, whatever the player holds. */
    public static boolean thunderGodRunning(ServerPlayer player) {
        Long until = THUNDER_GOD_UNTIL.get(player.getUUID());
        return until != null && until > player.level().getGameTime() && player.isAlive();
    }

    /** Ends every Thunder God whose time ran out; returns the players it ended for (for the ending effect). */
    static java.util.List<UUID> expireThunderGod(long gameTime) {
        java.util.List<UUID> ended = new java.util.ArrayList<>();
        THUNDER_GOD_UNTIL.entrySet().removeIf(entry -> {
            if (entry.getValue() > gameTime) return false;
            ended.add(entry.getKey());
            return true;
        });
        PHASE_UNTIL.values().removeIf(until -> until < gameTime - 200);
        return ended;
    }

    /**
     * Whether this player's sword attacks have no cooldown right now: Thunder God is running and a sword is
     * in the main hand. Asked on both sides; the client answers from what the server told it.
     */
    public static boolean noAttackCooldown(Player player) {
        if (player == null || !SwordRunes.isEligibleSword(player.getMainHandItem())) return false;
        if (player.level().isClientSide()) return clientThunderGod.test(player);
        return player instanceof ServerPlayer serverPlayer && thunderGodRunning(serverPlayer);
    }

    /** Client entry point only. */
    public static void setClientThunderGod(Predicate<Player> predicate) {
        clientThunderGod = predicate == null ? player -> false : predicate;
    }
}
