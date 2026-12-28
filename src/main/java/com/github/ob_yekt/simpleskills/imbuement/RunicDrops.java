package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.abyss.AbyssWorldgen;
import com.github.ob_yekt.simpleskills.summoning.ShadowTier;
import com.github.ob_yekt.simpleskills.summoning.SummoningTags;
import com.github.ob_yekt.simpleskills.summoning.WorldMobScaling;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

/**
 * Rare rune drops. Only mobs killed by a player, or damaged by one shortly before dying, can drop runes.
 * The family comes from the mob itself, or from its dimension / biome; the rarity roll favours rarer
 * runes for elites and bosses. Special runes come only from the exclusive pools in the config.
 */
public final class RunicDrops {
    private static final long RECENT_HIT_TICKS = 200L;
    private static final Map<UUID, RecentHit> RECENT_HITS = new ConcurrentHashMap<>();
    private static final RuneFamily[] ELEMENTAL = {
            RuneFamily.FIRE, RuneFamily.FROST, RuneFamily.ARCANE, RuneFamily.NATURE, RuneFamily.LIGHTNING};

    private record RecentHit(UUID playerId, long tick) {}

    private RunicDrops() {}

    static void register() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register(RunicDrops::recordDamage);
        ServerLivingEntityEvents.AFTER_DEATH.register(RunicDrops::onDeath);
    }

    private static void recordDamage(LivingEntity entity, DamageSource source, float originalAmount,
                                     float actualAmount, boolean blocked) {
        if (actualAmount <= 0.0F || !(entity.level() instanceof ServerLevel level)
                || !(source.getEntity() instanceof ServerPlayer attacker)) return;
        RECENT_HITS.put(entity.getUUID(), new RecentHit(attacker.getUUID(), level.getGameTime()));
        if (RECENT_HITS.size() > 4096) {
            long now = level.getGameTime();
            RECENT_HITS.entrySet().removeIf(e -> now - e.getValue().tick() > RECENT_HIT_TICKS);
        }
    }

    private static void onDeath(LivingEntity entity, DamageSource source) {
        if (!(entity.level() instanceof ServerLevel level) || !RunicConfig.get().enabled) return;
        RecentHit recent = RECENT_HITS.remove(entity.getUUID());
        boolean byPlayer = source.getEntity() instanceof ServerPlayer
                || recent != null && level.getGameTime() - recent.tick() <= RECENT_HIT_TICKS;
        if (!byPlayer) return;
        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
        rollDrops(level, entity, entityId);
    }

    /** Exclusive drop for creatures that never fire a normal death event (the Celestial Seraphim). */
    public static void grantExclusive(ServerLevel level, LivingEntity entity) {
        if (!RunicConfig.get().enabled) return;
        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
        rollExclusive(level, entity, entityId);
    }

    private static void rollDrops(ServerLevel level, LivingEntity entity, String entityId) {
        if (rollExclusive(level, entity, entityId)) return;
        if (!(entity instanceof Enemy) && !RunicConfig.get().mobFamilies.containsKey(entityId)) return;

        String band = band(entity);
        RandomSource random = level.getRandom();
        if (random.nextDouble() >= RunicConfig.dropChance(band)) return;

        List<RuneFamily> families = families(level, entity, entityId);
        if (families.isEmpty()) return;
        RuneFamily family = families.get(random.nextInt(families.size()));
        RuneType type = rollRarity(RuneType.ofFamily(family), boost(band), random);
        if (type != null) spawn(level, entity, type);
    }

    private static boolean rollExclusive(ServerLevel level, LivingEntity entity, String entityId) {
        List<String> pool = RunicConfig.get().exclusiveDrops.get(entityId);
        if (pool == null || pool.isEmpty()) return false;
        Double chance = RunicConfig.get().exclusiveDropChance.get(entityId);
        RandomSource random = level.getRandom();
        if (random.nextDouble() >= (chance == null ? 0.0 : chance)) return false;
        RuneType type = RuneType.byId(pool.get(random.nextInt(pool.size())));
        if (type == null) return false;
        spawn(level, entity, type);
        return true;
    }

    private static String band(LivingEntity entity) {
        if (entity.getType().builtInRegistryHolder().is(SummoningTags.BOSSES)) return "boss";
        if (entity.getType().builtInRegistryHolder().is(SummoningTags.ELITES)) return "elite";
        if (entity instanceof Mob mob) {
            ShadowTier tier = WorldMobScaling.variantTier(mob);
            if (tier == ShadowTier.BOSS) return "boss";
            if (tier == ShadowTier.ELITE) return "elite";
            if (tier == ShadowTier.RARE) return "rare";
            if (tier == ShadowTier.UNCOMMON) return "uncommon";
        }
        return "common";
    }

    private static double boost(String band) {
        return switch (band) {
            case "boss" -> Math.max(1.0, RunicConfig.get().bossRarityBoost);
            case "elite" -> Math.max(1.0, RunicConfig.get().eliteRarityBoost);
            case "rare" -> 1.2;
            default -> 1.0;
        };
    }

    private static List<RuneFamily> families(ServerLevel level, LivingEntity entity, String entityId) {
        List<RuneFamily> result = new ArrayList<>();
        List<String> configured = RunicConfig.get().mobFamilies.get(entityId);
        if (configured != null) {
            for (String id : configured) {
                RuneFamily family = RuneFamily.byId(id);
                if (family != null && !family.special()) result.add(family);
            }
            if (!result.isEmpty()) return result;
        }

        BlockPos pos = entity.blockPosition();
        if (level.dimension().equals(Level.NETHER)) {
            result.add(RuneFamily.FIRE);
        } else if (level.dimension().equals(Level.END)) {
            result.add(RuneFamily.ARCANE);
        } else {
            if (level.dimension().equals(Level.OVERWORLD) && AbyssWorldgen.isAbyssY(pos.getY())) {
                result.add(RuneFamily.ARCANE);
                result.add(RuneFamily.FROST);
            }
            Holder<Biome> biome = level.getBiome(pos);
            String path = biome.unwrapKey().map(key -> key.identifier().getPath()).orElse("");
            if (biome.value().getBaseTemperature() < 0.2F) result.add(RuneFamily.FROST);
            if (path.contains("forest") || path.contains("jungle") || path.contains("swamp")
                    || path.contains("taiga") || path.contains("grove") || path.contains("lush")) {
                result.add(RuneFamily.NATURE);
            }
            if (path.contains("desert") || path.contains("badlands") || path.contains("savanna")) {
                result.add(RuneFamily.FIRE);
            }
            if (level.isThundering()) result.add(RuneFamily.LIGHTNING);
        }
        if (result.isEmpty()) {
            for (RuneFamily family : ELEMENTAL) result.add(family);
        }
        return result;
    }

    /**
     * Weighted roll inside a family. A boost above 1 flattens the weights (w^(1/boost)), so elites and
     * bosses find rarer runes more often without making them common.
     */
    static RuneType rollRarity(List<RuneType> pool, double boost, RandomSource random) {
        return rollRarity(pool, RuneRarity.COMMON, boost, random);
    }

    /** Weighted roll inside a pool, filtering out runes below {@code minRarity} when higher ones exist. */
    static RuneType rollRarity(List<RuneType> pool, RuneRarity minRarity, double boost, RandomSource random) {
        if (pool == null || pool.isEmpty()) return null;
        List<RuneType> eligible = pool;
        if (minRarity != null && minRarity != RuneRarity.COMMON) {
            List<RuneType> filtered = new ArrayList<>();
            for (RuneType type : pool) {
                if (type.rarity().ordinal() >= minRarity.ordinal()) filtered.add(type);
            }
            if (!filtered.isEmpty()) eligible = filtered;
        }
        double effectiveBoost = Math.max(0.1, boost);
        double total = 0.0;
        double[] weights = new double[eligible.size()];
        for (int i = 0; i < eligible.size(); i++) {
            double base = RunicConfig.rarityWeight(eligible.get(i).rarity());
            weights[i] = base <= 0.0 ? 0.0 : Math.pow(base, 1.0 / effectiveBoost);
            total += weights[i];
        }
        if (total <= 0.0) return null;
        double roll = random.nextDouble() * total;
        for (int i = 0; i < eligible.size(); i++) {
            roll -= weights[i];
            if (roll <= 0.0) return eligible.get(i);
        }
        return eligible.get(eligible.size() - 1);
    }

    private static void spawn(ServerLevel level, LivingEntity entity, RuneType type) {
        Item item = ImbuementItems.rune(type);
        if (item == null) return;
        ItemEntity drop = new ItemEntity(level, entity.getX(), entity.getY() + 0.4, entity.getZ(), new ItemStack(item));
        drop.setDefaultPickUpDelay();
        level.addFreshEntity(drop);
    }
}
