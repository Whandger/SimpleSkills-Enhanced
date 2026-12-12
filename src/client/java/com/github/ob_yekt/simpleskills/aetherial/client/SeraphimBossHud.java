package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.aetherial.entity.CelestialSeraphimEntity;
import java.util.UUID;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * Custom Celestial HUD Boss Bar for the Celestial Seraphim:
 * - Winged celestial quartz & polished gold pixel-art frame with top solar eye crest
 * - Smooth trailing damage bar & animated radiant shimmer
 * - Phase 1 molten gold / Phase 2 celestial sky-cyan & gold bar fills
 * - Live 8-Ring-Eye & Radiant Core indicator row + status badge + exact HP readout
 */
public final class SeraphimBossHud implements HudElement {
    private static final Identifier HUD_ID = Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "seraphim_boss_hud");
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            Simpleskills.MOD_ID, "textures/gui/seraphim_boss_bar.png");

    private static final int TEX_W = 256;
    private static final int TEX_H = 64;
    private static final int FRAME_W = 256;
    private static final int FRAME_H = 29;
    private static final int BAR_OFF_X = 28;
    private static final int BAR_OFF_Y = 12;
    private static final int BAR_W = 200;
    private static final int BAR_H = 9;

    private static UUID trackedBossId;
    private static float trailingRatio = 1.0F;
    private static long lastFrameNanos = 0L;

    private SeraphimBossHud() {}

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, HUD_ID, new SeraphimBossHud());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return;

        CelestialSeraphimEntity boss = findNearestSeraphim(client);
        if (boss == null) {
            trackedBossId = null;
            return;
        }

        float maxHp = Math.max(1.0F, boss.getMaxHealth());
        float hp = boss.isDyingCinematic() ? 0.0F : Mth.clamp(boss.getHealth(), 0.0F, maxHp);
        float hpRatio = hp / maxHp;

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Mth.clamp((now - lastFrameNanos) / 1_000_000_000.0F, 0.0F, 0.1F);
        lastFrameNanos = now;

        if (!boss.getUUID().equals(trackedBossId)) {
            trackedBossId = boss.getUUID();
            trailingRatio = hpRatio;
        } else if (trailingRatio > hpRatio) {
            trailingRatio = Math.max(hpRatio, trailingRatio - dt * 0.32F);
        } else {
            trailingRatio = hpRatio;
        }

        int screenW = graphics.guiWidth();
        int cx = screenW / 2;
        int frameX = cx - FRAME_W / 2;
        int frameY = 16;
        int barX = frameX + BAR_OFF_X;
        int barY = frameY + BAR_OFF_Y;

        Font font = client.font;
        float animSec = (now % 100_000_000_000L) / 1_000_000_000.0F;

        drawTitleCard(graphics, font, boss, screenW, graphics.guiHeight());

        // 1. Boss Title cleanly centered above the celestial crest
        Component title = Component.literal("✦ ").append(boss.getDisplayName()).append(Component.literal(" ✦"));
        int titleColor = boss.phase() >= 3 ? 0xFFFFB8A8 : (boss.phase() >= 2 ? 0xFFE6FAFF : 0xFFFFE58A);
        int titleW = font.width(title);
        graphics.text(font, title, cx - titleW / 2, frameY - 10, titleColor, true);

        // 2. Ornate winged celestial frame + recessed dark trough
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, frameX, frameY, 0, 0, FRAME_W, FRAME_H, TEX_W, TEX_H);

        // 3. Trailing damage flash bar (warm ivory-white catch-up)
        int trailPx = Math.round(trailingRatio * BAR_W);
        int fillPx = Math.round(hpRatio * BAR_W);
        if (trailPx > fillPx) {
            graphics.fill(barX + fillPx, barY, barX + trailPx, barY + BAR_H, 0xCCFFF2C2);
        }

        // 4. Health Fill Strip (Phase 1 = Molten Gold; Phase 2 = Divine White-Gold & Sky-Cyan)
        if (fillPx > 0) {
            int fillV = boss.phase() >= 2 ? 47 : 35;
            graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, barX, barY, BAR_OFF_X, fillV, fillPx, BAR_H, TEX_W, TEX_H);
            if (boss.phase() >= 3) {
                // Phase III: the bar burns rose-red and throbs
                int a = (int) ((0.38F + 0.12F * Mth.sin(animSec * 6.0F)) * 255.0F);
                graphics.fill(barX, barY, barX + fillPx, barY + BAR_H, (a << 24) | 0xFF5A48);
            }

            // Animated radiant light shimmer sweeping gently across the bar
            int shimmerPos = (int) ((animSec * 52.0F) % (BAR_W + 40)) - 20;
            int s0 = Math.max(0, shimmerPos);
            int s1 = Math.min(fillPx, shimmerPos + 18);
            if (s1 > s0) {
                int shimmerCol = boss.phase() >= 2 ? 0x45D8F6FF : 0x40FFF8D0;
                graphics.fill(barX + s0, barY + 1, barX + s1, barY + BAR_H - 1, shimmerCol);
            }

            // State-reactive pulse tint (Astrolabe Charge warning / Stunned vulnerability)
            int st = boss.bossState();
            if (boss.isInvulnerableBeat()) {
                int alpha = (int) ((0.30F + 0.20F * Mth.sin(animSec * 8.0F)) * 255.0F);
                graphics.fill(barX, barY, barX + fillPx, barY + BAR_H, (alpha << 24) | 0xFFFFFF);
            } else if (st == CelestialSeraphimEntity.STATE_FINAL_LIGHT) {
                int alpha = (int) ((0.25F + 0.25F * Mth.sin(animSec * 16.0F)) * 255.0F);
                graphics.fill(barX, barY, barX + fillPx, barY + BAR_H, (alpha << 24) | 0xFF3020);
            } else if (st == CelestialSeraphimEntity.STATE_ASTROLABE_CHARGE || st == CelestialSeraphimEntity.STATE_ASTROLABE_FIRE) {
                int alpha = (int) ((0.18F + 0.16F * Mth.sin(animSec * 12.0F)) * 255.0F);
                graphics.fill(barX, barY, barX + fillPx, barY + BAR_H, (alpha << 24) | 0xFFF4A8);
            } else if (st == CelestialSeraphimEntity.STATE_STUNNED) {
                int alpha = (int) ((0.24F + 0.14F * Mth.sin(animSec * 9.0F)) * 255.0F);
                graphics.fill(barX, barY, barX + fillPx, barY + BAR_H, (alpha << 24) | 0x8FD3E8);
            }
        }

        // 5. Phase threshold notches (66% -> Phase II, 33% -> Phase III)
        for (float ratio : new float[]{CelestialSeraphimEntity.PHASE_TWO_RATIO, CelestialSeraphimEntity.PHASE_THREE_RATIO}) {
            int nx = barX + Math.round(BAR_W * ratio);
            graphics.fill(nx, barY - 1, nx + 1, barY + BAR_H + 1, 0xEE3A2812);
            graphics.fill(nx - 1, barY - 2, nx + 2, barY - 1, 0xFFFFE58A);
        }

        // 6. Subtle HP numbers centered inside the bar
        String hpText = Math.round(hp) + " / " + Math.round(maxHp);
        int hpTextW = font.width(hpText);
        graphics.text(font, hpText, cx - hpTextW / 2, barY + 1, 0xFFFFFFFF, true);

        // 7. Row beneath the bar: Left = Phase/State badge | Center = 8 Ring Eyes + Core | Right = Eyes count
        int subY = frameY + FRAME_H + 1;

        // Center 8 Ring Eye icons (4 left of Core, Core emblem in middle, 4 right of Core)
        int eyesMask = boss.activeEyesMask();
        int eyeSpan = 4 * 10 + 13 + 4 * 10; // 93 px total
        int ex = cx - eyeSpan / 2;
        for (int i = 0; i < 4; i++) {
            boolean lit = (eyesMask & (1 << i)) != 0;
            graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, ex + i * 10, subY, lit ? 28 : 40, 58, 9, 6, TEX_W, TEX_H);
        }
        // Central Radiant Core emblem (pulses bright when exposed or stunned!)
        boolean coreVuln = boss.isCoreExposed()
                || boss.bossState() == CelestialSeraphimEntity.STATE_STUNNED
                || boss.bossState() == CelestialSeraphimEntity.STATE_ASTROLABE_CHARGE;
        int coreX = ex + 4 * 10 + 2;
        if (coreVuln) {
            int pulseAlpha = (int) ((0.45F + 0.35F * Mth.sin(animSec * 10.0F)) * 255.0F);
            graphics.fill(coreX - 1, subY - 1, coreX + 10, subY + 7, (pulseAlpha << 24) | 0xFFE678);
        }
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, coreX, subY, coreVuln ? 52 : 40, 58, 9, 6, TEX_W, TEX_H);
        for (int i = 4; i < 8; i++) {
            boolean lit = (eyesMask & (1 << i)) != 0;
            graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, coreX + 11 + (i - 4) * 10, subY, lit ? 28 : 40, 58, 9, 6, TEX_W, TEX_H);
        }

        // Left status tag (State / Phase)
        Component statusComp;
        int statusColor;
        if (boss.bossState() == CelestialSeraphimEntity.STATE_INTRO
                || boss.bossState() == CelestialSeraphimEntity.STATE_PHASE_SHIFT) {
            statusComp = Component.translatable("hud.simpleskills.seraphim.invulnerable");
            statusColor = 0xFFFFFFFF;
        } else if (boss.bossState() == CelestialSeraphimEntity.STATE_FINAL_LIGHT) {
            statusComp = Component.translatable("hud.simpleskills.seraphim.final_light");
            statusColor = (((int) (animSec * 6.0F)) & 1) == 0 ? 0xFFFF6050 : 0xFFFFE0A0;
        } else if (boss.bossState() == CelestialSeraphimEntity.STATE_JUDGMENT_CROSS) {
            statusComp = Component.translatable("hud.simpleskills.seraphim.judgment");
            statusColor = 0xFFFFB070;
        } else if (boss.bossState() == CelestialSeraphimEntity.STATE_SERAPHIC_DIVE && boss.isCoreExposed()) {
            statusComp = Component.translatable("hud.simpleskills.seraphim.grounded");
            statusColor = 0xFF8FD3E8;
        } else if (boss.bossState() == CelestialSeraphimEntity.STATE_STUNNED) {
            statusComp = Component.translatable("hud.simpleskills.seraphim.stunned");
            statusColor = 0xFF8FD3E8;
        } else if (boss.bossState() == CelestialSeraphimEntity.STATE_ASTROLABE_CHARGE
                || boss.bossState() == CelestialSeraphimEntity.STATE_ASTROLABE_FIRE) {
            statusComp = Component.translatable("hud.simpleskills.seraphim.astrolabe");
            statusColor = 0xFFFFD859;
        } else if (boss.isCoreExposed()) {
            statusComp = Component.translatable("hud.simpleskills.seraphim.core_exposed");
            statusColor = 0xFFFFF0A0;
        } else if (boss.phase() >= 3) {
            statusComp = Component.translatable("hud.simpleskills.seraphim.phase3");
            statusColor = 0xFFFF9C8C;
        } else if (boss.phase() >= 2) {
            statusComp = Component.translatable("hud.simpleskills.seraphim.phase2");
            statusColor = 0xFFB8ECFF;
        } else {
            statusComp = Component.translatable("hud.simpleskills.seraphim.phase1");
            statusColor = 0xFFE8D59C;
        }
        graphics.text(font, statusComp, barX, subY - 1, statusColor, true);

        // Right remaining eyes readout (e.g. "8/8")
        int litEyes = Integer.bitCount(eyesMask & 0xFF);
        String eyeCountText = litEyes + "/8";
        int eyeTextW = font.width(eyeCountText);
        graphics.text(font, eyeCountText, barX + BAR_W - eyeTextW, subY - 1,
                litEyes <= 4 ? 0xFFFFE578 : 0xFF8FD3E8, true);
    }

    /**
     * Cinematic title card: the boss name during the intro wing-burst, and the phase name at each phase shift.
     * Big scaled text with a fade in/out and letter-spacing that settles in.
     */
    private static void drawTitleCard(GuiGraphicsExtractor graphics, Font font, CelestialSeraphimEntity boss,
                                      int screenW, int screenH) {
        int st = boss.bossState();
        float t = boss.stateTick();
        Component main;
        Component sub;
        int color;
        float start;
        float dur;
        if (st == CelestialSeraphimEntity.STATE_INTRO) {
            main = boss.getDisplayName();
            sub = Component.translatable("hud.simpleskills.seraphim.title_sub");
            color = 0xFFE58A;
            start = CelestialSeraphimEntity.INTRO_BURST_TICK - 6;
            dur = CelestialSeraphimEntity.INTRO_TICKS - start;
        } else if (st == CelestialSeraphimEntity.STATE_PHASE_SHIFT) {
            boolean three = boss.attackParam() >= 3;
            main = Component.translatable(three ? "hud.simpleskills.seraphim.card_phase3" : "hud.simpleskills.seraphim.card_phase2");
            sub = Component.translatable(three ? "hud.simpleskills.seraphim.card_phase3_sub" : "hud.simpleskills.seraphim.card_phase2_sub");
            color = three ? 0xFF8C78 : 0xBFEFFF;
            start = CelestialSeraphimEntity.PHASE_SHIFT_NOVA_TICK - 4;
            dur = CelestialSeraphimEntity.PHASE_SHIFT_TICKS - start;
        } else {
            return;
        }
        float local = t - start;
        if (local < 0.0F || local > dur) return;
        float fadeIn = Mth.clamp(local / 6.0F, 0.0F, 1.0F);
        float fadeOut = Mth.clamp((dur - local) / 8.0F, 0.0F, 1.0F);
        float alpha = Math.min(fadeIn, fadeOut);
        int a = Math.max(8, (int) (alpha * 255.0F));
        float scale = 3.0F - 0.6F * fadeIn;
        int cy = screenH / 3;

        graphics.pose().pushMatrix();
        graphics.pose().translate(screenW / 2.0F, cy);
        graphics.pose().scale(scale, scale);
        int w = font.width(main);
        graphics.text(font, main, -w / 2, -font.lineHeight, (a << 24) | color, true);
        graphics.pose().popMatrix();

        // Thin gold rule under the name, expanding outwards
        int ruleHalf = (int) (90 * fadeIn);
        graphics.fill(screenW / 2 - ruleHalf, cy + 6, screenW / 2 + ruleHalf, cy + 7, (a << 24) | color);

        int sw = font.width(sub);
        graphics.text(font, sub, screenW / 2 - sw / 2, cy + 11, (a << 24) | 0xF4F0E0, true);
    }

    private static CelestialSeraphimEntity findNearestSeraphim(Minecraft client) {
        CelestialSeraphimEntity best = null;
        double bestDistSq = 148.0D * 148.0D;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity instanceof CelestialSeraphimEntity seraphim && !seraphim.isRemoved()) {
                double d = seraphim.distanceToSqr(client.player);
                if (d < bestDistSq) {
                    bestDistSq = d;
                    best = seraphim;
                }
            }
        }
        return best;
    }
}
