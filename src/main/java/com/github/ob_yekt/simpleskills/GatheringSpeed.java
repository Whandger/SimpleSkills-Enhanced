
package com.github.ob_yekt.simpleskills;

import com.github.ob_yekt.simpleskills.crafting.CraftingEquipmentManager;
import com.github.ob_yekt.simpleskills.managers.DatabaseManager;
import com.github.ob_yekt.simpleskills.managers.XPManager;
import com.github.ob_yekt.simpleskills.utils.BlockSkillClassifier;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Profession break speed: +1% block-breaking speed per level for Mining (pickaxe),
 * Woodcutting (axe) and Excavating (shovel), with the equipment Break Speed stat added on top.
 *
 * Levels are kept in tiny in-memory caches so the per-tick break-speed calculation never touches
 * the database (DatabaseManager.getAllSkills pings the JDBC connection on every call):
 *  - server side: UUID -> levels, written by AttributeManager.updatePlayerAttributes
 *  - client side: levels received through LevelsPayload
 */
public final class GatheringSpeed {
    private GatheringSpeed() {}

    public static final float BONUS_PER_LEVEL = 0.01f;

    // Index order: [MINING, WOODCUTTING, EXCAVATING, FARMING, DEFENSE, SLAYING, RANGED, PRAYER].
    // This small synchronized cache also feeds the equipment-level penalty calculations.
    private static final Map<UUID, int[]> SERVER_LEVELS = new ConcurrentHashMap<>();
    private static volatile int[] clientLevels = new int[8];

    // ---------------------------------------------------------------- networking

    public record LevelsPayload(int mining, int woodcutting, int excavating,
                                int farming, int defense, int slaying, int ranged, int prayer)
            implements CustomPacketPayload {

        public static final CustomPacketPayload.Type<LevelsPayload> TYPE =
                new CustomPacketPayload.Type<>(
                        Identifier.fromNamespaceAndPath(
                                Simpleskills.MOD_ID,
                                "gathering_speed_levels"
                        )
                );

        public static final StreamCodec<RegistryFriendlyByteBuf, LevelsPayload> CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.VAR_INT, LevelsPayload::mining,
                        ByteBufCodecs.VAR_INT, LevelsPayload::woodcutting,
                        ByteBufCodecs.VAR_INT, LevelsPayload::excavating,
                        ByteBufCodecs.VAR_INT, LevelsPayload::farming,
                        ByteBufCodecs.VAR_INT, LevelsPayload::defense,
                        ByteBufCodecs.VAR_INT, LevelsPayload::slaying,
                        ByteBufCodecs.VAR_INT, LevelsPayload::ranged,
                        ByteBufCodecs.VAR_INT, LevelsPayload::prayer,
                        LevelsPayload::new
                );

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Registers the server-to-client payload type.
     * Call from the common initializer.
     */
    public static void registerPayloads() {
        PayloadTypeRegistry.clientboundPlay().register(
                LevelsPayload.TYPE,
                LevelsPayload.CODEC
        );
    }

    /** Called on the client when the server sends new levels. */
    public static void setClientLevels(
            int mining,
            int woodcutting,
            int excavating,
            int farming,
            int defense,
            int slaying,
            int ranged,
            int prayer
    ) {
        clientLevels = new int[]{mining, woodcutting, excavating, farming, defense, slaying, ranged, prayer};
    }

    public static void resetClientLevels() {
        clientLevels = new int[8];
    }

    /** Current client's synchronized Woodcutting level, used by Tree Feller previews. */
    public static int getClientWoodcuttingLevel() {
        return Math.max(0, clientLevels[1]);
    }

    // ---------------------------------------------------------------- server cache

    /**
     * Loads all three gathering skill levels from the database once when the player joins.
     * Stores the levels in memory and synchronizes them with the client.
     */
    public static void initPlayerLevels(ServerPlayer player) {
        if (player == null) return;

        String uuid = player.getStringUUID();
        DatabaseManager db = DatabaseManager.getInstance();

        Map<String, DatabaseManager.SkillData> skills = db.getAllSkills(uuid);

        int mining = cachedLevel(skills, Skills.MINING);
        int woodcutting = cachedLevel(skills, Skills.WOODCUTTING);
        int excavating = cachedLevel(skills, Skills.EXCAVATING);
        int farming = cachedLevel(skills, Skills.FARMING);
        int defense = cachedLevel(skills, Skills.DEFENSE);
        int slaying = cachedLevel(skills, Skills.SLAYING);
        int ranged = cachedLevel(skills, Skills.RANGED);
        int prayer = cachedLevel(skills, Skills.PRAYER);

        int[] levels = SERVER_LEVELS.computeIfAbsent(
                player.getUUID(),
                id -> new int[8]
        );

        synchronized (levels) {
            levels[0] = mining;
            levels[1] = woodcutting;
            levels[2] = excavating;
            levels[3] = farming;
            levels[4] = defense;
            levels[5] = slaying;
            levels[6] = ranged;
            levels[7] = prayer;
        }
        sync(player, levels);
    }

    private static int cachedLevel(Map<String, DatabaseManager.SkillData> skills, Skills skill) {
        return skills.getOrDefault(skill.getId(), new DatabaseManager.SkillData(0, 1)).level();
    }

    private static int indexOf(Skills skill) {
        return switch (skill) {
            case MINING -> 0;
            case WOODCUTTING -> 1;
            case EXCAVATING -> 2;
            case FARMING -> 3;
            case DEFENSE -> 4;
            case SLAYING -> 5;
            case RANGED -> 6;
            case PRAYER -> 7;
            default -> -1;
        };
    }

    /** Updates the cached level of one skill and syncs the client when the value changed. */
    public static void setServerLevel(
            ServerPlayer player,
            Skills skill,
            int level
    ) {
        int index = indexOf(skill);

        if (player == null || index < 0) return;

        int[] levels = SERVER_LEVELS.computeIfAbsent(
                player.getUUID(),
                id -> new int[8]
        );

        boolean changed;

        synchronized (levels) {
            changed = levels[index] != level;
            levels[index] = level;
        }

        if (changed) {
            sync(player, levels);
        }
    }

    private static void sync(ServerPlayer player, int[] levels) {
        // Only send to clients that have the mod.
        if (player.connection == null
                || !ServerPlayNetworking.canSend(player, LevelsPayload.TYPE)) {
            return;
        }

        int mining;
        int woodcutting;
        int excavating;
        int farming;
        int defense;
        int slaying;
        int ranged;
        int prayer;

        synchronized (levels) {
            mining = levels[0];
            woodcutting = levels[1];
            excavating = levels[2];
            farming = levels[3];
            defense = levels[4];
            slaying = levels[5];
            ranged = levels[6];
            prayer = levels[7];
        }

        ServerPlayNetworking.send(
                player,
                new LevelsPayload(mining, woodcutting, excavating, farming, defense, slaying, ranged, prayer)
        );
    }

    public static void clearServerLevels(UUID playerUuid) {
        if (playerUuid != null) {
            SERVER_LEVELS.remove(playerUuid);
        }
    }

    /**
     * Returns a gathering skill level directly from the server cache.
     * Does not perform database queries.
     */
    public static int getSkillLevelFromCache(UUID playerUuid, Skills skill) {
        if (playerUuid == null || skill == null) {
            return 0;
        }

        int index = indexOf(skill);
        if (index < 0) {
            return 0;
        }

        int[] levels = SERVER_LEVELS.get(playerUuid);
        if (levels == null) {
            return 0;
        }

        synchronized (levels) {
            return levels[index];
        }
    }

    // ---------------------------------------------------------------- calculation

    /** Returns the already-cached skill level on either logical side. */
    public static int getSkillLevel(Player player, Skills skill) {
        return getLevel(player, skill);
    }

    private static int getLevel(Player player, Skills skill) {
        int index = indexOf(skill);
        if (index < 0 || player == null) return 0;

        if (player.level().isClientSide()) {
            int[] levels = clientLevels;
            return index < levels.length ? levels[index] : 0;
        }

        int[] levels = SERVER_LEVELS.get(player.getUUID());
        if (levels == null) return 0;
        synchronized (levels) {
            return index < levels.length ? levels[index] : 0;
        }
    }

    /** Current synchronized client level for item tooltips. */
    public static int getClientSkillLevel(Skills skill) {
        int index = indexOf(skill);
        int[] levels = clientLevels;
        return index < 0 || index >= levels.length ? 0 : levels[index];
    }

    private static boolean isCorrectTool(Skills skill, ItemStack stack) {
        if (stack.isEmpty()) return false;

        return switch (skill) {
            case MINING -> stack.is(ItemTags.PICKAXES);
            case WOODCUTTING -> stack.is(ItemTags.AXES);
            case EXCAVATING -> stack.is(ItemTags.SHOVELS);
            case FARMING -> stack.is(ItemTags.HOES);
            default -> false;
        };
    }

    /**
     * @return 1.0f + level * 0.01f when the block's skill (shared classification with XP) is
     *         Mining/Woodcutting/Excavating and the main-hand tool matches it; otherwise 1.0f.
     */
    public static float getMultiplier(Player player, BlockState state) {
        ItemStack heldTool = player.getMainHandItem();
        // Equipment penalties apply to the held tiered tool even on blocks that are not
        // assigned to that tool's profession (for example, a low-level hoe breaking hay).
        float equipmentLevelMultiplier = com.github.ob_yekt.simpleskills.managers.EquipmentLevelManager
                .getToolSpeedMultiplier(player, heldTool);

        Skills skill = BlockSkillClassifier.classify(state);
        if (skill == null || indexOf(skill) < 0) {
            return equipmentLevelMultiplier;
        }

        if (!isCorrectTool(skill, heldTool)) {
            return equipmentLevelMultiplier;
        }

        int level = Math.max(
                0,
                Math.min(getLevel(player, skill), XPManager.getMaxLevel())
        );

        // Farming keeps its existing harvest progression; it does not gain the gathering
        // speed-per-level bonus. Its hoe can still receive the under-level equipment penalty.
        float professionBonus = skill == Skills.FARMING ? 0.0f : level * BONUS_PER_LEVEL;
        float equipmentBonus = skill == Skills.FARMING
                ? 0.0f : CraftingEquipmentManager.getBreakSpeedBonus(heldTool);
        float normalMultiplier = 1.0f + professionBonus + equipmentBonus;
        return normalMultiplier * equipmentLevelMultiplier;
    }

    /**
 * Returns the durability protection chance for the matching gathering skill.
 * Each level provides 1% protection, up to 99% at level 99.
 */
public static float getDurabilityProtectionChance(
        Player player,
        BlockState state,
        ItemStack stack
) {
    if (player == null || state == null || stack == null || stack.isEmpty()) {
        return 0.0f;
    }

    Skills skill = BlockSkillClassifier.classify(state);

    if (skill == null || indexOf(skill) < 0) {
        return 0.0f;
    }

    if (!isCorrectTool(skill, stack)) {
        return 0.0f;
    }

    int level = Math.max(
            0,
            Math.min(getLevel(player, skill), XPManager.getMaxLevel())
    );

    return Math.min(level * BONUS_PER_LEVEL, 0.99f);
}

    /**
     * Convenience roll for callers that apply gathering durability directly. The normal
     * ItemStack.mineBlock path carries the profession chance into hurtAndBreak so both
     * protection sources are evaluated together there.
     */
    public static boolean shouldPreventDurabilityLoss(
            Player player,
            BlockState state,
            ItemStack stack
    ) {
        if (player == null || stack == null || stack.isEmpty()) return false;

        // Indestructible adds to the matching profession's protection instead of making
        // a second independent roll. Keep the profession system's existing 99% ceiling.
        double professionChance = getDurabilityProtectionChance(player, state, stack);
        double equipmentChance = CraftingEquipmentManager.getIndestructibleChance(stack);
        double combinedChance = Math.min(0.99, professionChance + equipmentChance);
        return combinedChance > 0.0 && player.getRandom().nextDouble() < combinedChance;
    }
}
