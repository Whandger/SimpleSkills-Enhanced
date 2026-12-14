package com.github.ob_yekt.simpleskills;

import com.github.ob_yekt.simpleskills.summoning.WorldThreatPayload;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Bottom-right World Danger indicator: an icon that changes every 10 % and a bar, from 0 to 100 %. */
public final class WorldThreatHud implements HudElement {
    private static final Identifier HUD_ID = Identifier.fromNamespaceAndPath("simpleskills", "world_threat");
    private static final int BOX_WIDTH = 92;
    private static final int BOX_HEIGHT = 20;
    /** One icon per 10 % (0-9 %, 10-19 % ... 100 %), drawn by tools/build_world_danger_icons.py. */
    private static final Identifier[] ICONS = new Identifier[11];
    /** Glow colour of each icon, mirrored from COLORS in tools/build_world_danger_icons.py. */
    private static final int[] BAR_COLORS = {
            0xFF8DE89A, 0xFFB2EC7A, 0xFFDDF06A, 0xFFFFEE6A, 0xFFFFD25E, 0xFFFFB852,
            0xFFFF9648, 0xFFFF743E, 0xFFFF5548, 0xFFFF3D6E, 0xFFD86BFF};
    private static int percent;
    private static boolean disabled;

    static {
        for (int i = 0; i < ICONS.length; i++) {
            ICONS[i] = Identifier.fromNamespaceAndPath("simpleskills", String.format("world_danger/level_%02d", i));
        }
    }

    private WorldThreatHud() {}

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, HUD_ID, new WorldThreatHud());
    }

    public static void accept(WorldThreatPayload payload) {
        // -1: World Danger is off on this server.
        disabled = payload.percent() < 0;
        percent = Math.max(0, Math.min(100, payload.percent()));
    }

    /** True when the server has World Danger switched off: no threat meter and no wild-creature bars. */
    public static boolean isWorldDangerOff() {
        return disabled;
    }

    public static void clear() {
        percent = 0;
        disabled = false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return;
        if (disabled || !ClientConfig.isWorldDangerHudEnabled()) return;
        int step = Math.min(10, percent / 10);
        int right = graphics.guiWidth() - 8;
        int bottom = graphics.guiHeight() - 8;
        int x = right - BOX_WIDTH;
        int y = bottom - BOX_HEIGHT;

        graphics.fill(x - 1, y - 1, right + 1, bottom + 1, 0xE6000000);
        graphics.fill(x, y, right, bottom, 0xC018202A);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, ICONS[step], x + 2, y + 2, 16, 16);

        // Bar with a notch every 10 %, filled in the colour of the current danger icon.
        int barX = x + 22;
        int barY = y + 7;
        int barWidth = right - 4 - barX;
        graphics.fill(barX - 1, barY - 1, barX + barWidth + 1, barY + 7, 0xFF0C0F14);
        graphics.fill(barX, barY, barX + barWidth, barY + 6, 0xFF303841);
        int filled = barWidth * percent / 100;
        if (filled > 0) {
            graphics.fill(barX, barY, barX + filled, barY + 6, BAR_COLORS[step]);
            graphics.fill(barX, barY, barX + filled, barY + 1, 0x55FFFFFF);
        }
        for (int i = 1; i < 10; i++) {
            int notch = barX + barWidth * i / 10;
            graphics.fill(notch, barY, notch + 1, barY + 6, 0x66000000);
        }
    }
}
