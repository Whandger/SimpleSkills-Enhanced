package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.abyss.CrimsonBlightEffect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the player's HUD heart icons with faceted Crimson Crystal Hearts
 * whenever the player is afflicted with Crimson Blight.
 */
@Mixin(Hud.class)
public abstract class CrimsonBlightHeartsMixin {
    @Unique
    private static final Identifier HEART_CONTAINER = Identifier.fromNamespaceAndPath(
            Simpleskills.MOD_ID, "textures/gui/hud/crimson_heart_container.png");
    @Unique
    private static final Identifier HEART_FULL = Identifier.fromNamespaceAndPath(
            Simpleskills.MOD_ID, "textures/gui/hud/crimson_heart_full.png");
    @Unique
    private static final Identifier HEART_HALF = Identifier.fromNamespaceAndPath(
            Simpleskills.MOD_ID, "textures/gui/hud/crimson_heart_half.png");
    @Unique
    private static final Identifier HEART_FULL_BLINK = Identifier.fromNamespaceAndPath(
            Simpleskills.MOD_ID, "textures/gui/hud/crimson_heart_full_blink.png");
    @Unique
    private static final Identifier HEART_HALF_BLINK = Identifier.fromNamespaceAndPath(
            Simpleskills.MOD_ID, "textures/gui/hud/crimson_heart_half_blink.png");

    @Inject(method = "extractHeart", at = @At("HEAD"), cancellable = true)
    private void simpleskills$renderCrimsonCrystalHeart(GuiGraphicsExtractor graphics, @Coerce Object type,
                                                        int xo, int yo, boolean isHardcore, boolean blinks,
                                                        boolean half, CallbackInfo ci) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;

        Holder<MobEffect> blight = BuiltInRegistries.MOB_EFFECT.get(CrimsonBlightEffect.ID).orElse(null);
        if (blight == null || !player.hasEffect(blight)) return;

        String typeName = type instanceof Enum<?> e ? e.name() : "";
        // Preserve golden absorption hearts; crystallize heart containers and health hearts!
        if ("ABSORBING".equals(typeName)) return;

        Identifier tex;
        if ("CONTAINER".equals(typeName)) {
            tex = HEART_CONTAINER;
        } else if (half) {
            tex = blinks ? HEART_HALF_BLINK : HEART_HALF;
        } else {
            tex = blinks ? HEART_FULL_BLINK : HEART_FULL;
        }

        graphics.blit(RenderPipelines.GUI_TEXTURED, tex, xo, yo, 0.0F, 0.0F, 9, 9, 9, 9);
        ci.cancel();
    }
}
