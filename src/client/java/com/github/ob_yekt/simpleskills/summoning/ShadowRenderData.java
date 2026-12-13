package com.github.ob_yekt.simpleskills.summoning;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import java.util.List;
import net.minecraft.network.chat.Component;

/**
 * Extra render-state data that turns any living-entity render state into a shadow. Stored on the state
 * itself (not in a static), so it also works for deferred GUI previews.
 */
public final class ShadowRenderData {
    /** Appearance to draw; absent = render the entity normally. */
    public static final RenderStateDataKey<ShadowAppearance> APPEARANCE = RenderStateDataKey.create(() -> "simpleskills:shadow_appearance");
    /** Opacity multiplier in [0, 1] (aura pulse, rise and dissolve animations). */
    public static final RenderStateDataKey<Float> ALPHA = RenderStateDataKey.create(() -> "simpleskills:shadow_alpha");
    /** Brightening towards white in [0, 1] (energy-form flash of the extraction cinematic). */
    public static final RenderStateDataKey<Float> FLASH = RenderStateDataKey.create(() -> "simpleskills:shadow_flash");

    /** Optional visuals overriding the appearance's own (the aura's ghost look). */
    public static final RenderStateDataKey<ShadowAppearanceVisuals> VISUALS = RenderStateDataKey.create(() -> "simpleskills:shadow_visuals");
    /** Target details or the level plate for a native mob shadow. */
    public static final RenderStateDataKey<List<Component>> WORLD_LABEL = RenderStateDataKey.create(() -> "simpleskills:mob_label");

    private ShadowRenderData() {}
}
