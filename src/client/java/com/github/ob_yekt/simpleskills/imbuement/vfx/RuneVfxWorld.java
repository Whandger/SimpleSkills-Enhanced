package com.github.ob_yekt.simpleskills.imbuement.vfx;

import com.github.ob_yekt.simpleskills.imbuement.RuneType;
import com.github.ob_yekt.simpleskills.imbuement.RunicTime;
import com.github.ob_yekt.simpleskills.imbuement.RunicVfxPayload;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Client manager of rune effects: receives them, ticks their particles and draws their geometry. */
public final class RuneVfxWorld {
    private static final List<RuneFx> ACTIVE = new ArrayList<>();
    private static final int MAX_ACTIVE = 64;
    private static final double MS_PER_TICK = 50.0;

    private RuneVfxWorld() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(RunicVfxPayload.TYPE, (payload, context) ->
                context.client().execute(() -> accept(payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(ACTIVE::clear));
        ClientTickEvents.END_CLIENT_TICK.register(RuneVfxWorld::tick);
        LevelRenderEvents.COLLECT_SUBMITS.register(RuneVfxWorld::render);
    }

    private static void accept(RunicVfxPayload payload) {
        RuneType[] types = RuneType.values();
        if (payload.rune() < 0 || payload.rune() >= types.length) return;
        RuneType type = types[payload.rune()];
        float[] raw = payload.points();
        Vec3[] points = new Vec3[raw.length / 3];
        for (int i = 0; i < points.length; i++) {
            points[i] = new Vec3(raw[i * 3], raw[i * 3 + 1], raw[i * 3 + 2]);
        }
        long seed = RunicTime.millis() * 31L + payload.rune() * 7919L + points.length;
        RuneFx probe = new RuneFx(payload.kind(), type, payload.stage(), payload.follow(), points, payload.params(),
                RunicTime.millis(), 1, seed);
        int life = RuneVfxEffects.life(probe);
        RuneFx fx = new RuneFx(payload.kind(), type, payload.stage(), payload.follow(), points, payload.params(),
                RunicTime.millis(), life, seed);
        if (ACTIVE.size() >= MAX_ACTIVE) ACTIVE.remove(0);
        ACTIVE.add(fx);
    }

    static double age(RuneFx fx) {
        return (RunicTime.millis() - fx.startMs) / MS_PER_TICK;
    }

    static Vec3 followPosition(RuneFx fx, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (fx.follow < 0 || mc.level == null) return null;
        Entity entity = mc.level.getEntity(fx.follow);
        return entity == null ? null : entity.getPosition(partialTick);
    }

    private static void tick(Minecraft client) {
        ClientLevel level = client.level;
        if (level == null) {
            ACTIVE.clear();
            return;
        }
        RuneVfxHand.tick(client);
        if (ACTIVE.isEmpty()) return;
        Iterator<RuneFx> it = ACTIVE.iterator();
        while (it.hasNext()) {
            RuneFx fx = it.next();
            int age = (int) Math.floor(age(fx));
            if (age >= fx.life) {
                it.remove();
                continue;
            }
            Vec3 follow = followPosition(fx, 1.0F);
            if (follow != null && fx.trail.size() < 64) fx.trail.add(follow);
            // Catch up on missed ticks (lag) without spawning a burst of particles twice.
            for (int a = Math.max(fx.lastTickedAge + 1, age - 2); a <= age; a++) {
                try {
                    RuneVfxEffects.tick(level, fx, a, follow);
                } catch (RuntimeException ignored) {
                    // A broken effect must never break the game loop.
                }
            }
            fx.lastTickedAge = age;
        }
    }

    private static void render(LevelRenderContext context) {
        if (ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 camera = context.levelState().cameraRenderState.pos;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        List<RuneFx> snapshot = new ArrayList<>(ACTIVE);
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.debugQuads(),
                (pose, vertices) -> drawAll(new RuneVfxDraw(pose.pose(), vertices, false), snapshot, camera, partial));
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.lightning(),
                (pose, vertices) -> drawAll(new RuneVfxDraw(pose.pose(), vertices, true), snapshot, camera, partial));
    }

    private static void drawAll(RuneVfxDraw draw, List<RuneFx> effects, Vec3 camera, float partial) {
        for (RuneFx fx : effects) {
            double age = age(fx);
            if (age < 0.0 || age >= fx.life) continue;
            try {
                RuneVfxEffects.draw(draw, fx, age, camera, followPosition(fx, partial));
            } catch (RuntimeException ignored) {
                // Skip a broken effect for this frame.
            }
        }
    }
}
