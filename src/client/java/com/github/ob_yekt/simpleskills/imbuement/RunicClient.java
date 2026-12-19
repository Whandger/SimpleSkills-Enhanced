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
            if (!SwordRunes.isEligibleSword(stack)) return;
            int capacity = SwordRunes.slotCount(stack);
            int used = SwordRunes.engravedCount(stack);
            if (capacity <= 0 && used <= 0) return;
            List<RuneType> slots = SwordRunes.slots(stack);
            List<Integer> usable = SwordRunes.filledSlots(stack);
            lines.add(Component.translatable("tooltip.simpleskills.runic.slots", used, capacity)
                    .withStyle(ChatFormatting.DARK_PURPLE));
            for (int i = 0; i < SwordRunes.MAX_SLOTS; i++) {
                RuneType rune = slots.get(i);
                if (rune == null) continue;
                boolean active = usable.contains(i);
                lines.add(Component.literal(" " + (i + 1) + " ◆ ").append(Component.translatable(rune.translationKey()))
                        .withStyle(style -> active ? style.withColor(rune.family().color()) : style.withColor(ChatFormatting.DARK_GRAY)));
            }
            if (used > 0) {
                lines.add(Component.translatable("tooltip.simpleskills.runic.controls",
                        CYCLE_RUNE_KEY.getTranslatedKeyMessage()).withStyle(ChatFormatting.GRAY));
            }
        });
    }
}
