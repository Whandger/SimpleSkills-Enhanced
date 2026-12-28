package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.Skills;
import com.github.ob_yekt.simpleskills.managers.DatabaseManager;
import com.github.ob_yekt.simpleskills.managers.XPManager;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Optional;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

/**
 * The Shadow Extraction ritual. Server-authoritative: the client only asks for an attempt; the chance is
 * recomputed here from the player's current level and the aura's stored profile, rounded exactly as the
 * screen displays it, and rolled with the server random.
 */
public final class ShadowExtractionService {

    /** What a successful extraction granted (already applied when the cinematic starts). */
    public record Reward(String mobId, int xp, boolean isNew, int rank, ShadowTier tier, boolean upgraded,
                         int shadowLevel) {}

    private ShadowExtractionService() {}

    // =====================================================================================
    // Open / state
    // =====================================================================================

    public static void open(ServerPlayer player, ShadowAuraEntity aura) {
        if (!validate(player, aura, true)) return;
        send(player, SummoningScreenPayload.EXTRACTION, stateJson(player, aura, "open"));
    }

    private static boolean validate(ServerPlayer player, ShadowAuraEntity aura, boolean notify) {
        if (aura == null || aura.isRemoved() || aura.isResolved()) {
            send(player, SummoningScreenPayload.EXTRACTION_CLOSE, "{}");
            return false;
        }
        if (!aura.canBeUsedBy(player)) {
            if (notify) aura.denyNotOwner(player);
            return false;
        }
        double range = SummoningConfig.auraInteractRange;
        if (player.level() != aura.level() || player.distanceToSqr(aura) > range * range) {
            send(player, SummoningScreenPayload.EXTRACTION_CLOSE, "{}");
            return false;
        }
        return true;
    }

    private static MobProfile profileOf(ShadowAuraEntity aura) {
        EntityType<?> type = aura.mobType().orElse(net.minecraft.world.entity.EntityTypes.PIG);
        return MobPowerEvaluator.evaluate(type, aura.maxHealth(), aura.attack(), aura.tier(),
                aura.mobLevel(), aura.wildVariant());
    }

    private static String stateJson(ServerPlayer player, ShadowAuraEntity aura, String event) {
        int level = XPManager.getSkillLevel(player.getStringUUID(), Skills.SUMMONING);
        MobProfile profile = profileOf(aura);
        int used = aura.attemptsUsed();
        SummoningBalance.Chance chance = SummoningBalance.extractionChance(level, profile, used);

        JsonObject json = new JsonObject();
        json.addProperty("event", event);
        json.addProperty("entity", aura.getId());
        json.addProperty("mob", aura.mobId());
        json.addProperty("tier", profile.tier().id());
        json.addProperty("level", level);
        json.addProperty("chance", SummoningBalance.displayRounded(chance.value()));
        json.addProperty("attempt", Math.min(SummoningConfig.extractionMaxAttempts, used + 1));
        json.addProperty("attempts_used", used);
        json.addProperty("max_attempts", SummoningConfig.extractionMaxAttempts);
        json.addProperty("health", profile.maxHealth());
        json.addProperty("attack", profile.attack());
        json.addProperty("power", profile.power());
        json.addProperty("boss", profile.boss());
        json.addProperty("elite", profile.elite());
        json.addProperty("difficulty", profile.difficulty());
        json.addProperty("mob_level", profile.mobLevel());
        json.addProperty("wild_variant", profile.wildVariant());
        json.addProperty("shadow_level", SummoningBalance.shadowLevel(profile.mobLevel(), 0));
        ShadowRecord owned = DatabaseManager.getInstance().getShadow(player.getStringUUID(), aura.mobId());
        json.addProperty("xp", owned == null ? SummoningBalance.absorptionXp(profile) : SummoningBalance.duplicateXp(profile));
        json.addProperty("owned", owned != null);
        if (owned != null) {
            // A different creature lets the player choose, after the ritual, which of the two the shadow keeps.
            json.addProperty("owned_mob_level", owned.mobLevel());
            json.addProperty("replaces_owned", !candidate(aura, profile, level).sameSpecimen(owned));
        }
        json.addProperty("failure_penalty", level >= SummoningConfig.milestoneResonantRitual
                ? SummoningConfig.extractionFailureBonusResonant : SummoningConfig.extractionFailureBonus);
        json.addProperty("life", aura.remainingLifeTicks());
        JsonArray modifiers = new JsonArray();
        for (SummoningBalance.Modifier modifier : chance.modifiers()) {
            JsonObject m = new JsonObject();
            m.addProperty("key", modifier.key());
            m.addProperty("value", modifier.value());
            modifiers.add(m);
        }
        json.add("modifiers", modifiers);
        return json.toString();
    }

    // =====================================================================================
    // Attempt
    // =====================================================================================

    public static void handleAction(ServerPlayer player, SummoningActionPayload payload) {
        Entity entity = player.level().getEntity(payload.entityId());
        if (!(entity instanceof ShadowAuraEntity aura)) {
            send(player, SummoningScreenPayload.EXTRACTION_CLOSE, "{}");
            return;
        }
        if (payload.action() == SummoningActionPayload.EXTRACT_ATTEMPT) {
            attempt(player, aura);
        }
    }

    private static void attempt(ServerPlayer player, ShadowAuraEntity aura) {
        if (!validate(player, aura, true)) return;
        if (aura.isBusy()) return;                       // animation of the previous attempt still playing
        int used = aura.attemptsUsed();
        int max = SummoningConfig.extractionMaxAttempts;
        if (used >= max) return;

        ServerLevel level = (ServerLevel) aura.level();
        String uuid = player.getStringUUID();
        int summoningLevel = XPManager.getSkillLevel(uuid, Skills.SUMMONING);
        MobProfile profile = profileOf(aura);
        double chance = SummoningBalance.displayRounded(SummoningBalance.extractionChance(summoningLevel, profile, used).value());
        boolean success = level.getRandom().nextDouble() < chance;

        if (success) {
            Reward reward;
            try {
                reward = grant(player, aura, profile, summoningLevel);
            } catch (RuntimeException e) {
                Simpleskills.LOGGER.error("Failed to store extracted shadow {} for {}", aura.mobId(), player.getName().getString(), e);
                player.sendSystemMessage(Component.translatable("summoning.simpleskills.extraction.error"), false);
                return;
            }
            aura.markSucceeded(player, reward);
            send(player, SummoningScreenPayload.EXTRACTION_CLOSE, "{\"event\":\"success\"}");
            return;
        }

        boolean exhausted = used + 1 >= max;
        aura.markFailed(exhausted);
        if (exhausted) {
            level.playSound(null, aura.getX(), aura.getY(), aura.getZ(), SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(),
                    SoundSource.PLAYERS, 1.0F, 0.5F);
            level.playSound(null, aura.getX(), aura.getY(), aura.getZ(), SoundEvents.SOUL_ESCAPE.value(),
                    SoundSource.PLAYERS, 1.4F, 0.4F);
            send(player, SummoningScreenPayload.EXTRACTION, stateJson(player, aura, "dissipated"));
        } else {
            level.playSound(null, aura.getX(), aura.getY(), aura.getZ(), SoundEvents.FIRE_EXTINGUISH,
                    SoundSource.PLAYERS, 0.8F, 0.6F);
            level.playSound(null, aura.getX(), aura.getY(), aura.getZ(), SoundEvents.ILLUSIONER_CAST_SPELL,
                    SoundSource.PLAYERS, 0.6F, 0.5F);
            send(player, SummoningScreenPayload.EXTRACTION, stateJson(player, aura, "failed"));
        }
    }

    /** Applies the reward once, at roll time, so a crash or reload during the cinematic can never lose or duplicate it. */
    private static Reward grant(ServerPlayer player, ShadowAuraEntity aura, MobProfile profile, int summoningLevel) {
        String uuid = player.getStringUUID();
        DatabaseManager db = DatabaseManager.getInstance();
        ShadowRecord record = candidate(aura, profile, summoningLevel);
        ShadowRecord before = db.getShadow(uuid, aura.mobId());
        // A duplicate only adds a rank; the swap screen (after the cinematic) asks which creature to keep.
        boolean upgraded = false;
        boolean isNew = db.addOrAbsorbShadow(uuid, record, SummoningConfig.maxShadowRank);
        if (before != null && !record.sameSpecimen(before)) ShadowReplaceService.offer(player, record);
        int xp = isNew ? SummoningBalance.absorptionXp(profile) : SummoningBalance.duplicateXp(profile);
        XPManager.addXPWithoutGainNotification(player, Skills.SUMMONING, xp);
        ShadowRecord stored = db.getShadow(uuid, aura.mobId());
        int rank = stored == null ? 0 : stored.rank();
        int shadowLevel = stored == null ? SummoningBalance.shadowLevel(profile.mobLevel(), 0)
                : SummoningBalance.shadowLevel(stored.mobLevel(), stored.rank());
        // First shadow ever: equip it automatically so the player can summon right away.
        if (isNew && db.getEquippedShadow(uuid) == null) {
            db.setEquippedShadow(uuid, aura.mobId());
        }
        com.github.ob_yekt.simpleskills.advancements.RuneLegacyAdvancements.onShadowExtracted(player, profile.tier());
        return new Reward(aura.mobId(), xp, isNew, rank, profile.tier(), upgraded, shadowLevel);
    }

    /** The shadow this aura would become, before it is merged with an existing one. */
    private static ShadowRecord candidate(ShadowAuraEntity aura, MobProfile profile, int summoningLevel) {
        return new ShadowRecord(aura.mobId(), ShadowAppearance.VOID.id(), profile.power(),
                profile.maxHealth(), profile.attack(), profile.tier().id(), profile.mobLevel(), profile.wildVariant(),
                summoningLevel, System.currentTimeMillis(), 0, 0, aura.wildPowers(), aura.wildSpell());
    }

    static void announce(ServerPlayer player, Reward reward) {
        if (ServerPlayNetworking.canSend(player, ShadowExtractedPayload.TYPE)) {
            ServerPlayNetworking.send(player, new ShadowExtractedPayload(reward.mobId(), reward.xp(), reward.isNew(),
                    reward.rank(), reward.tier().ordinal(), reward.upgraded(), reward.shadowLevel()));
        }
        Optional<EntityType<?>> type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                .getOptional(net.minecraft.resources.Identifier.tryParse(reward.mobId()));
        Component name = type.map(EntityType::getDescription).orElse(Component.literal(reward.mobId()));
        if (reward.upgraded()) {
            player.sendSystemMessage(Component.translatable("summoning.simpleskills.extraction.upgraded_chat",
                    name, reward.shadowLevel(), reward.xp(), reward.rank()), false);
            return;
        }
        player.sendSystemMessage(Component.translatable(reward.isNew()
                ? "summoning.simpleskills.extraction.new_chat" : "summoning.simpleskills.extraction.duplicate_chat",
                name, reward.xp(), reward.rank()), false);
        ShadowReplaceService.open(player);
    }

    static void send(ServerPlayer player, int kind, String json) {
        if (ServerPlayNetworking.canSend(player, SummoningScreenPayload.TYPE)) {
            ServerPlayNetworking.send(player, new SummoningScreenPayload(kind, json));
        }
    }
}
