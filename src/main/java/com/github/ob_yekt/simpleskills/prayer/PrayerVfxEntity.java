package com.github.ob_yekt.simpleskills.prayer;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.abyss.AbyssalFallenKingEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialHarpyEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialWispEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.LightSpearEntity;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** Server-tracked visual carrier that triggers spell impact effects upon reaching its target. */
public final class PrayerVfxEntity extends Entity {
    public static void register() { /* Trigger class initialization before entity registries freeze. */ }
    public static final EntityType<PrayerVfxEntity> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "prayer_vfx"),
            EntityType.Builder.<PrayerVfxEntity>of(PrayerVfxEntity::new, MobCategory.MISC).sized(0.05f, 0.05f)
                    .clientTrackingRange(96).updateInterval(1)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE,
                            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "prayer_vfx"))));
    private static final EntityDataAccessor<Integer> STYLE = SynchedEntityData.defineId(PrayerVfxEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3fc> END = SynchedEntityData.defineId(PrayerVfxEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(PrayerVfxEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TARGET = SynchedEntityData.defineId(PrayerVfxEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DURATION = SynchedEntityData.defineId(PrayerVfxEntity.class, EntityDataSerializers.INT);
    /** Tempo de vida autoritativo do servidor; o cliente usa para não atrasar pelo ping. */
    private static final EntityDataAccessor<Integer> LIFE = SynchedEntityData.defineId(PrayerVfxEntity.class, EntityDataSerializers.INT);
    /**
     * Relógio de animação dos projéteis reais. A animação de cada magia foi desenhada para chegar ao
     * destino em FLIGHT_NOMINAL ticks; o voo real leva FLIGHT_REAL ticks (distância / velocidade).
     * Durante o voo o relógio corre na proporção NOMINAL/REAL; depois volta a correr 1:1. FLIGHT_REAL
     * <= 0 desliga a conversão (todas as outras magias).
     */
    private static final EntityDataAccessor<Float> FLIGHT_REAL = SynchedEntityData.defineId(PrayerVfxEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> FLIGHT_NOMINAL = SynchedEntityData.defineId(PrayerVfxEntity.class, EntityDataSerializers.FLOAT);
    /** Alcance de um projétil lançado com mira livre: segue reto até bater em algo ou chegar aqui. */
    private static final double PROJECTILE_RANGE = 64.0;
    /** Current player barrage schedule spawns and launches 46 Spears of Light per cast. */
    private static final int PLAYER_SPEARS_OF_LIGHT_COUNT = 46;

    private int life;
    private int maxLife = 24;

    // Server-side delayed impact payload
    private UUID casterUuid;
    private UUID targetUuid;
    private Vec3 impactPos;
    private PrayerAbility payloadAbility;
    private int prayerLevel;
    /** Effective cooldown captured when the player cast the spell; used for hit-based Prayer XP. */
    private int prayerXpCooldownTicks = -1;
    private int impactTick = -1;
    private boolean impactFired = false;
    /** True when this carrier is resolving a Prayer spell cast by the Abyssal Fallen King. */
    private boolean kingSpellPayload = false;
    /** True when this carrier is resolving a Prayer spell cast by a hostile mob (Harpy / Wisp). */
    private boolean mobSpellPayload = false;
    private float mobTotalDamage = 0.0F;
    private Vec3 playerLaserDir = null;
    private final Deque<LightSpearEntity> hoveringSpears = new ArrayDeque<>();
    private int spearSpawnCounter = 0;
    private int[] impactTicks = new int[0];
    private int nextImpact = 0;
    /** Magia sem alvo travado (aimbot desligado): o golpe acerta quem estiver no ponto de impacto. */
    private boolean freeAim = false;
    private boolean friendlyFire = false;
    private boolean lightEnabled = true;
    /** Projéteis reais: onde o projétil estava no tick anterior (varredura de colisão) e se já bateu/chegou. */
    private Vec3 flightPrev = null;
    /** Olho do Serafim mirado no lançamento: a magia persegue esse olho, não o núcleo. */
    private UUID trackedPartUuid = null;
    private boolean trackedPartChosen = false;
    private boolean flightResolved = false;

    /**
     * Gancho só do cliente para efeitos puramente visuais (partículas do estilo visual ativo).
     * O lado cliente do mod define; no servidor fica nulo e nunca é chamado.
     */
    public interface ClientTicker { void tick(PrayerVfxEntity entity); }
    public static volatile ClientTicker clientTicker;

    /** Cliente: estilo visual travado no primeiro frame do efeito (trocar a config não mistura estilos). */
    public Object clientVisualStyle;
    /** Cliente: último tick de vida já processado pelo emissor de partículas. */
    public int clientFxCursor = -1;

    // Client-side cache para manter a última posição caso o alvo morra no meio da animação
    private Vec3 lastKnownHandOffset = null;
    private Vec3 lastKnownEndOffset = null;
    private Vec3 prevClientEnd = null;
    private Vec3 currClientEnd = null;

    public PrayerVfxEntity(EntityType<?> type, Level level) { super(type, level); }

    public PrayerVfxEntity(Level level, int style, Vec3 start, Vec3 end, int owner, int duration) {
        this(TYPE, level);
        setPos(start);
        entityData.set(STYLE, style);
        entityData.set(END, new Vector3f((float) (end.x - start.x), (float) (end.y - start.y), (float) (end.z - start.z)));
        entityData.set(OWNER, owner);
        entityData.set(TARGET, -1);
        entityData.set(DURATION, duration);
        maxLife = duration;
    }

    /** Visual puramente cosmético (conexões): não ocupa uma luz de magia. */
    public PrayerVfxEntity lightless() {
        this.lightEnabled = false;
        return this;
    }

    public void setSpellPayload(UUID casterUuid, UUID targetUuid, Vec3 impactPos,
                                PrayerAbility ability, int prayerLevel, int impactTick) {
        this.casterUuid = casterUuid;
        this.targetUuid = targetUuid;
        this.impactPos = impactPos;
        this.payloadAbility = ability;
        this.prayerLevel = prayerLevel;
        this.impactTick = impactTick;
        this.impactTicks = ability != null ? ability.impactTicks() : new int[0];
        this.nextImpact = 0;
        this.impactFired = false;

        if (level() instanceof ServerLevel server) {
            if (targetUuid != null) {
                Entity target = server.getEntity(targetUuid);
                if (target != null) entityData.set(TARGET, target.getId());
            }
            if (casterUuid != null && ownerId() < 0) {
                Entity caster = server.getEntity(casterUuid);
                if (caster != null) entityData.set(OWNER, caster.getId());
            }
        }
    }

    /** Configures the existing Prayer VFX carrier to apply the same spell against player targets for the boss. */
    public void setKingSpellPayload(UUID casterUuid, UUID targetUuid, Vec3 impactPos,
                                    PrayerAbility ability, int prayerLevel) {
        setSpellPayload(casterUuid, targetUuid, impactPos, ability, prayerLevel,
                ability != null ? ability.impactTick() : -1);
        this.kingSpellPayload = true;
    }

    /** Configures the Prayer VFX carrier for a hostile sky mob (Harpy / Elemental Wisp). */
    public void setMobSpellPayload(UUID casterUuid, UUID targetUuid, Vec3 impactPos,
                                   PrayerAbility ability, float totalDamage) {
        int[] baseTicks = ability != null ? ability.impactTicks() : new int[] { 18 };
        int minFirstTick = 18; // Minimum 0.9s travel/telegraph delay so mob spells are never instant aimbot
        int shift = (baseTicks.length > 0 && baseTicks[0] < minFirstTick) ? (minFirstTick - baseTicks[0]) : 0;
        setSpellPayload(casterUuid, targetUuid, impactPos, ability, 40,
                baseTicks.length > 0 ? baseTicks[0] + shift : minFirstTick);
        if (shift > 0) {
            int[] shifted = new int[baseTicks.length];
            for (int i = 0; i < baseTicks.length; i++) {
                shifted[i] = baseTicks[i] + shift;
            }
            this.impactTicks = shifted;
            int neededLife = shifted[shifted.length - 1] + 10;
            if (neededLife > this.maxLife) {
                this.maxLife = neededLife;
                entityData.set(DURATION, neededLife);
            }
        }
        this.mobSpellPayload = true;
        this.mobTotalDamage = totalDamage;
        // Do not hard-bind TARGET entity on client for mob spells so client renders the true dodged END point
        entityData.set(TARGET, -1);
    }

    public void setFreeAim(boolean freeAim) {
        this.freeAim = freeAim;
    }

    public void setFriendlyFire(boolean friendlyFire) {
        this.friendlyFire = friendlyFire;
    }

    public void setPrayerXpCooldownTicks(int cooldownTicks) {
        this.prayerXpCooldownTicks = Math.max(20, cooldownTicks);
    }

    public void setTargetId(int targetId) {
        entityData.set(TARGET, targetId);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STYLE, 0)
                .define(END, new Vector3f())
                .define(OWNER, -1)
                .define(TARGET, -1)
                .define(DURATION, 24)
                .define(LIFE, 0)
                .define(FLIGHT_REAL, -1.0F)
                .define(FLIGHT_NOMINAL, 0.0F);
    }

    @Override protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {}
    @Override protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {}

    @Override public void remove(Entity.RemovalReason reason) {
        if (level() instanceof ServerLevel) PrayerLighting.release(getUUID());
        super.remove(reason);
    }

    /** Luz real do efeito: acompanha o voo nos projéteis e depois fica no ponto de impacto. */
    private void updateLighting(ServerLevel server) {
        if (!lightEnabled) return;
        PrayerAbility ability = payloadAbility != null ? payloadAbility : PrayerLighting.abilityOf(style());
        if (ability == null) return;
        int peak = impactTicks.length > 0 ? impactTicks[impactTicks.length / 2] : Math.max(1, maxLife / 3);

        Vec3 center;
        if (payloadAbility != null && impactPos != null) {
            // Magias que saem da mão (ou caem do céu) levam a luz junto até o primeiro contato:
            // nada acende no ponto da mira antes de o feitiço chegar lá.
            boolean travels = PrayerLighting.isProjectile(ability) || PrayerVisualEffects.travelsFromHand(ability);
            int arrival = impactTicks.length > 0 ? impactTicks[0] : peak;
            if (travels && anim() < arrival) {
                Entity caster = casterUuid != null ? server.getEntity(casterUuid) : null;
                Vec3 from = ability == PrayerAbility.METEOR ? impactPos.add(0, 12, 0)
                        : (caster != null ? caster.getEyePosition() : impactPos);
                double p = Math.min(1.0, anim() / Math.max(1, arrival));
                center = from.add(impactPos.subtract(from).scale(p));
            } else {
                center = impactPos.add(0, 0.5, 0);
            }
        } else {
            // Sem payload (ex.: Spark): a luz percorre o trajeto até o alvo, guardado em END.
            Vector3fc offset = entityData.get(END);
            boolean fastBolt = ability == PrayerAbility.SPARK || ability == PrayerAbility.CHAIN_LIGHTNING;
            int flight = fastBolt ? maxLife / 4 : maxLife / 2;
            double p = Math.min(1.0, life / (double) Math.max(1, flight));
            double lift = offset.lengthSquared() > 1.0E-4 ? 0.0 : 1.0;
            center = position().add(offset.x() * p, offset.y() * p + lift, offset.z() * p);
        }
        PrayerLighting.update(getUUID(), server, ability, (int) anim(), maxLife, peak, center);
    }

    @Override public void tick() {
        super.tick();
        maxLife = entityData.get(DURATION);

        if (level().isClientSide()) {
            // Usa o life do servidor quando ele estiver na frente, para a animação não atrasar pelo ping.
            life = Math.max(life + 1, entityData.get(LIFE));
            prevClientEnd = currClientEnd != null ? currClientEnd : endOffset();
            currClientEnd = endOffset();
            ClientTicker ticker = clientTicker;
            if (ticker != null) ticker.tick(this);
        } else {
            life++;
            entityData.set(LIFE, life);
        }

        if (!level().isClientSide() && level() instanceof ServerLevel server) {
            if ((style() == 1 || payloadAbility == PrayerAbility.SPEARS_OF_LIGHT
                    || payloadAbility == PrayerAbility.HOLY_CONVERGENCE) && ownerId() >= 0) {
                var owner = server.getEntity(ownerId());
                if (owner instanceof LivingEntity living && living.isAlive()) {
                    if (payloadAbility == PrayerAbility.HOLY_CONVERGENCE) {
                        Vec3 look = living.getLookAngle().normalize();
                        if (playerLaserDir == null) {
                            playerLaserDir = look;
                        } else {
                            // Responsive smooth steering so the player can aim the 80-block laser sideways while channeling!
                            Vec3 steered = playerLaserDir.lerp(look, 0.38);
                            playerLaserDir = steered.lengthSqr() > 1.0E-5 ? steered.normalize() : look;
                        }
                        Vec3 hand = living.getEyePosition().add(playerLaserDir.scale(0.65));
                        setPos(hand.x, hand.y, hand.z);
                        impactPos = hand.add(playerLaserDir.scale(80.0));
                        entityData.set(END, new Vector3f(
                                (float) (impactPos.x - getX()),
                                (float) (impactPos.y - getY()),
                                (float) (impactPos.z - getZ())
                        ));
                    } else {
                        setPos(owner.getX(), owner.getY(), owner.getZ());
                    }
                }
            }

            // Mantém o alvo sincronizado e atualiza o ponto de impacto enquanto o projétil/raio voa
            if (targetUuid != null && payloadAbility != PrayerAbility.HOLY_CONVERGENCE
                    && !(flightResolved && isTrueProjectile())) {
                Entity target = server.getEntity(targetUuid);
                if (!mobSpellPayload && target != null && entityData.get(TARGET) != target.getId()) {
                    entityData.set(TARGET, target.getId());
                }
                if (!impactFired && target instanceof LivingEntity living && living.isAlive()) {
                    Vec3 liveCenter = homingPoint(server, living);
                    if (mobSpellPayload) {
                        // Gentle early-flight tracking (ticks 1..6 only), then completely locked for 0.6-0.8s so players can dodge!
                        if (life <= 6 && impactPos != null) {
                            impactPos = impactPos.lerp(liveCenter, 0.10);
                        }
                    } else {
                        impactPos = liveCenter;
                    }
                    if (impactPos != null) {
                        entityData.set(END, new Vector3f(
                                (float) (impactPos.x - getX()),
                                (float) (impactPos.y - getY()),
                                (float) (impactPos.z - getZ())
                        ));
                    }
                }
            }

            // Clear ground/air telegraph particles before a mob spell lands so players can read & dodge it
            if (mobSpellPayload && !impactFired && impactPos != null && impactTicks.length > 0
                    && life < impactTicks[0] && (life % 3) == 0) {
                server.sendParticles(ParticleTypes.END_ROD, impactPos.x, impactPos.y, impactPos.z, 2, 0.25, 0.25, 0.25, 0.02);
            }

            if (!flightResolved && isTrueProjectile()) {
                tickProjectileFlight(server);
            }

            if (payloadAbility == PrayerAbility.SHADOW_BOLT && !impactFired) {
                tickShadowBolt(server);
            } else if (payloadAbility == PrayerAbility.SPEARS_OF_LIGHT && !mobSpellPayload && !kingSpellPayload) {
                tickPlayerSpearsOfLight(server);
            } else if (payloadAbility == PrayerAbility.HOLY_CONVERGENCE && !mobSpellPayload && !kingSpellPayload) {
                tickPlayerHolyConvergence(server);
            }

            if (!impactFired && payloadAbility != null
                    && payloadAbility != PrayerAbility.SPEARS_OF_LIGHT
                    && payloadAbility != PrayerAbility.HOLY_CONVERGENCE) {
                // Cada golpe dispara no seu tick com a sua fração do dano (1 golpe = dano inteiro)
                while (nextImpact < impactTicks.length && anim() >= impactTicks[nextImpact]) {
                    nextImpact++;
                    if (kingSpellPayload) {
                        AbyssalFallenKingEntity.executeBossSpellImpact(server, casterUuid, targetUuid,
                                impactPos, payloadAbility, prayerLevel, 1.0f / impactTicks.length);
                    } else if (mobSpellPayload) {
                        executeMobSpellImpact(server, 1.0f / impactTicks.length);
                    } else {
                        PrayerManager.executeDelayedImpact(server, casterUuid, targetUuid, impactPos,
                                payloadAbility, prayerLevel, 1.0f / impactTicks.length, freeAim, friendlyFire,
                                prayerXpCooldownTicks);
                    }
                }
                if (nextImpact >= impactTicks.length) impactFired = true;
            }

            updateLighting(server);
            if (anim() >= maxLife) discard();
        }
    }

    /**
     * Ponto que a magia persegue. Normalmente o centro do alvo; no Serafim, se o jogador mirou um olho
     * aceso, o próprio olho (que gira no anel), até ele apagar.
     */
    private Vec3 homingPoint(ServerLevel server, LivingEntity living) {
        if (living instanceof com.github.ob_yekt.simpleskills.aetherial.entity.CelestialSeraphimEntity) {
            if (!trackedPartChosen) {
                trackedPartChosen = true;
                if (impactPos != null) {
                    for (var part : server.getEntitiesOfClass(
                            com.github.ob_yekt.simpleskills.aetherial.entity.SeraphimPartEntity.class,
                            AABB.ofSize(impactPos, 4.0, 4.0, 4.0),
                            pt -> pt.partIndex() >= 0 && pt.isSpellSolid(server) && pt.parentBoss(server) == living)) {
                        if (part.getBoundingBox().inflate(0.5).contains(impactPos)) {
                            trackedPartUuid = part.getUUID();
                            break;
                        }
                    }
                }
            }
            if (trackedPartUuid != null) {
                Entity part = server.getEntity(trackedPartUuid);
                if (part instanceof com.github.ob_yekt.simpleskills.aetherial.entity.SeraphimPartEntity eye
                        && eye.isSpellSolid(server)) {
                    return eye.getBoundingBox().getCenter();
                }
                trackedPartUuid = null; // o olho apagou: volta para o núcleo
            }
        }
        return PrayerTargeting.bodyPoint(living, 0.5);
    }

    /**
     * Magias de projétil lançadas por jogador: o projétil voa de verdade e bate no que estiver no caminho.
     * Só essas três têm um projétil que sai da mão e voa até a mira; as outras são feixes instantâneos,
     * golpes do céu ou áreas.
     */
    private boolean isTrueProjectile() {
        return !kingSpellPayload && !mobSpellPayload && impactPos != null
                && (payloadAbility == PrayerAbility.FIREBALL || payloadAbility == PrayerAbility.ICE_SHARD
                || payloadAbility == PrayerAbility.SHADOW_BOLT);
    }

    /**
     * Fração do caminho (0 = mão, 1 = destino) no tick dado. É a mesma curva que o renderer de cada magia
     * usa para desenhar o projétil (PrayerFireballVfx, PrayerIceShardVfx, PrayerShadowBoltVfx), então a
     * colisão do servidor acontece exatamente onde o jogador vê o projétil.
     */
    private static double flightFraction(PrayerAbility ability, double age, int duration) {
        return switch (ability) {
            case FIREBALL -> {
                double lin = Math.min(1.0, Math.max(0.0, age / Math.max(4.0, duration * 0.58)));
                yield lin * lin * (2.2 - 1.2 * lin);
            }
            case ICE_SHARD -> smooth(2.0, duration * 0.58, age);
            case SHADOW_BOLT -> smooth(0.0, 0.26, age / Math.max(1.0, duration));
            default -> 1.0;
        };
    }

    /** Tick em que o projétil desenhado chega ao destino. */
    private static double arrivalTick(PrayerAbility ability, int duration) {
        return switch (ability) {
            case FIREBALL -> Math.max(4.0, duration * 0.58);
            case ICE_SHARD -> duration * 0.58;
            case SHADOW_BOLT -> duration * 0.26;
            default -> 0.0;
        };
    }

    private static double smooth(double start, double end, double value) {
        double t = Math.min(1.0, Math.max(0.0, (value - start) / Math.max(1.0E-5, end - start)));
        return t * t * (3 - 2 * t);
    }

    /**
     * Um tick de voo: varre o trecho percorrido desde o tick anterior procurando bloco ou alvo. Se bater
     * antes do destino, o impacto passa a ser ali: o destino (END) vira o ponto atingido e o tempo de vida
     * pula para o tick de chegada. Como o projétil desenhado já estava naquele ponto, a animação segue
     * direto para o impacto sem salto.
     */
    private void tickProjectileFlight(ServerLevel server) {
        double arrival = arrivalTick(payloadAbility, maxLife);
        Vec3 start = position();
        Vec3 path = impactPos.subtract(start);
        Vec3 current = start.add(path.scale(flightFraction(payloadAbility, anim(), maxLife)));
        Vec3 previous = flightPrev != null ? flightPrev : start;
        flightPrev = current;

        Entity caster = casterUuid != null ? server.getEntity(casterUuid) : null;
        PrayerTargeting.SweepHit hit = PrayerTargeting.sweep(server, caster != null ? caster : this,
                previous, current, friendlyFire);
        if (hit == null) {
            if (anim() >= arrival) flightResolved = true; // chegou ao destino sem bater em nada no caminho
            return;
        }

        flightResolved = true;
        impactPos = hit.point();
        entityData.set(END, new Vector3f(
                (float) (impactPos.x - getX()),
                (float) (impactPos.y - getY()),
                (float) (impactPos.z - getZ())));
        // O cliente passa a desenhar até o ponto atingido (END), não até o centro de um alvo travado.
        entityData.set(TARGET, -1);
        if (hit.entity() != null) {
            targetUuid = hit.entity().getUUID();
            freeAim = false;
        } else {
            // Bateu num bloco: o golpe acerta quem estiver encostado no ponto, se houver alguém.
            targetUuid = null;
            freeAim = true;
        }

        // O voo termina agora: o relógio de animação salta para a chegada (anim() == nominal neste tick).
        if (anim() < arrival) entityData.set(FLIGHT_REAL, (float) life);
    }

    private void executeMobSpellImpact(ServerLevel server, float hitShare) {
        if (impactPos == null || payloadAbility == null) return;
        Entity casterEnt = casterUuid != null ? server.getEntity(casterUuid) : null;
        if (!(casterEnt instanceof LivingEntity caster) || !caster.isAlive()) return;
        float dmg = Math.max(1.5F, mobTotalDamage * hitShare);

        LivingEntity target = (targetUuid != null && server.getEntity(targetUuid) instanceof LivingEntity l && l.isAlive())
                ? l : null;
        if (target != null) {
            AABB body = target.getBoundingBox();
            double dx = Math.max(body.minX - impactPos.x, Math.max(0.0, impactPos.x - body.maxX));
            double dy = Math.max(body.minY - impactPos.y, Math.max(0.0, impactPos.y - body.maxY));
            double dz = Math.max(body.minZ - impactPos.z, Math.max(0.0, impactPos.z - body.maxZ));
            double hitRadius = payloadAbility == PrayerAbility.FIREBALL ? 1.55 : 1.25;
            if (dx * dx + dy * dy + dz * dz <= hitRadius * hitRadius) {
                target.damageCooldownTime = 0;
                if (target.hurtServer(server, caster.damageSources().indirectMagic(caster, caster), dmg)) {
                    if (payloadAbility.element() == PrayerElement.FIRE) {
                        target.igniteForSeconds(4.0F);
                    } else if (payloadAbility.element() == PrayerElement.ICE) {
                        target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.SLOWNESS, 60, 1));
                    }
                }
                PrayerVisualEffects.spawnImpactParticles(server,
                        PrayerTargeting.bodyPoint(target, 0.5), payloadAbility);
                return;
            }
        }
        PrayerVisualEffects.spawnImpactParticles(server, impactPos, payloadAbility);
    }

    /**
     * Player-steered 80-block Holy Convergence:
     * - Ticks 4..23 (every 4 ticks): the 6 smaller spinning cone beams deal partial damage to anything they graze.
     * - Ticks 24..58 (every 5 ticks): the concentrated central 80-block laser deals full piercing damage to everything in its path.
     */
    private void tickPlayerHolyConvergence(ServerLevel server) {
        Entity casterEnt = casterUuid != null ? server.getEntity(casterUuid) : null;
        if (!(casterEnt instanceof ServerPlayer player) || !player.isAlive() || playerLaserDir == null) return;

        Vec3 origin = position();
        Vec3 dir = playerLaserDir;
        double range = 80.0;
        Vec3 beamEnd = origin.add(dir.scale(range));

        float runeBonus = com.github.ob_yekt.simpleskills.prayer.grimoire.GrimoireRunes.damageBonus(player,
                PrayerAbility.HOLY_CONVERGENCE);
        float scaling = PrayerScaling.damageScale(prayerLevel) + runeBonus;
        float fullTickDamage = (3.4F + prayerLevel * 0.085F) * scaling;
        // Five 38%-strength cone pulses and seven full-strength beam pulses make one spell budget.
        float totalDamageWeight = 5.0F * 0.38F + 7.0F;
        float smallPulseXpShare = 0.38F / totalDamageWeight;
        float fullPulseXpShare = 1.0F / totalDamageWeight;

        if (life >= 4 && life < 24 && (life % 4 == 0)) {
            double hitXpThisPulse = 0.0;
            // 6 small spinning cone beams: partial damage (~38% of concentrated beam)
            double converge = Math.min(1.0, life / 24.0);
            double openFactor = Math.pow(1.0 - converge, 1.45);
            double spinAngle = life * (0.16 + 0.22 * converge);
            Vec3 upRef = Math.abs(dir.y) > 0.92 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 right = dir.cross(upRef).normalize();
            Vec3 up = right.cross(dir).normalize();

            double maxConeR = Math.min(11.0, (0.35 + range * 0.14) * openFactor + 0.06);
            AABB coneBox = new AABB(origin, beamEnd).inflate(maxConeR + 1.2);
            float smallDmg = fullTickDamage * 0.38F;

            for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class, coneBox,
                    e -> PrayerManager.canPrayerDamageEntity(e, player, friendlyFire))) {
                Vec3 vc = PrayerTargeting.bodyPoint(victim, 0.5);
                double proj = vc.subtract(origin).dot(dir);
                if (proj < 0.5 || proj > range) continue;
                double u = proj / range;
                double r0 = 0.32 * openFactor + 0.05;
                double rAt = r0 + (maxConeR - r0) * u;
                Vec3 axisPt = origin.add(dir.scale(proj));
                double hitR = 0.65 + victim.getBbWidth() * 0.42;
                double hitRSq = hitR * hitR;

                for (int i = 0; i < 6; i++) {
                    double a = spinAngle + i * (Math.PI * 2.0 / 6.0);
                    Vec3 rayPt = axisPt.add(right.scale(Math.cos(a) * rAt)).add(up.scale(Math.sin(a) * rAt));
                    if (vc.distanceToSqr(rayPt) <= hitRSq) {
                        if (PrayerManager.hurtPrayerDirect(server, victim,
                                player.damageSources().indirectMagic(player, player), smallDmg, true)) {
                            hitXpThisPulse += PrayerManager.prayerHitXp(player, victim, PrayerAbility.HOLY_CONVERGENCE,
                                    prayerLevel, prayerXpCooldownTicks, smallPulseXpShare);
                        }
                        server.sendParticles(ParticleTypes.END_ROD, vc.x, vc.y, vc.z, 2, 0.2, 0.2, 0.2, 0.04);
                        break;
                    }
                }
            }
            PrayerManager.awardPrayerXp(player, hitXpThisPulse);
        } else if (life >= 24 && life <= 58 && ((life - 24) % 5 == 0)) {
            double hitXpThisPulse = 0.0;
            // Concentrated central 80-block holy laser: full damage to everything along the beam!
            AABB sweep = new AABB(origin, beamEnd).inflate(1.85);
            for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class, sweep,
                    e -> PrayerManager.canPrayerDamageEntity(e, player, friendlyFire))) {
                Vec3 vc = PrayerTargeting.bodyPoint(victim, 0.5);
                double proj = vc.subtract(origin).dot(dir);
                if (proj < 0.0 || proj > range) continue;
                Vec3 closest = origin.add(dir.scale(proj));
                double hitR = 1.25 + victim.getBbWidth() * 0.45;
                if (vc.distanceToSqr(closest) <= hitR * hitR) {
                    if (PrayerManager.hurtPrayerDirect(server, victim,
                            player.damageSources().indirectMagic(player, player), fullTickDamage, true)) {
                        hitXpThisPulse += PrayerManager.prayerHitXp(player, victim, PrayerAbility.HOLY_CONVERGENCE,
                                prayerLevel, prayerXpCooldownTicks, fullPulseXpShare);
                    }
                    server.sendParticles(ParticleTypes.END_ROD, vc.x, vc.y, vc.z, 5, 0.25, 0.25, 0.25, 0.08);
                }
            }
            PrayerManager.awardPrayerXp(player, hitXpThisPulse);
        }
    }

    /**
     * Player-cast Spears of Light: spawns 1 spear every 2 ticks (0.1s) in an angelic arc behind the player
     * and launches 1 spear every 4 ticks (0.2s) toward the player's current aim for up to 120 ticks (6s).
     */
    private void tickPlayerSpearsOfLight(ServerLevel server) {
        Entity casterEnt = casterUuid != null ? server.getEntity(casterUuid) : null;
        if (!(casterEnt instanceof ServerPlayer player) || !player.isAlive()) {
            while (!hoveringSpears.isEmpty()) {
                LightSpearEntity s = hoveringSpears.poll();
                if (s != null && s.isAlive()) s.discard();
            }
            discard();
            return;
        }

        // Clean any dead spears from queue
        while (!hoveringSpears.isEmpty() && (!hoveringSpears.peek().isAlive() || !hoveringSpears.peek().isHovering())) {
            hoveringSpears.poll();
        }

        // Spawn 1 light spear every 2 ticks (0.1s) up to 116 ticks while keeping active hover arc sleek
        if (life <= 116 && life % 2 == 0 && hoveringSpears.size() < 18) {
            int slot = spearSpawnCounter++;
            double arcAngle = ((slot % 10) - 4.5) * 0.30;
            double radius = 1.65 + (slot % 2) * 0.35;
            Vec3 localOffset = new Vec3(
                    Math.sin(arcAngle) * radius,
                    1.55 + Math.cos(arcAngle) * 0.95 + (slot % 3) * 0.16,
                    -0.95 - (slot % 2) * 0.25
            );
            float yawRad = (float) Math.toRadians(player.getYRot());
            double sin = Math.sin(yawRad);
            double cos = Math.cos(yawRad);
            Vec3 spawnPos = new Vec3(
                    player.getX() + localOffset.x * cos - localOffset.z * sin,
                    player.getY() + localOffset.y,
                    player.getZ() + localOffset.x * sin + localOffset.z * cos
            );
            float scaling = PrayerScaling.damageScale(prayerLevel)
                    + com.github.ob_yekt.simpleskills.prayer.grimoire.GrimoireRunes.damageBonus(player,
                            PrayerAbility.SPEARS_OF_LIGHT);
            float spearDamage = (2.6F + prayerLevel * 0.06F) * scaling;
            PrayerTargeting.Aim aim = PrayerTargeting.aim(player, 42.0, friendlyFire);
            LivingEntity aimTarget = freeAim ? null : aim.entity();
            LightSpearEntity spear = new LightSpearEntity(
                    server, player, aimTarget, spawnPos, localOffset, slot, spearDamage, true, friendlyFire,
                    prayerLevel, prayerXpCooldownTicks, 1.0F / PLAYER_SPEARS_OF_LIGHT_COUNT);
            server.addFreshEntity(spear);
            hoveringSpears.add(spear);
        }

        // Launch 1 spear every 4 ticks (0.2s) for up to 6 seconds (120 ticks)
        if (life >= 6 && life <= 120 && (life % 4 == 2)) {
            LightSpearEntity next = hoveringSpears.poll();
            if (next != null && next.isAlive() && next.isHovering()) {
                PrayerTargeting.Aim aim = PrayerTargeting.aim(player, 44.0, friendlyFire);
                Vec3 aimPoint = (!freeAim && aim.entity() != null && aim.entity().isAlive())
                        ? PrayerTargeting.bodyPoint(aim.entity(), 0.55)
                        : aim.point();
                next.launchToward(aimPoint, 1.80);
            }
        }

        // At 120 ticks (6 seconds), release any remaining hovering spears cleanly
        if (life >= 120) {
            PrayerTargeting.Aim aim = PrayerTargeting.aim(player, 44.0, friendlyFire);
            Vec3 aimPoint = (!freeAim && aim.entity() != null && aim.entity().isAlive())
                    ? PrayerTargeting.bodyPoint(aim.entity(), 0.55)
                    : aim.point();
            while (!hoveringSpears.isEmpty()) {
                LightSpearEntity s = hoveringSpears.poll();
                if (s != null && s.isAlive() && s.isHovering()) {
                    s.launchToward(aimPoint, 1.85);
                }
            }
        }
    }

    private void tickShadowBolt(ServerLevel server) {
        final Entity caster = casterUuid != null ? server.getEntity(casterUuid) : null;
        final LivingEntity primaryTarget = (targetUuid != null
                && server.getEntity(targetUuid) instanceof LivingEntity living
                && living.isAlive()) ? living : null;

        // 1. Mantém a orbe e o buraco negro acompanhando o centro do mob atingido
        if (primaryTarget != null) {
            impactPos = PrayerTargeting.bodyPoint(primaryTarget, 0.5);
            entityData.set(END, new Vector3f(
                    (float) (impactPos.x - getX()),
                    (float) (impactPos.y - getY()),
                    (float) (impactPos.z - getZ())
            ));
        }

        if (impactPos == null) return;

        // 2. Fase de Buraco Negro (entre 26% da duração e o tick de explosão)
        double progress = anim() / Math.max(1, maxLife);
        if (progress >= 0.26 && anim() < impactTick) {
            // Prende o mob atingido no centro da singularidade enquanto não explode
            if (primaryTarget != null) {
                Vec3 targetCenter = PrayerTargeting.bodyPoint(primaryTarget, 0.5);
                Vec3 toCore = impactPos.subtract(targetCenter);
                Vec3 pinVel = toCore.lengthSqr() > 0.01 ? toCore.scale(0.45) : Vec3.ZERO;
                primaryTarget.setDeltaMovement(pinVel);
                primaryTarget.fallDistance = 0;
                primaryTarget.needsSync = true;
            }

            // Puxa entidades numa área 4x4; outros jogadores só entram com Friendly Fire ativo.
            AABB suctionBox = AABB.ofSize(impactPos, 4.0, 3.5, 4.0);
            List<LivingEntity> nearbyEntities = server.getEntitiesOfClass(LivingEntity.class, suctionBox,
                    e -> e != caster && e != primaryTarget && e.isAlive()
                            && (friendlyFire || !(e instanceof Player)));

            for (LivingEntity entity : nearbyEntities) {
                Vec3 entityCenter = PrayerTargeting.bodyPoint(entity, 0.5);
                Vec3 pull = impactPos.subtract(entityCenter);
                double dist = pull.length();
                if (dist > 0.28) {
                    double strength = Math.min(0.42, 0.16 + (1.0 - Math.min(1.0, dist / 2.8)) * 0.22);
                    Vec3 dir = pull.normalize().scale(strength);
                    entity.setDeltaMovement(entity.getDeltaMovement().scale(0.35).add(dir.x, Math.max(dir.y, 0.04), dir.z));
                } else {
                    entity.setDeltaMovement(Vec3.ZERO);
                }
                entity.fallDistance = 0;
                entity.needsSync = true;
            }

            if (life % 2 == 0) {
                server.sendParticles(ParticleTypes.REVERSE_PORTAL,
                        impactPos.x, impactPos.y, impactPos.z, 3, 1.4, 0.6, 1.4, 0.08);
            }
        }
    }

    public int style() { return entityData.get(STYLE); }
    public int ownerId() { return entityData.get(OWNER); }
    public int targetId() { return entityData.get(TARGET); }

    public Vec3 endOffset() {
        Vector3fc v = entityData.get(END);
        return new Vec3(v.x(), v.y(), v.z());
    }

    /** Posição interpolada do centro do alvo em tempo real (fallback para o ponto fixo caso não haja entidade). */
    public Vec3 endOffset(float partialTick) {
        int id = targetId();
        if (id >= 0) {
            Entity target = level().getEntity(id);
            if (target != null && target.isAlive()) {
                Vec3 targetCenter = target.getPosition(partialTick)
                        .add(0.0, PrayerTargeting.bodyOffsetY(target, 0.5), 0.0);
                lastKnownEndOffset = targetCenter.subtract(this.getPosition(partialTick));
                return lastKnownEndOffset;
            }
        }
        if (prevClientEnd != null && currClientEnd != null) {
            return prevClientEnd.lerp(currClientEnd, partialTick);
        }
        return lastKnownEndOffset != null ? lastKnownEndOffset : endOffset();
    }

    public Vec3 handOffset() {
        return handOffset(1.0f);
    }

    /** Posição interpolada da mão do conjurador frame a frame. */
    public Vec3 handOffset(float partialTick) {
        if (ownerId() >= 0) {
            Entity owner = level().getEntity(ownerId());
            if (owner instanceof LivingEntity living && living.isAlive()) {
                Vec3 look = living.getViewVector(partialTick);
                Vec3 horizLook = new Vec3(look.x, 0.0, look.z);
                Vec3 forward = horizLook.lengthSqr() > 1.0E-5 ? horizLook.normalize() : look.normalize();
                Vec3 side = forward.cross(new Vec3(0, 1, 0));
                if (side.lengthSqr() < 1.0E-5) side = new Vec3(1, 0, 0);
                else side = side.normalize();

                double hand = living.getMainArm() == HumanoidArm.LEFT ? -1.0 : 1.0;
                Vec3 position = living.getPosition(partialTick)
                        .add(0, living.getBbHeight() * 0.69 + look.y * 0.22, 0)
                        .add(side.scale(0.34 * hand))
                        .add(forward.scale(0.28));
                lastKnownHandOffset = position.subtract(this.getPosition(partialTick));
                return lastKnownHandOffset;
            }
        }
        return lastKnownHandOffset != null ? lastKnownHandOffset : Vec3.ZERO;
    }

    public int life() { return life; }

    /** Converte uma idade real (ticks) no relógio de animação; ver FLIGHT_REAL. */
    public double animTime(double realAge) {
        float real = entityData.get(FLIGHT_REAL);
        if (real <= 0.0F) return realAge;
        float nominal = entityData.get(FLIGHT_NOMINAL);
        return realAge < real ? realAge * nominal / real : realAge - real + nominal;
    }

    /** Idade da animação para desenhar, com o tempo parcial do frame. */
    public float animAge(float partialTick) {
        return (float) animTime(life + partialTick);
    }

    /** Tick atual no relógio de animação (partículas do cliente). */
    public int animLife() {
        return (int) Math.floor(animTime(life));
    }

    private double anim() {
        return animTime(life);
    }

    /** Velocidade de cruzeiro de cada projétil, em blocos por tick. */
    private static double projectileSpeed(PrayerAbility ability) {
        return switch (ability) {
            case ICE_SHARD -> 2.0;
            case SHADOW_BOLT -> 1.3;
            default -> 1.5;
        };
    }

    /**
     * Prepara o voo de um projétil real (chamar depois de setSpellPayload/setFreeAim, antes do spawn).
     * Com mira livre o projétil segue reto na direção da mira até o primeiro bloco ou PROJECTILE_RANGE,
     * em vez de parar no ponto mirado. O tempo de voo sai da distância e de uma velocidade fixa, então
     * um mob perto e um alvo longe são atingidos com a mesma velocidade.
     */
    public void initProjectileFlight() {
        if (!isTrueProjectile() || !(level() instanceof ServerLevel server)) return;
        Vec3 start = position();
        if (targetUuid == null) {
            Vec3 dir = impactPos.subtract(start);
            if (dir.lengthSqr() > 1.0E-6) {
                Vec3 far = start.add(dir.normalize().scale(Math.max(PROJECTILE_RANGE, dir.length())));
                net.minecraft.world.phys.BlockHitResult block = server.clip(new net.minecraft.world.level.ClipContext(
                        start, far, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                        net.minecraft.world.level.ClipContext.Fluid.NONE, this));
                impactPos = block.getType() != net.minecraft.world.phys.HitResult.Type.MISS ? block.getLocation() : far;
                entityData.set(END, new Vector3f(
                        (float) (impactPos.x - getX()),
                        (float) (impactPos.y - getY()),
                        (float) (impactPos.z - getZ())));
            }
        }
        double distance = impactPos.distanceTo(start);
        double real = Math.max(3.0, distance / projectileSpeed(payloadAbility));
        entityData.set(FLIGHT_NOMINAL, (float) arrivalTick(payloadAbility, maxLife));
        entityData.set(FLIGHT_REAL, (float) real);
    }
    public int maxLife() { return maxLife; }
    @Override public boolean shouldRender(double x, double y, double z) { return true; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeHitByProjectile() { return false; }
    @Override public boolean hurtServer(ServerLevel level,
            net.minecraft.world.damagesource.DamageSource source, float amount) { return false; }
}
