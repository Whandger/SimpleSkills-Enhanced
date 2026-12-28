package com.github.ob_yekt.simpleskills.imbuement.vfx;

import com.github.ob_yekt.simpleskills.imbuement.RuneMotion;
import com.github.ob_yekt.simpleskills.imbuement.RuneType;
import com.github.ob_yekt.simpleskills.imbuement.RunicClientState;
import com.github.ob_yekt.simpleskills.imbuement.RunicImbuement;
import com.github.ob_yekt.simpleskills.imbuement.RunicVfx;
import com.github.ob_yekt.simpleskills.imbuement.RunicVfxPayload;
import com.github.ob_yekt.simpleskills.imbuement.SwordRunes;
import com.github.ob_yekt.simpleskills.imbuement.anim.BladeTracker;
import com.github.ob_yekt.simpleskills.imbuement.anim.RuneMotionClient;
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
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Client manager of rune effects: receives them, starts the sword techniques, ticks their sounds and
 * particles and draws their geometry, including the Thunder Execution marks and the lasting auras.
 */
public final class RuneVfxWorld {
    private static final List<RuneFx> ACTIVE = new ArrayList<>();
    private static final int MAX_ACTIVE = 96;

    private RuneVfxWorld() {}

    public static void register() {
        RuneGlowRenderType.init();
        ClientPlayNetworking.registerGlobalReceiver(RunicVfxPayload.TYPE, (payload, context) ->
                context.client().execute(() -> accept(payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            ACTIVE.clear();
            RuneMotionClient.clear();
            RuneMarks.clear();
            RuneBuffsClient.clear();
            BladeTracker.clear();
        }));
        ClientTickEvents.END_CLIENT_TICK.register(RuneVfxWorld::tick);
        LevelRenderEvents.COLLECT_SUBMITS.register(RuneVfxWorld::render);
        RuneBuffsClient.register();
        RunicImbuement.clientUse = RuneVfxWorld::predict;
    }

    /**
     * A swordsman performing a technique faces where it goes: the body turns to the head, as in a vanilla
     * attack, so the sword's sweep and the power it releases go the same way.
     */
    private static void alignBodies(ClientLevel level) {
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || RuneMotionClient.get(entity.getId()) == null) continue;
            living.yBodyRot = Mth.rotLerp(0.75F, living.yBodyRot, living.getYHeadRot());
        }
    }

    /** The local technique started ahead of the server's answer, if any. */
    private record Prediction(RuneType type, RuneMotion motion, double time) {}

    private static Prediction prediction;

    /**
     * The local player used a rune: when it is ready as far as this client knows, its sword technique starts
     * at once (the server's own motion message is then not replayed). The power itself still waits for the
     * server, which alone decides whether the rune fires.
     */
    public static void predict(Player player, ItemStack sword) {
        Minecraft mc = Minecraft.getInstance();
        if (player != mc.player || mc.level == null || !RunicClientState.enabled()) return;
        int slot = RunicClientState.selectedSlot(sword);
        if (slot < 0 || slot >= SwordRunes.slots(sword).size()) return;
        RuneType type = SwordRunes.slots(sword).get(slot);
        if (type == null || RunicClientState.remainingMs(sword, slot) > 0L) return;
        if (RuneMotionClient.get(player.getId()) != null) return;
        // Blink depends on a destination only the server checks; Thunder God cannot be renewed while it lasts.
        if (type == RuneType.BLINK) return;
        if (type == RuneType.OVERCHARGE && RuneBuffsClient.thunderGod(player.getId())) return;
        RuneMotion motion = type.motion();
        if (motion == null) return;
        Vec3 feet = player.position();
        Vec3 eye = player.getEyePosition();
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        accept(new RunicVfxPayload(RunicVfx.MOTION, type.ordinal(), motion.ordinal(), player.getId(),
                new float[]{(float) feet.x, (float) feet.y, (float) feet.z, (float) eye.x, (float) eye.y, (float) eye.z},
                new float[]{player.getYRot(), player.getXRot(), right ? 1.0F : 0.0F}));
        prediction = new Prediction(type, motion, RuneClock.now());
    }

    /** True for the server's motion message of a technique this client already started on its own. */
    private static boolean predicted(RunicVfxPayload payload, RuneType type) {
        Minecraft mc = Minecraft.getInstance();
        Prediction p = prediction;
        if (p == null || mc.player == null || payload.follow() != mc.player.getId()) return false;
        if (RuneClock.now() - p.time() > 10.0) {
            prediction = null;
            return false;
        }
        if (p.type() != type || p.motion() != RuneMotion.byOrdinal(payload.stage())) return false;
        prediction = null;
        return true;
    }

    private static void accept(RunicVfxPayload payload) {
        RuneType[] types = RuneType.values();
        if (payload.rune() < 0 || payload.rune() >= types.length) return;
        RuneType type = types[payload.rune()];
        if (payload.kind() == RunicVfx.MOTION && predicted(payload, type)) return;
        if (payload.kind() == RunicVfx.MOTION) {
            RuneMotion motion = RuneMotion.byOrdinal(payload.stage());
            boolean right = payload.params().length < 3 || payload.params()[2] > 0.5F;
            RuneMotionClient.start(payload.follow(), type, motion, right);
        }
        float[] raw = payload.points();
        Vec3[] points = new Vec3[raw.length / 3];
        for (int i = 0; i < points.length; i++) {
            points[i] = new Vec3(raw[i * 3], raw[i * 3 + 1], raw[i * 3 + 2]);
        }
        if (payload.kind() == RunicVfx.ABILITY && handleState(type, payload, points)) return;
        long seed = Util.getMillis() * 31L + payload.rune() * 7919L + points.length * 131L + payload.stage();
        double now = RuneClock.now();
        RuneFx probe = new RuneFx(payload.kind(), type, payload.stage(), payload.follow(), points, payload.params(),
                now, 1, seed);
        int life = RuneVfxEffects.life(probe);
        RuneFx fx = new RuneFx(payload.kind(), type, payload.stage(), payload.follow(), points, payload.params(),
                now, life, seed);
        if (ACTIVE.size() >= MAX_ACTIVE) ACTIVE.remove(0);
        ACTIVE.add(fx);
        RuneVfxEffects.started(fx);
    }

    /** Messages that change lasting client state instead of starting a one-off effect. */
    private static boolean handleState(RuneType type, RunicVfxPayload payload, Vec3[] points) {
        float[] params = payload.params();
        switch (type) {
            case CHAIN_LIGHTNING -> {
                if (payload.stage() == 1) {
                    int index = params.length > 0 ? Math.round(params[0]) : 1;
                    int caster = params.length > 1 ? Math.round(params[1]) : -1;
                    int life = params.length > 2 ? Math.round(params[2]) : 100;
                    RuneMarks.mark(payload.follow(), caster, index, life);
                    return false;
                }
                if (payload.stage() == 3) {
                    RuneMarks.clearFor(payload.follow());
                    return true;
                }
            }
            case OVERCHARGE -> {
                if (payload.stage() == 0) {
                    RuneBuffsClient.startThunderGod(payload.follow(), params.length > 0 ? params[0] : 100.0F);
                } else if (payload.stage() == 2) {
                    RuneBuffsClient.endThunderGod(payload.follow());
                }
            }
            case NATURES_EMBRACE -> {
                if (payload.stage() == 0) {
                    RuneBuffsClient.startEmbrace(payload.follow(), params.length > 0 ? params[0] : 160.0F);
                    // Casting again replaces the aura on the server, so the old one goes here too.
                    ACTIVE.removeIf(fx -> fx.kind == RunicVfx.ABILITY && fx.type == RuneType.NATURES_EMBRACE
                            && fx.stage == 0 && fx.follow == payload.follow());
                }
            }
            default -> { }
        }
        return false;
    }

    static double age(RuneFx fx) {
        return RuneClock.now() - fx.startTick;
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
        RuneMarks.tick(level);
        RuneBuffsClient.tick(client);
        BladeTracker.prune();
        alignBodies(level);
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
                    if (fx.kind == RunicVfx.MOTION) {
                        RuneMotionFx.tick(level, fx, a);
                    } else {
                        RuneVfxEffects.tick(level, fx, a, follow);
                    }
                } catch (RuntimeException ignored) {
                    // A broken effect must never break the game loop.
                }
            }
            fx.lastTickedAge = age;
        }
    }

    private static void render(LevelRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (ACTIVE.isEmpty() && RuneMarks.isEmpty() && RuneBuffsClient.isEmpty()) return;
        Vec3 camera = context.levelState().cameraRenderState.pos;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        List<RuneFx> snapshot = new ArrayList<>(ACTIVE);
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.debugQuads(),
                (pose, vertices) -> drawAll(new RuneVfxDraw(pose.pose(), vertices, false), snapshot, camera, partial));
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RuneGlowRenderType.GLOW,
                (pose, vertices) -> drawAll(new RuneVfxDraw(pose.pose(), vertices, true), snapshot, camera, partial));
    }

    private static void drawAll(RuneVfxDraw draw, List<RuneFx> effects, Vec3 camera, float partial) {
        for (RuneFx fx : effects) {
            double age = age(fx);
            if (age < 0.0 || age >= fx.life) continue;
            try {
                if (fx.kind == RunicVfx.MOTION) {
                    RuneMotionFx.draw(draw, fx, age, camera, partial);
                } else {
                    RuneVfxEffects.draw(draw, fx, age, camera, followPosition(fx, partial), partial);
                }
            } catch (RuntimeException ignored) {
                // Skip a broken effect for this frame.
            }
        }
        try {
            RuneMarks.draw(draw, camera, partial);
            RuneBuffsClient.draw(draw, camera, partial);
        } catch (RuntimeException ignored) {
            // Never let an aura break the frame.
        }
    }
}
