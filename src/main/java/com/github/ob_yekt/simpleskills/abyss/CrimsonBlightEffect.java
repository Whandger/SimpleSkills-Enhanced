package com.github.ob_yekt.simpleskills.abyss;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Crimson Blight: progressive movement slow, periodic crystal-blight damage and crystal fragments.
 * The attached physical 3D crystals are synced and rendered client-side directly on affected mobs and players.
 */
public final class CrimsonBlightEffect extends MobEffect {
    public static final Identifier ID =
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "crimson_blight");
    public static final ResourceKey<DamageType> DAMAGE_TYPE =
            ResourceKey.create(Registries.DAMAGE_TYPE, ID);

    private static final Identifier SLOWNESS_MODIFIER_ID =
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "crimson_blight_slowness");

    private static boolean registered;

    private CrimsonBlightEffect() {
        super(MobEffectCategory.HARMFUL, 0x9C0E2A);
        // The attribute template is multiplied by amplifier + 1 in Minecraft 26.3:
        // I = 10%, II = 20%, III = 30% movement-speed reduction.
        this.addAttributeModifier(
                Attributes.MOVEMENT_SPEED,
                SLOWNESS_MODIFIER_ID,
                -0.10D,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
        );
        this.setBlendDuration(8, 12, 6);
    }

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        Registry.register(BuiltInRegistries.MOB_EFFECT, ID, new CrimsonBlightEffect());
        Simpleskills.LOGGER.info("Registered Crimson Blight status effect.");
    }

    public static int getDamageIntervalTicks(int amplifier) {
        return switch (Math.min(Math.max(amplifier, 0), 2)) {
            case 0 -> 40; // 0.75 damage per second
            case 1 -> 25; // 2.0 damage per second
            default -> 14; // about 5.0 damage per second
        };
    }

    public static float getPulseDamage(int amplifier) {
        return switch (Math.min(Math.max(amplifier, 0), 2)) {
            case 0 -> 1.5F;
            case 1 -> 2.5F;
            default -> 3.5F;
        };
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int tickCount, int amplifier) {
        return tickCount % getDamageIntervalTicks(amplifier) == 0;
    }

    public static DamageSource createDamageSource(ServerLevel level, LivingEntity entity) {
        Holder<DamageType> holder = level.registryAccess()
                .lookupOrThrow(Registries.DAMAGE_TYPE)
                .get(DAMAGE_TYPE)
                .orElse(null);
        return holder != null ? new DamageSource(holder) : entity.damageSources().magic();
    }

    /** Shared pulse used by both the normal mob effect and Crimson gear's self-curse. */
    public static void applyBlightPulse(ServerLevel level, LivingEntity entity, int amplifier) {
        if (level == null || entity == null || !entity.isAlive()) return;
        int levelIndex = Math.min(Math.max(amplifier, 0), 2);
        entity.hurtServer(level, createDamageSource(level, entity), getPulseDamage(levelIndex));

        double width = Math.max(0.35D, entity.getBbWidth());
        double height = Math.max(0.75D, entity.getBbHeight());
        double centerY = entity.getY() + height * 0.55D;

        level.sendParticles(
                ParticleTypes.CRIMSON_SPORE,
                entity.getX(), centerY, entity.getZ(),
                4 + levelIndex * 3,
                width * 0.42D, height * 0.36D, width * 0.42D,
                0.012D
        );

        level.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, AbyssContent.RED_CRYSTAL_BLOCK.defaultBlockState()),
                entity.getX(), centerY, entity.getZ(),
                2 + levelIndex * 2,
                width * 0.40D, height * 0.40D, width * 0.40D,
                0.035D
        );
    }

    @Override
    public boolean applyEffectTick(ServerLevel level, LivingEntity entity, int amplifier) {
        applyBlightPulse(level, entity, amplifier);
        return true;
    }
}
