package com.github.ob_yekt.simpleskills.aetherial.item;

import com.github.ob_yekt.simpleskills.Simpleskills;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Seraphic Angel-Wing Elytra — crafted by infusing a vanilla Elytra with a Seraphic Feather.
 * Renders as luminous white-and-gold angel wings via Minecraft 26.3's EquipmentAsset WINGS layer,
 * and grants a rocket-free vertical upward boost when sneaking + jumping or pressing boost!
 */
public final class SeraphicElytraItem extends Item {
    public static final ResourceKey<EquipmentAsset> ASSET_KEY = ResourceKey.create(
            EquipmentAssets.ROOT_ID,
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "seraphic_elytra")
    );

    private static final Map<UUID, Long> BOOST_COOLDOWNS = new HashMap<>();
    private static final int BOOST_COOLDOWN_TICKS = 36; // 1.8s cooldown between free vertical surges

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

    /** Triggers a rocket-free angelic vertical + forward updraft impulse for a player wearing Seraphic Elytra. */
    public static boolean tryVerticalBoost(ServerPlayer player) {
        if (player == null || !player.isAlive() || player.isSpectator()) return false;
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!(chest.getItem() instanceof SeraphicElytraItem)) return false;

        long now = player.level().getGameTime();
        long ready = BOOST_COOLDOWNS.getOrDefault(player.getUUID(), 0L);
        if (now < ready) return false;
        BOOST_COOLDOWNS.put(player.getUUID(), now + BOOST_COOLDOWN_TICKS);

        Vec3 look = player.getLookAngle();
        Vec3 vel = player.getDeltaMovement();
        // Strong vertical lift + gentle forward glide momentum — zero fireworks required!
        Vec3 boosted = player.isFallFlying()
                ? new Vec3(vel.x * 0.55 + look.x * 0.85, Math.max(0.82, vel.y * 0.3 + 0.92 + look.y * 0.35), vel.z * 0.55 + look.z * 0.85)
                : new Vec3(vel.x * 0.6 + look.x * 0.38, 1.18, vel.z * 0.6 + look.z * 0.38);
        player.setDeltaMovement(boosted);
        player.fallDistance = 0.0F;
        player.needsSync = true;

        ServerLevel server = (ServerLevel) player.level();
        server.playSound(null, player.blockPosition(), SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 1.0F, 1.45F);
        server.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85F, 1.55F);
        server.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 0.6, player.getZ(), 18, 0.7, 0.3, 0.7, 0.14);
        server.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.2, player.getZ(), 10, 0.5, 0.15, 0.5, 0.08);
        return true;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide() && player instanceof ServerPlayer sp
                && sp.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof SeraphicElytraItem) {
            if (tryVerticalBoost(sp)) return InteractionResult.SUCCESS;
        }
        return super.use(level, player, hand);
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
