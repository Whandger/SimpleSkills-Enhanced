package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.abyss.item.CrimsonRuneItem;
import com.github.ob_yekt.simpleskills.aetherial.SeraphicElytraBoostPayload;
import com.github.ob_yekt.simpleskills.aetherial.item.AngelicRuneItem;
import com.github.ob_yekt.simpleskills.aetherial.item.SeraphicElytraItem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.phys.Vec3;

/**
 * Client controls for Seraphic Angel-Wing Elytra:
 * - Right-Click while gliding (or airborne): free supersonic forward boost (stronger & faster than rockets!)
 * - Sneak + Jump on ground: free vertical angelic launch directly into the sky!
 */
public final class SeraphicElytraClientHandler {
    private static boolean wasJumpDown;
    private static boolean wasUseDown;
    private static int localBoostCooldown;
    private static boolean registered;

    private SeraphicElytraClientHandler() {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            var player = client.player;
            if (player == null || client.gui.screen() != null) {
                wasJumpDown = false;
                wasUseDown = false;
                return;
            }
            if (localBoostCooldown > 0) localBoostCooldown--;

            boolean jumpDown = client.options.keyJump.isDown();
            boolean jumpPressed = jumpDown && !wasJumpDown;
            wasJumpDown = jumpDown;

            boolean useDown = client.options.keyUse.isDown();
            boolean usePressed = useDown && !wasUseDown;
            wasUseDown = useDown;

            if (!(player.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof SeraphicElytraItem)) return;

            // 1. Right-click while gliding or airborne -> FREE forward super-boost (faster & stronger than fireworks!)
            if (usePressed && localBoostCooldown <= 0 && (player.isFallFlying() || !player.onGround())
                    && !player.getAbilities().flying && !isHoldUseConflict(player.getMainHandItem())) {
                if (!player.isFallFlying() && !player.onGround() && !player.isInLiquid()) {
                    if (player.tryToStartFallFlying() && client.getConnection() != null) {
                        client.getConnection().send(new ServerboundPlayerCommandPacket(
                                player, ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
                    }
                }
                // Immediate responsive client impulse matched by server-authoritative sustained thrust
                Vec3 look = player.getLookAngle();
                player.setDeltaMovement(look.scale(2.25D));
                localBoostCooldown = 18;
                if (ClientPlayNetworking.canSend(SeraphicElytraBoostPayload.TYPE)) {
                    ClientPlayNetworking.send(new SeraphicElytraBoostPayload(false));
                }
                return;
            }

            // 2. Sneak + Jump on ground -> Free vertical takeoff into flight!
            if (jumpPressed && localBoostCooldown <= 0 && player.isShiftKeyDown() && player.onGround()) {
                Vec3 look = player.getLookAngle();
                player.setDeltaMovement(look.x * 0.55D, 1.32D, look.z * 0.55D);
                localBoostCooldown = 18;
                if (ClientPlayNetworking.canSend(SeraphicElytraBoostPayload.TYPE)) {
                    ClientPlayNetworking.send(new SeraphicElytraBoostPayload(true));
                }
            }
        });
    }

    /** Do not hijack right-click when the player is using food, a bow/crossbow/trident, a shield, or a runestone. */
    private static boolean isHoldUseConflict(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.has(DataComponents.FOOD)
                || stack.has(DataComponents.CONSUMABLE)
                || stack.has(DataComponents.BLOCKS_ATTACKS)
                || stack.getItem() instanceof ShieldItem
                || stack.getItem() instanceof BowItem
                || stack.getItem() instanceof CrossbowItem
                || stack.getItem() instanceof TridentItem
                || stack.getItem() instanceof CrimsonRuneItem
                || stack.getItem() instanceof AngelicRuneItem;
    }
}
