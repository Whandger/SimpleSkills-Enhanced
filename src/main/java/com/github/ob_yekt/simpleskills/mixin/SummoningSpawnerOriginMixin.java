package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.summoning.SummoningManager;
import com.github.ob_yekt.simpleskills.summoning.WorldMobScaling;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Summoning anti-farming: tags mobs created by monster spawners and trial spawners (persistent entity tag),
 * so their aura drops and shadow combat XP use the reduced spawner multipliers.
 */
@Mixin(Mob.class)
public abstract class SummoningSpawnerOriginMixin {
    @Inject(method = "finalizeSpawn", at = @At("HEAD"))
    private void simpleskills$tagSpawnerOrigin(ServerLevelAccessor level, DifficultyInstance difficulty,
                                               EntitySpawnReason reason, SpawnGroupData groupData,
                                               CallbackInfoReturnable<SpawnGroupData> cir) {
        if (reason == EntitySpawnReason.SPAWNER || reason == EntitySpawnReason.TRIAL_SPAWNER) {
            ((Mob) (Object) this).addTag(SummoningManager.SPAWNER_TAG);
        }
    }

    @Inject(method = "finalizeSpawn", at = @At("TAIL"))
    private void simpleskills$applyNaturalMobVariant(ServerLevelAccessor level, DifficultyInstance difficulty,
                                                      EntitySpawnReason reason, SpawnGroupData groupData,
                                                      CallbackInfoReturnable<SpawnGroupData> cir) {
        if ((reason == EntitySpawnReason.NATURAL || reason == EntitySpawnReason.CHUNK_GENERATION)
                && level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            WorldMobScaling.queueNaturalVariant((Mob) (Object) this, serverLevel);
        }
    }
}
