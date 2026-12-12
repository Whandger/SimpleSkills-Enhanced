package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.aetherial.entity.SeraphimPartEntity;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;

/** Invisible hitbox renderer for Celestial Seraphim's 3x3x3 Core and 1.2x1.2 Ring Eye sub-parts. */
public final class SeraphimPartRenderer extends EntityRenderer<SeraphimPartEntity, EntityRenderState> {
    public SeraphimPartRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public EntityRenderState createRenderState() {
        return new EntityRenderState();
    }
}
