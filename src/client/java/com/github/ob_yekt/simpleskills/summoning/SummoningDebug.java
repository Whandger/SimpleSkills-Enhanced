package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

/**
 * Development-only checks, enabled with -Dsimpleskills.summoning.debug=true. Never active in normal play.
 */
final class SummoningDebug {
    private static int ticksInWorld;
    private static boolean done;

    private SummoningDebug() {}

    static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null || client.player == null) {
                ticksInWorld = 0;
                return;
            }
            if (done || ++ticksInWorld < 60) return;
            done = true;
            runMimicChecks();
        });
    }

    private static void runMimicChecks() {
        Minecraft mc = Minecraft.getInstance();
        List<String> ids = List.of("minecraft:salmon", "minecraft:cod", "minecraft:zombie", "minecraft:wolf",
                "minecraft:chicken", "minecraft:spider", "minecraft:creeper", "minecraft:ender_dragon",
                "simpleskills:crimson_colossus");
        for (String id : ids) {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.tryParse(id)).orElse(null);
            if (type == null) {
                Simpleskills.LOGGER.info("[summoning-debug] {}: no such type", id);
                continue;
            }
            try {
                Entity mimic = ShadowMimics.get(type);
                if (mimic == null) {
                    Simpleskills.LOGGER.info("[summoning-debug] {}: mimic NULL (difficulty={})", id, mc.level.getDifficulty());
                    continue;
                }
                ShadowMimics.setStaticPose(mimic, mc.player.getX(), mc.player.getY(), mc.player.getZ(), 0.0F, 10);
                EntityRenderState state = ShadowMimics.extract(mimic, 0.0F);
                boolean styled = ShadowMimics.applyShadow(state, ShadowAppearance.VOID, 1.0F, 0.0F);
                Simpleskills.LOGGER.info("[summoning-debug] {}: OK state={} living={} styled={} data={}", id,
                        state.getClass().getSimpleName(), state instanceof LivingEntityRenderState, styled,
                        state.getData(ShadowRenderData.APPEARANCE));
            } catch (Throwable t) {
                Simpleskills.LOGGER.error("[summoning-debug] {}: FAILED", id, t);
            }
        }
    }
}
