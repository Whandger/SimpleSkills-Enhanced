package com.github.ob_yekt.simpleskills.summoning;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

/** Client-side ambient particles of a summoned shadow, themed by its appearance style. */
public final class ShadowSummonParticles {
    private ShadowSummonParticles() {}

    static void tick(ShadowSummonEntity shadow) {
        Level level = shadow.level();
        RandomSource random = shadow.getRandom();
        ShadowAppearance style = shadow.appearance();
        double w = shadow.getBbWidth() * 0.6;
        double h = shadow.getBbHeight();
        float summonAge = shadow.summonAge(0.0F);

        // Summon animation: a column of dark energy while the shadow rises from its circle.
        if (summonAge < ShadowSummonEntity.SUMMON_ANIMATION_TICKS) {
            for (int i = 0; i < 6; i++) {
                double a = random.nextDouble() * Math.PI * 2.0;
                double r = w + random.nextDouble() * 0.6;
                level.addParticle(ShadowAuraEntity.dust(style.primaryColor(), 1.3F),
                        shadow.getX() + Math.cos(a) * r, shadow.getY() + 0.05, shadow.getZ() + Math.sin(a) * r,
                        0.0, 0.1 + random.nextDouble() * 0.1, 0.0);
            }
        }

        if (random.nextInt(3) != 0) return;
        double x = shadow.getX() + (random.nextDouble() - 0.5) * w * 2.0;
        double y = shadow.getY() + random.nextDouble() * h;
        double z = shadow.getZ() + (random.nextDouble() - 0.5) * w * 2.0;
        int color = random.nextInt(3) == 0 ? style.secondaryColor() : style.primaryColor();
        level.addParticle(ShadowAuraEntity.dust(color, 0.8F), x, y, z, 0.0, 0.015, 0.0);

        if (random.nextInt(4) == 0) {
            level.addParticle(signature(style), x, y, z, 0.0, 0.02, 0.0);
        }
        if (random.nextInt(5) == 0) {
            level.addParticle(ParticleTypes.SMOKE, x, shadow.getY() + 0.1, z, 0.0, 0.01, 0.0);
        }
    }

    private static ParticleOptions signature(ShadowAppearance style) {
        return switch (style) {
            case VOID -> ParticleTypes.REVERSE_PORTAL;
            case SPECTRAL -> ParticleTypes.SOUL_FIRE_FLAME;
            case CRIMSON -> ParticleTypes.CRIMSON_SPORE;
            case GALACTIC -> ParticleTypes.END_ROD;
            case ASTRAL -> ParticleTypes.WAX_ON;
        };
    }
}
