package com.github.ob_yekt.simpleskills.abyss.weapon;

import com.github.ob_yekt.simpleskills.abyss.AbyssalKatanaItems;
import com.github.ob_yekt.simpleskills.abyss.KatanaBladeWaveEntity;
import com.github.ob_yekt.simpleskills.crafting.TranscendentAbilities;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Katana right click in Lakai mode: a quick draw that throws a crescent of light
 * ({@link KatanaBladeWaveEntity}) along the player's aim. Parry mode (the default) is untouched.
 */
public final class KatanaBladeWaveAbility {
    public static final int COOLDOWN_TICKS = 30;
    private static final double DAMAGE_SCALE = 0.6D;

    private static final Map<UUID, Long> NEXT_USE = new ConcurrentHashMap<>();
    private static boolean registered;

    private KatanaBladeWaveAbility() {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;

        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (world.isClientSide() || hand != InteractionHand.MAIN_HAND
                    || !(player instanceof ServerPlayer serverPlayer)
                    || !(world instanceof ServerLevel serverLevel)) {
                return InteractionResult.PASS;
            }
            ItemStack stack = player.getItemInHand(hand);
            if (!AbyssalKatanaItems.isKatana(stack.getItem())
                    || !TranscendentAbilities.isKatanaLakaiEnabled(serverPlayer)
                    || serverPlayer.isSpectator()
                    || KatanaStanceManager.isInSpecial(serverPlayer)) {
                return InteractionResult.PASS;
            }

            long now = serverLevel.getGameTime();
            Long next = NEXT_USE.get(serverPlayer.getUUID());
            if (next != null && now < next) return InteractionResult.FAIL;
            NEXT_USE.put(serverPlayer.getUUID(), now + COOLDOWN_TICKS);
            serverPlayer.getCooldowns().addCooldown(stack, COOLDOWN_TICKS);

            var attribute = serverPlayer.getAttribute(Attributes.ATTACK_DAMAGE);
            double attack = attribute == null ? 8.0D : attribute.getValue();
            float damage = (float) (attack * DAMAGE_SCALE);

            Vec3 look = serverPlayer.getLookAngle();
            Vec3 origin = serverPlayer.getEyePosition().add(look.scale(0.8D)).subtract(0.0D, 0.25D, 0.0D);
            // Alternate the cut's tilt so consecutive waves read as separate slashes.
            float roll = (now / COOLDOWN_TICKS) % 2 == 0 ? 0.45F : -0.45F;
            KatanaBladeWaveEntity.fire(serverLevel, serverPlayer, origin, look, damage, roll, false);
            serverPlayer.swing(hand, SwingAnimation.DEFAULT, true);
            return InteractionResult.SUCCESS;
        });
    }

    public static void forget(UUID playerId) {
        NEXT_USE.remove(playerId);
    }
}
