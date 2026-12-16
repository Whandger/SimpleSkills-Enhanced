package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.managers.ConfigManager;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Loot bags: with World Danger on, a creature with a rarity has a small chance to drop a bag of that rarity when a
 * player (or their shadow) kills it. Opening the bag rolls its rarity's table; higher rarities hold rarer resources.
 */
public final class LootBags {
    private LootBags() {}

    private static final Map<ShadowTier, Item> BAGS = new EnumMap<>(ShadowTier.class);

    /** One weighted possibility of a table: an item id (vanilla or this mod) and a count range. */
    private record Entry(String id, int min, int max, int weight) {}

    private record Table(int rolls, List<Entry> entries) {}

    private static final Map<ShadowTier, Table> TABLES = new EnumMap<>(ShadowTier.class);

    static {
        TABLES.put(ShadowTier.COMMON, new Table(2, List.of(
                new Entry("minecraft:coal", 4, 10, 10),
                new Entry("minecraft:iron_ingot", 2, 5, 10),
                new Entry("minecraft:copper_ingot", 4, 10, 8),
                new Entry("minecraft:gold_ingot", 1, 3, 6),
                new Entry("minecraft:redstone", 4, 10, 6),
                new Entry("minecraft:lapis_lazuli", 3, 8, 6),
                new Entry("minecraft:experience_bottle", 1, 3, 5),
                new Entry("minecraft:emerald", 1, 2, 3),
                new Entry("minecraft:diamond", 1, 1, 1))));
        TABLES.put(ShadowTier.UNCOMMON, new Table(3, List.of(
                new Entry("minecraft:iron_ingot", 4, 8, 8),
                new Entry("minecraft:gold_ingot", 3, 6, 8),
                new Entry("minecraft:emerald", 2, 4, 6),
                new Entry("minecraft:experience_bottle", 2, 5, 6),
                new Entry("minecraft:ender_pearl", 1, 3, 5),
                new Entry("minecraft:amethyst_shard", 3, 8, 5),
                new Entry("minecraft:golden_carrot", 3, 6, 4),
                new Entry("minecraft:diamond", 1, 2, 4),
                new Entry("simpleskills:red_crystal_shard", 1, 2, 2),
                new Entry("simpleskills:rune", 1, 1, 1))));
        TABLES.put(ShadowTier.RARE, new Table(3, List.of(
                new Entry("minecraft:diamond", 1, 3, 8),
                new Entry("minecraft:emerald", 4, 8, 7),
                new Entry("minecraft:experience_bottle", 4, 8, 6),
                new Entry("minecraft:gold_block", 1, 1, 5),
                new Entry("minecraft:golden_apple", 1, 2, 5),
                new Entry("minecraft:ender_pearl", 2, 4, 4),
                new Entry("simpleskills:red_crystal_shard", 2, 4, 4),
                new Entry("simpleskills:rune", 1, 2, 3),
                new Entry("minecraft:netherite_scrap", 1, 1, 2),
                new Entry("minecraft:name_tag", 1, 1, 2))));
        TABLES.put(ShadowTier.ELITE, new Table(4, List.of(
                new Entry("minecraft:diamond", 3, 6, 8),
                new Entry("minecraft:experience_bottle", 8, 16, 6),
                new Entry("minecraft:emerald_block", 1, 2, 5),
                new Entry("minecraft:golden_apple", 2, 3, 5),
                new Entry("minecraft:netherite_scrap", 1, 2, 5),
                new Entry("simpleskills:rune", 2, 3, 4),
                new Entry("simpleskills:red_crystal_shard", 3, 6, 4),
                new Entry("minecraft:diamond_block", 1, 1, 2),
                new Entry("minecraft:totem_of_undying", 1, 1, 1),
                new Entry("minecraft:enchanted_golden_apple", 1, 1, 1))));
        TABLES.put(ShadowTier.BOSS, new Table(5, List.of(
                new Entry("minecraft:diamond", 5, 10, 7),
                new Entry("minecraft:netherite_scrap", 2, 3, 6),
                new Entry("minecraft:diamond_block", 1, 2, 5),
                new Entry("minecraft:experience_bottle", 16, 32, 5),
                new Entry("simpleskills:rune", 3, 5, 5),
                new Entry("minecraft:emerald_block", 2, 4, 4),
                new Entry("minecraft:enchanted_golden_apple", 1, 1, 3),
                new Entry("minecraft:totem_of_undying", 1, 1, 3),
                new Entry("minecraft:netherite_ingot", 1, 1, 2),
                new Entry("minecraft:nether_star", 1, 1, 1))));
    }

    public static void register() {
        for (ShadowTier tier : ShadowTier.values()) {
            ResourceKey<Item> key = ResourceKey.create(Registries.ITEM,
                    Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "loot_bag_" + tier.id()));
            BAGS.put(tier, Registry.register(BuiltInRegistries.ITEM, key,
                    new LootBagItem(tier, new Item.Properties().setId(key).stacksTo(16))));
        }
        ServerLivingEntityEvents.AFTER_DEATH.register(LootBags::onDeath);
        PayloadTypeRegistry.clientboundPlay().register(LootBagOpenPayload.TYPE, LootBagOpenPayload.CODEC);
    }

    public static List<ItemStack> creativeItems() {
        List<ItemStack> items = new ArrayList<>();
        for (Item bag : BAGS.values()) items.add(new ItemStack(bag));
        return items;
    }

    public static Item bag(ShadowTier tier) {
        return BAGS.get(tier);
    }

    // ------------------------------------------------------------------ drop

    private static void onDeath(LivingEntity victim, DamageSource source) {
        if (!(victim.level() instanceof ServerLevel level) || !(victim instanceof Mob mob)) return;
        if (!ConfigManager.isWorldDangerEnabled()) return;
        if (victim instanceof ShadowSummonAccess shadow && shadow.simpleskills$isShadowSummon()) return;
        ShadowTier tier = WorldMobScaling.variantTier(mob);
        if (tier == null) return;
        if (!killedByPlayer(source.getEntity())) return;
        // Reward stronger encounters more generously without changing the rarity's base drop rate.
        // Combat Power is evaluated from the mob's actual max health, attack damage, level and rarity.
        // The bonus rises linearly to +100% at 500 Power, then stays capped.
        MobProfile profile = MobPowerEvaluator.evaluate(mob);
        double powerBonus = Math.min(1.0, Math.max(0.0, profile.power()) / 500.0);
        double chance = chance(tier) * (1.0 + powerBonus);
        if (mob.entityTags().contains(SummoningManager.SPAWNER_TAG)) chance *= SummoningConfig.lootBagSpawnerMultiplier;
        if (level.getRandom().nextDouble() >= chance) return;

        ItemEntity drop = new ItemEntity(level, victim.getX(), victim.getY() + 0.5, victim.getZ(), new ItemStack(BAGS.get(tier)));
        drop.setDefaultPickUpDelay();
        level.addFreshEntity(drop);
        level.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.BUNDLE_DROP_CONTENTS,
                SoundSource.PLAYERS, 1.0F, 0.8F);
        level.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, 1.0F, 1.2F);
    }

    private static boolean killedByPlayer(Entity killer) {
        if (killer instanceof ServerPlayer) return true;
        return killer instanceof ShadowSummonAccess shadow && shadow.simpleskills$isShadowSummon()
                && shadow.simpleskills$ownerPlayer() != null;
    }

    public static double chance(ShadowTier tier) {
        return switch (tier) {
            case COMMON -> SummoningConfig.lootBagChanceCommon;
            case UNCOMMON -> SummoningConfig.lootBagChanceUncommon;
            case RARE -> SummoningConfig.lootBagChanceRare;
            case ELITE -> SummoningConfig.lootBagChanceElite;
            case BOSS -> SummoningConfig.lootBagChanceBoss;
        };
    }

    // ------------------------------------------------------------------ contents

    /** What a bag can hold, for its tooltip: the item, its count range and the chance it shows up at least once. */
    public record Odds(Item item, int min, int max, double chance) {}

    public static int rolls(ShadowTier tier) {
        return TABLES.get(tier).rolls();
    }

    /** Every possible item of a bag with the chance it appears in one opening, most likely first. */
    public static List<Odds> odds(ShadowTier tier) {
        Table table = TABLES.get(tier);
        int totalWeight = 0;
        for (Entry entry : table.entries()) totalWeight += entry.weight();
        List<Odds> odds = new ArrayList<>();
        for (Entry entry : table.entries()) {
            Item item = BuiltInRegistries.ITEM.getOptional(Identifier.parse(entry.id())).orElse(null);
            if (item == null) continue;
            double missOnce = 1.0 - (double) entry.weight() / totalWeight;
            odds.add(new Odds(item, entry.min(), entry.max(), 1.0 - Math.pow(missOnce, table.rolls())));
        }
        odds.sort((a, b) -> Double.compare(b.chance(), a.chance()));
        return odds;
    }

    /** Rolls a bag's table; the same item rolled twice is merged into one stack (split later by max stack size). */
    static List<ItemStack> roll(ShadowTier tier, RandomSource random) {
        Table table = TABLES.get(tier);
        List<ItemStack> loot = new ArrayList<>();
        int totalWeight = 0;
        for (Entry entry : table.entries()) totalWeight += entry.weight();
        for (int i = 0; i < table.rolls(); i++) {
            int pick = random.nextInt(totalWeight);
            for (Entry entry : table.entries()) {
                pick -= entry.weight();
                if (pick >= 0) continue;
                Item item = BuiltInRegistries.ITEM.getOptional(Identifier.parse(entry.id())).orElse(null);
                if (item == null) break;
                int count = entry.min() + random.nextInt(entry.max() - entry.min() + 1);
                merge(loot, new ItemStack(item, count));
                break;
            }
        }
        return loot;
    }

    private static void merge(List<ItemStack> loot, ItemStack stack) {
        for (ItemStack existing : loot) {
            if (ItemStack.isSameItemSameComponents(existing, stack)) {
                existing.grow(stack.getCount());
                return;
            }
        }
        loot.add(stack);
    }
}
