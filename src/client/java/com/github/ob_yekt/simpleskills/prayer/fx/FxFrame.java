package com.github.ob_yekt.simpleskills.prayer.fx;

import com.github.ob_yekt.simpleskills.prayer.PrayerAbility;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;

/**
 * Tudo o que uma composição do New Skill precisa saber num frame, em coordenadas locais da entidade:
 * tempo, mão do conjurador, destino, semente do lançamento, câmera e luz do mundo. Imutável.
 */
public final class FxFrame {
    public final PrayerAbility ability;
    public final float age;
    public final int duration;
    /** age / duration. */
    public final double t;
    public final double hx, hy, hz;
    public final double dx, dy, dz;
    public final long seed;
    public final double camX, camY, camZ;
    /** Multiplicador de cor da camada MATTER pela luz do local (0.18 no escuro total, 1 em pleno dia). */
    public final float lit;
    /** 1 perto da câmera, cai com a distância: use para reduzir quantidade de elementos. */
    public final double detail;
    /** Altura local do chão sob a origem e sob o destino (procura até 8 blocos abaixo). */
    public final double originGround, destGround;
    private final int[] hits;

    FxFrame(PrayerVfxRenderer.State state, PrayerAbility ability, CameraRenderState camera) {
        this.ability = ability;
        this.age = state.age;
        this.duration = Math.max(1, state.duration);
        this.t = age / (double) duration;
        this.hx = state.hand.x; this.hy = state.hand.y; this.hz = state.hand.z;
        this.dx = state.end.x; this.dy = state.end.y; this.dz = state.end.z;
        this.seed = FxMath.mix(state.seed ^ (ability.ordinal() * 0x632BE59BD9B4E019L));
        this.camX = camera.pos.x - state.x;
        this.camY = camera.pos.y - state.y;
        this.camZ = camera.pos.z - state.z;
        this.lit = worldLight(state.lightCoords);
        double distance = Math.sqrt(state.distanceToCameraSq);
        this.detail = distance < 24 ? 1.0 : Math.max(0.35, 24.0 / distance);
        // Conexões do Chain Lightning usam duração própria: só a magia "cheia" tem a lista de golpes.
        this.hits = state.duration == ability.durationTicks() ? ability.impactTicks() : new int[] {0};
        this.originGround = groundBelow(state.x, state.y, state.z, 0.05) - state.y;
        this.destGround = groundBelow(state.x + dx, state.y + dy, state.z + dz, 0.05) - state.y;
    }

    /** Topo da colisão do primeiro bloco sólido abaixo (mundo), ou y - 1 se não houver. */
    private static double groundBelow(double x, double y, double z, double lift) {
        var level = Minecraft.getInstance().level;
        if (level == null) return y - 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int top = (int) Math.floor(y + lift);
        for (int k = 0; k <= 8; k++) {
            pos.set(Math.floor(x), top - k, Math.floor(z));
            var shape = level.getBlockState(pos).getCollisionShape(level, pos);
            if (!shape.isEmpty()) {
                double surface = pos.getY() + shape.max(Direction.Axis.Y);
                if (surface <= y + lift + 1.0E-3) return surface;
            }
        }
        return y - 1;
    }

    private static float worldLight(int coords) {
        int block = LightCoordsUtil.block(coords);
        int sky = LightCoordsUtil.sky(coords);
        var level = Minecraft.getInstance().level;
        if (level != null) sky = Math.max(0, sky - level.getSkyDarken());
        return 0.18f + 0.82f * Math.max(block, sky) / 15f;
    }

    /** Tick do golpe i (mesmo tick do dano no servidor). */
    public int hit(int i) {
        return hits[Math.max(0, Math.min(hits.length - 1, i))];
    }

    public int hitCount() {
        return hits.length;
    }

    /** Ticks desde o tick dado (negativo antes dele). */
    public double since(double tick) {
        return age - tick;
    }

    /** Quantidade escalada pela distância, nunca abaixo de min. */
    public int count(int full, int min) {
        return Math.max(min, (int) Math.round(full * detail));
    }

    /** Distância até o destino. */
    public double reach() {
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
