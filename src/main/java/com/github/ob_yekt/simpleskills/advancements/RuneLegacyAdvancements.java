package com.github.ob_yekt.simpleskills.advancements;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.crafting.CraftingRarity;
import com.github.ob_yekt.simpleskills.excavating.ExcavatingRarity;
import com.github.ob_yekt.simpleskills.managers.DatabaseManager;
import com.github.ob_yekt.simpleskills.enchanting.RuneInfusionMinigame;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Grants the code-driven advancements of the "Rune Legacy" tab.
 *
 * <p>The tab lives in {@code data/simpleskills/advancement/rune_legacy/}. Advancements that vanilla
 * triggers can detect (items, kills, biomes, structures) are pure JSON. The ones that depend on the
 * mod's own systems (skill levels, Rune Infusion, crafting rarity, fishing minigame, parry, spells,
 * shadows, sand investigation, frying pan) use {@code minecraft:impossible} criteria and are awarded
 * here, from the exact place in the code where the event is confirmed on the server.</p>
 */
public final class RuneLegacyAdvancements {
    private static final String TAB = "rune_legacy/";

    public static final String APPRENTICE = "apprentice";
    public static final String SPECIALIST = "specialist";
    public static final String MASTER = "master_of_the_craft";
    public static final String REBORN = "reborn";
    public static final String RUNIC_INFUSION = "runic_infusion";
    public static final String PERFECT_STABILIZATION = "perfect_stabilization";
    public static final String GLINT_STYLE = "glint_style";
    public static final String LUCKY_FORGE = "lucky_forge";
    public static final String LEGENDARY = "legendary";
    public static final String BEYOND_MYTH = "beyond_myth";
    public static final String HOOKED = "hooked";
    public static final String SEA_PREDATOR = "sea_predator";
    public static final String GENTLE_GIANT = "gentle_giant";
    public static final String ICHTHYOLOGIST = "ichthyologist";
    public static final String PERFECT_PARRY = "perfect_parry";
    public static final String RETURN_TO_SENDER = "return_to_sender";
    public static final String FIRST_PRAYER = "first_prayer";
    public static final String SHADOW_EXTRACTED = "shadow_extracted";
    public static final String SAND_SECRETS = "sand_secrets";
    public static final String MYTHIC_TREASURE = "mythic_treasure";
    public static final String PERFECT_FLIP = "perfect_flip";
    public static final String LIGHT_DEFEATED = "light_defeated";

    /** The 15 catchable species, matching {@code FishSpecies#toString()} and the Ichthyologist criteria. */
    public static final List<String> FISH_SPECIES = List.of(
            "cod", "salmon", "tropical_fish", "pufferfish", "trout", "bass", "catfish", "pike", "carp",
            "tuna", "swordfish", "mahi_mahi", "reef_shark", "great_white_shark", "whale_shark");

    private RuneLegacyAdvancements() {}

    public static void register() {
        // Players that already reached a milestone before this update receive it on their next login.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            if (player != null) server.execute(() -> syncStoredProgress(player));
        });
    }

    // ------------------------------------------------------------------------------------------
    // Event hooks
    // ------------------------------------------------------------------------------------------

    /** Called whenever a skill reaches a new level. */
    public static void onSkillLevel(ServerPlayer player, int newLevel) {
        if (newLevel >= 10) grant(player, APPRENTICE);
        if (newLevel >= 50) grant(player, SPECIALIST);
        if (newLevel >= 99) grant(player, MASTER);
    }

    /** Called after a successful Prestige. */
    public static void onPrestige(ServerPlayer player) {
        grant(player, REBORN);
    }

    /** Called when a Rune Infusion is applied to the equipment. */
    public static void onRuneInfusion(ServerPlayer player, RuneInfusionMinigame.Grade grade) {
        grant(player, RUNIC_INFUSION);
        if (grade == RuneInfusionMinigame.Grade.PERFECT) grant(player, PERFECT_STABILIZATION);
    }

    /** Called when a themed (non-vanilla) Glint Style is applied. */
    public static void onGlintStyleApplied(ServerPlayer player) {
        grant(player, GLINT_STYLE);
    }

    /** Called when crafted (or ascended) equipment receives its rarity. */
    public static void onEquipmentRarity(ServerPlayer player, CraftingRarity rarity) {
        if (rarity == null) return;
        if (rarity.ordinal() >= CraftingRarity.EPIC.ordinal()) grant(player, LUCKY_FORGE);
        if (rarity.ordinal() >= CraftingRarity.LEGENDARY.ordinal()) grant(player, LEGENDARY);
        if (rarity == CraftingRarity.TRANSCENDENT) grant(player, BEYOND_MYTH);
    }

    /** Called when a fish is landed through the fishing minigame. */
    public static void onFishCaught(ServerPlayer player, String speciesId) {
        grant(player, HOOKED);
        if ("reef_shark".equals(speciesId) || "great_white_shark".equals(speciesId)
                || "whale_shark".equals(speciesId)) {
            grant(player, SEA_PREDATOR);
        }
        if ("whale_shark".equals(speciesId)) grant(player, GENTLE_GIANT);
        if (speciesId != null && FISH_SPECIES.contains(speciesId)) {
            grantCriterion(player, ICHTHYOLOGIST, speciesId);
        }
    }

    public static void onPerfectParry(ServerPlayer player) {
        grant(player, PERFECT_PARRY);
    }

    public static void onProjectileReflected(ServerPlayer player) {
        grant(player, RETURN_TO_SENDER);
    }

    public static void onSpellCast(ServerPlayer player) {
        grant(player, FIRST_PRAYER);
    }

    public static void onShadowExtracted(ServerPlayer player) {
        grant(player, SHADOW_EXTRACTED);
    }

    /** Called when a Sand Investigation completes; {@code rarity} is null when nothing was found. */
    public static void onSandInvestigated(ServerPlayer player, ExcavatingRarity rarity) {
        grant(player, SAND_SECRETS);
        if (rarity == ExcavatingRarity.MYTHIC) grant(player, MYTHIC_TREASURE);
    }

    public static void onPerfectFlip(ServerPlayer player) {
        grant(player, PERFECT_FLIP);
    }

    /**
     * The Celestial Seraphim never "dies" in the vanilla sense (it plays a cinematic and is discarded),
     * so its victory is granted from its own reward code, to every challenger in the arena.
     */
    public static void onSeraphimDefeated(ServerPlayer player) {
        grant(player, LIGHT_DEFEATED);
    }

    // ------------------------------------------------------------------------------------------
    // Retroactive sync
    // ------------------------------------------------------------------------------------------

    /** Awards milestones that are already stored in the database (levels, prestige, weapon ranks). */
    public static void syncStoredProgress(ServerPlayer player) {
        try {
            DatabaseManager db = DatabaseManager.getInstance();
            String uuid = player.getStringUUID();
            db.ensurePlayerInitialized(uuid);

            int highest = 0;
            Map<String, DatabaseManager.SkillData> skills = db.getAllSkills(uuid);
            for (DatabaseManager.SkillData data : skills.values()) {
                highest = Math.max(highest, data.level());
            }
            onSkillLevel(player, highest);

            if (db.getPrestige(uuid) > 0) onPrestige(player);
            if (db.hasDefeatedSeraphim(uuid)) onSeraphimDefeated(player);

            // Weapon rarity titles are saved permanently when a high-rarity weapon is crafted.
            List<CraftingRarity> earned = new ArrayList<>();
            for (String rarityId : db.getCraftedWeaponRanks(uuid)) {
                for (CraftingRarity rarity : CraftingRarity.values()) {
                    if (rarity.id().equals(rarityId)) earned.add(rarity);
                }
            }
            for (CraftingRarity rarity : earned) onEquipmentRarity(player, rarity);
        } catch (Exception e) {
            Simpleskills.LOGGER.warn("Could not sync Rune Legacy advancements for {}", player.getName().getString(), e);
        }
    }

    // ------------------------------------------------------------------------------------------
    // Granting
    // ------------------------------------------------------------------------------------------

    /** Completes every remaining criterion of {@code rune_legacy/<path>}. */
    public static void grant(ServerPlayer player, String path) {
        AdvancementHolder holder = find(player, path);
        if (holder == null) return;
        AdvancementProgress progress = player.getAdvancements().getOrStartProgress(holder);
        if (progress.isDone()) return;
        List<String> remaining = new ArrayList<>();
        for (String criterion : progress.getRemainingCriteria()) remaining.add(criterion);
        for (String criterion : remaining) player.getAdvancements().award(holder, criterion);
    }

    /** Completes one criterion of {@code rune_legacy/<path>} (used by multi-step advancements). */
    public static void grantCriterion(ServerPlayer player, String path, String criterion) {
        AdvancementHolder holder = find(player, path);
        if (holder == null) return;
        player.getAdvancements().award(holder, criterion);
    }

    private static AdvancementHolder find(ServerPlayer player, String path) {
        if (player == null) return null;
        MinecraftServer server = ((ServerLevel) player.level()).getServer();
        if (server == null) return null;
        AdvancementHolder holder = server.getAdvancements()
                .get(Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, TAB + path));
        if (holder == null) {
            Simpleskills.LOGGER.warn("Rune Legacy advancement {} is missing", TAB + path);
        }
        return holder;
    }
}
