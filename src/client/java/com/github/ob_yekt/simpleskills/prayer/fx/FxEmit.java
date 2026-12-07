package com.github.ob_yekt.simpleskills.prayer.fx;

import com.github.ob_yekt.simpleskills.prayer.PrayerAbility;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Emissor de partículas vanilla do New Skill, só no cliente (o servidor não envia nada por isso).
 * Coordenadas locais à entidade. Respeita a opção de partículas do jogo (o motor vanilla corta pela
 * distância e pela configuração) e não emite nada se a câmera estiver longe.
 */
public final class FxEmit {
    public final PrayerAbility ability;
    public final int duration;
    public final long seed;
    public final double dx, dy, dz, hx, hy, hz;
    private final Level level;
    private final double ox, oy, oz;
    private final RandomSource random;
    private final int[] hits;

    FxEmit(PrayerVfxEntity entity, PrayerAbility ability) {
        this.ability = ability;
        this.level = entity.level();
        this.duration = Math.max(1, entity.maxLife());
        this.seed = FxMath.mix(entity.getUUID().getLeastSignificantBits() ^ entity.getUUID().getMostSignificantBits()
                ^ (ability.ordinal() * 0x632BE59BD9B4E019L));
        this.ox = entity.getX(); this.oy = entity.getY(); this.oz = entity.getZ();
        Vec3 end = entity.endOffset(1f), hand = entity.handOffset(1f);
        this.dx = end.x; this.dy = end.y; this.dz = end.z;
        this.hx = hand.x; this.hy = hand.y; this.hz = hand.z;
        this.random = level.getRandom();
        this.hits = entity.maxLife() == ability.durationTicks() ? ability.impactTicks() : new int[] {0};
    }

    /** Câmera perto o suficiente para valer a pena emitir (o motor ainda corta em 32 blocos). */
    static boolean worthEmitting(PrayerVfxEntity entity) {
        var viewer = Minecraft.getInstance().getCameraEntity();
        return viewer == null || viewer.distanceToSqr(entity) < 72 * 72;
    }

    public int hit(int i) {
        return hits[Math.max(0, Math.min(hits.length - 1, i))];
    }

    public int hitCount() {
        return hits.length;
    }

    /** true se tick é um dos ticks de golpe. */
    public boolean isHit(int tick) {
        for (int h : hits) if (h == tick) return true;
        return false;
    }

    public double rnd() {
        return random.nextDouble();
    }

    public double rs() {
        return random.nextDouble() * 2 - 1;
    }

    public void at(ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
        level.addParticle(type, ox + x, oy + y, oz + z, vx, vy, vz);
    }

    /** n partículas espalhadas numa caixa de meia-largura spread, com velocidade aleatória até speed. */
    public void burst(ParticleOptions type, double x, double y, double z, int n, double spread, double speed) {
        for (int i = 0; i < n; i++) {
            at(type, x + rs() * spread, y + rs() * spread * 0.6, z + rs() * spread,
                    rs() * speed, rs() * speed * 0.8 + speed * 0.3, rs() * speed);
        }
    }

    /** n partículas num anel horizontal de raio r, saindo para fora com velocidade out. */
    public void ring(ParticleOptions type, double x, double y, double z, double r, int n, double out, double up) {
        double phase = rnd() * FxMath.TAU;
        for (int i = 0; i < n; i++) {
            double a = phase + FxMath.TAU * i / n + rs() * 0.12;
            double c = Math.cos(a), s = Math.sin(a);
            at(type, x + c * r, y, z + s * r, c * out, up * (0.6 + rnd() * 0.8), s * out);
        }
    }

    /** n partículas num disco de raio r (área), subindo com velocidade up. */
    public void area(ParticleOptions type, double x, double y, double z, double r, int n, double up) {
        for (int i = 0; i < n; i++) {
            double a = rnd() * FxMath.TAU, d = Math.sqrt(rnd()) * r;
            at(type, x + Math.cos(a) * d, y, z + Math.sin(a) * d, rs() * 0.01, up * (0.5 + rnd()), rs() * 0.01);
        }
    }

    /** Pó do bloco real do chão sob (x,y,z): o mundo reage ao golpe. */
    public void groundDust(double x, double y, double z, int n, double spread, double speed) {
        BlockState ground = groundBelow(x, y, z);
        if (ground == null) return;
        BlockParticleOption dust = new BlockParticleOption(ParticleTypes.BLOCK, ground);
        for (int i = 0; i < n; i++) {
            double a = rnd() * FxMath.TAU, d = rnd() * spread;
            at(dust, x + Math.cos(a) * d, y + 0.1, z + Math.sin(a) * d,
                    Math.cos(a) * speed * rnd(), speed * (0.6 + rnd()), Math.sin(a) * speed * rnd());
        }
    }

    private BlockState groundBelow(double x, double y, double z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int k = 0; k <= 3; k++) {
            pos.set(ox + x, oy + y - 0.05 - k, oz + z);
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && state.getRenderShape() != net.minecraft.world.level.block.RenderShape.INVISIBLE) {
                return state;
            }
        }
        return null;
    }

    public static DustParticleOptions dust(int rgb, float scale) {
        return new DustParticleOptions(rgb, scale);
    }
}
