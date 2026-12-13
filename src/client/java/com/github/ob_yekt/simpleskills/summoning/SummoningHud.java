package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Keybinds;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * Summoning HUD, as in the concept art: the "SHADOW EXTRACTED!" banner after an absorption, and a bottom-left
 * panel with the active shadow's portrait, health bar (plus a moisture bar for swimmers on land) and the
 * summon key ("[Z] DISMISS / RECALL"), or the remaining re-summon cooldown.
 */
public final class SummoningHud implements HudElement {
    private static final Identifier HUD_ID = Identifier.fromNamespaceAndPath("simpleskills", "summoning");
    private static final int BANNER_TICKS = 120;
    private static final int PANEL_W = 168;
    private static final int PANEL_H = 46;

    private static int summonEntityId = -1;
    private static String summonMob = "";
    private static int cooldownTicks;
    private static long cooldownStartedAt;

    private static ShadowExtractedPayload banner;
    private static long bannerStartedAt;

    private SummoningHud() {}

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, HUD_ID, new SummoningHud());
    }

    public static void onStatus(SummonStatusPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        summonEntityId = payload.entityId();
        if (!payload.mobId().isEmpty()) summonMob = payload.mobId();
        cooldownTicks = Math.max(0, Math.min(72_000, payload.cooldownTicks()));
        cooldownStartedAt = mc.level == null ? 0L : mc.level.getGameTime();
    }

    public static void onExtracted(ShadowExtractedPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        banner = payload;
        bannerStartedAt = mc.level == null ? 0L : mc.level.getGameTime();
    }

    public static void reset() {
        summonEntityId = -1;
        summonMob = "";
        cooldownTicks = 0;
        banner = null;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        float pt = delta.getGameTimeDeltaPartialTick(false);
        drawBanner(g, mc, pt);
        if (!(mc.gui.screen() instanceof ChatScreen)) drawSummonPanel(g, mc, pt);
    }

    // ---------------------------------------------------------------- banner

    private static void drawBanner(GuiGraphicsExtractor g, Minecraft mc, float pt) {
        if (banner == null) return;
        float age = (mc.level.getGameTime() - bannerStartedAt) + pt;
        if (age > BANNER_TICKS || age < 0) {
            banner = null;
            return;
        }
        float in = Mth.clamp(age / 8.0F, 0.0F, 1.0F);
        float out = Mth.clamp((BANNER_TICKS - age) / 15.0F, 0.0F, 1.0F);
        float alpha = Math.min(in, out);
        int a = Math.round(alpha * 255.0F);
        if (a < 8) return;
        Font font = mc.font;

        Component title = Component.translatable(banner.isNew() ? "summoning.simpleskills.banner.extracted"
                : "summoning.simpleskills.banner.strengthened").withStyle(ChatFormatting.BOLD);
        Component xp = Component.translatable("summoning.simpleskills.banner.xp", ShadowUi.grouped(banner.xp()))
                .withStyle(ChatFormatting.BOLD);
        Component name = Component.translatable("summoning.simpleskills.shadow_name", ShadowUi.mobName(banner.mobId()));
        Component sub = banner.isNew()
                ? Component.translatable("summoning.simpleskills.banner.new", name)
                : banner.upgraded()
                ? Component.translatable("summoning.simpleskills.banner.upgraded", name, banner.shadowLevel(), banner.rank())
                : Component.translatable("summoning.simpleskills.banner.rank", name, banner.rank());

        int cx = g.guiWidth() / 2;
        int top = g.guiHeight() / 6;
        int w = Math.max(250, Math.max(font.width(sub), font.width(xp)) + 110);
        int h = 50;
        int x0 = cx - w / 2;
        int bannerY = top + 12;
        ShadowUi.sprite(g, "banner", x0, bannerY, w, h, ARGB.color(a, 0xFFFFFF));

        // Big gold-to-violet title over the banner's top edge, popping in.
        float titleScale = 2.5F + (1.0F - in) * 0.8F;
        float maxScale = (w + 40) / (float) Math.max(1, font.width(title));
        titleScale = Math.min(titleScale, maxScale);
        gradientTitle(g, font, title, cx, top + 2 - (titleScale - 2.5F) * 4.0F, titleScale, 0xFFE9C66A, 0xFFB57CFF, a);

        ShadowUi.centered(g, font, xp, cx, bannerY + 22, 1.0F, ARGB.color(a, 0xFFE3C26B), true);
        ShadowUi.centered(g, font, sub, cx, bannerY + 34, 1.0F, ARGB.color(a, 0xFFF1EAFF), true);
    }

    /** Outlined title whose fill fades vertically from {@code top} to {@code bottom} (four clipped bands). */
    private static void gradientTitle(GuiGraphicsExtractor g, Font font, Component text, float cx, float y, float scale,
                                      int top, int bottom, int alpha) {
        int width = font.width(text);
        g.pose().pushMatrix();
        g.pose().translate(cx - width * scale / 2.0F, y);
        g.pose().scale(scale, scale);
        int outline = ARGB.color(alpha, 0xFF14081F);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                if (dx != 0 || dy != 0) g.text(font, text, dx, dy, outline, false);
            }
        }
        int bands = 4;
        for (int i = 0; i < bands; i++) {
            int color = ARGB.srgbLerp(i / (float) (bands - 1), top, bottom);
            g.enableScissor(-2, i * 2, width + 2, i == bands - 1 ? 10 : (i + 1) * 2);
            g.text(font, text, 0, 0, ARGB.color(alpha, color), false);
            g.disableScissor();
        }
        g.pose().popMatrix();
    }

    // ---------------------------------------------------------------- summon panel

    private static void drawSummonPanel(GuiGraphicsExtractor g, Minecraft mc, float pt) {
        int remaining = Math.max(0, cooldownTicks - (int) (mc.level.getGameTime() - cooldownStartedAt));
        Entity entity = summonEntityId >= 0 ? mc.level.getEntity(summonEntityId) : null;
        ShadowSummonAccess shadow = entity instanceof ShadowSummonAccess s && s.simpleskills$isShadowSummon() ? s : null;
        LivingEntity living = entity instanceof LivingEntity l ? l : null;
        if (shadow == null && remaining <= 0) return;
        Font font = mc.font;
        float t = mc.player.tickCount + pt;

        int x = 4;
        int y = g.guiHeight() - PANEL_H - 4;
        ShadowUi.sprite(g, "hud_frame", x, y, PANEL_W, PANEL_H);
        ShadowUi.sprite(g, "hud_portrait", x + 5, y + 5, 36, 36);
        String mob = shadow != null ? shadow.simpleskills$mobId() : summonMob;
        ShadowAppearance appearance = shadow != null ? shadow.simpleskills$appearance() : ShadowAppearance.VOID;
        if (!mob.isEmpty()) {
            ShadowPreview.draw(g, mob, appearance, x + 7, y + 7, x + 39, y + 39, 30.0F + Mth.sin(t * 0.05F) * 15.0F, t,
                    shadow != null ? 1.0F : 0.45F, 0.0F, 2.0F, 0.55F);
        }

        int tx = x + 46;
        int tw = PANEL_W - 46 - 6;
        Component name = mob.isEmpty() ? Component.translatable("summoning.simpleskills.hud.shadow")
                : Component.translatable("summoning.simpleskills.shadow_name", ShadowUi.mobName(mob));
        Component key = Keybinds.SUMMON_TOGGLE_KEY.getTranslatedKeyMessage();

        if (shadow != null && living != null) {
            float hp = Mth.clamp(living.getHealth() / Math.max(1.0F, living.getMaxHealth()), 0.0F, 1.0F);
            Component hpText = Component.translatable("summoning.simpleskills.hud.hp", Math.round(hp * 100.0F));
            float nameScale = ShadowUi.fit(font, name.copy().withStyle(ChatFormatting.BOLD), tw - font.width(hpText) - 4, 1.0F);
            ShadowUi.text(g, font, name.copy().withStyle(ChatFormatting.BOLD), tx, y + 6 + (8 - 8 * nameScale) / 2.0F, nameScale,
                    0xFFF1EAFF, true);
            ShadowUi.right(g, font, hpText, tx + tw, y + 6, 1.0F, hp > 0.5F ? ShadowUi.GOOD : hp > 0.25F ? ShadowUi.GOLD : ShadowUi.BAD, true);

            ShadowUi.sprite(g, "bar_frame", tx, y + 17, tw, 10);
            ShadowUi.spriteBar(g, hp > 0.5F ? "bar_green" : hp > 0.25F ? "bar_gold" : "bar_red", tx + 2, y + 19, tw - 4, 6, hp);

            boolean aquatic = shadow.simpleskills$movement().aquatic();
            float moisture = shadow.simpleskills$moisture();
            if (aquatic && moisture < 0.999F && !living.isInWater()) {
                ShadowUi.spriteBar(g, "bar_blue", tx + 2, y + 28, tw - 4, 2, moisture);
                boolean blink = moisture > 0.0F || ((int) (t / 6.0F)) % 2 == 0;
                if (blink) {
                    ShadowUi.text(g, font, Component.translatable("summoning.simpleskills.hud.drying").withStyle(ChatFormatting.BOLD),
                            tx, y + 33, 0.7F, moisture > 0.0F ? 0xFF7FD0FF : ShadowUi.BAD, true);
                }
            } else {
                ShadowUi.text(g, font, Component.translatable("summoning.simpleskills.hud.recall", key).withStyle(ChatFormatting.BOLD),
                        tx, y + 33, 0.7F, 0xFFC9BEDD, true);
            }
        } else {
            float nameScale = ShadowUi.fit(font, name, tw, 1.0F);
            ShadowUi.text(g, font, name, tx, y + 6, nameScale, 0xFF9C90B3, true);
            int total = Math.max(1, cooldownTicks);
            ShadowUi.sprite(g, "bar_frame", tx, y + 17, tw, 10);
            ShadowUi.spriteBar(g, "bar_red", tx + 2, y + 19, tw - 4, 6, 1.0F - remaining / (float) total);
            ShadowUi.text(g, font, Component.translatable("summoning.simpleskills.hud.cooldown", (remaining + 19) / 20)
                    .withStyle(ChatFormatting.BOLD), tx, y + 33, 0.7F, 0xFFFF8A8A, true);
        }
    }
}
