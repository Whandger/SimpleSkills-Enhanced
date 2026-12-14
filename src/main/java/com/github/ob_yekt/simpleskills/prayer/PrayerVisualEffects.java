package com.github.ob_yekt.simpleskills.prayer;

import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Creates server-tracked carriers for client-side procedural Prayer spell renderers. */
public final class PrayerVisualEffects {
    private static final Set<PrayerAbility> HAND_CASTS = Set.of(
            PrayerAbility.HOLY_BOLT,
            PrayerAbility.SHADOW_BOLT,
            PrayerAbility.LIFE_DRAIN,
            PrayerAbility.CURSE_OF_WEAKNESS,
            PrayerAbility.CORRUPTION,
            PrayerAbility.SPARK,
            PrayerAbility.CHAIN_LIGHTNING,
            PrayerAbility.FIREBALL,
            PrayerAbility.ICE_SHARD,
            PrayerAbility.ICE_PRISON,
            PrayerAbility.LIGHTNING_BOLT,
            PrayerAbility.HOLY_CONVERGENCE,
            PrayerAbility.SHADOW_MEND
    );

    private PrayerVisualEffects() {}

    /** Magias que nascem na mão do conjurador e viajam até a mira. */
    public static boolean travelsFromHand(PrayerAbility ability) {
        return HAND_CASTS.contains(ability);
    }

    /** Kept as an initialization hook; VFX now advance locally on tracked render entities. */
    public static void register() {}

    public static PrayerVfxEntity play(ServerLevel level, Vec3 hand, Vec3 impact, PrayerAbility ability,
                                       int prayerLevel, LivingEntity caster) {
        return play(level, hand, impact, ability, prayerLevel, caster, visual -> { });
    }

    /**
     * beforeSpawn configura o efeito (payload: dono, alvo) ANTES de ele entrar no mundo. O pacote de
     * spawn sai na hora do addFreshEntity; dados definidos depois só chegam ao cliente no tick
     * seguinte. Sem dono nesse intervalo, a "mão" do efeito caía na própria posição dele (o alvo, nas
     * magias de área), e o cliente desenhava a conjuração na mira antes de a magia sair da mão.
     */
    public static PrayerVfxEntity play(ServerLevel level, Vec3 hand, Vec3 impact, PrayerAbility ability,
                                       int prayerLevel, LivingEntity caster, Consumer<PrayerVfxEntity> beforeSpawn) {
        int style = styleFor(ability);
        int duration = durationFor(ability);
        Vec3 start = switch (ability) {
            case METEOR, DIVINE_HEALING -> impact;
            case SHADOWSTEP, SPEARS_OF_LIGHT -> hand;
            case LIGHT_ORB, SHADOW_LEGION -> caster.position();
            default -> HAND_CASTS.contains(ability) ? hand : impact;
        };
        Vec3 end = impact;
        // Dono = o efeito sabe onde está o conjurador (mão). Soul Harvest precisa dele porque a área
        // fica na mira e as almas voltam para quem lançou.
        int owner = ability == PrayerAbility.DIVINE_HEALING || ability == PrayerAbility.LIGHTNING_BOLT
                || ability == PrayerAbility.SOUL_HARVEST || ability == PrayerAbility.HOLY_CONVERGENCE
                || ability == PrayerAbility.SPEARS_OF_LIGHT ? caster.getId() : -1;
        PrayerVfxEntity visual = new PrayerVfxEntity(level, style, start, end, owner, duration);
        beforeSpawn.accept(visual);
        level.addFreshEntity(visual);

        // Impacto imediato (tick 0): partículas agora; caso contrário, partículas de conjuração na mão.
        if (impactTickFor(ability) <= 0) {
            spawnImpactParticles(level, impact, ability);
        } else {
            level.sendParticles(particleFor(ability), hand.x, hand.y, hand.z, 4, 0.15, 0.15, 0.15, 0.02);
        }

        // Sem som aqui: o PrayerSoundtrack (cliente) toca cada som no tick da animação em que ele
        // acontece. Antes o cast tocava no servidor e chegava antes do visual e do dano.
        return visual;
    }

    public static void spawnImpactParticles(ServerLevel level, Vec3 pos, PrayerAbility ability) {
        int count = 6 + ability.requiredLevel() / 4;
        level.sendParticles(particleFor(ability), pos.x, pos.y + 0.3, pos.z, count, 0.6, 0.4, 0.6, 0.03);
    }

    private static ParticleOptions particleFor(PrayerAbility ability) {
        return switch (ability.specialization()) {
            case DIVINE -> ParticleTypes.END_ROD;
            case UNHOLY -> ParticleTypes.SOUL_FIRE_FLAME;
            case SUMMONER -> ParticleTypes.REVERSE_PORTAL;
            case ELEMENTALIST -> switch (ability.element()) {
                case FIRE -> ParticleTypes.FLAME;
                case ICE -> ParticleTypes.SNOWFLAKE;
                case ELECTRICITY -> ParticleTypes.ELECTRIC_SPARK;
            };
        };
    }

    public static void playConnection(ServerLevel level, Vec3 start, Vec3 end, PrayerAbility ability) {
        PrayerVfxEntity connection = new PrayerVfxEntity(level, styleFor(ability), start, end, -1, 18).lightless();
        level.addFreshEntity(connection);
    }

    /**
     * Estilo reservado (fora da faixa de abilityForStyle) para o Spark recolorido de carmesim,
     * usado pela barreira de cristais do Colosso Carmesim. Puramente cosmético: sem dano e sem luz.
     */
    public static final int STYLE_CRIMSON_SPARK = 2000;

    /** Mesmo arco do Spark, em vermelho, entre dois pontos. */
    public static void playCrimsonConnection(ServerLevel level, Vec3 start, Vec3 end, int durationTicks) {
        PrayerVfxEntity connection = new PrayerVfxEntity(
                level, STYLE_CRIMSON_SPARK, start, end, -1, Math.max(4, durationTicks)).lightless();
        level.addFreshEntity(connection);
    }

    public static int styleFor(PrayerAbility ability) {
        return switch (ability) {
            case LIGHTNING_BOLT -> 0;
            case DIVINE_HEALING -> 1;
            case METEOR -> 2;
            default -> 3 + ability.ordinal();
        };
    }

    public static PrayerAbility abilityForStyle(int style) {
        if (style < 3) return null;
        int ordinal = style - 3;
        PrayerAbility[] abilities = PrayerAbility.values();
        return ordinal >= 0 && ordinal < abilities.length ? abilities[ordinal] : null;
    }

    /** Tick exato em que o golpe encosta no alvo. Delegado para PrayerAbility (fonte única). */
    public static int impactTickFor(PrayerAbility ability) {
        return ability.impactTick();
    }

    /** Duração da animação. Delegado para PrayerAbility (fonte única). */
    public static int durationFor(PrayerAbility ability) {
        return ability.durationTicks();
    }
}
