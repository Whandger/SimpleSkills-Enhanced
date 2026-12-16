package com.github.ob_yekt.simpleskills.summoning;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Comandos do Cajado das Sombras para a sombra principal do jogador:
 * <ul>
 *   <li>gema vermelha: marca um alvo (até {@link #MARK_RANGE} blocos) que a sombra persegue até morrer;</li>
 *   <li>gema azul: a sombra fica parada guardando o lugar (só luta com o que chegar perto); de novo, volta a seguir;</li>
 *   <li>gema branca: liga / desliga o limite de distância (sem ele, a sombra nunca é teleportada para perto).</li>
 * </ul>
 * Alvo e posição valem só para a sombra em que foram dados; o "sem limite" é uma preferência do dono enquanto ele
 * estiver online.
 */
public final class ShadowCommands {
    /** Alcance do clique de marcar alvo (o cliente procura o mob até aqui; o servidor confere). */
    public static final double MARK_RANGE = 48.0;
    /** Parada, a sombra só sai para lutar com o que estiver até esta distância do ponto de guarda. */
    private static final double GUARD_RADIUS = 6.0;

    private static final class State {
        UUID shadow;
        UUID focus;
        Vec3 stayPos;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();
    private static final Set<UUID> UNLEASHED = new HashSet<>();

    private ShadowCommands() {}

    // =====================================================================================
    // Comandos vindos do cajado
    // =====================================================================================

    /** Clique direito com o cajado: usa o comando da gema que está na ponta. */
    public static void use(ServerPlayer player, int entityId) {
        ItemStack staff = player.getMainHandItem();
        if (!ShadowStaffItem.isStaff(staff)) return;
        switch (ShadowStaffItem.gem(staff)) {
            case ShadowStaffItem.RED -> mark(player, entityId);
            case ShadowStaffItem.BLUE -> toggleStay(player);
            case ShadowStaffItem.WHITE -> toggleUnleash(player);
            default -> { }
        }
    }

    private static void mark(ServerPlayer player, int entityId) {
        Optional<Mob> active = ShadowSummonManager.active(player);
        if (active.isEmpty()) {
            player.sendSystemMessage(Component.translatable("summoning.simpleskills.staff.no_shadow"), true);
            return;
        }
        Mob shadow = active.get();
        State state = state(player, shadow);
        Entity entity = entityId < 0 ? null : player.level().getEntity(entityId);
        if (!(entity instanceof LivingEntity target) || !canMark(player, target)) {
            boolean hadFocus = state.focus != null;
            state.focus = null;
            if (hadFocus) {
                shadow.setTarget(null);
                player.sendSystemMessage(Component.translatable("summoning.simpleskills.staff.mark_cleared"), true);
            } else {
                player.sendSystemMessage(Component.translatable("summoning.simpleskills.staff.mark_none"), true);
            }
            return;
        }
        state.focus = target.getUUID();
        shadow.setTarget(target);
        ServerLevel level = (ServerLevel) player.level();
        markParticles(level, target, 14);
        level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.WITHER_SHOOT,
                SoundSource.PLAYERS, 0.35F, 1.7F);
        player.sendSystemMessage(Component.translatable("summoning.simpleskills.staff.marked",
                target.getDisplayName()), true);
    }

    private static boolean canMark(ServerPlayer player, LivingEntity target) {
        if (!target.isAlive() || target == player || target instanceof Player) return false;
        if (target.level() != player.level() || target.distanceToSqr(player) > (MARK_RANGE + 4) * (MARK_RANGE + 4)) return false;
        return !(target instanceof ShadowSummonAccess access && access.simpleskills$isShadowSummon()
                && player.getUUID().equals(access.simpleskills$ownerUuid()));
    }

    private static void toggleStay(ServerPlayer player) {
        Optional<Mob> active = ShadowSummonManager.active(player);
        if (active.isEmpty()) {
            player.sendSystemMessage(Component.translatable("summoning.simpleskills.staff.no_shadow"), true);
            return;
        }
        Mob shadow = active.get();
        State state = state(player, shadow);
        ServerLevel level = (ServerLevel) shadow.level();
        if (state.stayPos == null) {
            state.stayPos = shadow.position();
            shadow.getNavigation().stop();
            ring(level, shadow.position(), ShadowStaffItem.GEM_COLORS[ShadowStaffItem.BLUE], 18);
            level.playSound(null, shadow.getX(), shadow.getY(), shadow.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                    SoundSource.PLAYERS, 0.8F, 0.7F);
            player.sendSystemMessage(Component.translatable("summoning.simpleskills.staff.stay"), true);
        } else {
            state.stayPos = null;
            level.playSound(null, shadow.getX(), shadow.getY(), shadow.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.PLAYERS, 0.8F, 1.2F);
            player.sendSystemMessage(Component.translatable("summoning.simpleskills.staff.follow"), true);
        }
    }

    private static void toggleUnleash(ServerPlayer player) {
        boolean unleashed = UNLEASHED.add(player.getUUID());
        if (!unleashed) UNLEASHED.remove(player.getUUID());
        ServerLevel level = (ServerLevel) player.level();
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                unleashed ? SoundEvents.BEACON_POWER_SELECT : SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.6F, 1.4F);
        ShadowSummonManager.active(player).ifPresent(shadow ->
                ring(level, shadow.position(), ShadowStaffItem.GEM_COLORS[ShadowStaffItem.WHITE], 14));
        player.sendSystemMessage(Component.translatable(unleashed
                ? "summoning.simpleskills.staff.unleashed" : "summoning.simpleskills.staff.leashed"), true);
    }

    // =====================================================================================
    // Tick da sombra
    // =====================================================================================

    /** Dono com o "sem limite de distância" ligado. */
    public static boolean isUnleashed(ServerPlayer owner) {
        return owner != null && UNLEASHED.contains(owner.getUUID());
    }

    /** Alvo marcado pela gema vermelha: a sombra pode atacá-lo mesmo que seja passivo (galinha, vaca...). */
    public static boolean isMarkedTarget(Mob shadow, LivingEntity target) {
        State state = commandsFor(shadow);
        return state != null && state.focus != null && target != null && state.focus.equals(target.getUUID());
    }

    /** Sombra parada pelo cajado: o "seguir o dono" fica desligado. */
    public static boolean isHolding(Mob shadow) {
        State state = commandsFor(shadow);
        return state != null && (state.stayPos != null || state.focus != null);
    }

    /**
     * Aplica os comandos a cada tick da sombra principal. Devolve true quando o teleporte automático para perto do
     * dono deve ser pulado (sombra parada, perseguindo um alvo marcado ou sem limite de distância).
     */
    public static boolean tick(Mob shadow, ServerPlayer owner) {
        boolean skipTeleport = isUnleashed(owner);
        State state = commandsFor(shadow);
        if (state == null) return skipTeleport;
        ServerLevel level = (ServerLevel) shadow.level();

        if (state.focus != null) {
            Entity entity = level.getEntity(state.focus);
            if (!(entity instanceof LivingEntity target) || !target.isAlive() || target.level() != shadow.level()) {
                state.focus = null;
                owner.sendSystemMessage(Component.translatable("summoning.simpleskills.staff.mark_done"), true);
            } else {
                if (shadow.getTarget() != target) shadow.setTarget(target);
                if (shadow.tickCount % 8 == 0) markParticles(level, target, 3);
                return true;
            }
        }

        if (state.stayPos != null) {
            Vec3 post = state.stayPos;
            LivingEntity target = shadow.getTarget();
            if (target != null && target.distanceToSqr(post) > GUARD_RADIUS * GUARD_RADIUS) shadow.setTarget(null);
            if (shadow.getTarget() == null) {
                if (shadow.position().distanceToSqr(post) > 2.25) {
                    if (shadow.tickCount % 10 == 0) shadow.getNavigation().moveTo(post.x, post.y, post.z, 1.1);
                } else {
                    shadow.getNavigation().stop();
                }
            }
            if (shadow.tickCount % 30 == 0) ring(level, post, ShadowStaffItem.GEM_COLORS[ShadowStaffItem.BLUE], 10);
            return true;
        }
        return skipTeleport;
    }

    /** Estado de comandos desta sombra (só a sombra principal recebe comandos; a legião não). */
    private static State commandsFor(Mob shadow) {
        if (!(shadow instanceof ShadowSummonAccess access)) return null;
        UUID owner = access.simpleskills$ownerUuid();
        State state = owner == null ? null : STATES.get(owner);
        return state != null && shadow.getUUID().equals(state.shadow) ? state : null;
    }

    /** Estado do dono, recomeçado quando a sombra principal muda (dispensada, destruída, outra invocada). */
    private static State state(ServerPlayer player, Mob shadow) {
        State state = STATES.computeIfAbsent(player.getUUID(), id -> new State());
        if (!shadow.getUUID().equals(state.shadow)) {
            state.shadow = shadow.getUUID();
            state.focus = null;
            state.stayPos = null;
        }
        return state;
    }

    public static void onDisconnect(ServerPlayer player) {
        STATES.remove(player.getUUID());
        UNLEASHED.remove(player.getUUID());
    }

    public static void clearAll() {
        STATES.clear();
        UNLEASHED.clear();
    }

    // =====================================================================================
    // Efeitos
    // =====================================================================================

    private static void markParticles(ServerLevel level, LivingEntity target, int count) {
        DustParticleOptions dust = new DustParticleOptions(ShadowStaffItem.GEM_COLORS[ShadowStaffItem.RED], 1.3F);
        double top = target.getY() + target.getBbHeight() + 0.45;
        level.sendParticles(dust, target.getX(), top, target.getZ(), count, 0.18, 0.12, 0.18, 0.0);
        if (count > 6) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME, target.getX(),
                    target.getY() + target.getBbHeight() * 0.5, target.getZ(), 10, 0.3, 0.4, 0.3, 0.02);
        }
    }

    private static void ring(ServerLevel level, Vec3 center, int color, int points) {
        DustParticleOptions dust = new DustParticleOptions(color, 1.0F);
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2 * i / points;
            level.sendParticles(dust, center.x + Math.cos(angle) * 0.9, center.y + 0.1, center.z + Math.sin(angle) * 0.9,
                    1, 0.0, 0.0, 0.0, 0.0);
        }
    }

}
