package com.github.ob_yekt.simpleskills.cooking;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4fc;

/**
 * Renders animated food inside the cast-iron frying pan (placement drop, live sizzle,
 * stage-change reactions, 3D spatula flip arc, and smooth withdrawal lift) along with
 * a compact, diegetic 3D world-space Cooking interface floating above and around the pan.
 */
public final class FryingPanRenderer implements BlockEntityRenderer<FryingPanBlockEntity, FryingPanRenderer.PanRenderState> {
    private static final int FULL_BRIGHT = 0x00F000F0;
    private static final double MAX_HUD_DIST_SQ = 9.5D * 9.5D;
    private static final float ATLAS_W = 128.0F;
    private static final float ATLAS_H = 64.0F;
    private static final Identifier HUD_ATLAS = Identifier.fromNamespaceAndPath(
            Simpleskills.MOD_ID, "textures/gui/cooking/pan_hud_elements.png");

    private final ItemModelResolver itemModelResolver;
    private final Font font;

    public FryingPanRenderer(BlockEntityRendererProvider.Context context) {
        this.itemModelResolver = context.itemModelResolver();
        this.font = context.font();
    }

    @Override
    public PanRenderState createRenderState() {
        return new PanRenderState();
    }

    @Override
    public void extractRenderState(FryingPanBlockEntity blockEntity, PanRenderState state,
                                   float partialTick, Vec3 cameraPosition,
                                   @Nullable ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(blockEntity, state, partialTick, cameraPosition, breakProgress);

        ItemStack food = blockEntity.getFoodStack();
        Item rawItem = blockEntity.getRawIngredientItem();
        FryingPanQuality liveVisualQuality = blockEntity.getLiveVisualQuality();

        state.hasFood = !food.isEmpty();
        state.ready = blockEntity.isReady();
        state.canCollect = blockEntity.canCollectNow();
        state.heatActive = blockEntity.getLevel() != null
                && FryingPanBlockEntity.isHeatSourceActive(blockEntity.getLevel(), blockEntity.getBlockPos());
        state.cooking = blockEntity.isCooking() && state.heatActive;
        state.burnt = blockEntity.getQuality() == FryingPanQuality.BURNT;
        state.perfectFlip = blockEntity.wasPerfectFlip();
        state.currentSideOne = !blockEntity.isFlipped();
        state.inPerfectWindow = blockEntity.isInPerfectFlipWindow();
        state.flipAnimationTicks = blockEntity.getFlipAnimationTicks();
        state.insertAnimationTicks = blockEntity.getInsertAnimationTicks();
        state.collectAnimationTicks = blockEntity.getCollectAnimationTicks();
        state.flipFeedbackTicks = blockEntity.getFlipFeedbackTicks();
        state.xpPopupTicks = blockEntity.getXpPopupTicks();
        state.lastAwardedXp = blockEntity.getLastAwardedXp();
        state.lastCollectedPerfect = blockEntity.wasLastCollectedPerfect();
        state.lastFlipPerfect = blockEntity.wasLastFlipPerfect();
        state.collectDirX = blockEntity.getCollectDirX();
        state.collectDirZ = blockEntity.getCollectDirZ();
        state.stagePulseTicks = blockEntity.getClientStagePulseTicks();
        state.cookTicks = blockEntity.getCookTicks();
        state.targetFlipTicks = blockEntity.getTargetFlipTicks();
        state.burnThreshold = blockEntity.getCurrentBurnThreshold();
        state.readyBurnTicks = blockEntity.getReadyBurnTicks();
        state.readyBurnThreshold = blockEntity.getReadyBurnThreshold();
        state.sideOneRecorded = blockEntity.isDisplaySideOneRecorded();
        state.sideTwoRecorded = blockEntity.isDisplaySideTwoRecorded();
        state.sideOneQuality = blockEntity.getDisplaySideOneQuality();
        state.sideTwoQuality = blockEntity.getDisplaySideTwoQuality();
        state.liveQuality = liveVisualQuality;
        state.partialTick = partialTick;
        state.gameTime = blockEntity.getLevel() != null ? blockEntity.getLevel().getGameTime() : 0L;

        double[] bowlOffset = FryingPanBlockEntity.bowlCenterOffset(blockEntity.getBlockState());
        state.bowlX = (float) bowlOffset[0];
        state.bowlZ = (float) bowlOffset[1];

        BlockPos pos = blockEntity.getBlockPos();
        double dx = cameraPosition.x - (pos.getX() + state.bowlX);
        double dy = cameraPosition.y - (pos.getY() + 0.35D);
        double dz = cameraPosition.z - (pos.getZ() + state.bowlZ);
        state.cameraDistSq = dx * dx + dy * dy + dz * dz;
        state.cameraYawRad = (float) Math.atan2(dx, dz);

        if (blockEntity.getLevel() != null) {
            BlockPos above = pos.above();
            state.topLightCoords = LightCoordsUtil.pack(
                    blockEntity.getLevel().getBrightness(LightLayer.BLOCK, above),
                    blockEntity.getLevel().getBrightness(LightLayer.SKY, above));
        } else {
            state.topLightCoords = FULL_BRIGHT;
        }

        if (state.hasFood) {
            ItemStack displayStack = CookingMeatVisuals.createDisplayStack(food, rawItem, liveVisualQuality);
            state.foodName = food.getHoverName();
            itemModelResolver.updateForTopItem(state.item, displayStack, ItemDisplayContext.FIXED,
                    blockEntity.getLevel(), null, (int) pos.asLong());
        } else {
            state.foodName = Component.empty();
            state.item.clear();
        }

        ItemStack ghost = blockEntity.getCollectGhostStack();
        if (!ghost.isEmpty() && state.collectAnimationTicks > 0) {
            state.hasCollectGhost = true;
            itemModelResolver.updateForTopItem(state.collectGhost, ghost, ItemDisplayContext.FIXED,
                    blockEntity.getLevel(), null, (int) pos.asLong() + 17);
        } else {
            state.hasCollectGhost = false;
            state.collectGhost.clear();
        }
    }

    @Override
    public void submit(PanRenderState state, PoseStack poseStack,
                       SubmitNodeCollector collector, CameraRenderState camera) {
        float time = (state.gameTime % 24000L) + state.partialTick;

        // 1. Render smooth withdrawal lift animation after collecting food
        if (state.hasCollectGhost && !state.collectGhost.isEmpty()) {
            submitCollectGhost(state, poseStack, collector);
        }

        // 2. Render floating 3D "+XP" popup rising above the pan after collecting food
        if (state.xpPopupTicks > 0 && state.lastAwardedXp > 0 && state.cameraDistSq <= MAX_HUD_DIST_SQ) {
            submitXpPopup(state, poseStack, collector);
        }

        if (!state.hasFood) return;

        // 2. Render sizzling / flipping / settling food inside the skillet bowl
        if (!state.item.isEmpty()) {
            submitPanFood(state, poseStack, collector, time);
        }

        // 3. Render diegetic 3D world-space Cooking interface above & around the skillet
        if (state.cameraDistSq <= MAX_HUD_DIST_SQ) {
            submitWorldSpaceHud(state, poseStack, collector, time);
        }
    }

    private void submitPanFood(PanRenderState state, PoseStack poseStack,
                               SubmitNodeCollector collector, float time) {
        boolean flipping = state.flipAnimationTicks > 0;
        boolean inserting = state.insertAnimationTicks > 0;
        boolean nearBurn = isNearBurn(state);

        float offsetX = 0.0F;
        float offsetY = 0.0F;
        float offsetZ = 0.0F;
        float scaleXZ = 0.44F;
        float scaleY = 0.44F;
        float rotX = state.currentSideOne ? 0.0F : 180.0F;
        float rotY = 0.0F;
        float rotZ = 0.0F;

        // Entry / placement drop-and-settle bounce
        if (inserting) {
            float t = Mth.clamp(1.0F - (state.insertAnimationTicks - state.partialTick)
                    / (float) FryingPanBlockEntity.INSERT_ANIMATION_TICKS, 0.0F, 1.0F);
            if (t < 0.65F) {
                float drop = t / 0.65F;
                float inv = 1.0F - drop;
                offsetY += inv * inv * 0.24F;
                rotZ += inv * 16.0F;
            } else {
                float bounce = (t - 0.65F) / 0.35F;
                float squash = Mth.sin(bounce * (float) Math.PI);
                offsetY += squash * 0.018F;
                scaleXZ *= 1.0F + squash * 0.07F;
                scaleY *= 1.0F - squash * 0.06F;
            }
        }

        // Natural live sizzle & heat reaction while cooking
        if (state.cooking && !flipping) {
            float sizzleSpeed = nearBurn ? 0.68F : (state.inPerfectWindow ? 0.42F : 0.30F);
            float sizzleAmp = nearBurn ? 0.0055F : (state.inPerfectWindow ? 0.0042F : 0.0026F);
            offsetY += Math.abs(Mth.sin(time * sizzleSpeed)) * sizzleAmp;
            offsetX += Mth.sin(time * (sizzleSpeed * 0.73F)) * (nearBurn ? 0.0065F : 0.0022F);
            offsetZ += Mth.cos(time * (sizzleSpeed * 0.61F)) * (nearBurn ? 0.0065F : 0.0022F);
            rotZ += Mth.sin(time * (sizzleSpeed * 0.85F)) * (nearBurn ? 2.4F : 0.9F);
        }

        // Subtle pulse when doneness advances to a new stage
        if (state.stagePulseTicks > 0 && !flipping) {
            float pt = Mth.clamp(1.0F - (state.stagePulseTicks - state.partialTick)
                    / (float) FryingPanBlockEntity.STAGE_PULSE_TICKS, 0.0F, 1.0F);
            float pop = Mth.sin(pt * (float) Math.PI);
            offsetY += pop * 0.025F;
            scaleXZ *= 1.0F + pop * 0.08F;
            scaleY *= 1.0F + pop * 0.08F;
        }

        // Full 3D chef-toss flip arc with mid-air twist and soft landing bounce
        if (flipping) {
            float ft = Mth.clamp(1.0F - (state.flipAnimationTicks - state.partialTick)
                    / (float) FryingPanBlockEntity.FLIP_ANIMATION_TICKS, 0.0F, 1.0F);
            float arc;
            if (ft < 0.84F) {
                float u = ft / 0.84F;
                arc = Mth.sin(u * (float) Math.PI) * 0.21F;
                // Smooth cubic ease-in-out for the 180-degree flip spin
                float eased = u < 0.5F ? 4.0F * u * u * u : 1.0F - (float) Math.pow(-2.0F * u + 2.0F, 3.0) * 0.5F;
                rotX = state.currentSideOne ? (1.0F - eased) * 180.0F : eased * 180.0F;
                rotY = Mth.sin(u * (float) Math.PI) * 16.0F;
                rotZ = Mth.sin(u * (float) Math.PI) * 10.0F;
            } else {
                float land = (ft - 0.84F) / 0.16F;
                float bounce = Mth.sin(land * (float) Math.PI);
                arc = bounce * 0.016F;
                scaleXZ *= 1.0F + bounce * 0.06F;
            }
            offsetY += arc;
        }

        poseStack.pushPose();
        poseStack.translate(state.bowlX + offsetX, 0.088F + offsetY, state.bowlZ + offsetZ);
        poseStack.rotateDegrees(Axis.YP, rotY);
        poseStack.rotateDegrees(Axis.XP, 90.0F + rotX);
        poseStack.rotateDegrees(Axis.ZP, rotZ);
        poseStack.scale(scaleXZ, scaleY, 0.44F);
        state.item.submit(poseStack, collector, state.topLightCoords, OverlayTexture.NO_OVERLAY, 0);
        poseStack.popPose();
    }

    private void submitCollectGhost(PanRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        float t = Mth.clamp(1.0F - (state.collectAnimationTicks - state.partialTick)
                / (float) FryingPanBlockEntity.COLLECT_ANIMATION_TICKS, 0.0F, 1.0F);
        // Smooth ease-out lift toward the player
        float easeOut = 1.0F - (1.0F - t) * (1.0F - t);
        float liftY = easeOut * 0.44F;
        float glide = easeOut * 0.28F;
        float scale = 0.44F * Mth.lerp(t * t, 1.0F, 0.12F);

        poseStack.pushPose();
        poseStack.translate(
                state.bowlX + state.collectDirX * glide,
                0.095F + liftY,
                state.bowlZ + state.collectDirZ * glide);
        poseStack.rotateDegrees(Axis.YP, t * 75.0F);
        poseStack.rotateDegrees(Axis.XP, 90.0F - easeOut * 55.0F);
        poseStack.scale(scale, scale, scale);
        state.collectGhost.submit(poseStack, collector, state.topLightCoords, OverlayTexture.NO_OVERLAY, 0);
        poseStack.popPose();
    }

    private void submitXpPopup(PanRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        float t = Mth.clamp(1.0F - (state.xpPopupTicks - state.partialTick)
                / (float) FryingPanBlockEntity.XP_POPUP_TICKS, 0.0F, 1.0F);
        float easeOut = 1.0F - (1.0F - t) * (1.0F - t);
        float riseY = (state.hasFood ? 0.76F : 0.44F) + easeOut * 0.28F;
        float popScale = t < 0.16F ? Mth.lerp(t / 0.16F, 0.65F, 1.12F)
                : (t < 0.28F ? Mth.lerp((t - 0.16F) / 0.12F, 1.12F, 1.0F) : 1.0F);
        float fade = t > 0.65F ? Mth.clamp(1.0F - (t - 0.65F) / 0.35F, 0.0F, 1.0F) : 1.0F;
        if (fade <= 0.04F) return;

        poseStack.pushPose();
        poseStack.translate(state.bowlX, riseY, state.bowlZ);
        poseStack.rotateDegrees(Axis.YP, state.cameraYawRad * Mth.RAD_TO_DEG);
        poseStack.rotateDegrees(Axis.XP, -10.0F);
        poseStack.scale(popScale, popScale, popScale);

        Component xpText = Component.translatable("ui.simpleskills.frying_pan.xp_popup", state.lastAwardedXp);
        int alphaByte = Mth.clamp(Math.round(fade * 255.0F), 8, 255);
        int colorRgb = state.lastCollectedPerfect ? 0xFFE04D : 0x7CFF8A;
        submitWorldText(poseStack, collector, xpText, 0.0F, 0.0F, 0.012F,
                0.0082F, true, (alphaByte << 24) | colorRgb);

        if (state.lastCollectedPerfect) {
            float halfW = (this.font.width(xpText.getVisualOrderText()) * 0.0082F) * 0.5F;
            collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(HUD_ATLAS), (pose, vc) -> {
                float starSize = 0.092F;
                drawSprite(pose, vc, -halfW - starSize - 0.015F, -starSize * 0.72F,
                        starSize, starSize, 0.012F, 80, 0, 16, 16, 1.0F, 1.0F, 1.0F, fade);
            });
        }
        poseStack.popPose();
    }

    private void submitWorldSpaceHud(PanRenderState state, PoseStack poseStack,
                                     SubmitNodeCollector collector, float time) {
        // Gentle distance fade near the outer visibility boundary
        float dist = (float) Math.sqrt(state.cameraDistSq);
        float alpha = Mth.clamp((9.5F - dist) / 2.0F, 0.0F, 1.0F);
        if (alpha <= 0.04F) return;

        float bob = Mth.sin(time * 0.09F) * 0.008F;
        boolean nearBurn = isNearBurn(state);
        float pulse = 0.5F + 0.5F * Mth.sin(time * (nearBurn ? 0.55F : 0.24F));

        poseStack.pushPose();
        // Anchor cleanly above the skillet bowl, facing the camera yaw with a gentle ergonomic tilt
        poseStack.translate(state.bowlX, 0.36F + bob, state.bowlZ);
        poseStack.rotateDegrees(Axis.YP, state.cameraYawRad * Mth.RAD_TO_DEG);
        poseStack.rotateDegrees(Axis.XP, -10.0F);

        // --- 1. 3D Segmented Progress Ribbon (center, y = 0.14) ---
        float barW = 0.58F;
        float barH = 0.096F;
        float barY = 0.14F;
        float progress = computeProgress(state);
        int fillArgb = progressColor(state, progress, nearBurn, pulse);

        // Subtle 3D depth backing for the progress bar (thin extruded steel edge, NOT a big black slab)
        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vc) -> {
            Matrix4fc m = pose.pose();
            float halfW = barW * 0.5F - 0.012F;
            float halfH = barH * 0.5F - 0.012F;
            float zBack = -0.010F;
            float zMid = -0.002F;

            // Thin 3D steel back extrusion
            addColorBox(m, vc, -halfW, halfW, barY - halfH, barY + halfH, zBack, zMid,
                    0.11F, 0.12F, 0.15F, 0.88F * alpha);

            // Stage zone indicators inside the recessed track (Raw | Med-Rare | Ideal Gold | Well | Burn)
            float trackL = -barW * 0.5F + 0.022F;
            float trackR = barW * 0.5F - 0.022F;
            float trackB = barY - barH * 0.5F + 0.020F;
            float trackT = barY + barH * 0.5F - 0.020F;
            float trackSpan = trackR - trackL;

            if (!state.ready && !state.burnt) {
                float burnMax = Math.max(1.0F, (float) state.burnThreshold);
                float zRare = Mth.clamp(40.0F / burnMax, 0.0F, 1.0F);
                float zMedStart = Mth.clamp(90.0F / burnMax, 0.0F, 1.0F);
                float zMedEnd = Mth.clamp(110.0F / burnMax, 0.0F, 1.0F);
                float zWellEnd = Mth.clamp(135.0F / burnMax, 0.0F, 1.0F);

                // Subtle colored zone guide strip along bottom of track
                float stripT = trackB + (trackT - trackB) * 0.28F;
                addFlatQuad(m, vc, trackL, trackL + trackSpan * zRare, trackB, stripT, 0.001F,
                        0.45F, 0.25F, 0.25F, 0.55F * alpha);
                addFlatQuad(m, vc, trackL + trackSpan * zRare, trackL + trackSpan * zMedStart, trackB, stripT, 0.001F,
                        0.85F, 0.52F, 0.24F, 0.65F * alpha);
                addFlatQuad(m, vc, trackL + trackSpan * zMedStart, trackL + trackSpan * zMedEnd, trackB, stripT, 0.001F,
                        0.32F, 0.92F, 0.42F, 0.85F * alpha);
                addFlatQuad(m, vc, trackL + trackSpan * zMedEnd, trackL + trackSpan * zWellEnd, trackB, stripT, 0.001F,
                        0.85F, 0.56F, 0.18F, 0.70F * alpha);
                addFlatQuad(m, vc, trackL + trackSpan * zWellEnd, trackR, trackB, stripT, 0.001F,
                        0.92F, 0.18F, 0.12F, 0.80F * alpha);
            }

            // Live progress fill bar (with top highlight edge for 3D sheen)
            float fillR = trackL + trackSpan * progress;
            if (fillR > trackL + 0.002F) {
                float r = ((fillArgb >> 16) & 0xFF) / 255.0F;
                float g = ((fillArgb >> 8) & 0xFF) / 255.0F;
                float b = (fillArgb & 0xFF) / 255.0F;
                addFlatQuad(m, vc, trackL, fillR, trackB + 0.004F, trackT - 0.002F, 0.0025F,
                        r, g, b, 0.95F * alpha);
                addFlatQuad(m, vc, trackL, fillR, trackT - 0.011F, trackT - 0.002F, 0.0030F,
                        Math.min(1.0F, r + 0.22F), Math.min(1.0F, g + 0.22F), Math.min(1.0F, b + 0.22F), 0.75F * alpha);
            }
        });

        // --- 2. Textured Pixel-Art Sprites (frame, side medallions, flame, cues, warning, star) ---
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(HUD_ATLAS), (pose, vc) -> {
            // Sleek riveted iron-and-brass progress bar frame (96x16 at 0, 16)
            drawSprite(pose, vc, -barW * 0.5F, barY - barH * 0.5F, barW, barH, 0.004F,
                    0, 16, 96, 16, 1.0F, 1.0F, 1.0F, alpha);

            // Sweet-spot golden diamond pointer on the progress bar (16x16 at 0, 32)
            if (!state.ready && !state.burnt) {
                float trackL = -barW * 0.5F + 0.022F;
                float trackSpan = barW - 0.044F;
                float targetFrac = Mth.clamp(state.targetFlipTicks / (float) Math.max(1, state.burnThreshold), 0.0F, 1.0F);
                float px = trackL + trackSpan * targetFrac;
                float pScale = state.inPerfectWindow ? (0.092F + pulse * 0.016F) : 0.078F;
                drawSprite(pose, vc, px - pScale * 0.5F, barY + barH * 0.10F, pScale, pScale, 0.008F,
                        0, 32, 16, 16, 1.0F, 1.0F, 1.0F, alpha);
            }

            // Side A & Side B flanking medallions (left and right of the bar)
            float medSize = 0.118F;
            float medX = barW * 0.5F + 0.072F;
            drawSideMedallion(pose, vc, -medX, barY, medSize, state.sideOneRecorded, state.sideOneQuality,
                    state.currentSideOne && state.cooking, pulse, alpha);
            drawSideMedallion(pose, vc, medX, barY, medSize, state.sideTwoRecorded, state.sideTwoQuality,
                    !state.currentSideOne && state.cooking, pulse, alpha);

            // Top food crest golden corner-brackets (around the mini food icon)
            float crestX = -0.22F;
            float crestY = 0.31F;
            float crestSize = 0.145F;
            drawSprite(pose, vc, crestX - crestSize * 0.5F, crestY - crestSize * 0.5F,
                    crestSize, crestSize, 0.003F, 112, 16, 16, 16, 1.0F, 1.0F, 1.0F, alpha);

            // Bottom row: Flame / heat indicator on the left
            float badgeY = 0.028F;
            float badgeSize = 0.098F;
            if (state.heatActive) {
                int flameU = ((state.gameTime / 4L) % 2L == 0L) ? 0 : 16;
                drawSprite(pose, vc, -0.24F - badgeSize * 0.5F, badgeY - badgeSize * 0.5F,
                        badgeSize, badgeSize, 0.005F, flameU, 0, 16, 16, 1.0F, 1.0F, 1.0F, alpha);
            } else {
                drawSprite(pose, vc, -0.24F - badgeSize * 0.5F, badgeY - badgeSize * 0.5F,
                        badgeSize, badgeSize, 0.005F, 32, 0, 16, 16, 0.9F, 0.9F, 0.95F, alpha);
            }

            // Contextual status & interaction badge on the right/center of the bottom row
            float cueX = 0.24F;
            if (state.flipFeedbackTicks > 0 && state.lastFlipPerfect) {
                float s = badgeSize * (1.05F + pulse * 0.18F);
                drawSprite(pose, vc, cueX - s * 0.5F, badgeY - s * 0.5F, s, s, 0.006F,
                        80, 0, 16, 16, 1.0F, 1.0F, 1.0F, alpha);
            } else if (state.burnt) {
                drawSprite(pose, vc, cueX - badgeSize * 0.5F, badgeY - badgeSize * 0.5F,
                        badgeSize, badgeSize, 0.006F, 64, 0, 16, 16, 1.0F, 1.0F, 1.0F, alpha);
            } else if (nearBurn) {
                float s = badgeSize * (0.98F + pulse * 0.22F);
                drawSprite(pose, vc, cueX - s * 0.5F, badgeY - s * 0.5F, s, s, 0.006F,
                        48, 0, 16, 16, 1.0F, 1.0F, 1.0F, alpha);
            } else if (state.canCollect || state.ready) {
                float liftBob = Mth.sin(time * 0.28F) * 0.012F;
                drawSprite(pose, vc, cueX - badgeSize * 0.5F, badgeY - badgeSize * 0.5F + liftBob,
                        badgeSize, badgeSize, 0.006F, 112, 0, 16, 16, 1.0F, 1.0F, 1.0F, alpha);
                if (state.perfectFlip || state.liveQuality == FryingPanQuality.MEDIUM) {
                    drawSprite(pose, vc, crestX + crestSize * 0.34F, crestY + crestSize * 0.20F,
                            0.072F, 0.072F, 0.012F, 80, 0, 16, 16, 1.0F, 1.0F, 1.0F, alpha);
                }
            } else if (state.inPerfectWindow) {
                float s = badgeSize * (1.02F + pulse * 0.16F);
                drawSprite(pose, vc, cueX - s * 0.5F, badgeY - s * 0.5F, s, s, 0.006F,
                        96, 0, 16, 16, 1.0F, 1.0F, 1.0F, alpha);
                drawSprite(pose, vc, crestX + crestSize * 0.34F, crestY + crestSize * 0.20F,
                        0.075F, 0.075F, 0.012F, 80, 0, 16, 16, 1.0F, 1.0F, 1.0F, alpha);
            } else if (state.heatActive) {
                drawSprite(pose, vc, cueX - badgeSize * 0.5F, badgeY - badgeSize * 0.5F,
                        badgeSize, badgeSize, 0.006F, 96, 0, 16, 16, 0.85F, 0.85F, 0.85F, alpha * 0.85F);
            }
        });

        // --- 3. Crisp Mini 3D Food Icon inside the Top Crest ---
        if (!state.item.isEmpty()) {
            poseStack.pushPose();
            poseStack.translate(-0.22F, 0.31F, 0.008F);
            float iconScale = state.stagePulseTicks > 0 ? 0.128F : 0.112F;
            poseStack.scale(iconScale, iconScale, iconScale * 0.35F);
            state.item.submit(poseStack, collector, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }

        // --- 4. Crisp Native Minecraft Font Text (Food Name, Doneness, Status Cue, A/B labels) ---
        int alphaByte = Mth.clamp(Math.round(alpha * 255.0F), 8, 255);
        int textAlphaMask = alphaByte << 24;

        // Food Name (top right of crest)
        submitWorldText(poseStack, collector, state.foodName, -0.125F, 0.352F, 0.008F,
                0.0068F, false, textAlphaMask | 0xFFF5E6);

        // Current Doneness State right beneath food name
        Component stageText = Component.translatable(state.liveQuality.translationKey());
        int stageColor = qualityColorRgb(state.liveQuality);
        submitWorldText(poseStack, collector, stageText, -0.125F, 0.285F, 0.008F,
                0.0060F, false, textAlphaMask | stageColor);

        // Action / Status Prompt centered on the bottom row
        Component statusLine = resolveStatusPrompt(state, nearBurn);
        int statusColor = resolveStatusColorRgb(state, nearBurn);
        submitWorldText(poseStack, collector, statusLine, 0.0F, 0.044F, 0.008F,
                0.0062F, true, textAlphaMask | statusColor);

        // Tiny crisp A / B labels beneath the side medallions
        float medX = barW * 0.5F + 0.072F;
        submitWorldText(poseStack, collector, Component.literal("A"), -medX, barY - 0.068F, 0.008F,
                0.0052F, true, textAlphaMask | (state.currentSideOne && state.cooking ? 0xFFE37A : 0xB8C0CC));
        submitWorldText(poseStack, collector, Component.literal("B"), medX, barY - 0.068F, 0.008F,
                0.0052F, true, textAlphaMask | (!state.currentSideOne && state.cooking ? 0xFFE37A : 0xB8C0CC));

        poseStack.popPose();
    }

    private void submitWorldText(PoseStack poseStack, SubmitNodeCollector collector,
                                 Component text, float x, float y, float z,
                                 float scale, boolean centered, int argb) {
        FormattedCharSequence seq = text.getVisualOrderText();
        float drawX = centered ? -this.font.width(seq) * 0.5F : 0.0F;
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        poseStack.scale(scale, -scale, scale);
        collector.submitText(poseStack, drawX, 0.0F, seq, true,
                Font.DisplayMode.POLYGON_OFFSET, FULL_BRIGHT, argb, 0, 0);
        poseStack.popPose();
    }

    private static Component resolveStatusPrompt(PanRenderState state, boolean nearBurn) {
        if (state.flipFeedbackTicks > 0) {
            return Component.translatable(state.lastFlipPerfect
                    ? "ui.simpleskills.frying_pan.perfect_flipped"
                    : "ui.simpleskills.frying_pan.flipped");
        }
        if (state.burnt) return Component.translatable("ui.simpleskills.frying_pan.burnt");
        if (!state.heatActive) return Component.translatable("ui.simpleskills.frying_pan.no_heat");
        if (nearBurn) return Component.translatable("ui.simpleskills.frying_pan.burn_warning");
        if (state.ready || state.canCollect) return Component.translatable("ui.simpleskills.frying_pan.ready");
        if (state.inPerfectWindow) return Component.translatable("ui.simpleskills.frying_pan.flip_now");
        int percent = Mth.clamp(
                Math.round(state.cookTicks * 100.0F / Math.max(1, state.targetFlipTicks)), 0, 999);
        return Component.translatable("ui.simpleskills.frying_pan.cook",
                state.currentSideOne ? "A" : "B", percent);
    }

    private static int resolveStatusColorRgb(PanRenderState state, boolean nearBurn) {
        if (state.flipFeedbackTicks > 0) return state.lastFlipPerfect ? 0xFFE052 : 0x8AF29C;
        if (state.burnt) return 0xFF4238;
        if (!state.heatActive) return 0x9EA8B8;
        if (nearBurn) return 0xFF5238;
        if (state.ready || state.canCollect) return 0x6BFF84;
        if (state.inPerfectWindow) return 0xFFE65C;
        return 0xF2E5C9;
    }

    private static boolean isNearBurn(PanRenderState state) {
        if (state.burnt || !state.heatActive) return false;
        if (state.ready) {
            return state.readyBurnTicks / (float) Math.max(1, state.readyBurnThreshold) > 0.58F;
        }
        return state.cookTicks / (float) Math.max(1, state.burnThreshold) > 0.78F;
    }

    private static float computeProgress(PanRenderState state) {
        if (state.burnt) return 1.0F;
        if (state.ready) {
            return Mth.clamp(state.readyBurnTicks / (float) Math.max(1, state.readyBurnThreshold), 0.0F, 1.0F);
        }
        return Mth.clamp(state.cookTicks / (float) Math.max(1, state.burnThreshold), 0.0F, 1.0F);
    }

    private static int progressColor(PanRenderState state, float progress, boolean nearBurn, float pulse) {
        if (state.burnt) return 0xFFCC291F;
        if (!state.heatActive) return 0xFF7D8694;
        if (nearBurn) {
            int g = Math.round(Mth.lerp(pulse, 36.0F, 92.0F));
            return (0xFF << 24) | (0xFF << 16) | (g << 8) | 0x1E;
        }
        if (state.ready) return 0xFF47E667;
        if (state.inPerfectWindow) return 0xFF66FF78;
        float normTicks = state.cookTicks * 100.0F / Math.max(1, state.targetFlipTicks);
        if (normTicks < 40.0F) return 0xFFE0775E;
        if (normTicks < 90.0F) return 0xFFF5A93B;
        if (normTicks <= 115.0F) return 0xFF4CE86A;
        return 0xFFEB7D2A;
    }

    private static int qualityColorRgb(FryingPanQuality q) {
        return switch (q) {
            case RAW -> 0xF28A80;
            case RARE -> 0xF2A072;
            case MEDIUM_RARE -> 0xF5B762;
            case MEDIUM -> 0x6BFF7D;
            case MEDIUM_WELL -> 0xE6A245;
            case WELL_DONE -> 0xCC7B38;
            case BURNT -> 0xFF4238;
        };
    }

    private static void drawSideMedallion(PoseStack.Pose pose, VertexConsumer vc,
                                          float cx, float cy, float size,
                                          boolean recorded, FryingPanQuality quality,
                                          boolean activeSide, float pulse, float alpha) {
        float scale = activeSide ? size * (1.0F + pulse * 0.06F) : size;
        // Gem fill tinted by doneness tier (16x16 at 16, 32)
        int rgb = recorded ? qualityColorRgb(quality) : 0x3D434F;
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        drawSprite(pose, vc, cx - scale * 0.5F, cy - scale * 0.5F, scale, scale, 0.002F,
                16, 32, 16, 16, r, g, b, alpha * (recorded ? 0.95F : 0.65F));

        // Iron-and-brass octagonal bezel frame (16x16 at 96, 16)
        float frameBright = activeSide ? (0.95F + pulse * 0.15F) : 0.85F;
        drawSprite(pose, vc, cx - scale * 0.5F, cy - scale * 0.5F, scale, scale, 0.004F,
                96, 16, 16, 16,
                Math.min(1.0F, frameBright), Math.min(1.0F, frameBright), Math.min(1.0F, frameBright), alpha);
    }

    private static void drawSprite(PoseStack.Pose pose, VertexConsumer vc,
                                   float x, float y, float w, float h, float z,
                                   int uPx, int vPx, int wPx, int hPx,
                                   float r, float g, float b, float a) {
        float u0 = uPx / ATLAS_W;
        float v0 = vPx / ATLAS_H;
        float u1 = (uPx + wPx) / ATLAS_W;
        float v1 = (vPx + hPx) / ATLAS_H;
        int ri = Mth.clamp(Math.round(r * 255.0F), 0, 255);
        int gi = Mth.clamp(Math.round(g * 255.0F), 0, 255);
        int bi = Mth.clamp(Math.round(b * 255.0F), 0, 255);
        int ai = Mth.clamp(Math.round(a * 255.0F), 0, 255);
        Matrix4fc m = pose.pose();

        vc.addVertex(m, x, y + h, z).setColor(ri, gi, bi, ai).setUv(u0, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0.0F, 0.0F, 1.0F);
        vc.addVertex(m, x, y, z).setColor(ri, gi, bi, ai).setUv(u0, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0.0F, 0.0F, 1.0F);
        vc.addVertex(m, x + w, y, z).setColor(ri, gi, bi, ai).setUv(u1, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0.0F, 0.0F, 1.0F);
        vc.addVertex(m, x + w, y + h, z).setColor(ri, gi, bi, ai).setUv(u1, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0.0F, 0.0F, 1.0F);
    }

    private static void addColorBox(Matrix4fc m, VertexConsumer vc,
                                    float x1, float x2, float y1, float y2, float z1, float z2,
                                    float r, float g, float b, float a) {
        // Front & back
        addFlatQuad(m, vc, x1, x2, y1, y2, z2, r, g, b, a);
        addFlatQuad(m, vc, x2, x1, y1, y2, z1, r * 0.7F, g * 0.7F, b * 0.7F, a);
        // Top & bottom
        addQuad(m, vc, x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1, r * 1.15F, g * 1.15F, b * 1.15F, a);
        addQuad(m, vc, x1, y1, z2, x1, y1, z1, x2, y1, z1, x2, y1, z2, r * 0.65F, g * 0.65F, b * 0.65F, a);
        // Left & right
        addQuad(m, vc, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1, r * 0.85F, g * 0.85F, b * 0.85F, a);
        addQuad(m, vc, x2, y1, z2, x2, y1, z1, x2, y2, z1, x2, y2, z2, r * 0.85F, g * 0.85F, b * 0.85F, a);
    }

    private static void addFlatQuad(Matrix4fc m, VertexConsumer vc,
                                    float x1, float x2, float y1, float y2, float z,
                                    float r, float g, float b, float a) {
        addQuad(m, vc, x1, y2, z, x1, y1, z, x2, y1, z, x2, y2, z, r, g, b, a);
    }

    private static void addQuad(Matrix4fc m, VertexConsumer vc,
                                float x1, float y1, float z1,
                                float x2, float y2, float z2,
                                float x3, float y3, float z3,
                                float x4, float y4, float z4,
                                float r, float g, float b, float a) {
        vc.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
        vc.addVertex(m, x2, y2, z2).setColor(r, g, b, a);
        vc.addVertex(m, x3, y3, z3).setColor(r, g, b, a);
        vc.addVertex(m, x4, y4, z4).setColor(r, g, b, a);
    }

    public static final class PanRenderState extends BlockEntityRenderState {
        public final ItemStackRenderState item = new ItemStackRenderState();
        public final ItemStackRenderState collectGhost = new ItemStackRenderState();
        public Component foodName = Component.empty();
        public boolean hasFood;
        public boolean hasCollectGhost;
        public boolean cooking;
        public boolean heatActive;
        public boolean ready;
        public boolean canCollect;
        public boolean burnt;
        public boolean perfectFlip;
        public boolean currentSideOne;
        public boolean inPerfectWindow;
        public boolean sideOneRecorded;
        public boolean sideTwoRecorded;
        public boolean lastFlipPerfect;
        public int flipAnimationTicks;
        public int insertAnimationTicks;
        public int collectAnimationTicks;
        public int flipFeedbackTicks;
        public int xpPopupTicks;
        public int lastAwardedXp;
        public boolean lastCollectedPerfect;
        public int stagePulseTicks;
        public float collectDirX;
        public float collectDirZ;
        public float bowlX = 0.5F;
        public float bowlZ = 0.5625F;
        public double cameraDistSq;
        public float cameraYawRad;
        public int cookTicks;
        public int targetFlipTicks = FryingPanBlockEntity.TARGET_FLIP_TICKS;
        public int burnThreshold = FryingPanBlockEntity.BURN_TICKS;
        public int readyBurnTicks;
        public int readyBurnThreshold = FryingPanBlockEntity.READY_BURN_TICKS;
        public FryingPanQuality sideOneQuality = FryingPanQuality.RAW;
        public FryingPanQuality sideTwoQuality = FryingPanQuality.RAW;
        public FryingPanQuality liveQuality = FryingPanQuality.RAW;
        public int topLightCoords = FULL_BRIGHT;
        public float partialTick;
        public long gameTime;
    }
}
