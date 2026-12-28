package com.github.ob_yekt.simpleskills.imbuement.vfx;

import com.github.ob_yekt.simpleskills.imbuement.RuneFamily;
import com.github.ob_yekt.simpleskills.imbuement.RuneType;
import com.github.ob_yekt.simpleskills.imbuement.RunicClientState;
import com.github.ob_yekt.simpleskills.imbuement.SwordRunes;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Small life around an engraved sword: embers, frost, sparks... drift from the blade while runes are
 * ready, and a burst leaves the blade when a rune is activated.
 */
public final class RuneVfxHand {
    private static String lastActivation = "";

    private RuneVfxHand() {}

    static void tick(Minecraft mc) {
        // The element's life is now drawn on the blade itself (SwordEngravingRenderer), in the style of the
        // reference GIFs. World particles spawned at a guessed hand position showed up huge in front of the
        // camera in first person, as the in-game recording showed, so they are no longer spawned.
        if (ENABLED) tickParticles(mc);
    }

    private static final boolean ENABLED = false;

    private static void tickParticles(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) return;
        if (mc.player == null) return;
        for (Player player : level.players()) {
            if (player.distanceToSqr(mc.player) > 48.0 * 48.0) continue;
            ItemStack sword = player.getMainHandItem();
            if (!SwordRunes.hasRunes(sword)) continue;
            List<RuneType> slots = SwordRunes.slots(sword);
            RandomSource random = level.getRandom();
            for (int index : SwordRunes.filledSlots(sword)) {
                RuneType type = slots.get(index);
                if (type == null || random.nextInt(14) != 0) continue;
                if (player == mc.player && RunicClientState.remainingMs(sword, index) > 0L) continue;
                Vec3 p = bladePoint(player, 0.25 + index * 0.17, random);
                level.addParticle(ambient(type.family(), random), p.x, p.y, p.z,
                        (random.nextDouble() - 0.5) * 0.01, 0.01 + random.nextDouble() * 0.02,
                        (random.nextDouble() - 0.5) * 0.01);
            }
        }
        String key = RunicClientState.activationKey();
        if (!key.isEmpty() && !key.equals(lastActivation)) {
            lastActivation = key;
            RuneType type = RunicClientState.lastActivated();
            if (type != null) burst(level, mc.player, type.family());
        }
    }

    /** Rough position of the blade of the held sword, from the hilt (0) to the tip (1). */
    static Vec3 bladePoint(Player player, double along, RandomSource random) {
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        if (flat.lengthSqr() < 1.0E-4) flat = new Vec3(0, 0, 1);
        flat = flat.normalize();
        Vec3 right = new Vec3(-flat.z, 0, flat.x);
        double side = player.getMainArm() == HumanoidArm.RIGHT ? 1.0 : -1.0;
        Vec3 hand = player.position().add(0, player.getBbHeight() * 0.48, 0).add(right.scale(0.38 * side))
                .add(flat.scale(0.25));
        Vec3 bladeDir = flat.scale(0.55).add(0, 0.65, 0).normalize();
        return hand.add(bladeDir.scale(0.25 + along * 0.85))
                .add((random.nextDouble() - 0.5) * 0.06, (random.nextDouble() - 0.5) * 0.06, (random.nextDouble() - 0.5) * 0.06);
    }

    private static void burst(ClientLevel level, Player player, RuneFamily family) {
        RandomSource random = level.getRandom();
        for (int i = 0; i < 26; i++) {
            Vec3 p = bladePoint(player, random.nextDouble(), random);
            level.addParticle(i % 2 == 0 ? ambient(family, random) : new DustParticleOptions(family.color(), 1.1F),
                    p.x, p.y, p.z, (random.nextDouble() - 0.5) * 0.25, random.nextDouble() * 0.2,
                    (random.nextDouble() - 0.5) * 0.25);
        }
        Vec3 p = bladePoint(player, 0.6, random);
        level.addParticle(ParticleTypes.END_ROD, p.x, p.y, p.z, 0.0, 0.05, 0.0);
    }

    static ParticleOptions ambient(RuneFamily family, RandomSource random) {
        return switch (family) {
            case FIRE -> random.nextInt(3) == 0 ? ParticleTypes.SMALL_FLAME : ParticleTypes.FLAME;
            case FROST -> ParticleTypes.SNOWFLAKE;
            case ARCANE -> ParticleTypes.WITCH;
            case NATURE -> ParticleTypes.HAPPY_VILLAGER;
            case LIGHTNING -> ParticleTypes.ELECTRIC_SPARK;
            case BLOOD -> new DustParticleOptions(0xB0101E, 0.9F);
            case DIVINE -> ParticleTypes.END_ROD;
            case VOID -> ParticleTypes.REVERSE_PORTAL;
            case SOUL -> ParticleTypes.SOUL_FIRE_FLAME;
        };
    }
}
