package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.resources.Identifier;

/**
 * Client rendering parameters of each appearance. One table for every mob type: the original texture is
 * tinted by {@code baseTint} and an animated overlay texture is scrolled over the same geometry.
 * Adding a style = one enum entry in {@link ShadowAppearance} + one row here + one overlay texture.
 */
/**
 * How one shadow style is drawn: the mob model tinted by {@code baseTint}, then {@code overlay} scrolled over it as glowing
 * energy. {@code baseTexture} replaces the mob's own skin when set (the aura ghost uses a pale mist so every creature
 * reads as the same lavender spirit); the skin then shows only as a faint detail pass.
 */
public record ShadowAppearanceVisuals(int baseTint, Identifier overlay, int overlayTint, float scrollU, float scrollV,
                                      Identifier baseTexture) {
    public ShadowAppearanceVisuals(int baseTint, Identifier overlay, int overlayTint, float scrollU, float scrollV) {
        this(baseTint, overlay, overlayTint, scrollU, scrollV, null);
    }

    private static final ShadowAppearanceVisuals[] TABLE = {
            // VOID: near-black body, purple smoke drifting upward.
            new ShadowAppearanceVisuals(0xF0201028, tex("overlay_void"), 0xFFB070FF, 0.004F, 0.012F),
            // SPECTRAL: translucent ghostly cyan.
            new ShadowAppearanceVisuals(0x8C9FE6FF, tex("overlay_spectral"), 0xFF8FF2FF, 0.010F, 0.003F),
            // CRIMSON: dark body with pulsing red veins.
            new ShadowAppearanceVisuals(0xF02A0A10, tex("overlay_crimson"), 0xFFFF4055, 0.002F, 0.006F),
            // GALACTIC: deep space body, slow drifting star field.
            new ShadowAppearanceVisuals(0xF0151638, tex("overlay_galactic"), 0xFFFFFFFF, 0.002F, 0.002F),
            // ASTRAL: celestial navy body, golden runes.
            new ShadowAppearanceVisuals(0xF02A3266, tex("overlay_astral"), 0xFFFFE7A0, 0.006F, 0.004F),
    };

    public static final Identifier CIRCLE = tex("summoning_circle");
    /** Dark disc with cyan runes under Shadow Auras. */
    public static final Identifier AURA_CIRCLE = tex("aura_circle");
    /** Shadow Aura look: a pale, translucent lavender ghost with drifting cyan soul wisps. */
    public static final ShadowAppearanceVisuals AURA_GHOST =
            new ShadowAppearanceVisuals(0xB0C8B0FF, tex("overlay_spectral"), 0xFFCDB8FF, 0.006F, 0.010F, tex("ghost_body"));

    public static ShadowAppearanceVisuals of(ShadowAppearance appearance) {
        int index = appearance.ordinal();
        return index < TABLE.length ? TABLE[index] : TABLE[0];
    }

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "textures/entity/summoning/" + name + ".png");
    }
}
