package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.Skills;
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
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import java.util.function.BiConsumer;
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
    /**
     * Set by the client: called on the client the moment a rune is used, so the caster's own sword
     * technique starts without waiting for the server's answer. Visual only; the server still decides.
     */
    public static volatile BiConsumer<Player, ItemStack> clientUse;

    /** Cooldowns per player: rune id to {endsAtEpochMs, totalMs}. Loaded from the database on join. */
    private static final Map<UUID, Map<String, long[]>> COOLDOWNS = new ConcurrentHashMap<>();
    /** Selected slot per player and sword id. */
    private static final Map<UUID, Map<String, Integer>> SELECTION = new ConcurrentHashMap<>();
    /** Rune Table each player opened last; engraving is only accepted next to it. */
    private static final Map<UUID, BlockPos> TABLES = new ConcurrentHashMap<>();
    /** Sword each player has resting on a Rune Table, shown to nearby players. */
    private static final Map<UUID, TableDisplay> DISPLAYS = new ConcurrentHashMap<>();

    /**
     * A tracing the player started at the Rune Table. The engraving request must answer it, which makes
     * every engraving (and its Smithing XP) happen at most once, however many times a payload arrives.
     */
    private static final Map<UUID, PendingTrace> TRACES = new ConcurrentHashMap<>();
    /** Fastest believable tracing; anything quicker is not a real drawing. */
    private static final long MIN_TRACE_MS = 400L;
    /** A tracing older than this is dropped. */
    private static final long MAX_TRACE_MS = 10L * 60L * 1000L;

    private record TableDisplay(ServerLevel level, BlockPos pos) {}

    private record PendingTrace(BlockPos table, int position, int runeSlot, RuneType rune, long startedAt) {}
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
        RunicLightningState.register();
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            RunicConfig.load();
            applySlotTable();
            COOLDOWNS.clear();
            SELECTION.clear();
            TABLES.clear();
            DISPLAYS.clear();
            TRACES.clear();
            RunicAbilities.clear();
        });

        ServerPlayNetworking.registerGlobalReceiver(RunicActionPayload.TYPE,
                (payload, context) -> context.server().execute(() -> handle(context.player(), payload)));

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            if (player == null) return;
            server.execute(() -> {
                loadCooldowns(player);
                sendState(player, null, true);
            });
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer player = handler.getPlayer();
            if (player == null) return;
            COOLDOWNS.remove(player.getUUID());
            SELECTION.remove(player.getUUID());
            TABLES.remove(player.getUUID());
            TRACES.remove(player.getUUID());
            hideTable(player.getUUID());
        });

        // Rune Table: right click with a sword lays it on the table, right click again opens the table,
        // Shift + right click takes the sword back. Runs before the rune activation below.
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || player.isSpectator()) return InteractionResult.PASS;
            BlockPos pos = hit.getBlockPos();
            if (RunicTableContent.RUNIC_TABLE == null || !level.getBlockState(pos).is(RunicTableContent.RUNIC_TABLE)) {
                return InteractionResult.PASS;
            }
            if (!(level.getBlockEntity(pos) instanceof RunicTableBlockEntity table)) return InteractionResult.PASS;
            ItemStack held = player.getMainHandItem();
            if (player.isShiftKeyDown()) {
                if (!table.hasSword()) return InteractionResult.PASS;
                if (player instanceof ServerPlayer serverPlayer) takeSword(serverPlayer, table);
                return InteractionResult.SUCCESS;
            }
            if (!table.hasSword()) {
                if (!SwordRunes.isEligibleSword(held)) return InteractionResult.PASS;
                if (player instanceof ServerPlayer serverPlayer) placeSword(serverPlayer, table, held);
                return InteractionResult.SUCCESS;
            }
            if (player instanceof ServerPlayer serverPlayer) openTable(serverPlayer, pos);
            return InteractionResult.SUCCESS;
        });

        // Right click with an engraved sword in the main hand activates the selected rune.
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (hand != InteractionHand.MAIN_HAND || player.isSpectator()) return InteractionResult.PASS;
            ItemStack stack = player.getItemInHand(hand);
            if (!RunicConfig.get().enabled || !SwordRunes.hasRunes(stack)) return InteractionResult.PASS;
            if (!shouldActivate(player)) return InteractionResult.PASS;
            // Fabric's UseItemCallback only sends ServerboundUseItemPacket when the client returns SUCCESS
            // (CONSUME cancels locally without notifying the server). RuneMotionFirstPersonMixin suppresses
            // the vanilla swing/equip bob while the rune technique plays.
            if (level.isClientSide()) {
                BiConsumer<Player, ItemStack> hook = clientUse;
                if (hook != null) hook.accept(player, stack);
                return InteractionResult.SUCCESS;
            }
            if (player instanceof ServerPlayer serverPlayer) activate(serverPlayer, stack);
            return InteractionResult.CONSUME;
        });

        // Smithing changes the tracing tolerance and every rune cooldown: keep the client's copy current.
        // (The XP listener slot is otherwise unused.)
        com.github.ob_yekt.simpleskills.managers.XPManager.setOnXPChangeListener((player, skill) -> {
            if (skill == Skills.SMITHING) sendState(player, null);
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
        RunicChestLoot.register();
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
            case RunicActionPayload.SHATTER -> shatter(player, payload.b());
            case RunicActionPayload.REQUEST_STATE -> sendState(player, null);
            case RunicActionPayload.TABLE_SHOW -> showTable(player, payload.b(), payload.c(), false);
            case RunicActionPayload.TABLE_TRACE -> startTrace(player, payload.b(), payload.c());
            case RunicActionPayload.TABLE_HIDE -> {
                TRACES.remove(player.getUUID());
                hideTable(player.getUUID());
            }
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

        String cooldownKey = SwordRunes.cooldownKey(SwordRunes.swordId(sword), slot, type);
        long now = System.currentTimeMillis();
        Map<String, long[]> cooldowns = COOLDOWNS.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
        long[] cooldown = cooldowns.get(cooldownKey);
        if (cooldown != null && cooldown[0] > now) {
            long seconds = (cooldown[0] - now + 999) / 1000;
            player.sendSystemMessage(Component.translatable("message.simpleskills.runic.cooldown",
                    Component.translatable(type.translationKey()), seconds).withStyle(ChatFormatting.GRAY), true);
            return;
        }

        // Still in the middle of another rune's technique: ignore the click without a message.
        if (RunicAbilities.isCasting(player)) return;
        RunicAbilities.Resonance resonance = RunicAbilities.resonance(SwordRunes.familyCounts(sword));
        if (!RunicAbilities.cast(player, type, cooldownKey, resonance)) {
            sendState(player, null);
            return;
        }

        // One calculation for the server and the tooltips: base, Resonance, engraving quality and Smithing.
        double seconds = RunicTuning.current().cooldownSeconds(type, SwordRunes.quality(sword, slot),
                smithingLevel(player), SwordRunes.familyCounts(sword));
        long total = Math.max(500L, Math.round(seconds * 1000.0));
        long endsAt = now + total;
        cooldowns.put(cooldownKey, new long[]{endsAt, total});
        try {
            DatabaseManager.getInstance().setRuneCooldown(player.getStringUUID(), cooldownKey, endsAt, total);
        } catch (Exception e) {
            Simpleskills.LOGGER.warn("Could not persist rune cooldown for {}", player.getName().getString(), e);
        }
        sendState(player, type, cooldownKey, false);
        com.github.ob_yekt.simpleskills.advancements.RuneLegacyAdvancements.onSwordRuneActivated(player);
    }

    /**
     * Gives a rune's cooldown back when its technique ended without doing anything (Thunder Execution with
     * no target marked).
     */
    static void refundCooldown(ServerPlayer player, String cooldownKey) {
        if (clearCooldown(player, cooldownKey)) sendState(player, null);
    }

    private static boolean clearCooldown(ServerPlayer player, String cooldownKey) {
        if (player == null || cooldownKey == null || cooldownKey.isEmpty()) return false;
        Map<String, long[]> cooldowns = COOLDOWNS.get(player.getUUID());
        if (cooldowns == null || cooldowns.remove(cooldownKey) == null) return false;
        try {
            DatabaseManager.getInstance().setRuneCooldown(player.getStringUUID(), cooldownKey, 0L, 0L);
        } catch (Exception e) {
            Simpleskills.LOGGER.warn("Could not clear rune cooldown for {}", player.getName().getString(), e);
        }
        return true;
    }

    /** Opens the Rune Table interface and remembers which table the player is using. */
    public static void openTable(ServerPlayer player, BlockPos pos) {
        if (player == null || pos == null) return;
        TABLES.put(player.getUUID(), pos.immutable());
        openScreen(player, RunicScreenPayload.STATUS_NONE);
    }

    private static void placeSword(ServerPlayer player, RunicTableBlockEntity table, ItemStack held) {
        if (SwordRunes.slotCount(held) <= 0) {
            player.sendSystemMessage(Component.translatable("message.simpleskills.runic.table_no_slots")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        table.setSword(held.copyWithCount(1));
        held.shrink(1);
        if (held.isEmpty()) player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.getInventory().setChanged();
        BlockPos pos = table.getBlockPos();
        if (player.level() instanceof ServerLevel level) {
            level.playSound(null, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                    SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.BLOCKS, 1.0F, 0.9F);
            level.playSound(null, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8F, 1.2F);
            level.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5,
                    30, 0.3, 0.2, 0.3, 0.6);
        }
        player.sendSystemMessage(Component.translatable("message.simpleskills.runic.table_placed")
                .withStyle(ChatFormatting.GRAY), true);
        sendState(player, null);
    }

    private static void takeSword(ServerPlayer player, RunicTableBlockEntity table) {
        BlockPos pos = table.getBlockPos();
        hideTablesAt(player.level(), pos);
        ItemStack sword = table.takeSword();
        if (sword.isEmpty()) return;
        if (player.getMainHandItem().isEmpty()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, sword);
        } else if (!player.getInventory().add(sword)) {
            net.minecraft.world.level.block.Block.popResource(player.level(), player.blockPosition(), sword);
        }
        player.getInventory().setChanged();
        if (player.level() instanceof ServerLevel level) {
            level.playSound(null, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                    SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.BLOCKS, 1.0F, 1.2F);
        }
        sendState(player, null);
    }

    /** The sword left the table: nobody keeps engraving it. */
    private static void hideTablesAt(net.minecraft.world.level.Level level, BlockPos pos) {
        for (Map.Entry<UUID, TableDisplay> entry : new HashMap<>(DISPLAYS).entrySet()) {
            if (entry.getValue().pos().equals(pos) && entry.getValue().level() == level) hideTable(entry.getKey());
        }
    }

    /** The table the player is using, with the sword resting on it, or null. */
    private static RunicTableBlockEntity table(ServerPlayer player) {
        if (!nearTable(player)) return null;
        BlockPos pos = TABLES.get(player.getUUID());
        return player.level().getBlockEntity(pos) instanceof RunicTableBlockEntity table ? table : null;
    }

    private static boolean nearTable(ServerPlayer player) {
        BlockPos pos = TABLES.get(player.getUUID());
        if (pos == null || RunicTableContent.RUNIC_TABLE == null) return false;
        if (!player.level().getBlockState(pos).is(RunicTableContent.RUNIC_TABLE)) return false;
        return player.position().distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0;
    }

    /** The player starts drawing a rune: show it on the table and remember the attempt. */
    private static void startTrace(ServerPlayer player, int position, int runeInvSlot) {
        showTable(player, position, runeInvSlot, true);
        RunicTableBlockEntity tableEntity = table(player);
        if (tableEntity == null || runeInvSlot < 0 || runeInvSlot >= MAIN_INVENTORY_SLOTS) {
            TRACES.remove(player.getUUID());
            return;
        }
        RuneType rune = ImbuementItems.runeOf(player.getInventory().getItem(runeInvSlot));
        if (rune == null || position < 0 || position >= SwordRunes.MAX_SLOTS) {
            TRACES.remove(player.getUUID());
            return;
        }
        TRACES.put(player.getUUID(), new PendingTrace(tableEntity.getBlockPos().immutable(), position, runeInvSlot,
                rune, System.currentTimeMillis()));
    }

    public static int smithingLevel(ServerPlayer player) {
        try {
            return com.github.ob_yekt.simpleskills.managers.XPManager.getSkillLevel(player.getStringUUID(), Skills.SMITHING);
        } catch (Exception e) {
            return 1;
        }
    }

    private static int smithingXp(ServerPlayer player) {
        try {
            var skills = com.github.ob_yekt.simpleskills.managers.DatabaseManager.getInstance()
                    .getAllSkills(player.getStringUUID());
            var data = skills.get(Skills.SMITHING.getId());
            return data == null ? 0 : data.xp();
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Engraves the traced rune. {@code qualityCode} is the grade of the finished tracing; a failed tracing
     * never sends this request, so nothing is ever spent on a failure.
     */
    private static void engrave(ServerPlayer player, int qualityCode, int position, int runeInvSlot) {
        Inventory inventory = player.getInventory();
        // Every engraving answers exactly one tracing: a repeated or forged request finds nothing here.
        PendingTrace trace = TRACES.remove(player.getUUID());
        EngravingQuality quality = EngravingQuality.byCode(qualityCode);
        long elapsed = trace == null ? -1L : System.currentTimeMillis() - trace.startedAt();
        if (trace == null || quality == null || trace.position() != position || trace.runeSlot() != runeInvSlot
                || elapsed < MIN_TRACE_MS || elapsed > MAX_TRACE_MS) {
            openScreen(player, RunicScreenPayload.STATUS_INVALID);
            return;
        }
        RunicTableBlockEntity tableEntity = table(player);
        if (tableEntity == null) {
            openScreen(player, RunicScreenPayload.STATUS_NO_TABLE);
            return;
        }
        if (runeInvSlot < 0 || runeInvSlot >= MAIN_INVENTORY_SLOTS) {
            openScreen(player, RunicScreenPayload.STATUS_INVALID);
            return;
        }
        ItemStack sword = tableEntity.sword();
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
        if (type == null || type != trace.rune() || !tableEntity.getBlockPos().equals(trace.table())
                || !RunicTuning.current().canEngrave(type, RuneEquipment.of(sword))) {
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

        // Replacing destroys the old rune for good: it is overwritten, never handed back.
        RuneType old = SwordRunes.slots(sword).get(position);
        boolean replacing = old != null;
        if (old != null) clearCooldown(player, SwordRunes.cooldownKey(SwordRunes.swordId(sword), position, old));
        SwordRunes.engrave(sword, position, type, quality);
        clearCooldown(player, SwordRunes.cooldownKey(SwordRunes.swordId(sword), position, type));
        if (!creative) runeStack.shrink(1);
        consumeLapis(inventory, lapisNeeded);
        if (levelsNeeded > 0) player.giveExperienceLevels(-levelsNeeded);
        inventory.setChanged();
        tableEntity.changed();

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
        // Smithing XP: rarer runes give more, scaled by how well the rune was traced. The usual XP path keeps
        // multipliers, Ironman rules, notifications and level-up effects.
        int gained = 0;
        int xp = (int) Math.round(RunicConfig.smithingXp(type.rarity()) * RunicConfig.qualityXpMultiplier(quality));
        if (RunicConfig.get().smithing.enabled && xp > 0) {
            int before = smithingXp(player);
            com.github.ob_yekt.simpleskills.managers.XPManager.addXPWithNotification(player, Skills.SMITHING, xp);
            gained = Math.max(0, smithingXp(player) - before);
        }
        com.github.ob_yekt.simpleskills.advancements.RuneLegacyAdvancements.onSwordRuneEngraved(
                player, sword, type, quality);
        openScreen(player, replacing ? RunicScreenPayload.STATUS_REPLACED : RunicScreenPayload.STATUS_ENGRAVED,
                quality, gained);
        sendState(player, null);
    }

    /**
     * Destroys the rune in {@code position} of the sword on the table for good, freeing the place. The rune
     * never returns to the inventory, nothing is refunded and no XP is given.
     */
    private static void shatter(ServerPlayer player, int position) {
        RunicTableBlockEntity tableEntity = table(player);
        if (tableEntity == null) {
            openScreen(player, RunicScreenPayload.STATUS_NO_TABLE);
            return;
        }
        ItemStack sword = tableEntity.sword();
        if (!SwordRunes.isEligibleSword(sword) || position < 0 || position >= SwordRunes.MAX_SLOTS
                || SwordRunes.slots(sword).get(position) == null) {
            openScreen(player, RunicScreenPayload.STATUS_INVALID);
            return;
        }
        String swordId = SwordRunes.swordId(sword);
        RuneType old = SwordRunes.shatter(sword, position);
        if (old != null) clearCooldown(player, SwordRunes.cooldownKey(swordId, position, old));
        tableEntity.changed();
        BlockPos table = tableEntity.getBlockPos();
        if (player.level() instanceof ServerLevel level && old != null) {
            double x = table.getX() + 0.5;
            double y = table.getY() + 1.1;
            double z = table.getZ() + 0.5;
            level.playSound(null, x, y, z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.BLOCKS, 1.0F, 0.7F);
            level.playSound(null, x, y, z, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.7F, 0.6F);
            level.sendParticles(ParticleTypes.SMOKE, x, y + 0.1, z, 18, 0.25, 0.1, 0.25, 0.02);
            level.sendParticles(ParticleTypes.CRIT, x, y + 0.1, z, 24, 0.3, 0.15, 0.3, 0.25);
        }
        if (old != null) {
            com.github.ob_yekt.simpleskills.advancements.RuneLegacyAdvancements.onSwordRuneShattered(player);
        }
        openScreen(player, RunicScreenPayload.STATUS_SHATTERED);
        sendState(player, null);
    }

    /** Shows nearby players the place and rune chosen for the sword on the table, and the tracing. */
    private static void showTable(ServerPlayer player, int position, int runeInvSlot, boolean tracing) {
        BlockPos pos = TABLES.get(player.getUUID());
        RunicTableBlockEntity tableEntity = table(player);
        if (pos == null || tableEntity == null || !(player.level() instanceof ServerLevel level)) {
            hideTable(player.getUUID());
            return;
        }
        Inventory inventory = player.getInventory();
        ItemStack sword = tableEntity.sword();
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
        openScreen(player, status, null, 0);
    }

    private static void openScreen(ServerPlayer player, int status, EngravingQuality quality, int xpGained) {
        sendState(player, null, true);
        if (ServerPlayNetworking.canSend(player, RunicScreenPayload.TYPE)) {
            BlockPos table = TABLES.get(player.getUUID());
            ServerPlayNetworking.send(player, new RunicScreenPayload(status, table == null ? BlockPos.ZERO : table,
                    quality == null ? 0 : quality.code(), xpGained));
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
        sendState(player, activated, activated == null ? null : activated.id(), false);
    }

    /** As above; {@code withTuning} also sends the engraving and cooldown tuning (on join and at the table). */
    public static void sendState(ServerPlayer player, RuneType activated, boolean withTuning) {
        sendState(player, activated, activated == null ? null : activated.id(), withTuning);
    }

    private static void sendState(ServerPlayer player, RuneType activated, String activatedKey, boolean withTuning) {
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
            map.entrySet().removeIf(entry -> entry.getValue()[0] <= now);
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
        if (activated != null && activatedKey != null && !activatedKey.isEmpty()) {
            root.addProperty("act", activatedKey);
            root.addProperty("act_type", activated.id());
        }
        root.addProperty("enabled", RunicConfig.get().enabled);
        JsonArray cost = new JsonArray();
        cost.add(RunicConfig.get().lapisCost);
        cost.add(RunicConfig.get().xpLevelCost);
        root.add("cost", cost);
        root.addProperty("smith", smithingLevel(player));
        if (withTuning) root.add("tuning", RunicTuning.current().toJson());
        ServerPlayNetworking.send(player, new RunicStatePayload(root.toString()));
    }
}
