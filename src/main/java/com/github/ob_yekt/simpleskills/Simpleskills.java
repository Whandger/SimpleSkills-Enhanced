package com.github.ob_yekt.simpleskills;
import com.github.ob_yekt.simpleskills.settings.PlayerMinigamePrefs;
import com.github.ob_yekt.simpleskills.settings.EquipmentSettingsNetworking;

import com.github.ob_yekt.simpleskills.commands.SimpleskillsCommands;
import com.github.ob_yekt.simpleskills.abyss.AbyssalSolidCaveFormationFeature;
import com.github.ob_yekt.simpleskills.abyss.AbyssalDeadTreeFeature;
import com.github.ob_yekt.simpleskills.abyss.CrimsonCrystalBiomePainterFeature;
import com.github.ob_yekt.simpleskills.abyss.CrimsonCrystalSpireFeature;
import com.github.ob_yekt.simpleskills.abyss.CrimsonCrystalHeartFeature;
import com.github.ob_yekt.simpleskills.abyss.AbyssContent;
import com.github.ob_yekt.simpleskills.abyss.CrimsonCrystalItems;
import com.github.ob_yekt.simpleskills.abyss.CrimsonBlightEffect;
import com.github.ob_yekt.simpleskills.abyss.CrimsonBlightSync;
import com.github.ob_yekt.simpleskills.abyss.CrimsonCrystalCombat;
import com.github.ob_yekt.simpleskills.abyss.CrimsonEquipmentCurseManager;
import com.github.ob_yekt.simpleskills.abyss.AbyssalFallenKingEntity;
import com.github.ob_yekt.simpleskills.abyss.AbyssalSamuraiEntity;
import com.github.ob_yekt.simpleskills.abyss.AbyssPredatorMobs;
import com.github.ob_yekt.simpleskills.abyss.entity.CrimsonColossusEntity;
import com.github.ob_yekt.simpleskills.abyss.entity.CrimsonColossusLighting;
import com.github.ob_yekt.simpleskills.abyss.AbyssalKingItems;
import com.github.ob_yekt.simpleskills.abyss.AbyssalKatanaItems;
import com.github.ob_yekt.simpleskills.abyss.weapon.KatanaStanceManager;
import com.github.ob_yekt.simpleskills.abyss.AbyssWorldgen;
import com.github.ob_yekt.simpleskills.abyss.AbyssEntryTracker;
import com.github.ob_yekt.simpleskills.managers.*;
import com.github.ob_yekt.simpleskills.events.EventHandlers;
import com.github.ob_yekt.simpleskills.excavating.ExcavatingManager;
import com.github.ob_yekt.simpleskills.excavating.ModBlocks;
import com.github.ob_yekt.simpleskills.runes.RuneContent;
import com.github.ob_yekt.simpleskills.runes.RuneWorldgen;
import com.github.ob_yekt.simpleskills.runes.RuneMiningManager;
import com.github.ob_yekt.simpleskills.farming.BoneMealMastery;
import com.github.ob_yekt.simpleskills.agility.AgilityManager;
import com.github.ob_yekt.simpleskills.fishing.FishingManager;
import com.github.ob_yekt.simpleskills.fishing.FishingEntities;
import com.github.ob_yekt.simpleskills.fishing.FishingItems;
import com.github.ob_yekt.simpleskills.fishing.FishingSpeciesRegistration;
import com.github.ob_yekt.simpleskills.fishing.FishingFaunaSpawner;
import com.github.ob_yekt.simpleskills.fishing.FishingNaturalSpawns;
import com.github.ob_yekt.simpleskills.enchanting.RuneInfusionMinigameRuntime;
import com.github.ob_yekt.simpleskills.enchanting.RuneInfusionStatePayload;
import com.github.ob_yekt.simpleskills.enchanting.RuneInfusionNetworking;
import com.github.ob_yekt.simpleskills.ui.RankTitleManager;
import com.github.ob_yekt.simpleskills.ui.SkillOverviewManager;
import com.github.ob_yekt.simpleskills.ui.AbyssLoreManager;
import com.github.ob_yekt.simpleskills.prayer.PrayerManager;
import com.github.ob_yekt.simpleskills.prayer.PrayerVisualEffects;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxEntity;
import com.github.ob_yekt.simpleskills.shields.GlowstoneShieldLight;
import com.github.ob_yekt.simpleskills.shields.GlowstoneShields;
import com.github.ob_yekt.simpleskills.crafting.CraftingEquipmentManager;
import com.github.ob_yekt.simpleskills.celestial.CelestialAltarContent;
import com.github.ob_yekt.simpleskills.aetherial.AetherialContent;
import com.github.ob_yekt.simpleskills.aetherial.AetherialMobs;
import com.github.ob_yekt.simpleskills.aetherial.AetherialWorldgen;
import com.github.ob_yekt.simpleskills.aetherial.SeraphimArenaManager;
import com.github.ob_yekt.simpleskills.aetherial.SeraphicElytraBoostPayload;
import com.github.ob_yekt.simpleskills.grinder.OreGrinderContent;
import com.github.ob_yekt.simpleskills.cooking.FryingPanContent;
import com.github.ob_yekt.simpleskills.celestial.CelestialAltarManager;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

import net.fabricmc.api.ModInitializer;
import com.github.ob_yekt.simpleskills.prayer.PrayerLighting;
import com.github.ob_yekt.simpleskills.prayer.PrayerLightingBlocks;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


public class Simpleskills implements ModInitializer {
	public static final String MOD_ID = "simpleskills";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);



	@Override
	public void onInitialize() {
		LOGGER.info("Initializing SimpleSkills mod...");
		SimpleSkillsSounds.register();

		// Register aquatic content before FishingConfig reads the registered species list.
		FishingEntities.register();
		AbyssalFallenKingEntity.register();
		AbyssalSamuraiEntity.register();
		CrimsonColossusEntity.register();
		com.github.ob_yekt.simpleskills.abyss.entity.CrimsonExecutionSlashEntity.register();
		AbyssPredatorMobs.register();
		AetherialMobs.register();
		com.github.ob_yekt.simpleskills.summoning.SummoningManager.registerEntities();
		FishingItems.register();
		FishingSpeciesRegistration.register();
		FryingPanContent.register();
		com.github.ob_yekt.simpleskills.utils.FurnaceCommon.registerFurnaceBreakCredit();

		// Blocks must be registered during initialization, before the registries freeze.
		ModBlocks.register();
		PrayerLightingBlocks.register();
		com.github.ob_yekt.simpleskills.imbuement.RuneLightingBlocks.register();
		RuneContent.register();
		AbyssContent.register();
		AetherialContent.register();
		CrimsonCrystalItems.register();
		com.github.ob_yekt.simpleskills.crafting.MagicDefense.register();
		com.github.ob_yekt.simpleskills.prayer.grimoire.GrimoireItems.register();
		com.github.ob_yekt.simpleskills.summoning.ShadowStaffItem.register();
		com.github.ob_yekt.simpleskills.summoning.LootBags.register();
		CrimsonBlightEffect.register();
		AbyssalKingItems.register();
		AbyssalKatanaItems.register();
		AbyssalSolidCaveFormationFeature.registerType();
		AbyssalDeadTreeFeature.registerType();
		CrimsonCrystalBiomePainterFeature.registerType();
		CrimsonCrystalSpireFeature.registerType();
		CrimsonCrystalHeartFeature.registerType();
		RuneMiningManager.register();
		RuneWorldgen.register();
		AbyssWorldgen.register();
		AetherialWorldgen.register();

		// Escudos de glowstone (itens); precisam existir antes do registro congelar.
		GlowstoneShields.register();
		// Runic Imbuement: Mesa de Runas e as runas de gravação.
		com.github.ob_yekt.simpleskills.imbuement.RunicTableContent.register();
		com.github.ob_yekt.simpleskills.imbuement.ImbuementItems.register();
		// O altar e sua essência precisam ser registrados antes da aba criativa e do freeze.
		CelestialAltarContent.register();
		OreGrinderContent.register();
		// Aba própria do SimpleSkills no criativo (depois que os itens existem).
		SimpleSkillsCreativeTab.register();

		GatheringSpeed.registerPayloads();
		ExcavatingManager.registerPayloads();
		FishingManager.registerPayloads();
		CelestialAltarManager.registerPayloads();
		AgilityManager.registerPayloads();
		RankTitleManager.registerPayloads();
		CraftingEquipmentManager.registerPayloads();
		KatanaStanceManager.registerPayloads();
		SkillOverviewManager.registerPayloads();
		AbyssLoreManager.registerPayloads();
		AbyssEntryTracker.registerPayloads();
		CrimsonBlightSync.registerPayloads();
		PrayerManager.registerPayloads();
		com.github.ob_yekt.simpleskills.imbuement.RunicImbuement.registerPayloads();
		SeraphicElytraBoostPayload.registerPayloads();
		com.github.ob_yekt.simpleskills.summoning.SummoningManager.registerPayloads();
		com.github.ob_yekt.simpleskills.summoning.WorldMobScaling.register();
		com.github.ob_yekt.simpleskills.summoning.WildMobPowers.register();
		PrayerVfxEntity.register();
		SimpleskillsCommands.registerCommands();
		IronmanManager.init();
		AttributeManager.registerPlayerEvents();
		LoreManager.initialize();
		ConfigManager.initialize();
		EquipmentArmorEnforcement.register();
		FishingNaturalSpawns.register();
		EventHandlers.registerAll();
		CrimsonCrystalCombat.register();
		CrimsonEquipmentCurseManager.register();
		DefenseWalkingXPManager.register();
		DefenseCombat.register();
		AgilityManager.register();
		CraftingEquipmentManager.register();
		KatanaStanceManager.register();
		com.github.ob_yekt.simpleskills.abyss.weapon.KatanaBladeWaveAbility.register();
		CelestialAltarManager.register();
		RankTitleManager.registerReceivers();
		SkillOverviewManager.registerReceivers();
		AbyssLoreManager.registerReceivers();
		AbyssEntryTracker.register();
		com.github.ob_yekt.simpleskills.advancements.RuneLegacyAdvancements.register();
		com.github.ob_yekt.simpleskills.imbuement.RunicImbuement.register();
		PrayerManager.registerReceivers();
		SeraphicElytraBoostPayload.registerReceivers();
		PrayerVisualEffects.register();
		com.github.ob_yekt.simpleskills.summoning.SummoningManager.register();
		GlowstoneShieldLight.register();
		BoneMealMastery.register();
		TreeFeller.register();
		ExcavatingManager.register();
		FishingManager.register();
		FishingFaunaSpawner.register();
		RuneInfusionNetworking.registerPayloads();
		PayloadTypeRegistry.clientboundPlay().register(RuneInfusionStatePayload.TYPE, RuneInfusionStatePayload.CODEC);
		RuneInfusionNetworking.registerReceivers();
		PlayerMinigamePrefs.registerPayloads();
		PlayerMinigamePrefs.registerReceivers();
		EquipmentSettingsNetworking.registerPayloads();
		EquipmentSettingsNetworking.registerReceivers();
		RuneInfusionMinigameRuntime.register();

		// Initialize database and setup server lifecycle hooks
		DatabaseManager db = DatabaseManager.getInstance();
		ServerLifecycleEvents.SERVER_STARTING.register(server -> {
			ConfigManager.initialize();
			db.initializeDatabase(server);
			LOGGER.info("Database and config initialized for server.");
		});

		// Equipment of other mods: found once every mod has registered its items and the tags are loaded,
		// and again after /reload, since datapacks can change the tags (O menu > Level > Other mods).
		ServerLifecycleEvents.SERVER_STARTED.register(server ->
				com.github.ob_yekt.simpleskills.managers.ModdedEquipment.scan());
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> {
			if (!success) return;
			com.github.ob_yekt.simpleskills.managers.ModdedEquipment.scan();
			EquipmentSettingsNetworking.broadcastModded(server, true);
		});

		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			PrayerLighting.clearAll();
			com.github.ob_yekt.simpleskills.imbuement.RunicLighting.clearAll();
			CrimsonColossusLighting.clearAll();
			GlowstoneShieldLight.clearAll();
			SeraphimArenaManager.clearAll();
		});

		// Fecha em SERVER_STOPPED, depois que o stopServer desconectou os jogadores.
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			com.github.ob_yekt.simpleskills.managers.ModdedEquipment.clear();
			db.close();
			LOGGER.info("Database connection closed on server stop.");
		});

		LOGGER.info("SimpleSkills mod initialized successfully!");
	}
}
