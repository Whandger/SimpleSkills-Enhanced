package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.aetherial.SeraphicElytraBoostPayload;
import com.github.ob_yekt.simpleskills.aetherial.item.SeraphicElytraItem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * Allows players wearing the Seraphic Angel-Wing Elytra to press Jump while gliding
 * (or Sneak + Jump on ground) to trigger a rocket-free vertical updraft launch!
 */
public final class SeraphicElytraClientHandler {
    private static boolean wasJumpDown;
    private static boolean registered;

    private SeraphicElytraClientHandler() {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            var player = client.player;
            if (player == null || client.gui.screen() != null) {
                wasJumpDown = false;
                return;
            }
            boolean jumpDown = client.options.keyJump.isDown();
            boolean pressedThisTick = jumpDown && !wasJumpDown;
            wasJumpDown = jumpDown;

            if (!pressedThisTick) return;
            if (!(player.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof SeraphicElytraItem)) return;

            boolean triggerBoost = player.isFallFlying() || (player.isShiftKeyDown() && player.onGround());
            if (triggerBoost && ClientPlayNetworking.canSend(SeraphicElytraBoostPayload.TYPE)) {
                ClientPlayNetworking.send(new SeraphicElytraBoostPayload());
            }
        });
    }
}
