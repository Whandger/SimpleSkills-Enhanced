package com.github.ob_yekt.simpleskills.mixin.FISHING;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.Skills;
import com.github.ob_yekt.simpleskills.fishing.FishingManager;
import com.github.ob_yekt.simpleskills.fishing.FishingProgression;
import com.github.ob_yekt.simpleskills.managers.ConfigManager;
import com.github.ob_yekt.simpleskills.managers.XPManager;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FishingHook.class)
public abstract class FishingBobberEntityMixin {

    // 1) Grant fishing XP when a catch spawns - using WrapOperation for compatibility
    @WrapOperation(
            method = "retrieve",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"
            )
    )
    private boolean simpleskills$grantFishingXp(Level world, Entity entity, Operation<Boolean> original) {
        boolean result = original.call(world, entity);

        // With the fishing minigame enabled, XP is granted by FishingManager once a catch is confirmed.
        // This vanilla path only runs when the minigame is off for this player (no duplicated XP).
        FishingHook self = (FishingHook) (Object) this;
        if (result && entity instanceof ItemEntity && !FishingManager.isMinigameActiveFor(self)) {
            Player player = self.getPlayerOwner();
            if (player instanceof ServerPlayer sp && !world.isClientSide()) {
                // Vanilla fishing always pays 50% of the minigame's reference XP.
                int xp = FishingProgression.vanillaCatchXp(ConfigManager.getFishingXP("catch", Skills.FISHING));
                if (xp > 0) XPManager.addXPWithNotification(sp, Skills.FISHING, xp);
                Simpleskills.LOGGER.debug("Granted {} Fishing XP for {}.", xp, player.getName().getString());
            }
        }

        return result;
    }

    // 2) Faster bites based on level (apply after vanilla logic for stability)
    @Inject(method = "catchingFish", at = @At("TAIL"))
    private void simpleskills$applyFishingLevelBonus(CallbackInfo ci) {
        FishingHook self = (FishingHook) (Object) this;
        // With the minigame active the level bonus lives in Fish Attraction Speed instead.
        if (FishingManager.isMinigameActiveFor(self) || !ConfigManager.isFishingSpeedBonusEnabled()) {
            return;
        }

        Player player = self.getPlayerOwner();
        if (!(player instanceof ServerPlayer sp) || player.level().isClientSide()) return;

        int level = XPManager.getSkillLevel(sp.getStringUUID(), Skills.FISHING);
        int wait = ((FishingBobberEntityAccessor) self).getWaitCountdown();
        if (wait > 0 && level > 0) {
            double mult = 1.0 - (level * 0.005); // 0.5% per level
            int adjusted = (int) (wait * Math.max(0.20, mult)); // Never below 20% of vanilla
            if (adjusted < wait) {
                ((FishingBobberEntityAccessor) self).setWaitCountdown(adjusted);
                Simpleskills.LOGGER.debug("Fishing waitCountdown -> {} (lvl {}) for {}",
                        adjusted, level, player.getName().getString());
            }
        }
    }
}