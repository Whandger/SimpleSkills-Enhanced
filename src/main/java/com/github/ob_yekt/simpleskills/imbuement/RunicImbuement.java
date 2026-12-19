package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.managers.DatabaseManager;
import com.github.ob_yekt.simpleskills.shields.GlowstoneShields;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;

/**
 * Server side of the Runic Imbuement system: engraving, rune selection, activation, cooldowns and sync.
 * Every action is validated here; the client only asks.
 */
public final class RunicImbuement {
    /** Cooldowns per player: rune id to {endsAtEpochMs, totalMs}. Loaded from the database on join. */
    private static final Map<UUID, Map<String, long[]>> COOLDOWNS = new ConcurrentHashMap<>();
    /** Selected slot per player and sword id. */
    private static final Map<UUID, Map<String, Integer>> SELECTION = new ConcurrentHashMap<>();
    /** Rune Table each player opened last; engraving is only accepted next to it. */
    private static final Map<UUID, BlockPos> TABLES = new ConcurrentHashMap<>();
    /** Sword each player has resting on a Rune Table, shown to nearby players. */
    private static final Map<UUID, TableDisplay> DISPLAYS = new ConcurrentHashMap<>();

    private record TableDisplay(ServerLevel level, BlockPos pos) {}
    /** The 36 main inventory slots (hotbar included). */
    private static final int MAIN_INVENTORY_SLOTS = 36;

    private RunicImbuement() {}

    public static void registerPayloads() {
        PayloadTypeRegistry.serverboundPlay().register(RunicActionPayload.TYPE, RunicActionPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(RunicStatePayload.TYPE, RunicStatePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(RunicScreenPayload.TYPE, RunicScreenPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(RunicVfxPayload.TYPE, RunicVfxPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(RunicTablePayload.TYPE, RunicTablePayload.CODEC);
    }

    public static void register() {
        RunicConfig.load();
        applySlotTable();
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            RunicConfig.load();
            applySlotTable();
            COOLDOWNS.clear();
            SELECTION.clear();
            TABLES.clear();
            DISPLAYS.clear();
            RunicAbilities.clear();
        });

        ServerPlayNetworking.registerGlobalReceiver(RunicActionPayload.TYPE,
                (payload, context) -> context.server().execute(() -> handle(context.player(), payload)));

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            if (player == null) return;
            server.execute(() -> {
                loadCooldowns(player);
                sendState(player, null);
            });
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer player = handler.getPlayer();
            if (player == null) return;
            COOLDOWNS.remove(player.getUUID());
            SELECTION.remove(player.getUUID());
            TABLES.remove(player.getUUID());
            hideTable(player.getUUID());
        });

        // Right click with an engraved sword in the main hand activates the selected rune.
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (hand != InteractionHand.MAIN_HAND || player.isSpectator()) return InteractionResult.PASS;
            ItemStack stack = player.getItemInHand(hand);
            if (!RunicConfig.get().enabled || !SwordRunes.hasRunes(stack)) return InteractionResult.PASS;
            if (!shouldActivate(player)) return InteractionResult.PASS;
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            if (player instanceof ServerPlayer serverPlayer) activate(serverPlayer, stack);
            return InteractionResult.SUCCESS;
        });

        ServerTickEvents.END_SERVER_TICK.register(RunicAbilities::tick);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (DISPLAYS.isEmpty() || server.getTickCount() % 10 != 0) return;
            for (Map.Entry<UUID, TableDisplay> entry : new HashMap<>(DISPLAYS).entrySet()) {
                ServerPlayer owner = server.getPlayerList().getPlayer(entry.getKey());
                TableDisplay display = entry.getValue();
                boolean valid = owner != null && owner.level() == display.level()
                        && RunicTableContent.RUNIC_TABLE != null
                        && display.level().getBlockState(display.pos()).is(RunicTableContent.RUNIC_TABLE)
                        && owner.position().distanceToSqr(display.pos().getX() + 0.5, display.pos().getY() + 0.5,
                        display.pos().getZ() + 0.5) <= 64.0;
                if (!valid) hideTable(entry.getKey());
            }
        });
        RunicDrops.register();
    }

    private static void applySlotTable() {
        int[] table = new int[com.github.ob_yekt.simpleskills.crafting.CraftingRarity.values().length];
        for (var rarity : com.github.ob_yekt.simpleskills.crafting.CraftingRarity.values()) {
            table[rarity.ordinal()] = RunicConfig.slotsFor(rarity);
        }
        SwordRunes.setSlotTable(table);
    }

    /**
     * A shield in the off hand keeps right click for blocking (and parries); the rune then needs
     * Shift + right click. Without a shield, a plain right click activates the rune.
     */
    public static boolean shouldActivate(Player player) {
        ItemStack offhand = player.getOffhandItem();
        boolean shield = !offhand.isEmpty()
                && (offhand.getItem() instanceof ShieldItem || offhand.is(GlowstoneShields.SHIELDS));
        return !shield || player.isShiftKeyDown();
    }

    // ------------------------------------------------------------------ actions

    private static void handle(ServerPlayer player, RunicActionPayload payload) {
        if (player == null || payload == null) return;
        switch (payload.action()) {
            case RunicActionPayload.CYCLE -> cycle(player);
            case RunicActionPayload.ENGRAVE -> engrave(player, payload.a(), payload.b(), payload.c());
            case RunicActionPayload.REQUEST_STATE -> sendState(player, null);
            case RunicActionPayload.TABLE_SHOW -> showTable(player, payload.a(), payload.b(), payload.c(), false);
            case RunicActionPayload.TABLE_TRACE -> showTable(player, payload.a(), payload.b(), payload.c(), true);
            case RunicActionPayload.TABLE_HIDE -> hideTable(player.getUUID());
            default -> { }
        }
    }

    private static void cycle(ServerPlayer player) {
        ItemStack sword = player.getMainHandItem();
        List<Integer> filled = SwordRunes.filledSlots(sword);
        if (filled.isEmpty()) return;
        int current = selectedSlot(player, sword);
        int index = filled.indexOf(current);
        int next = filled.get((index + 1) % filled.size());
        SELECTION.computeIfAbsent(player.getUUID(), id -> new HashMap<>()).put(SwordRunes.swordId(sword), next);
        RuneType type = SwordRunes.slots(sword).get(next);
        if (type != null) {
            player.sendSystemMessage(Component.translatable("message.simpleskills.runic.selected",
                    Component.translatable(type.translationKey()))
                    .withStyle(style -> style.withColor(type.family().color())), true);
        }
        sendState(player, null);
    }

    /** Selected slot for this sword, always a filled slot when the sword has runes. */
    public static int selectedSlot(ServerPlayer player, ItemStack sword) {
        List<Integer> filled = SwordRunes.filledSlots(sword);
        if (filled.isEmpty()) return -1;
        Map<String, Integer> map = SELECTION.get(player.getUUID());
        Integer stored = map == null ? null : map.get(SwordRunes.swordId(sword));
        return stored != null && filled.contains(stored) ? stored : filled.get(0);
    }

    private static void activate(ServerPlayer player, ItemStack sword) {
        int slot = selectedSlot(player, sword);
        if (slot < 0) return;
        RuneType type = SwordRunes.slots(sword).get(slot);
        if (type == null) return;

        long now = System.currentTimeMillis();
        Map<String, long[]> cooldowns = COOLDOWNS.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
        long[] cooldown = cooldowns.get(type.id());
        if (cooldown != null && cooldown[0] > now) {
            long seconds = (cooldown[0] - now + 999) / 1000;
            player.sendSystemMessage(Component.translatable("message.simpleskills.runic.cooldown",
                    Component.translatable(type.translationKey()), seconds).withStyle(ChatFormatting.GRAY), true);
            return;
        }

        RunicAbilities.Resonance resonance = RunicAbilities.resonance(SwordRunes.familyCounts(sword));
        if (!RunicAbilities.cast(player, type, resonance)) {
            sendState(player, null);
            return;
        }

        double seconds = RunicConfig.ability(type).cooldownSeconds * resonance.cooldownMultiplier(type.family());
        long total = Math.max(500L, Math.round(seconds * 1000.0));
        long endsAt = now + total;
        cooldowns.put(type.id(), new long[]{endsAt, total});
        try {
            DatabaseManager.getInstance().setRuneCooldown(player.getStringUUID(), type.id(), endsAt, total);
        } catch (Exception e) {
            Simpleskills.LOGGER.warn("Could not persist rune cooldown for {}", player.getName().getString(), e);
        }
        sendState(player, type);
    }

    /** Opens the Rune Table interface and remembers which table the player is using. */
    public static void openTable(ServerPlayer player, BlockPos pos) {
        if (player == null || pos == null) return;
        TABLES.put(player.getUUID(), pos.immutable());
        openScreen(player, RunicScreenPayload.STATUS_NONE);
    }

    private static boolean nearTable(ServerPlayer player) {
        BlockPos pos = TABLES.get(player.getUUID());
        if (pos == null || RunicTableContent.RUNIC_TABLE == null) return false;
        if (!player.level().getBlockState(pos).is(RunicTableContent.RUNIC_TABLE)) return false;
        return player.position().distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0;
    }

    private static void engrave(ServerPlayer player, int swordSlot, int position, int runeInvSlot) {
        Inventory inventory = player.getInventory();
        if (!nearTable(player)) {
            openScreen(player, RunicScreenPayload.STATUS_NO_TABLE);
            return;
        }
        if (swordSlot < 0 || swordSlot >= MAIN_INVENTORY_SLOTS || runeInvSlot < 0
                || runeInvSlot >= MAIN_INVENTORY_SLOTS || swordSlot == runeInvSlot) {
            openScreen(player, RunicScreenPayload.STATUS_INVALID);
            return;
        }
        ItemStack sword = inventory.getItem(swordSlot);
        if (!SwordRunes.isEligibleSword(sword)) {
            openScreen(player, RunicScreenPayload.STATUS_INVALID);
            return;
        }
        if (!SwordRunes.canEngraveAt(sword, position)) {
            openScreen(player, RunicScreenPayload.STATUS_FULL);
            return;
        }
        ItemStack runeStack = inventory.getItem(runeInvSlot);
        RuneType type = ImbuementItems.runeOf(runeStack);
        if (type == null) {
            openScreen(player, RunicScreenPayload.STATUS_INVALID);
            return;
        }
        boolean creative = player.getAbilities().instabuild;
        int lapisNeeded = creative ? 0 : RunicConfig.get().lapisCost;
        int levelsNeeded = creative ? 0 : RunicConfig.get().xpLevelCost;
        if (countLapis(inventory) < lapisNeeded || player.experienceLevel < levelsNeeded) {
            openScreen(player, RunicScreenPayload.STATUS_NO_COST);
            return;
        }

        boolean replacing = SwordRunes.slots(sword).get(position) != null;
        SwordRunes.engrave(sword, position, type);
        if (!creative) runeStack.shrink(1);
        consumeLapis(inventory, lapisNeeded);
        if (levelsNeeded > 0) player.giveExperienceLevels(-levelsNeeded);
        inventory.setChanged();

        BlockPos table = TABLES.get(player.getUUID());
        if (player.level() instanceof ServerLevel level && table != null) {
            double x = table.getX() + 0.5;
            double y = table.getY() + 1.1;
            double z = table.getZ() + 0.5;
            level.playSound(null, x, y, z, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1.0F, 0.8F);
            level.playSound(null, x, y, z, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.6F, 1.3F);
            level.playSound(null, x, y, z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 0.7F);
            level.sendParticles(ParticleTypes.ENCHANT, x, y + 0.4, z, 70, 0.5, 0.6, 0.5, 1.0);
            level.sendParticles(ParticleTypes.END_ROD, x, y + 0.3, z, 18, 0.3, 0.4, 0.3, 0.06);
            RunicVfx.send(level, x, y, z, RunicVfx.ENGRAVE, type, 0, new double[]{x, y, z}, new double[0]);
        }
        openScreen(player, replacing ? RunicScreenPayload.STATUS_REPLACED : RunicScreenPayload.STATUS_ENGRAVED);
        sendState(player, null);
    }

    /** Puts the player's selected sword on the table they are using, for everyone nearby to see. */
    private static void showTable(ServerPlayer player, int swordSlot, int position, int runeInvSlot, boolean tracing) {
        BlockPos pos = TABLES.get(player.getUUID());
        if (pos == null || !nearTable(player) || !(player.level() instanceof ServerLevel level)) {
            hideTable(player.getUUID());
            return;
        }
        Inventory inventory = player.getInventory();
        ItemStack sword = swordSlot >= 0 && swordSlot < MAIN_INVENTORY_SLOTS ? inventory.getItem(swordSlot) : ItemStack.EMPTY;
        if (!SwordRunes.isEligibleSword(sword)) {
            hideTable(player.getUUID());
            return;
        }
        RuneType rune = runeInvSlot >= 0 && runeInvSlot < MAIN_INVENTORY_SLOTS
                ? ImbuementItems.runeOf(inventory.getItem(runeInvSlot)) : null;
        int place = position >= 0 && position < SwordRunes.MAX_SLOTS ? position : -1;
        // Only one sword per table: whoever used it last.
        for (Map.Entry<UUID, TableDisplay> entry : new HashMap<>(DISPLAYS).entrySet()) {
            if (!entry.getKey().equals(player.getUUID()) && entry.getValue().pos().equals(pos)
                    && entry.getValue().level() == level) {
                DISPLAYS.remove(entry.getKey());
            }
        }
        DISPLAYS.put(player.getUUID(), new TableDisplay(level, pos));
        broadcastTable(level, new RunicTablePayload(pos, sword.copyWithCount(1), place,
                rune == null ? -1 : rune.ordinal(),
                tracing ? RunicTablePayload.MODE_TRACING : RunicTablePayload.MODE_RESTING));
    }

    private static void hideTable(UUID playerId) {
        TableDisplay display = DISPLAYS.remove(playerId);
        if (display == null) return;
        broadcastTable(display.level(), new RunicTablePayload(display.pos(), ItemStack.EMPTY, -1, -1,
                RunicTablePayload.MODE_NONE));
    }

    private static void broadcastTable(ServerLevel level, RunicTablePayload payload) {
        BlockPos pos = payload.pos();
        for (ServerPlayer viewer : level.players()) {
            if (viewer.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64.0 * 64.0) continue;
            if (ServerPlayNetworking.canSend(viewer, RunicTablePayload.TYPE)) ServerPlayNetworking.send(viewer, payload);
        }
    }

    private static int countLapis(Inventory inventory) {
        int total = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.is(Items.LAPIS_LAZULI)) total += stack.getCount();
        }
        return total;
    }

    private static void consumeLapis(Inventory inventory, int amount) {
        int left = amount;
        for (int i = 0; i < inventory.getContainerSize() && left > 0; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.is(Items.LAPIS_LAZULI)) continue;
            int take = Math.min(left, stack.getCount());
            stack.shrink(take);
            left -= take;
        }
    }

    // ------------------------------------------------------------------ sync

    public static void openScreen(ServerPlayer player, int status) {
        sendState(player, null);
        if (ServerPlayNetworking.canSend(player, RunicScreenPayload.TYPE)) {
            ServerPlayNetworking.send(player, new RunicScreenPayload(status));
        }
    }

    private static void loadCooldowns(ServerPlayer player) {
        Map<String, long[]> stored = new HashMap<>();
        try {
            stored.putAll(DatabaseManager.getInstance().getRuneCooldowns(player.getStringUUID()));
        } catch (Exception e) {
            Simpleskills.LOGGER.warn("Could not load rune cooldowns for {}", player.getName().getString(), e);
        }
        COOLDOWNS.put(player.getUUID(), stored);
    }

    /** Sends slots, selection and cooldowns. {@code activated} marks the rune that was just used. */
    public static void sendState(ServerPlayer player, RuneType activated) {
        if (player == null || !ServerPlayNetworking.canSend(player, RunicStatePayload.TYPE)) return;
        JsonObject root = new JsonObject();
        JsonArray slots = new JsonArray();
        for (int value : SwordRunes.slotTable()) slots.add(value);
        root.add("slots", slots);

        JsonObject selection = new JsonObject();
        Map<String, Integer> selected = SELECTION.get(player.getUUID());
        if (selected != null) selected.forEach(selection::addProperty);
        root.add("sel", selection);

        JsonObject cooldowns = new JsonObject();
        long now = System.currentTimeMillis();
        Map<String, long[]> map = COOLDOWNS.get(player.getUUID());
        if (map != null) {
            for (Map.Entry<String, long[]> entry : map.entrySet()) {
                long remaining = entry.getValue()[0] - now;
                if (remaining <= 0) continue;
                JsonArray value = new JsonArray();
                value.add(remaining);
                value.add(Math.max(remaining, entry.getValue()[1]));
                cooldowns.add(entry.getKey(), value);
            }
        }
        root.add("cd", cooldowns);
        if (activated != null) root.addProperty("act", activated.id());
        root.addProperty("enabled", RunicConfig.get().enabled);
        JsonArray cost = new JsonArray();
        cost.add(RunicConfig.get().lapisCost);
        cost.add(RunicConfig.get().xpLevelCost);
        root.add("cost", cost);
        ServerPlayNetworking.send(player, new RunicStatePayload(root.toString()));
    }
}
