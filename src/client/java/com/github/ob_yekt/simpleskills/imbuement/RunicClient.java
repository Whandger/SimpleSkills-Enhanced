package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.Keybinds;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;

/** Client entry point of Runic Imbuement: rune selection key, sync, screen, HUD and sword tooltips. */
public final class RunicClient {
    public static final KeyMapping CYCLE_RUNE_KEY = new KeyMapping(
            "key.simpleskills.runic_cycle", InputConstants.Type.KEYBOARD, InputConstants.KEY_R, Keybinds.CATEGORY);

    private RunicClient() {}

    public static void register() {
        KeyMappingHelper.registerKeyMapping(CYCLE_RUNE_KEY);
        RunicHud.register();
        com.github.ob_yekt.simpleskills.imbuement.vfx.RuneVfxWorld.register();
        RunicTableDisplays.register();

        ClientPlayNetworking.registerGlobalReceiver(RunicStatePayload.TYPE, (payload, context) ->
                context.client().execute(() -> RunicClientState.accept(payload)));
        ClientPlayNetworking.registerGlobalReceiver(RunicScreenPayload.TYPE, (payload, context) ->
                context.client().execute(() -> RunicImbuementScreen.showOrUpdate(payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(RunicClientState::clear));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) return;
            while (CYCLE_RUNE_KEY.consumeClick()) {
                if (client.gui.screen() != null) continue;
                ItemStack held = client.player.getMainHandItem();
                if (SwordRunes.filledSlots(held).size() > 1 && ClientPlayNetworking.canSend(RunicActionPayload.TYPE)) {
                    ClientPlayNetworking.send(new RunicActionPayload(RunicActionPayload.CYCLE, 0, 0, 0));
                }
            }
        });

        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            if (stack.getItem() instanceof RuneItem rune) {
                appendYourCooldown(rune.runeType(), lines);
                return;
            }
            if (!SwordRunes.isEligibleSword(stack)) return;
            int capacity = SwordRunes.slotCount(stack);
            int used = SwordRunes.engravedCount(stack);
            if (capacity <= 0 && used <= 0) return;
            if (used <= 0) {
                // No runes yet: only say how many the sword can hold.
                lines.add(Component.translatable("tooltip.simpleskills.runic.slots", used, capacity)
                        .withStyle(ChatFormatting.DARK_PURPLE));
                return;
            }
            appendEngravedRunes(stack, capacity, used, lines);
        });
    }

    /**
     * Under a loose rune's base cooldown: the cooldown it would have for this player once engraved with a
     * Stable engraving (their Smithing included), from the same calculation the server uses.
     */
    private static void appendYourCooldown(RuneType rune, List<Component> lines) {
        int smithing = RunicClientState.smithingLevel();
        double seconds = RunicTuning.display().cooldownSeconds(rune, EngravingQuality.STABLE, smithing, null);
        Component line = Component.translatable("tooltip.simpleskills.rune.your_cooldown",
                RuneTooltips.seconds(seconds), smithing).withStyle(ChatFormatting.DARK_AQUA);
        int at = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).getContents() instanceof TranslatableContents tc
                    && "tooltip.simpleskills.rune.base_cooldown".equals(tc.getKey())) {
                at = i + 1;
                break;
            }
        }
        if (at < 0) lines.add(line);
        else lines.add(at, line);
    }

    /**
     * The "Engraved Runes" section of a sword tooltip: each installed rune with its rarity, engraving quality
     * and the cooldown it really has for the player looking at it (Smithing, quality and Resonance included,
     * from the same calculation the server uses when the rune is cast).
     */
    private static void appendEngravedRunes(ItemStack stack, int capacity, int used, List<Component> lines) {
        RunicTuning tuning = RunicTuning.display();
        int smithing = RunicClientState.smithingLevel();
        List<RuneType> slots = SwordRunes.slots(stack);
        List<Integer> usable = SwordRunes.filledSlots(stack);
        lines.add(Component.empty());
        lines.add(Component.translatable("tooltip.simpleskills.runic.engraved", used, capacity)
                .withStyle(ChatFormatting.DARK_PURPLE));
        for (int i = 0; i < SwordRunes.MAX_SLOTS; i++) {
            RuneType rune = slots.get(i);
            if (rune == null) continue;
            boolean active = usable.contains(i);
            EngravingQuality quality = SwordRunes.quality(stack, i);
            String name = Component.translatable(rune.translationKey()).getString();
            List<String> nameLines = RuneTooltips.wrap(name, RuneTooltips.WRAP - 6);
            for (int k = 0; k < nameLines.size(); k++) {
                String prefix = k == 0 ? " " + (i + 1) + " \u25C6 " : "      ";
                Component line = Component.literal(prefix + nameLines.get(k))
                        .withStyle(style -> active ? style.withColor(rune.family().color()) : style.withColor(ChatFormatting.DARK_GRAY));
                if (k == nameLines.size() - 1) {
                    line = line.copy().append(Component.literal(" (").withStyle(ChatFormatting.DARK_GRAY))
                            .append(active ? RuneTooltips.rarity(rune)
                                    : Component.translatable("rune_rarity.simpleskills." + rune.rarity().id()).withStyle(ChatFormatting.DARK_GRAY))
                            .append(Component.literal(")").withStyle(ChatFormatting.DARK_GRAY));
                }
                lines.add(line);
            }
            if (active) {
                double seconds = tuning.cooldownSeconds(stack, i, smithing);
                lines.add(Component.literal("      ")
                        .append(RuneTooltips.quality(quality == null ? EngravingQuality.STABLE : quality))
                        .append(Component.literal(" \u00B7 ").withStyle(ChatFormatting.DARK_GRAY))
                        .append(Component.translatable("tooltip.simpleskills.runic.cooldown_short",
                                RuneTooltips.seconds(seconds), RuneTooltips.seconds(tuning.baseCooldownSeconds(rune)))
                                .withStyle(ChatFormatting.DARK_AQUA)));
            } else {
                lines.add(Component.literal("      ")
                        .append(Component.translatable("tooltip.simpleskills.runic.inactive"))
                        .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
            }
        }
        lines.add(Component.translatable("tooltip.simpleskills.runic.controls",
                CYCLE_RUNE_KEY.getTranslatedKeyMessage()).withStyle(ChatFormatting.GRAY));
    }
}
