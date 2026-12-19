package com.github.ob_yekt.simpleskills.imbuement;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/** Client copy of the swords resting on Rune Tables nearby. */
public final class RunicTableDisplays {
    public record Display(ItemStack sword, int position, RuneType rune, int mode, long changedAt, long placedAt) {}

    private static final Map<BlockPos, Display> DISPLAYS = new HashMap<>();

    private RunicTableDisplays() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(RunicTablePayload.TYPE, (payload, context) ->
                context.client().execute(() -> accept(payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(DISPLAYS::clear));
    }

    private static void accept(RunicTablePayload payload) {
        BlockPos pos = payload.pos().immutable();
        if (payload.mode() == RunicTablePayload.MODE_NONE || payload.sword().isEmpty()) {
            DISPLAYS.remove(pos);
            return;
        }
        RuneType[] types = RuneType.values();
        RuneType rune = payload.rune() >= 0 && payload.rune() < types.length ? types[payload.rune()] : null;
        Display previous = DISPLAYS.get(pos);
        long now = RunicTime.millis();
        long placedAt = previous != null && ItemStack.isSameItem(previous.sword(), payload.sword()) ? previous.placedAt() : now;
        long changedAt = previous != null && previous.mode() == payload.mode() ? previous.changedAt() : now;
        DISPLAYS.put(pos, new Display(payload.sword(), payload.position(), rune, payload.mode(), changedAt, placedAt));
    }

    public static Display get(BlockPos pos) {
        return DISPLAYS.get(pos);
    }
}
