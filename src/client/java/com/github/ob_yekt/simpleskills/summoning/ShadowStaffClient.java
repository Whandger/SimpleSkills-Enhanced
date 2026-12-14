package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.mixin.RangeSelectItemModelPropertiesAccessor;
import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Controles do Cajado das Sombras (só com ele na mão principal e sem tela aberta): rodinha = troca a gema,
 * clique esquerdo = invoca / dispensa a sombra, clique direito = comando da gema. Também guarda o instante da
 * última troca de gema, lido pela propriedade de modelo {@code simpleskills:staff_gem_change} para animar a gema.
 */
public final class ShadowStaffClient {
    /** Duração da animação de troca da gema, em ms. */
    private static final long GEM_CHANGE_MS = 420L;
    private static long gemChangeStartMs = -GEM_CHANGE_MS, lastUseMs, lastSummonMs;

    private ShadowStaffClient() {}

    public static void register() {
        RangeSelectItemModelPropertiesAccessor.simpleskills$idMapper().put(
                Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "staff_gem_change"), GemChange.MAP_CODEC);
    }

    public static boolean isActive() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        return player != null && mc.gui.screen() == null && !player.isSpectator()
                && ShadowStaffItem.isStaff(player.getMainHandItem());
    }

    /** Rodinha: gira a gema (para baixo avança, como a hotbar). */
    public static void onScroll(int wheel) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || wheel == 0) return;
        ItemStack staff = player.getMainHandItem();
        int gem = Math.floorMod(ShadowStaffItem.gem(staff) + (wheel > 0 ? -1 : 1), ShadowStaffItem.GEM_IDS.length);
        // a cópia local muda na hora (o servidor confirma em seguida), para a animação já mostrar a cor nova
        ShadowStaffItem.setGem(staff, gem);
        send(SummoningActionPayload.STAFF_GEM, -1, gem);
        gemChangeStartMs = System.currentTimeMillis();
        player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9F, 0.75F + gem * 0.25F);
        gemBurst(player, gem);
    }

    /** Clique direito: comando da gema; a vermelha leva o mob sob a mira (até 48 blocos). */
    public static void onUse() {
        long now = System.currentTimeMillis();
        if (now - lastUseMs < 250L) return;
        lastUseMs = now;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        int gem = ShadowStaffItem.gem(player.getMainHandItem());
        int target = -1;
        if (gem == ShadowStaffItem.RED) {
            LivingEntity aimed = aimedMob(player);
            if (aimed != null) target = aimed.getId();
        }
        send(SummoningActionPayload.STAFF_USE, target, gem);
        player.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
    }

    /** Clique esquerdo: invoca a sombra equipada, ou dispensa a que está fora. */
    public static void onAttack() {
        long now = System.currentTimeMillis();
        if (now - lastSummonMs < 300L) return;
        lastSummonMs = now;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        send(SummoningActionPayload.STAFF_SUMMON, -1, 0);
        player.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
    }

    private static void send(int action, int entityId, int value) {
        if (ClientPlayNetworking.canSend(SummoningActionPayload.TYPE)) {
            ClientPlayNetworking.send(new SummoningActionPayload(action, entityId, "", value));
        }
    }

    /** Mob mais próximo sob a mira, sem atravessar blocos. A caixa é um pouco folgada para mirar de longe. */
    private static LivingEntity aimedMob(LocalPlayer player) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return null;
        Vec3 eye = player.getEyePosition(1.0F);
        Vec3 look = player.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(ShadowCommands.MARK_RANGE));
        HitResult block = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double maxSq = block.getType() == HitResult.Type.MISS ? ShadowCommands.MARK_RANGE * ShadowCommands.MARK_RANGE
                : block.getLocation().distanceToSqr(eye);
        AABB search = player.getBoundingBox().expandTowards(look.scale(ShadowCommands.MARK_RANGE)).inflate(1.5);
        LivingEntity best = null;
        double bestSq = maxSq;
        for (Entity entity : level.getEntities(player, search, e -> e instanceof LivingEntity living
                && living.isAlive() && !e.isSpectator() && e != player)) {
            AABB box = entity.getBoundingBox().inflate(0.35 + Math.min(0.6, entity.distanceTo(player) * 0.012));
            var hit = box.clip(eye, end);
            double distSq = box.contains(eye) ? 0.0 : hit.map(p -> p.distanceToSqr(eye)).orElse(Double.MAX_VALUE);
            if (distSq < bestSq) {
                bestSq = distSq;
                best = (LivingEntity) entity;
            }
        }
        return best;
    }

    /** Faíscas da cor nova na ponta do cajado. */
    private static void gemBurst(LocalPlayer player, int gem) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Vec3 look = player.getViewVector(1.0F);
        Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 tip = player.getEyePosition(1.0F).add(look.scale(0.9)).add(right.scale(0.45)).add(0, 0.12, 0);
        DustParticleOptions dust = new DustParticleOptions(ShadowStaffItem.GEM_COLORS[gem], 0.7F);
        for (int i = 0; i < 12; i++) {
            double angle = Math.PI * 2 * i / 12;
            double vx = Math.cos(angle) * 0.04, vz = Math.sin(angle) * 0.04;
            level.addParticle(dust, tip.x, tip.y, tip.z, vx, 0.02, vz);
        }
    }

    /** 0 = a gema acabou de trocar, 1 = animação terminada. */
    static float gemChangeProgress() {
        return Math.min(1.0F, (System.currentTimeMillis() - gemChangeStartMs) / (float) GEM_CHANGE_MS);
    }

    /**
     * Propriedade de modelo: progresso da troca de gema do cajado na mão do próprio jogador. O modelo do item usa
     * {@code range_dispatch} nela para mostrar o clarão, a gema nova pequena e o "pulso" antes da gema normal.
     */
    public record GemChange() implements RangeSelectItemModelProperty {
        public static final MapCodec<GemChange> MAP_CODEC = MapCodec.unit(new GemChange());

        @Override
        public float get(ItemStack stack, ClientLevel level, ItemOwner owner, int seed) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null || owner != player || !ShadowStaffItem.isStaff(stack)) return 1.0F;
            return gemChangeProgress();
        }

        @Override
        public MapCodec<GemChange> type() {
            return MAP_CODEC;
        }
    }
}
