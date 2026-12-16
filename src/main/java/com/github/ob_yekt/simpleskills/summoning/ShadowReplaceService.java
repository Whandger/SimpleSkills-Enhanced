package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Skills;
import com.github.ob_yekt.simpleskills.managers.DatabaseManager;
import com.github.ob_yekt.simpleskills.managers.XPManager;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;

/**
 * Extracting a creature the player already owns adds a rank to that shadow; when the new creature differs
 * (level, rarity, stats or powers) the player chooses, on a comparison screen, which of the two the shadow keeps.
 * The offer lives on the server until answered, replaced by a newer one, or ten minutes old.
 */
public final class ShadowReplaceService {
    private static final long OFFER_LIFETIME_MS = 10 * 60 * 1000L;

    private record Offer(ShadowRecord candidate, long expiresAt) {}

    private static final Map<UUID, Offer> OFFERS = new HashMap<>();

    private ShadowReplaceService() {}

    static void offer(ServerPlayer player, ShadowRecord candidate) {
        OFFERS.put(player.getUUID(), new Offer(candidate, System.currentTimeMillis() + OFFER_LIFETIME_MS));
    }

    /** Opens the comparison screen for the pending offer, if the player still has one. */
    static void open(ServerPlayer player) {
        Offer offer = live(player);
        if (offer == null) return;
        String uuid = player.getStringUUID();
        ShadowRecord current = DatabaseManager.getInstance().getShadow(uuid, offer.candidate().mobId());
        if (current == null) {
            OFFERS.remove(player.getUUID());
            return;
        }
        // Both sides show the stored rank (the duplicate already added its own) and the player's Summoning level.
        ShadowRecord incoming = current.withSpecimen(offer.candidate());
        int summoningLevel = XPManager.getSkillLevel(uuid, Skills.SUMMONING);
        JsonObject json = new JsonObject();
        json.addProperty("mob", current.mobId());
        json.addProperty("rank", current.rank());
        json.add("current", specimenJson(current, summoningLevel));
        json.add("incoming", specimenJson(incoming, summoningLevel));
        ShadowExtractionService.send(player, SummoningScreenPayload.REPLACE, json.toString());
    }

    public static void handleAction(ServerPlayer player, SummoningActionPayload payload) {
        Offer offer = live(player);
        OFFERS.remove(player.getUUID());
        if (offer == null || !offer.candidate().mobId().equals(payload.id())) return;
        if (payload.action() != SummoningActionPayload.REPLACE_ACCEPT) {
            player.sendSystemMessage(Component.translatable("summoning.simpleskills.replace.kept_chat",
                    displayName(offer.candidate().mobId())), false);
            return;
        }
        DatabaseManager db = DatabaseManager.getInstance();
        String uuid = player.getStringUUID();
        ShadowRecord current = db.getShadow(uuid, offer.candidate().mobId());
        if (current == null) return;
        ShadowRecord swapped = current.withSpecimen(offer.candidate());
        db.replaceShadowSpecimen(uuid, swapped);
        ShadowSummonManager.refresh(player);
        player.sendSystemMessage(Component.translatable("summoning.simpleskills.replace.swapped_chat",
                displayName(swapped.mobId()), SummoningBalance.shadowLevel(swapped.mobLevel(), swapped.rank())), false);
    }

    private static Offer live(ServerPlayer player) {
        Offer offer = OFFERS.get(player.getUUID());
        if (offer != null && offer.expiresAt() < System.currentTimeMillis()) {
            OFFERS.remove(player.getUUID());
            return null;
        }
        return offer;
    }

    private static JsonObject specimenJson(ShadowRecord record, int summoningLevel) {
        Optional<EntityType<?>> type = Optional.ofNullable(Identifier.tryParse(record.mobId()))
                .flatMap(BuiltInRegistries.ENTITY_TYPE::getOptional);
        SummoningBalance.SummonStats stats = SummoningBalance.summonStats(summoningLevel, record,
                type.map(ShadowSummonManager::originalSpeed).orElse(0.25));
        JsonObject json = new JsonObject();
        json.addProperty("tier", record.tier());
        json.addProperty("mob_level", record.mobLevel());
        json.addProperty("shadow_level", SummoningBalance.shadowLevel(record.mobLevel(), record.rank()));
        json.addProperty("health", stats.maxHealth());
        json.addProperty("attack", stats.attackDamage());
        json.addProperty("armor", stats.armor());
        json.addProperty("power", record.power());
        json.addProperty("powers", record.powers());
        json.addProperty("spell", record.spell());
        return json;
    }

    private static Component displayName(String mobId) {
        return Optional.ofNullable(Identifier.tryParse(mobId)).flatMap(BuiltInRegistries.ENTITY_TYPE::getOptional)
                .map(EntityType::getDescription).orElse(Component.literal(mobId));
    }
}
