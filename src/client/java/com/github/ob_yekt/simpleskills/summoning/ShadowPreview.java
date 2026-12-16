package com.github.ob_yekt.simpleskills.summoning;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** 3D creature previews for the summoning screens, drawn with the same appearance pipeline as the world. */
public final class ShadowPreview {
    private ShadowPreview() {}

    public static @Nullable EntityType<?> type(String mobId) {
        Identifier id = Identifier.tryParse(mobId == null ? "" : mobId);
        return id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
    }

    /**
     * Draws {@code mobId} inside the box. {@code appearance} null draws the creature with its normal look.
     * Returns false when the creature cannot be previewed (the caller draws a placeholder).
     */
    public static boolean draw(GuiGraphicsExtractor g, String mobId, @Nullable ShadowAppearance appearance,
                               int x0, int y0, int x1, int y1, float yaw, float ticks, float alpha, float flash) {
        return draw(g, mobId, appearance, x0, y0, x1, y1, yaw, ticks, alpha, flash, -1.0F);
    }

    /**
     * Same, with the creature's feet {@code feetMargin} pixels above the box bottom (standing on a pedestal or a
     * floor circle) instead of centred. Box coordinates are screen GUI coordinates: entity pictures ignore the
     * GUI pose, so scaled screens must pass already-transformed boxes.
     */
    public static boolean draw(GuiGraphicsExtractor g, String mobId, @Nullable ShadowAppearance appearance,
                               int x0, int y0, int x1, int y1, float yaw, float ticks, float alpha, float flash,
                               float feetMargin) {
        return draw(g, mobId, appearance, x0, y0, x1, y1, yaw, ticks, alpha, flash, feetMargin, 0.85F);
    }

    /**
     * As above; {@code maxBlocksScale} caps the pixels per block at that fraction of the box height, so small
     * creatures are enlarged only that far (long bodies like wolves need a lower cap in tiny square boxes).
     */
    public static boolean draw(GuiGraphicsExtractor g, String mobId, @Nullable ShadowAppearance appearance,
                               int x0, int y0, int x1, int y1, float yaw, float ticks, float alpha, float flash,
                               float feetMargin, float maxBlocksScale) {
        EntityType<?> type = type(mobId);
        if (type == null) return false;
        Entity mimic = ShadowMimics.get(type);
        if (mimic == null) return false;
        try {
            ShadowMimics.setStaticPose(mimic, 0.0D, 0.0D, 0.0D, 0.0F, (int) ticks);
            EntityRenderState state = ShadowMimics.extract(mimic, ticks - (int) ticks);
            ShadowMimics.setInWater(state, ShadowMimics.displayInWater(type));
            state.shadowPieces.clear();
            state.outlineColor = 0;
            state.nameTag = null;
            state.ageInTicks = ticks;
            float w = Math.max(0.3F, state.boundingBoxWidth);
            float h = Math.max(0.3F, state.boundingBoxHeight);
            if (state instanceof LivingEntityRenderState living) {
                living.bodyRot = 180.0F + yaw;
                living.yRot = 0.0F;
                living.xRot = 0.0F;
                w /= Math.max(0.01F, living.scale);
                h /= Math.max(0.01F, living.scale);
                living.scale = 1.0F;
            }
            if (appearance != null) {
                ShadowMimics.applyShadow(state, appearance, alpha, flash);
            }
            float boxW = x1 - x0;
            float boxH = y1 - y0;
            // Pixels per block: fit the larger of height and (rotating) width into the box.
            float size = Math.min(boxH * 0.78F / h, boxW * 0.72F / Math.max(w, h * 0.5F));
            size = Math.min(size, boxH * maxBlocksScale);
            Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI);
            Quaternionf tilt = new Quaternionf().rotateX(-8.0F * (float) (Math.PI / 180.0));
            rotation.mul(tilt);
            if (!(state instanceof LivingEntityRenderState)) {
                rotation.mul(new Quaternionf().rotateY(yaw * (float) (Math.PI / 180.0)));
            }
            Vector3f translation = new Vector3f(0.0F, h / 2.0F, 0.0F);
            if (feetMargin >= 0.0F) {
                float centerY = (y0 + y1) / 2.0F;
                translation.y = ((y1 - feetMargin) - centerY) / size;
            }
            g.entity(state, size, translation, rotation, tilt, x0, y0, x1, y1);
            return true;
        } catch (Throwable t) {
            ShadowMimics.reportFailure(type, t);
            return false;
        }
    }
}
