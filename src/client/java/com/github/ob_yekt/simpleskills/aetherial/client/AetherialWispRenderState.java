package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialWispEntity;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public final class AetherialWispRenderState extends LivingEntityRenderState {
    public int variant = AetherialWispEntity.VARIANT_HOLY;
    public int castTicks = 0;
}
