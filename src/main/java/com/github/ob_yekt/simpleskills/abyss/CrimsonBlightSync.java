package com.github.ob_yekt.simpleskills.abyss;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** Server-to-client synchronization of Crimson Blight level on all mobs and players. */
public final class CrimsonBlightSync {
    private static final double SYNC_RADIUS_SQ = 128.0D * 128.0D;
    private static boolean payloadsRegistered;

    private CrimsonBlightSync() {}

    public static synchronized void registerPayloads() {
        if (payloadsRegistered) return;
        payloadsRegistered = true;
        PayloadTypeRegistry.clientboundPlay().register(
                CrimsonBlightSyncPayload.TYPE,
                CrimsonBlightSyncPayload.CODEC
        );
    }

    public static void broadcast(LivingEntity entity, int amplifier) {
        if (entity == null || !(entity.level() instanceof ServerLevel serverLevel)) return;
        CrimsonBlightSyncPayload payload = new CrimsonBlightSyncPayload(entity.getId(), amplifier);
        for (ServerPlayer player : serverLevel.players()) {
            if (player.distanceToSqr(entity) <= SYNC_RADIUS_SQ
                    && ServerPlayNetworking.canSend(player, CrimsonBlightSyncPayload.TYPE)) {
                ServerPlayNetworking.send(player, payload);
            }
        }
    }

    public static void sendCurrentToPlayer(Entity entity, ServerPlayer recipient) {
        if (!(entity instanceof LivingEntity living) || recipient == null) return;
        if (!ServerPlayNetworking.canSend(recipient, CrimsonBlightSyncPayload.TYPE)) return;
        Holder<MobEffect> effect = BuiltInRegistries.MOB_EFFECT.get(CrimsonBlightEffect.ID).orElse(null);
        if (effect == null) return;
        MobEffectInstance active = living.getEffect(effect);
        if (active != null) {
            ServerPlayNetworking.send(recipient, new CrimsonBlightSyncPayload(living.getId(), active.getAmplifier()));
        }
    }
}
