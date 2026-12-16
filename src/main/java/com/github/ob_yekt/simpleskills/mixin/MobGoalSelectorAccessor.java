package com.github.ob_yekt.simpleskills.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Mob.class)
public interface MobGoalSelectorAccessor {
    @Accessor("goalSelector")
    GoalSelector simpleskills$goalSelector();

    @Accessor("targetSelector")
    GoalSelector simpleskills$targetSelector();
}
