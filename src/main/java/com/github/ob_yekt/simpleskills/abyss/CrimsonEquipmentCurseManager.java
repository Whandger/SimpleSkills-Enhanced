package com.github.ob_yekt.simpleskills.abyss;

import com.github.ob_yekt.simpleskills.GatheringSpeed;
import com.github.ob_yekt.simpleskills.managers.ConfigManager;
import com.github.ob_yekt.simpleskills.requirements.SkillRequirement;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** Applies a short, continuously refreshed Crimson Blight to players actively using Crimson Crystal gear. */
public final class CrimsonEquipmentCurseManager {
    private static final int EFFECT_DURATION_TICKS = 20; // One second, refreshed twice per second.
    private static final int EFFECT_REFRESH_INTERVAL_TICKS = 10;
    private static final int SELF_DAMAGE_INTERVAL_TICKS = CrimsonBlightEffect.getDamageIntervalTicks(0);
    private static final Map<UUID, Long> NEXT_DAMAGE_TICK = new ConcurrentHashMap<>();

    private CrimsonEquipmentCurseManager() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            long gameTime = server.overworld().getGameTime();
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                UUID uuid = player.getUUID();
                if (!ConfigManager.isEquipmentDebuffMode()
                        || !player.isAlive() || player.isCreative() || player.isSpectator()
                        || !hasActiveCrimsonEquipment(player)) {
                    NEXT_DAMAGE_TICK.remove(uuid);
                    continue;
                }

                if (player.tickCount % EFFECT_REFRESH_INTERVAL_TICKS != 0) continue;

                Holder<MobEffect> effect = BuiltInRegistries.MOB_EFFECT.get(CrimsonBlightEffect.ID).orElse(null);
                if (effect == null) continue;

                MobEffectInstance current = player.getEffect(effect);
                // Do not downgrade or shorten a stronger Crimson Blight applied by combat.
                if (current == null || (current.getAmplifier() == 0 && current.getDuration() <= EFFECT_REFRESH_INTERVAL_TICKS)) {
                    player.addEffect(new MobEffectInstance(
                            effect, EFFECT_DURATION_TICKS, 0, false, true), player);
                }

                long nextDamage = NEXT_DAMAGE_TICK.computeIfAbsent(
                        uuid, ignored -> gameTime + SELF_DAMAGE_INTERVAL_TICKS);
                if (gameTime >= nextDamage) {
                    MobEffectInstance active = player.getEffect(effect);
                    // Gear's one-second effect is refreshed every ten ticks. Longer effects
                    // came from combat and already run their own CrimsonBlightEffect pulses.
                    if (active != null && active.getAmplifier() == 0
                            && active.getDuration() <= EFFECT_DURATION_TICKS + EFFECT_REFRESH_INTERVAL_TICKS) {
                        CrimsonBlightEffect.applyBlightPulse((net.minecraft.server.level.ServerLevel) player.level(), player, 0);
                    }
                    NEXT_DAMAGE_TICK.put(uuid, gameTime + SELF_DAMAGE_INTERVAL_TICKS);
                }
            }

            NEXT_DAMAGE_TICK.keySet().removeIf(uuid -> server.getPlayerList().getPlayer(uuid) == null);
        });
    }

    private static boolean hasActiveCrimsonEquipment(ServerPlayer player) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.isEmpty() || !isCrimsonGear(stack)) continue;
            if (isBelowRecommendedLevel(player, stack)) return true;
        }
        return false;
    }

    /** The self-curse is a DEBUFF for using Crimson equipment before its profession requirement. */
    private static boolean isBelowRecommendedLevel(ServerPlayer player, ItemStack stack) {
        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        SkillRequirement requirement = ConfigManager.getToolRequirement(itemId);
        if (requirement == null) requirement = ConfigManager.getWeaponRequirement(itemId);
        if (requirement == null) requirement = ConfigManager.getArmorRequirement(itemId);
        if (requirement == null) return false;

        int currentLevel = GatheringSpeed.getSkillLevel(player, requirement.getSkill());
        return currentLevel < requirement.getLevel();
    }

    private static boolean isCrimsonGear(ItemStack stack) {
        return stack.is(CrimsonCrystalItems.CRIMSON_CRYSTAL_SWORD)
                || stack.is(CrimsonCrystalItems.CRIMSON_CRYSTAL_PICKAXE)
                || stack.is(CrimsonCrystalItems.CRIMSON_CRYSTAL_AXE)
                || stack.is(CrimsonCrystalItems.CRIMSON_CRYSTAL_SHOVEL)
                || stack.is(CrimsonCrystalItems.CRIMSON_CRYSTAL_HOE)
                || stack.is(CrimsonCrystalItems.CRIMSON_CRYSTAL_HELMET)
                || stack.is(CrimsonCrystalItems.CRIMSON_CRYSTAL_CHESTPLATE)
                || stack.is(CrimsonCrystalItems.CRIMSON_CRYSTAL_LEGGINGS)
                || stack.is(CrimsonCrystalItems.CRIMSON_CRYSTAL_BOOTS);
    }
}
