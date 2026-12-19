package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.imbuement.vfx.RuneVfxDraw;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Draws the sword resting on the Rune Table. While the rune is being drawn, the sword
 * rises a little, a magic circle turns on the table and the new rune glows above the chosen place.
 */
public final class RunicTableRenderer implements BlockEntityRenderer<RunicTableBlockEntity, RunicTableRenderer.TableRenderState> {
    private static final int FULL_BRIGHT = 0x00F000F0;
    private final ItemModelResolver itemModelResolver;

    public RunicTableRenderer(BlockEntityRendererProvider.Context context) {
        this.itemModelResolver = context.itemModelResolver();
    }

    @Override
    public TableRenderState createRenderState() {
        return new TableRenderState();
    }

    @Override
    public void extractRenderState(RunicTableBlockEntity blockEntity, TableRenderState state, float partialTick,
                                   Vec3 cameraPosition, @Nullable ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(blockEntity, state, partialTick, cameraPosition, breakProgress);
        BlockPos pos = blockEntity.getBlockPos();
        ItemStack sword = blockEntity.sword();
        long now = RunicTime.millis();
        if (!ItemStack.isSameItemSameComponents(sword, blockEntity.renderedSword)) {
            // A sword was just laid down (or engraved): let it settle onto the table again only when it is new.
            if (!ItemStack.isSameItem(sword, blockEntity.renderedSword)) blockEntity.renderedSince = now;
            blockEntity.renderedSword = sword.copy();
        }
        RunicTableDisplays.Display display = RunicTableDisplays.get(pos);
        state.visible = !sword.isEmpty();
        if (sword.isEmpty()) {
            state.item.clear();
            return;
        }
        state.mode = display == null ? RunicTablePayload.MODE_RESTING : display.mode();
        state.rune = display == null ? null : display.rune();
        state.position = display == null ? -1 : display.position();
        state.sinceChange = display == null ? 10.0F : (now - display.changedAt()) / 1000.0F;
        state.sincePlaced = (now - blockEntity.renderedSince) / 1000.0F;
        state.time = now / 1000.0F;
        if (blockEntity.getLevel() != null) {
            BlockPos above = pos.above();
            state.topLight = LightCoordsUtil.pack(
                    Math.max(6, blockEntity.getLevel().getBrightness(LightLayer.BLOCK, above)),
                    blockEntity.getLevel().getBrightness(LightLayer.SKY, above));
        } else {
            state.topLight = FULL_BRIGHT;
        }
        itemModelResolver.updateForTopItem(state.item, sword, ItemDisplayContext.FIXED,
                blockEntity.getLevel(), null, (int) pos.asLong());
    }

    @Override
    public void submit(TableRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
                       CameraRenderState camera) {
        if (!state.visible || state.item.isEmpty()) return;
        boolean tracing = state.mode == RunicTablePayload.MODE_TRACING;
        float settle = Math.min(1.0F, state.sincePlaced / 0.35F);
        float drop = (1.0F - settle) * (1.0F - settle) * 0.25F;
        float lift = tracing ? Math.min(1.0F, state.sinceChange / 0.6F) * 0.18F
                + (float) Math.sin(state.time * 2.2) * 0.015F : 0.0F;

        poseStack.pushPose();
        poseStack.translate(0.5F, 1.0F + 0.035F + drop + lift, 0.5F);
        poseStack.rotateDegrees(Axis.XP, 90.0F);
        poseStack.rotateDegrees(Axis.ZP, -45.0F);
        poseStack.scale(0.95F, 0.95F, 0.95F);
        state.item.submit(poseStack, collector, tracing ? FULL_BRIGHT : state.topLight, OverlayTexture.NO_OVERLAY, 0);
        poseStack.popPose();

        if (state.rune == null) return;
        int color = state.rune.family().color();
        float strength = tracing ? Math.min(1.0F, state.sinceChange / 0.5F) : 0.35F;
        float pulse = 0.75F + 0.25F * (float) Math.sin(state.time * (tracing ? 6.0 : 2.0));
        double rot = state.time * (tracing ? 0.9 : 0.25);
        // A rune circle turning on the table and the new rune hovering above the sword.
        collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vertices) -> {
            RuneVfxDraw d = new RuneVfxDraw(pose.pose(), vertices, true);
            Vec3 top = new Vec3(0.5, 1.012, 0.5);
            d.sigil(top, 0.46, rot, state.rune.family(), color, strength * pulse, tracing ? 1.0 : 0.6);
            if (tracing) {
                Vec3 at = new Vec3(0.5, 1.0 + 0.55 + lift + Math.sin(state.time * 3.0) * 0.03, 0.5);
                d.glyph(at, new Vec3(Math.cos(rot * 0.5), 0, Math.sin(rot * 0.5)), new Vec3(0, 1, 0),
                        state.rune.family(), 0.11, 0.17, 0.022, color, strength * pulse);
                d.glyph(at, new Vec3(-Math.sin(rot * 0.5), 0, Math.cos(rot * 0.5)), new Vec3(0, 1, 0),
                        state.rune.family(), 0.11, 0.17, 0.022, color, strength * pulse * 0.6F);
                d.beam(top, at, 0.05, 0.12, color, 0.0F, RuneVfxDraw.hot(color, 0.6), strength * 0.6F);
            }
        });
    }

    public static final class TableRenderState extends BlockEntityRenderState {
        public final ItemStackRenderState item = new ItemStackRenderState();
        public boolean visible;
        public int mode;
        public RuneType rune;
        public int position;
        public float sinceChange;
        public float sincePlaced;
        public float time;
        public int topLight = FULL_BRIGHT;
    }
}
