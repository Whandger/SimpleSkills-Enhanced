package com.github.ob_yekt.simpleskills.aetherial.item;

import com.github.ob_yekt.simpleskills.Simpleskills;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.phys.Vec3;

/**
 * Seraphic Angel-Wing Elytra — crafted by infusing a vanilla Elytra with Seraphic Feathers.
 * - Glides natively via MC 26.3 DataComponents.GLIDER + custom white-and-gold angel wing texture.
 * - Right-click while flying/airborne: free forward super-boost, stronger & faster than a firework rocket!
 * - Sneak + Jump on ground: free vertical angelic launch straight into glide!
 */
public final class SeraphicElytraItem extends Item {
    public static final ResourceKey<EquipmentAsset> ASSET_KEY = ResourceKey.create(
            EquipmentAssets.ROOT_ID,
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "seraphic_elytra")
    );

    private static final Map<UUID, Long> BOOST_COOLDOWNS = new HashMap<>();
    private static final Map<UUID, Integer> ACTIVE_THRUST = new HashMap<>();
    private static final int BOOST_COOLDOWN_TICKS = 18; // 0.9s crisp cooldown
    private static final int THRUST_DURATION_TICKS = 14; // Smooth rocket-like continuous propulsion
    private static boolean tickRegistered;

    public SeraphicElytraItem(Properties properties, Item repairItem) {
        super(properties
                .durability(920)
                .rarity(Rarity.EPIC)
                .fireResistant()
                .component(DataComponents.GLIDER, Unit.INSTANCE)
                .component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.CHEST)
                        .setEquipSound(SoundEvents.ARMOR_EQUIP_ELYTRA)
                        .setAsset(ASSET_KEY)
                        .setDamageOnHurt(false)
                        .build())
                .repairable(repairItem));
    }

    public static synchronized void registerServerTick() {
        if (tickRegistered) return;
        tickRegistered = true;
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (ACTIVE_THRUST.isEmpty()) return;
            Iterator<Map.Entry<UUID, Integer>> it = ACTIVE_THRUST.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, Integer> entry = it.next();
                ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
                int left = entry.getValue() - 1;
                if (player == null || !player.isAlive()
                        || !(player.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof SeraphicElytraItem)) {
                    it.remove();
                    continue;
                }
                if (player.isFallFlying()) {
                    // Stronger & faster sustained propulsion than vanilla firework rockets (vanilla ~1.5x, ours ~2.35x!)
                    Vec3 look = player.getLookAngle();
                    Vec3 vel = player.getDeltaMovement();
                    Vec3 next = vel.add(
                            look.x * 0.22D + (look.x * 2.35D - vel.x) * 0.42D,
                            look.y * 0.22D + (look.y * 2.35D - vel.y) * 0.42D,
                            look.z * 0.22D + (look.z * 2.35D - vel.z) * 0.42D
                    );
                    player.setDeltaMovement(next);
                    player.fallDistance = 0.0F;
                    player.needsSync = true;

                    if ((left & 1) == 0) {
                        ServerLevel lvl = (ServerLevel) player.level();
                        lvl.sendParticles(ParticleTypes.END_ROD,
                                player.getX() - look.x * 0.6, player.getY() + 0.6 - look.y * 0.6, player.getZ() - look.z * 0.6,
                                4, 0.25, 0.25, 0.25, 0.03);
                    }
                }
                if (left <= 0) it.remove();
                else entry.setValue(left);
            }
        });
    }

    /**
     * Mode 0 = Right-click forward super-boost (stronger & faster than firework rockets, free!).
     * Mode 1 = Ground Sneak+Jump vertical launch directly into flight.
     */
    public static boolean triggerBoost(ServerPlayer player, boolean verticalTakeoff) {
        if (player == null || !player.isAlive() || player.isSpectator()) return false;
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!(chest.getItem() instanceof SeraphicElytraItem)) return false;

        long now = player.level().getGameTime();
        long ready = BOOST_COOLDOWNS.getOrDefault(player.getUUID(), 0L);
        if (now < ready) return false;
        BOOST_COOLDOWNS.put(player.getUUID(), now + BOOST_COOLDOWN_TICKS);

        Vec3 look = player.getLookAngle();
        if (verticalTakeoff) {
            player.setDeltaMovement(look.x * 0.55D, 1.32D, look.z * 0.55D);
            player.fallDistance = 0.0F;
            player.needsSync = true;
        } else {
            if (!player.onGround() && !player.isFallFlying() && !player.isInLiquid() && !player.getAbilities().flying) {
                player.startFallFlying();
            }
            // Instant initial forward burst + 14 ticks of smooth supersonic angelic propulsion!
            Vec3 burst = look.scale(2.25D);
            if (player.onGround()) {
                burst = new Vec3(look.x * 1.45D, Math.max(0.95D, look.y * 1.35D + 0.75D), look.z * 1.45D);
            }
            player.setDeltaMovement(burst);
            player.fallDistance = 0.0F;
            player.needsSync = true;
            ACTIVE_THRUST.put(player.getUUID(), THRUST_DURATION_TICKS);
        }

        ServerLevel server = (ServerLevel) player.level();
        server.playSound(null, player.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 0.9F, 1.55F);
        server.playSound(null, player.blockPosition(), SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 1.1F, 1.40F);
        server.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8F, 1.65F);
        server.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 0.6, player.getZ(), 22, 0.7, 0.35, 0.7, 0.16);
        server.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.2, player.getZ(), 10, 0.5, 0.15, 0.5, 0.08);
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay tooltipDisplay,
                                Consumer<Component> tooltipAdder, TooltipFlag flag) {
        tooltipAdder.accept(Component.translatable("item.simpleskills.seraphic_elytra.desc")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
        tooltipAdder.accept(Component.translatable("item.simpleskills.seraphic_elytra.boost")
                .withStyle(ChatFormatting.AQUA));
    }
}
