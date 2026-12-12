package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialHarpyEntity;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.phys.Vec3;

public final class AetherialHarpyRenderState extends LivingEntityRenderState {
    public int attackType = AetherialHarpyEntity.ATTACK_NONE;
    public int attackTick = 0;
    public float partialTick = 0.0F;
    public Vec3 laserTargetOffset = new Vec3(0.0D, 0.0D, 12.0D);
}
