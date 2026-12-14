package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.joml.Matrix4fc;

/**
 * The floating mob plate: rarity badge, name plate, level hexagon, health bar and the mob's power icons, drawn as a
 * camera-facing billboard from {@code textures/gui/mob_bar.png}. The badge, the arrow tips and the health fill take
 * the rarity colour. Units are label pixels (0.025 block), y grows downwards, +z faces the camera.
 */
public final class MobHealthBarRenderer {
    public static final Identifier ATLAS = Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "textures/gui/mob_bar.png");
    public static final RenderStateDataKey<Bar> BAR = RenderStateDataKey.create(() -> "simpleskills:mob_health_bar");

    /** Everything the plate shows, captured at render-state extraction. */
    public record Bar(Component name, ShadowTier tier, int level, float health, float maxHealth, int powers) {}

    private static final float TEX = 512.0F;
    private static final float SCALE = 0.025F;

    // Atlas regions in pixels: x, y, width, height (see the generator layout).
    private static final int[] FRAME = {0, 0, 480, 52};
    private static final int[] ARROWS = {0, 56, 480, 52};
    private static final int[] FILL = {0, 112, 392, 28};
    private static final int[] PLATE = {0, 152, 384, 48};
    private static final int[] BADGE_FRAME = {0, 204, 176, 36};
    private static final int[] BADGE_TINT = {192, 204, 176, 36};
    private static final int[] HEX = {0, 244, 80, 88};
    private static final int[] HEART = {96, 244, 32, 32};
    static final int ICON_TOP = 336;
    static final int ICON_PX = 32;
    static final int ICONS_PER_ROW = 14;

    // Layout in label units, relative to the bottom of the power icons.
    private static final float ICON_SIZE = 10.0F;
    private static final float ICON_GAP = 2.0F;
    private static final float ICON_Y = -11.0F;
    private static final float BAR_Y = -25.0F;
    private static final float BAR_H = 13.0F;
    private static final float BAR_HALF_W = 60.0F;
    private static final float FILL_X = -49.0F;
    private static final float FILL_W = 98.0F;
    private static final float PLATE_Y = -37.0F;
    private static final float BADGE_Y = -44.0F;
    private static final int WHITE = 0xFFFFFFFF;

    private MobHealthBarRenderer() {}

    /** Rarity colours of the plate (badge, arrows, health fill). */
    public static int rarityColor(ShadowTier tier) {
        return switch (tier) {
            case COMMON -> 0xFFB4B9C4;
            case UNCOMMON -> 0xFF22C55E;
            case RARE -> 0xFF29B6F6;
            case ELITE -> 0xFFB46CFF;
            case BOSS -> 0xFFFF8A3C;
        };
    }

    public static void submit(PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, float entityHeight,
                              float entityWidth, Bar bar) {
        List<WildMobPower> powers = WildMobPower.fromMask(bar.powers());
        // Without powers the plate drops into the space the icons would take.
        float shift = powers.isEmpty() ? -ICON_Y : 0.0F;
        int tint = rarityColor(bar.tier());
        float ratio = bar.maxHealth() <= 0.0F ? 0.0F : Mth.clamp(bar.health() / bar.maxHealth(), 0.0F, 1.0F);

        pose.pushPose();
        pose.translate(0.0F, entityHeight + 0.25F, 0.0F);
        pose.rotate(camera.orientation);
        // In front of the body: seen from below, a big mob's own head would otherwise cover its plate.
        pose.translate(0.0F, 0.0F, entityWidth * 0.5F + 0.05F);
        pose.scale(SCALE, -SCALE, SCALE);
        pose.translate(0.0F, shift, 0.0F);

        // The text render type keeps submission order (back to front below) and needs no lighting or normals;
        // the translucent entity type sorted the layers by distance and drew the fill over the heart.
        collector.submitCustomGeometry(pose, RenderTypes.text(ATLAS), (p, vc) -> {
            Matrix4fc m = p.pose();
            quad(m, p, vc, -48.0F, PLATE_Y, 48.0F, PLATE_Y + 12.0F, 0.0F, PLATE, WHITE);
            quad(m, p, vc, -BAR_HALF_W, BAR_Y, BAR_HALF_W, BAR_Y + BAR_H, 0.4F, FRAME, WHITE);
            if (ratio > 0.0F) {
                int[] fill = {FILL[0], FILL[1], Math.max(1, Math.round(FILL[2] * ratio)), FILL[3]};
                quad(m, p, vc, FILL_X, BAR_Y + 2.5F, FILL_X + FILL_W * ratio, BAR_Y + 10.5F, 0.8F, fill, tint);
            }
            quad(m, p, vc, -BAR_HALF_W, BAR_Y, BAR_HALF_W, BAR_Y + BAR_H, 0.8F, ARROWS, tint);
            quad(m, p, vc, -46.0F, BAR_Y + 3.0F, -39.0F, BAR_Y + 10.0F, 1.2F, HEART, WHITE);
            float hexMid = BAR_Y + BAR_H / 2.0F;
            quad(m, p, vc, -70.0F, hexMid - 11.0F, -50.0F, hexMid + 11.0F, 1.6F, HEX, WHITE);
            quad(m, p, vc, -22.0F, BADGE_Y, 22.0F, BADGE_Y + 9.0F, 1.6F, BADGE_TINT, tint);
            quad(m, p, vc, -22.0F, BADGE_Y, 22.0F, BADGE_Y + 9.0F, 2.0F, BADGE_FRAME, WHITE);
            float rowWidth = powers.size() * ICON_SIZE + Math.max(0, powers.size() - 1) * ICON_GAP;
            float x = -rowWidth / 2.0F;
            for (WildMobPower power : powers) {
                int i = power.ordinal();
                int[] icon = {(i % ICONS_PER_ROW) * ICON_PX, ICON_TOP + (i / ICONS_PER_ROW) * ICON_PX, ICON_PX, ICON_PX};
                quad(m, p, vc, x, ICON_Y, x + ICON_SIZE, ICON_Y + ICON_SIZE, 0.4F, icon, WHITE);
                x += ICON_SIZE + ICON_GAP;
            }
        });

        Font font = Minecraft.getInstance().font;
        Component rarity = Component.translatable(bar.tier().translationKey());
        text(pose, collector, font, Component.literal(rarity.getString().toUpperCase(Locale.ROOT)),
                0.0F, BADGE_Y + 2.6F, 0.48F, 2.6F, WHITE, true);
        text(pose, collector, font, fitName(font, bar.name(), 116), 0.0F, PLATE_Y + 3.2F, 0.75F, 1.0F, 0xFFF3EBDD, true);
        String hp = String.format(Locale.ROOT, "%,d / %,d HP", Math.round(bar.health()), Math.round(bar.maxHealth()));
        text(pose, collector, font, Component.literal(hp), 4.0F, BAR_Y + 4.3F, 0.6F, 1.4F, WHITE, true);
        float hexMid = BAR_Y + BAR_H / 2.0F;
        text(pose, collector, font, Component.literal("LVL"), -60.0F, hexMid - 6.4F, 0.42F, 2.4F, 0xFFE9CF7A, false);
        text(pose, collector, font, Component.literal(Integer.toString(bar.level())), -60.0F, hexMid - 1.9F,
                bar.level() >= 100 ? 0.62F : 0.78F, 2.4F, 0xFFFFE79E, true);
        pose.popPose();
    }

    private static Component fitName(Font font, Component name, int maxWidth) {
        String text = name.getString();
        if (font.width(text) <= maxWidth) return name;
        return Component.literal(font.plainSubstrByWidth(text, maxWidth - font.width("…")) + "…").withStyle(name.getStyle());
    }

    private static void text(PoseStack pose, SubmitNodeCollector collector, Font font, Component text, float centerX,
                             float top, float scale, float z, int color, boolean shadow) {
        FormattedCharSequence sequence = text.getVisualOrderText();
        float width = font.width(sequence);
        pose.pushPose();
        pose.translate(centerX, top, z);
        pose.scale(scale, scale, 1.0F);
        collector.submitText(pose, -width / 2.0F, 0.0F, sequence, shadow, Font.DisplayMode.NORMAL,
                LightCoordsUtil.FULL_BRIGHT, color, 0, 0);
        pose.popPose();
    }

    private static void quad(Matrix4fc m, PoseStack.Pose p, VertexConsumer vc, float x0, float y0, float x1, float y1,
                             float z, int[] region, int argb) {
        float u0 = region[0] / TEX;
        float v0 = region[1] / TEX;
        float u1 = (region[0] + region[2]) / TEX;
        float v1 = (region[1] + region[3]) / TEX;
        int a = argb >>> 24;
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        // Both windings: visible whatever the culling state of the render type.
        vertex(m, p, vc, x0, y1, z, u0, v1, r, g, b, a);
        vertex(m, p, vc, x1, y1, z, u1, v1, r, g, b, a);
        vertex(m, p, vc, x1, y0, z, u1, v0, r, g, b, a);
        vertex(m, p, vc, x0, y0, z, u0, v0, r, g, b, a);
        vertex(m, p, vc, x0, y0, z, u0, v0, r, g, b, a);
        vertex(m, p, vc, x1, y0, z, u1, v0, r, g, b, a);
        vertex(m, p, vc, x1, y1, z, u1, v1, r, g, b, a);
        vertex(m, p, vc, x0, y1, z, u0, v1, r, g, b, a);
    }

    private static void vertex(Matrix4fc m, PoseStack.Pose p, VertexConsumer vc, float x, float y, float z, float u,
                               float v, int r, int g, int b, int a) {
        vc.addVertex(m, x, y, z).setColor(r, g, b, a).setUv(u, v).setLight(LightCoordsUtil.FULL_BRIGHT);
    }
}
