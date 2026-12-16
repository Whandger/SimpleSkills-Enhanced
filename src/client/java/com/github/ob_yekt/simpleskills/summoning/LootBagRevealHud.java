package com.github.ob_yekt.simpleskills.summoning;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/**
 * Opening a loot bag: the bag pops up above the crosshair, shakes harder and harder, bursts in its rarity's colour
 * and throws its items out one by one in arcs onto a row; after a moment they drop down into the hotbar.
 */
public final class LootBagRevealHud implements HudElement {
    private static final Identifier HUD_ID = Identifier.fromNamespaceAndPath("simpleskills", "loot_bag_reveal");

    private static final long APPEAR = 260;
    private static final long BURST = 900;
    private static final long STAGGER = 170;
    private static final long FLIGHT = 460;
    private static final long HOLD = 1700;
    private static final long OUT = 520;
    private static final int SPACING = 34;

    private static ShadowTier tier = ShadowTier.COMMON;
    private static List<ItemStack> items = List.of();
    private static ItemStack bag = ItemStack.EMPTY;
    private static long start = -1;
    private static int launched;
    private static boolean burstPlayed;
    private static boolean finalePlayed;

    private LootBagRevealHud() {}

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, HUD_ID, new LootBagRevealHud());
    }

    public static void accept(LootBagOpenPayload payload) {
        tier = ShadowTier.values()[Mth.clamp(payload.tier(), 0, ShadowTier.values().length - 1)];
        items = new ArrayList<>(payload.items());
        bag = new ItemStack(LootBags.bag(tier));
        start = Util.getMillis();
        launched = 0;
        burstPlayed = false;
        finalePlayed = false;
    }

    public static void clear() {
        start = -1;
        items = List.of();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        if (start < 0) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            clear();
            return;
        }
        long t = Util.getMillis() - start;
        int count = items.size();
        long allLanded = BURST + Math.max(0, count - 1) * STAGGER + FLIGHT;
        long fadeStart = allLanded + HOLD;
        if (t > fadeStart + OUT) {
            clear();
            return;
        }
        sounds(client, t, count, allLanded);

        Font font = client.font;
        int rgb = tier.color() & 0xFFFFFF;
        float cx = graphics.guiWidth() / 2.0F;
        float bagY = graphics.guiHeight() / 2.0F - 46.0F;
        float rowY = bagY + 50.0F;
        float hotbarY = graphics.guiHeight() - 12.0F;
        float appear = clamp01(t / (float) APPEAR);
        float out = clamp01((t - fadeStart) / (float) OUT);
        float fade = 1.0F - out;

        // Dark band behind the reveal, edged in the bag's colour.
        int bandTop = Math.round(bagY - 34);
        int bandBottom = Math.round(rowY + 26);
        int bandAlpha = Math.round(150 * appear * fade);
        graphics.fill(0, bandTop, graphics.guiWidth(), bandBottom, bandAlpha << 24);
        graphics.fill(0, bandTop, graphics.guiWidth(), bandTop + 1, (Math.round(200 * appear * fade) << 24) | rgb);
        graphics.fill(0, bandBottom - 1, graphics.guiWidth(), bandBottom, (Math.round(200 * appear * fade) << 24) | rgb);

        // Rays: spin slowly behind the bag once it bursts.
        if (t >= BURST) {
            float rayIn = clamp01((t - BURST) / 220.0F);
            int rays = 6 + tier.ordinal() * 2;
            float length = (22.0F + tier.ordinal() * 4.0F) * easeOutBack(rayIn);
            int rayColor = (Math.round(110 * fade) << 24) | rgb;
            for (int i = 0; i < rays; i++) {
                graphics.pose().pushMatrix();
                graphics.pose().translate(cx, bagY);
                graphics.pose().rotate((float) (i * Math.PI * 2 / rays + t * 0.0009));
                graphics.fill(-1, Math.round(-length), 1, -10, rayColor);
                graphics.pose().popMatrix();
            }
        }

        // The bag: pops in, shakes harder until the burst, squashes on the burst, shrinks away at the end.
        float bagScale = 2.4F * easeOutBack(appear);
        float angle = 0.0F;
        if (t < BURST) {
            float shake = clamp01((t - APPEAR) / (float) (BURST - APPEAR));
            angle = (float) Math.sin(t * 0.055) * 0.32F * shake * shake;
            bagScale *= 1.0F + 0.06F * shake;
        } else {
            float pop = clamp01((t - BURST) / 180.0F);
            bagScale *= 1.0F + 0.35F * (float) Math.sin(pop * Math.PI);
        }
        bagScale *= fade;
        if (bagScale > 0.02F) {
            graphics.pose().pushMatrix();
            graphics.pose().translate(cx, bagY);
            graphics.pose().rotate(angle);
            graphics.pose().scale(bagScale, bagScale);
            graphics.item(bag, -8, -8);
            graphics.pose().popMatrix();
        }

        // Bag name above it.
        if (appear > 0.5F && fade > 0.05F) {
            int textAlpha = Math.max(5, Math.round(255 * fade));
            Component name = bag.getHoverName();
            graphics.centeredText(font, name, Math.round(cx), Math.round(bagY - 30), (textAlpha << 24) | rgb);
        }

        // Burst sparks.
        if (t >= BURST && t < BURST + 600) {
            float p = (t - BURST) / 600.0F;
            int sparks = 10 + tier.ordinal() * 4;
            int sparkAlpha = Math.round(255 * (1.0F - p));
            for (int i = 0; i < sparks; i++) {
                double dir = i * Math.PI * 2 / sparks + i * 0.7;
                float dist = 10.0F + p * (40.0F + (i % 3) * 12.0F);
                int sx = Math.round(cx + (float) Math.cos(dir) * dist);
                int sy = Math.round(bagY + (float) Math.sin(dir) * dist + p * p * 18.0F);
                int color = (sparkAlpha << 24) | (i % 2 == 0 ? rgb : 0xFFF6C8);
                graphics.fill(sx - 1, sy - 1, sx + 1, sy + 1, color);
            }
        }

        // Items fly out in arcs onto a row under the bag, then fall into the hotbar.
        for (int i = 0; i < count; i++) {
            long launch = BURST + i * STAGGER;
            if (t < launch) break;
            float p = clamp01((t - launch) / (float) FLIGHT);
            float targetX = cx + (i - (count - 1) / 2.0F) * SPACING;
            float x = Mth.lerp(easeOutCubic(p), cx, targetX);
            float y = Mth.lerp(p, bagY, rowY) - (float) Math.sin(p * Math.PI) * 30.0F;
            float scale = Mth.lerp(easeOutBack(p), 0.4F, 1.5F);
            float spin = (1.0F - easeOutCubic(p)) * (i % 2 == 0 ? 2.4F : -2.4F);
            if (out > 0.0F) {
                float fall = out * out;
                x = Mth.lerp(fall, x, cx);
                y = Mth.lerp(fall, y, hotbarY);
                scale *= 1.0F - out * 0.8F;
            }
            // Glow square under a landed item.
            if (p >= 1.0F && fade > 0.05F) {
                int glowAlpha = Math.round(70 * fade);
                graphics.fill(Math.round(x - 13), Math.round(y - 13), Math.round(x + 13), Math.round(y + 13),
                        (glowAlpha << 24) | rgb);
            }
            graphics.pose().pushMatrix();
            graphics.pose().translate(x, y);
            graphics.pose().rotate(spin);
            graphics.pose().scale(scale, scale);
            graphics.item(items.get(i), -8, -8);
            graphics.pose().popMatrix();
            if (p >= 1.0F && fade > 0.3F) {
                int textAlpha = Math.max(5, Math.round(255 * fade));
                String amount = "x" + items.get(i).getCount();
                graphics.text(font, amount, Math.round(x - font.width(amount) / 2.0F), Math.round(y + 14),
                        (textAlpha << 24) | 0xFFFFFF, true);
            }
        }
    }

    private static void sounds(Minecraft client, long t, int count, long allLanded) {
        if (!burstPlayed && t >= BURST) {
            burstPlayed = true;
            client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BUNDLE_DROP_CONTENTS, 1.0F, 0.9F));
            client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F + tier.ordinal() * 0.1F, 1.0F));
        }
        while (launched < count && t >= BURST + launched * STAGGER) {
            client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_PICKUP, 0.9F + launched * 0.12F, 0.6F));
            launched++;
        }
        if (!finalePlayed && t >= allLanded) {
            finalePlayed = true;
            if (tier.ordinal() >= ShadowTier.ELITE.ordinal()) {
                client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.2F, 0.6F));
            } else {
                client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.1F, 0.6F));
            }
        }
    }

    private static float clamp01(float value) {
        return value < 0.0F ? 0.0F : Math.min(1.0F, value);
    }

    private static float easeOutCubic(float p) {
        float inv = 1.0F - p;
        return 1.0F - inv * inv * inv;
    }

    private static float easeOutBack(float p) {
        float c1 = 1.70158F;
        float c3 = c1 + 1.0F;
        float q = p - 1.0F;
        return 1.0F + c3 * q * q * q + c1 * q * q;
    }
}
