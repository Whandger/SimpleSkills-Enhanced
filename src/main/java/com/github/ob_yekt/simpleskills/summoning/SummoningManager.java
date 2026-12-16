package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.Skills;
import com.github.ob_yekt.simpleskills.managers.DatabaseManager;
import com.github.ob_yekt.simpleskills.managers.XPManager;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.monster.Enemy;

/** Wires the Summoning profession into the game: events, networking and the Grimoire snapshot. */
public final class SummoningManager {
    /** Entity tag (persistent) put on mobs created by monster / trial spawners. */
    public static final String SPAWNER_TAG = "simpleskills.spawner_origin";

    /** Per owner, per victim type: kills inside the decay window (anti-farming). */
    private static final Map<UUID, Map<EntityType<?>, KillWindow>> KILL_WINDOWS = new HashMap<>();
    /** Health already credited for hit XP, per victim (weak: forgotten when the creature unloads). */
    private static final Map<LivingEntity, Double> HIT_CREDIT = new java.util.WeakHashMap<>();
    /** Fractions of hit XP carried over to the next hit, per owner. */
    private static final Map<UUID, Double> HIT_XP_REMAINDER = new HashMap<>();
    private static int totalCollectable = -1;
    private static java.util.LinkedHashMap<EntityType<?>, Integer> recommended;

    private record KillWindow(long start, int count) {}

    private SummoningManager() {}

    public static void registerEntities() {
        ShadowAuraEntity.register();
        ShadowSummonEntity.register();
    }

    public static void registerPayloads() {
        PayloadTypeRegistry.serverboundPlay().register(SummoningActionPayload.TYPE, SummoningActionPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SummoningScreenPayload.TYPE, SummoningScreenPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ShadowExtractedPayload.TYPE, ShadowExtractedPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SummonStatusPayload.TYPE, SummonStatusPayload.CODEC);
    }

    public static void register() {
        SummoningConfig.load();
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            SummoningConfig.load();
            totalCollectable = -1;
            recommended = null;
        });
        ServerTickEvents.END_SERVER_TICK.register(ShadowSummonManager::tickLegions);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            ShadowSummonManager.clearAll();
            KILL_WINDOWS.clear();
            HIT_CREDIT.clear();
            HIT_XP_REMAINDER.clear();
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ShadowSummonManager.onDisconnect(handler.player);
            KILL_WINDOWS.remove(handler.player.getUUID());
            HIT_XP_REMAINDER.remove(handler.player.getUUID());
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                server.execute(() -> ShadowSummonManager.sendStatus(handler.player)));
        ServerLivingEntityEvents.AFTER_DAMAGE.register(SummoningManager::onAfterDamage);
        ServerLivingEntityEvents.AFTER_DEATH.register(SummoningManager::onDeath);

        ServerPlayNetworking.registerGlobalReceiver(SummoningActionPayload.TYPE, (payload, context) ->
                context.server().execute(() -> handleAction(context.player(), payload)));
    }

    // =====================================================================================
    // Deaths: aura drops and shadow combat XP
    // =====================================================================================

    private static void onDeath(LivingEntity victim, DamageSource source) {
        if (!(victim.level() instanceof ServerLevel level)) return;
        if (victim instanceof ShadowSummonAccess access && access.simpleskills$isShadowSummon()) {
            if (victim instanceof Mob mob && !(victim instanceof ShadowSummonEntity)) {
                ShadowSummonManager.onShadowDestroyed(mob);
            }
            return;
        }
        // Summons off (O menu > Summons): kills drop no Shadow Auras.
        if (!com.github.ob_yekt.simpleskills.managers.ConfigManager.isSummonsEnabled()) return;
        if (!MobPowerEvaluator.isEligible(victim)) return;
        try {
            // The aura chance is the same however the creature dies: a weapon, a spell, the player's shadow,
            // or a burn / poison / fall that followed their hit. When the final blow has no attacker of its
            // own, credit whoever hurt the creature last, the same rule vanilla uses for player loot.
            Entity killer = source.getEntity();
            if (!(killer instanceof ServerPlayer) && !(killer instanceof ShadowSummonAccess killerSummon
                    && killerSummon.simpleskills$isShadowSummon())) {
                LivingEntity credit = victim.getKillCredit();
                if (credit != null) killer = credit;
            }
            ServerPlayer player = null;
            Mob shadow = null;
            if (killer instanceof ServerPlayer serverPlayer) {
                player = serverPlayer;
            } else if (killer instanceof Mob mob && mob instanceof ShadowSummonAccess summon
                    && summon.simpleskills$isShadowSummon()) {
                shadow = mob;
                player = summon.simpleskills$ownerPlayer();
            }
            if (player == null) return;

            MobProfile profile = MobPowerEvaluator.evaluate(victim);
            boolean fromSpawner = victim.entityTags().contains(SPAWNER_TAG);
            if (shadow != null) awardCombatXp(player, shadow, victim, profile, fromSpawner);
            rollAura(level, player, victim, profile, shadow != null, fromSpawner);
        } catch (RuntimeException e) {
            Simpleskills.LOGGER.error("Summoning death handling failed for {}", victim.getType(), e);
        }
    }

    private static void rollAura(ServerLevel level, ServerPlayer player, LivingEntity victim, MobProfile profile,
                                 boolean byShadow, boolean fromSpawner) {
        int summoningLevel = XPManager.getSkillLevel(player.getStringUUID(), Skills.SUMMONING);
        double chance = SummoningBalance.auraDropChance(summoningLevel, profile, byShadow, fromSpawner).value();
        if (level.getRandom().nextDouble() >= chance) return;

        ShadowAuraEntity aura = ShadowAuraEntity.create(level, victim.position(), victim.getType(), profile,
                player.getUUID(), SummoningBalance.auraLifetimeTicks(summoningLevel));
        if (victim instanceof Mob mob) aura.setWildPowers(WildMobPowers.powers(mob), WildMobPowers.spellOrdinal(mob));
        level.addFreshEntity(aura);
        level.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.SCULK_SHRIEKER_SHRIEK,
                SoundSource.PLAYERS, 0.45F, 1.8F);
        level.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, 1.2F, 0.5F);
        ShadowAuraEntity.burst(level, victim.position().add(0, 0.6, 0), 30, 0.4);
        player.sendSystemMessage(Component.translatable("summoning.simpleskills.aura.dropped",
                victim.getType().getDescription()).withStyle(style -> style.withColor(0xB98CFF)), true);
    }

    private static void awardCombatXp(ServerPlayer owner, Mob shadow, LivingEntity victim,
                                      MobProfile profile, boolean fromSpawner) {
        double multiplier = combatMultiplier(owner, victim.getType(), fromSpawner, true);
        int xp = (int) Math.round(SummoningBalance.combatXp(profile) * multiplier);
        if (xp > 0) XPManager.addXPWithActionbarNotification(owner, Skills.SUMMONING, xp);
        HIT_CREDIT.remove(victim);
        DatabaseManager.getInstance().incrementShadowKills(owner.getStringUUID(),
                ((ShadowSummonAccess) shadow).simpleskills$mobId());
    }

    /**
     * Anti-farm multiplier shared by hit and kill XP: repeated kills of one creature type inside the decay
     * window give less, and spawner creatures give {@code spawnerCombatXpMultiplier}.
     */
    private static double combatMultiplier(ServerPlayer owner, EntityType<?> type, boolean fromSpawner, boolean countKill) {
        long now = owner.level().getServer().getTickCount();
        Map<EntityType<?>, KillWindow> windows = KILL_WINDOWS.computeIfAbsent(owner.getUUID(), k -> new HashMap<>());
        KillWindow window = windows.get(type);
        long windowTicks = SummoningConfig.combatDecayWindowSeconds * 20L;
        if (window == null || now - window.start() > windowTicks) window = new KillWindow(now, 0);
        if (countKill) {
            window = new KillWindow(window.start(), window.count() + 1);
            windows.put(type, window);
        }
        double multiplier = 1.0;
        int over = window.count() - SummoningConfig.combatDecayFreeKills;
        if (over > 0) multiplier = Math.max(SummoningConfig.combatDecayFloor, 1.0 - over * SummoningConfig.combatDecayPerKill);
        if (fromSpawner) multiplier *= SummoningConfig.spawnerCombatXpMultiplier;
        return multiplier;
    }

    /**
     * Unified post-damage handler for ALL shadow summons (native mobs and ShadowSummonEntity,
     * melee, ranged, and power hits): applies lifesteal and awards per-hit Summoning XP.
     */
    private static void onAfterDamage(LivingEntity victim, DamageSource source,
                                      float baseDamageTaken, float damageTaken, boolean blocked) {
        if (blocked || damageTaken <= 0.0F || !(victim.level() instanceof ServerLevel)) return;
        Entity attacker = source.getEntity();
        Mob mob = null;
        ShadowSummonAccess shadow = null;
        if (attacker instanceof Mob m && attacker instanceof ShadowSummonAccess s && s.simpleskills$isShadowSummon()) {
            mob = m;
            shadow = s;
        } else {
            Entity direct = source.getDirectEntity();
            if (direct instanceof Mob m && direct instanceof ShadowSummonAccess s && s.simpleskills$isShadowSummon()) {
                mob = m;
                shadow = s;
            }
        }
        if (mob == null || shadow == null) return;
        if (shadow.simpleskills$lifesteal()) {
            mob.heal((float) (damageTaken * SummoningConfig.lifestealFraction));
        }
        onShadowHit(shadow, victim, damageTaken);
    }

    /**
     * Summoning XP for every hit a shadow lands: {@code combatHitXpPerDamage} per point of health actually
     * removed, under the same anti-farm rules as kill XP. Each creature yields hit XP for at most
     * {@code combatHitXpCreditCap} times its max health, so healing creatures cannot be farmed.
     */
    public static void onShadowHit(ShadowSummonAccess shadowAccess, LivingEntity victim, float dealt) {
        if (dealt <= 0.0F || !(victim.level() instanceof ServerLevel)) return;
        ServerPlayer owner = shadowAccess.simpleskills$ownerPlayer();
        if (owner == null || !MobPowerEvaluator.isEligible(victim)) return;
        try {
            double cap = victim.getMaxHealth() * SummoningConfig.combatHitXpCreditCap;
            double credited = HIT_CREDIT.getOrDefault(victim, 0.0);
            double counted = Math.min(dealt, Math.max(0.0, cap - credited));
            if (counted <= 0.0) return;
            HIT_CREDIT.put(victim, credited + counted);

            boolean fromSpawner = victim.entityTags().contains(SPAWNER_TAG);
            MobProfile victimProfile = MobPowerEvaluator.evaluate(victim);
            double powerMultiplier = 1.0 + Math.min(
                    Math.max(0.0, SummoningConfig.combatHitXpPowerMaxBonus),
                    victimProfile.power() / Math.max(1.0, SummoningConfig.combatHitXpPowerScaleDivisor));
            double xp = counted * SummoningConfig.combatHitXpPerDamage
                    * powerMultiplier
                    * combatMultiplier(owner, victim.getType(), fromSpawner, false);
            double total = xp + HIT_XP_REMAINDER.getOrDefault(owner.getUUID(), 0.0);
            int whole = (int) total;
            HIT_XP_REMAINDER.put(owner.getUUID(), total - whole);
            if (whole > 0) XPManager.addXPWithActionbarNotification(owner, Skills.SUMMONING, whole);
        } catch (RuntimeException e) {
            Simpleskills.LOGGER.error("Summoning hit XP failed for {}", victim.getType(), e);
        }
    }

    // =====================================================================================
    // Actions
    // =====================================================================================

    private static void handleAction(ServerPlayer player, SummoningActionPayload payload) {
        if (player == null) return;
        if (!com.github.ob_yekt.simpleskills.managers.ConfigManager.isSummonsEnabled()) {
            player.sendSystemMessage(Component.translatable("summoning.simpleskills.disabled"), true);
            return;
        }
        try {
            switch (payload.action()) {
                case SummoningActionPayload.EXTRACT_ATTEMPT, SummoningActionPayload.EXTRACT_CANCEL ->
                        ShadowExtractionService.handleAction(player, payload);
                case SummoningActionPayload.GRIMOIRE_OPEN -> sendGrimoire(player);
                case SummoningActionPayload.EQUIP -> {
                    if (DatabaseManager.getInstance().getShadow(player.getStringUUID(), payload.id()) != null) {
                        DatabaseManager.getInstance().setEquippedShadow(player.getStringUUID(), payload.id());
                        ShadowSummonManager.refresh(player);
                    }
                    sendGrimoire(player);
                }
                case SummoningActionPayload.UNEQUIP -> {
                    DatabaseManager.getInstance().setEquippedShadow(player.getStringUUID(), null);
                    ShadowSummonManager.refresh(player);
                    sendGrimoire(player);
                }
                case SummoningActionPayload.APPEARANCE -> {
                    setAppearance(player, payload.id(), payload.value());
                    sendGrimoire(player);
                }
                case SummoningActionPayload.STAFF_GEM -> ShadowStaffItem.setGem(player.getMainHandItem(), payload.value());
                case SummoningActionPayload.STAFF_USE -> ShadowCommands.use(player, payload.entityId());
                case SummoningActionPayload.STAFF_SUMMON -> {
                    if (ShadowStaffItem.isStaff(player.getMainHandItem())) ShadowSummonManager.toggle(player);
                }
                case SummoningActionPayload.REPLACE_ACCEPT, SummoningActionPayload.REPLACE_KEEP ->
                        ShadowReplaceService.handleAction(player, payload);
                case SummoningActionPayload.SUMMON_TOGGLE -> {
                    if (payload.value() == 2) ShadowSummonManager.toggleOrRecall(player);
                    else ShadowSummonManager.toggle(player);
                    if (payload.value() == 1) sendGrimoire(player);
                }
                default -> { }
            }
        } catch (RuntimeException e) {
            Simpleskills.LOGGER.error("Summoning action {} failed for {}", payload.action(), player.getName().getString(), e);
        }
    }

    private static void setAppearance(ServerPlayer player, String mobId, int ordinal) {
        String uuid = player.getStringUUID();
        DatabaseManager db = DatabaseManager.getInstance();
        if (db.getShadow(uuid, mobId) == null) return;
        ShadowAppearance appearance = ShadowAppearance.byOrdinal(ordinal);
        int level = XPManager.getSkillLevel(uuid, Skills.SUMMONING);
        if (level < appearance.unlockLevel()) {
            player.sendSystemMessage(Component.translatable("summoning.simpleskills.appearance.locked",
                    Component.translatable(appearance.translationKey()), appearance.unlockLevel()), true);
            return;
        }
        db.setShadowAppearance(uuid, mobId, appearance.id());
        ShadowSummonManager.refresh(player);
    }

    // =====================================================================================
    // Grimoire snapshot
    // =====================================================================================

    public static void sendGrimoire(ServerPlayer player) {
        if (!ServerPlayNetworking.canSend(player, SummoningScreenPayload.TYPE)) return;
        ShadowExtractionService.send(player, SummoningScreenPayload.GRIMOIRE, grimoireJson(player));
    }

    private static String grimoireJson(ServerPlayer player) {
        String uuid = player.getStringUUID();
        DatabaseManager db = DatabaseManager.getInstance();
        db.ensurePlayerInitialized(uuid);
        DatabaseManager.SkillData skill = db.getAllSkills(uuid)
                .getOrDefault(Skills.SUMMONING.getId(), new DatabaseManager.SkillData(0, 1));
        int level = skill.level();

        JsonObject root = new JsonObject();
        root.addProperty("level", level);
        root.addProperty("xp", skill.xp());
        root.addProperty("xp_level", XPManager.getExperienceForLevel(level));
        root.addProperty("xp_next", level >= SummoningBalance.MAX_LEVEL ? -1 : XPManager.getExperienceForLevel(level + 1));
        String equipped = db.getEquippedShadow(uuid);
        root.addProperty("equipped", equipped == null ? "" : equipped);
        Optional<Mob> active = ShadowSummonManager.active(player);
        root.addProperty("active", active.map(entity -> ((ShadowSummonAccess) entity).simpleskills$mobId()).orElse(""));
        root.addProperty("total_collectable", totalCollectable());
        root.addProperty("cooldown_seconds", SummoningBalance.summonCooldownTicks(level) / 20);
        root.addProperty("max_rank", SummoningConfig.maxShadowRank);
        root.addProperty("stat_scale", SummoningBalance.statScale(level, 0));

        JsonArray shadows = new JsonArray();
        List<ShadowRecord> records = db.getShadows(uuid);
        for (ShadowRecord record : records) {
            JsonObject s = new JsonObject();
            s.addProperty("mob", record.mobId());
            s.addProperty("appearance", ShadowAppearance.byId(record.appearance()).id());
            s.addProperty("tier", ShadowTier.byId(record.tier()).id());
            s.addProperty("mob_level", record.mobLevel());
            s.addProperty("power", record.power());
            s.addProperty("health", record.maxHealth());
            s.addProperty("attack", record.attack());
            s.addProperty("kills", record.kills());
            s.addProperty("rank", record.rank());
            s.addProperty("captured_level", record.capturedLevel());
            Identifier id = Identifier.tryParse(record.mobId());
            Optional<EntityType<?>> type = id == null ? Optional.empty() : BuiltInRegistries.ENTITY_TYPE.getOptional(id);
            s.addProperty("available", type.isPresent());
            double baseSpeed = type.map(ShadowSummonManager::originalSpeed).orElse(0.25);
            SummoningBalance.SummonStats stats = SummoningBalance.summonStats(level, record, baseSpeed);
            s.addProperty("level", SummoningBalance.shadowLevel(record.mobLevel(), record.rank()));
            s.addProperty("spd", baseSpeed > 0 ? stats.movementSpeed() / baseSpeed : 1.0);
            s.addProperty("hp", stats.maxHealth());
            s.addProperty("dmg", stats.attackDamage());
            s.addProperty("powers", record.powers());
            s.addProperty("spell", record.spell());
            s.addProperty("movement", type.map(t -> SummoningTags.movement(t).name().toLowerCase(java.util.Locale.ROOT)).orElse("walk"));
            shadows.add(s);
        }
        root.add("shadows", shadows);

        // Undiscovered creatures: only their recommended level is sent (the grimoire shows "???" cards).
        java.util.Set<String> owned = new java.util.HashSet<>();
        for (ShadowRecord record : records) owned.add(record.mobId());
        JsonArray locked = new JsonArray();
        for (java.util.Map.Entry<EntityType<?>, Integer> entry : recommendedLevels().entrySet()) {
            if (!owned.contains(EntityType.getKey(entry.getKey()).toString())) locked.add(entry.getValue());
        }
        root.add("locked", locked);

        JsonArray appearances = new JsonArray();
        for (ShadowAppearance appearance : ShadowAppearance.values()) {
            JsonObject a = new JsonObject();
            a.addProperty("id", appearance.id());
            a.addProperty("unlock", appearance.unlockLevel());
            appearances.add(a);
        }
        root.add("appearances", appearances);

        JsonArray milestones = new JsonArray();
        for (SummoningBalance.Milestone milestone : SummoningBalance.milestones()) {
            JsonObject m = new JsonObject();
            m.addProperty("level", milestone.level());
            m.addProperty("key", milestone.key());
            milestones.add(m);
        }
        root.add("milestones", milestones);
        return root.toString();
    }

    /** Number of creature types that can become shadows (living mobs, not excluded). */
    private static int totalCollectable() {
        if (totalCollectable >= 0) return totalCollectable;
        totalCollectable = recommendedLevels().size();
        return totalCollectable;
    }

    private static boolean collectable(EntityType<?> type) {
        if (type == ShadowSummonEntity.TYPE || type == net.minecraft.world.entity.EntityTypes.PLAYER
                || type == net.minecraft.world.entity.EntityTypes.ARMOR_STAND) return false;
        if (type.builtInRegistryHolder().is(SummoningTags.EXCLUDED)) return false;
        return DefaultAttributes.hasSupplier(type);
    }

    /**
     * Every collectable creature with its recommended Summoning level (sorted ascending), from its default
     * attributes. Computed once per server start.
     */
    @SuppressWarnings("unchecked")
    private static java.util.LinkedHashMap<EntityType<?>, Integer> recommendedLevels() {
        if (recommended != null) return recommended;
        List<java.util.Map.Entry<EntityType<?>, Integer>> entries = new java.util.ArrayList<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (!collectable(type)) continue;
            try {
                net.minecraft.world.entity.ai.attributes.AttributeSupplier supplier =
                        DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) type);
                double health = supplier.hasAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH)
                        ? supplier.getBaseValue(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH) : 10.0;
                double attack = supplier.hasAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)
                        ? supplier.getBaseValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) : 0.0;
                if (attack <= 0.0 && type.getCategory() == net.minecraft.world.entity.MobCategory.MONSTER) attack = 4.0;
                MobProfile profile = MobPowerEvaluator.evaluate(type, Math.max(1.0, health), attack);
                entries.add(java.util.Map.entry(type, SummoningBalance.recommendedLevel(profile)));
            } catch (RuntimeException e) {
                entries.add(java.util.Map.entry(type, 1));
            }
        }
        entries.sort(java.util.Map.Entry.comparingByValue());
        java.util.LinkedHashMap<EntityType<?>, Integer> map = new java.util.LinkedHashMap<>();
        for (java.util.Map.Entry<EntityType<?>, Integer> e : entries) map.put(e.getKey(), e.getValue());
        recommended = map;
        return map;
    }

    /** Skills Overview (K menu) data for the Summoning card, computed with the server's config. */
    public static JsonObject overviewJson(int level) {
        JsonObject json = new JsonObject();
        int safe = SummoningBalance.clampLevel(level);
        json.addProperty("aura_bonus", safe * SummoningConfig.auraLevelBonusPerLevel);
        json.addProperty("extraction_bonus", safe * SummoningConfig.extractionLevelBonusPerLevel);
        json.addProperty("stat_scale", SummoningBalance.statScale(safe, 0));
        json.addProperty("cooldown_seconds", SummoningBalance.summonCooldownTicks(safe) / 20.0);
        JsonArray milestones = new JsonArray();
        for (SummoningBalance.Milestone milestone : SummoningBalance.milestones()) {
            JsonObject m = new JsonObject();
            m.addProperty("level", milestone.level());
            m.addProperty("key", milestone.key());
            milestones.add(m);
        }
        json.add("milestones", milestones);
        return json;
    }
}
