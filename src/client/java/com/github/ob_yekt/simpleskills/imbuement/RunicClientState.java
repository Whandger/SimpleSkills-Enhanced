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
    /** rune id to {endMs on the client clock, totalMs}. */
    private static final Map<String, long[]> COOLDOWNS = new HashMap<>();
    private static final Map<String, Integer> SELECTION = new HashMap<>();
    private static String activatedId = "";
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
            long now = RunicTime.millis();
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
                activatedId = root.get("act").getAsString();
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
        activatedId = "";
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

    public static long remainingMs(RuneType type) {
        long[] cooldown = type == null ? null : COOLDOWNS.get(type.id());
        return cooldown == null ? 0L : Math.max(0L, cooldown[0] - RunicTime.millis());
    }

    public static long totalMs(RuneType type) {
        long[] cooldown = type == null ? null : COOLDOWNS.get(type.id());
        return cooldown == null ? 1L : cooldown[1];
    }

    /** Milliseconds since the cooldown of this rune ended, or -1 when it never ran or is still running. */
    public static long msSinceReady(RuneType type) {
        long[] cooldown = type == null ? null : COOLDOWNS.get(type.id());
        if (cooldown == null) return -1L;
        long since = RunicTime.millis() - cooldown[0];
        return since >= 0L ? since : -1L;
    }

    /** Changes every time a rune is activated (used to fire one burst per activation). */
    public static String activationKey() {
        return activatedId.isEmpty() ? "" : activatedId + "@" + activatedAt;
    }

    public static RuneType lastActivated() {
        return activatedId.isEmpty() ? null : RuneType.byId(activatedId);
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

    /** Milliseconds since this rune was activated, or -1. */
    public static long msSinceActivated(RuneType type) {
        if (type == null || !type.id().equals(activatedId)) return -1L;
        return RunicTime.millis() - activatedAt;
    }
}
