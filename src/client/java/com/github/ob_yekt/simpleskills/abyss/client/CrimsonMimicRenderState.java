package com.github.ob_yekt.simpleskills.abyss.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.Direction;

public final class CrimsonMimicRenderState extends LivingEntityRenderState {
    public int mimicState;
    public int stateTick;
    public float revealProgress;
    public float fissureGlow;
    public Direction attachFace = Direction.UP;
}
