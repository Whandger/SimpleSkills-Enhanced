package com.github.ob_yekt.simpleskills.imbuement.vfx;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * The light layer of the rune effects: additive like vanilla lightning, but it never writes depth. Vanilla
 * lightning does, so a faint glow drawn first hid the coloured body just behind it (Crimson Harvest's blade
 * vanished in some frames) and tore other glows into stripes, depending on the order the game drew them in.
 */
public final class RuneGlowRenderType {
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.LIGHTNING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "pipeline/rune_glow"))
                    .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                    .build());

    public static final RenderType GLOW = RenderType.create("simpleskills_rune_glow",
            RenderSetup.builder(PIPELINE).sortOnUpload().createRenderSetup());

    private RuneGlowRenderType() {}

    /** Registers the pipeline with the others, before the shaders are first compiled. */
    public static void init() {}
}
