package com.github.ob_yekt.simpleskills.imbuement;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/** Client copy of the server's rune state: cooldowns, selection per sword and the last activation. */
public final class RunicClientState {
    /** cooldown key (per engraved rune slot on a sword) to {endMs on the client clock, totalMs}. */
    private static final Map<String, long[]> COOLDOWNS = new HashMap<>();
    private static final Map<String, Integer> SELECTION = new HashMap<>();
    private static String activatedKey = "";
    private static String activatedType = "";
    private static long activatedAt;
    private static boolean enabled = true;
    private static int lapisCost = 3;
    private static int xpLevelCost = 3;
    /** The player's Smithing level, as the server last sent it. */
    private static int smithingLevel = 1;

    private RunicClientState() {}

    public static void accept(RunicStatePayload payload) {
        if (payload == null || payload.json() == null) return;
        try {
            JsonObject root = JsonParser.parseString(payload.json()).getAsJsonObject();
            long now = Util.getMillis();
            if (root.has("slots") && root.get("slots").isJsonArray()) {
                JsonArray array = root.getAsJsonArray("slots");
                int[] table = new int[array.size()];
                for (int i = 0; i < array.size(); i++) table[i] = array.get(i).getAsInt();
                SwordRunes.setSlotTable(table);
            }
            if (root.has("sel") && root.get("sel").isJsonObject()) {
                SELECTION.clear();
                for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("sel").entrySet()) {
                    SELECTION.put(entry.getKey(), entry.getValue().getAsInt());
                }
            }
            if (root.has("cd") && root.get("cd").isJsonObject()) {
                COOLDOWNS.clear();
                for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("cd").entrySet()) {
                    JsonArray value = entry.getValue().getAsJsonArray();
                    long remaining = Math.max(0L, Math.min(3_600_000L, value.get(0).getAsLong()));
                    long total = Math.max(remaining, Math.min(3_600_000L, value.get(1).getAsLong()));
                    COOLDOWNS.put(entry.getKey(), new long[]{now + remaining, Math.max(1L, total)});
                }
            }
            if (root.has("act")) {
                activatedKey = root.get("act").getAsString();
                activatedType = root.has("act_type") ? root.get("act_type").getAsString() : activatedKey;
                activatedAt = now;
            }
            if (root.has("enabled")) enabled = root.get("enabled").getAsBoolean();
            if (root.has("cost") && root.get("cost").isJsonArray() && root.getAsJsonArray("cost").size() >= 2) {
                lapisCost = Math.max(0, root.getAsJsonArray("cost").get(0).getAsInt());
                xpLevelCost = Math.max(0, root.getAsJsonArray("cost").get(1).getAsInt());
            }
            if (root.has("smith")) smithingLevel = Math.max(0, root.get("smith").getAsInt());
            if (root.has("tuning") && root.get("tuning").isJsonObject()) {
                RunicTuning.setSynced(RunicTuning.fromJson(root.getAsJsonObject("tuning")));
            }
        } catch (RuntimeException ignored) {
            // A malformed state is ignored; the next sync replaces it.
        }
    }

    public static void clear() {
        COOLDOWNS.clear();
        SELECTION.clear();
        activatedKey = "";
        activatedType = "";
        activatedAt = 0L;
        enabled = true;
        smithingLevel = 1;
        RunicTuning.setSynced(null);
    }

    public static boolean enabled() {
        return enabled;
    }

    /** Selected slot for the sword, mirroring the server's rule (first filled slot by default). */
    public static int selectedSlot(ItemStack sword) {
        List<Integer> filled = SwordRunes.filledSlots(sword);
        if (filled.isEmpty()) return -1;
        Integer stored = SELECTION.get(SwordRunes.swordId(sword));
        return stored != null && filled.contains(stored) ? stored : filled.get(0);
    }

    public static long remainingMs(ItemStack sword, int slot) {
        return remainingMs(SwordRunes.cooldownKey(sword, slot));
    }

    public static long remainingMs(String key) {
        long[] cooldown = key == null || key.isEmpty() ? null : COOLDOWNS.get(key);
        return cooldown == null ? 0L : Math.max(0L, cooldown[0] - Util.getMillis());
    }

    public static long totalMs(ItemStack sword, int slot) {
        return totalMs(SwordRunes.cooldownKey(sword, slot));
    }

    public static long totalMs(String key) {
        long[] cooldown = key == null || key.isEmpty() ? null : COOLDOWNS.get(key);
        return cooldown == null ? 1L : cooldown[1];
    }

    /** Milliseconds since the cooldown of this rune ended, or -1 when it never ran or is still running. */
    public static long msSinceReady(String key) {
        long[] cooldown = key == null || key.isEmpty() ? null : COOLDOWNS.get(key);
        if (cooldown == null) return -1L;
        long since = Util.getMillis() - cooldown[0];
        return since >= 0L ? since : -1L;
    }

    /** Changes every time a rune is activated (used to fire one burst per activation). */
    public static String activationKey() {
        return activatedKey.isEmpty() ? "" : activatedKey + "@" + activatedAt;
    }

    public static RuneType lastActivated() {
        return activatedType.isEmpty() ? null : RuneType.byId(activatedType);
    }

    public static int smithingLevel() {
        return smithingLevel;
    }

    public static int lapisCost() {
        return lapisCost;
    }

    public static int xpLevelCost() {
        return xpLevelCost;
    }

    /** Milliseconds since this engraved rune was activated, or -1. */
    public static long msSinceActivated(String key) {
        if (key == null || key.isEmpty() || !key.equals(activatedKey)) return -1L;
        return Util.getMillis() - activatedAt;
    }
}
