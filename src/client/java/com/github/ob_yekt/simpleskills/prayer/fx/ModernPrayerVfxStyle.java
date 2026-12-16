package com.github.ob_yekt.simpleskills.prayer.fx;

import com.github.ob_yekt.simpleskills.prayer.PrayerAbility;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxEntity;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxRenderer;
import com.github.ob_yekt.simpleskills.prayer.fx.school.DivineFx;
import com.github.ob_yekt.simpleskills.prayer.fx.school.FireFx;
import com.github.ob_yekt.simpleskills.prayer.fx.school.IceFx;
import com.github.ob_yekt.simpleskills.prayer.fx.school.StormFx;
import com.github.ob_yekt.simpleskills.prayer.fx.school.SummonFx;
import com.github.ob_yekt.simpleskills.prayer.fx.school.UnholyFx;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;

/**
 * "New Skill": efeitos reformulados. Cada frame vira duas passadas da mesma composição: MATTER
 * (translúcida, fumaça/sombra/gelo, debugQuads) e GLOW (aditiva, energia/luz/fogo, lightning).
 * Partículas vanilla saem do clientTick, só no cliente.
 */
final class ModernPrayerVfxStyle implements PrayerVfxStyle {
    @Override
    public void submit(PrayerVfxRenderer.State state, PrayerAbility ability, PoseStack pose,
                       SubmitNodeCollector collector, CameraRenderState camera) {
        FxFrame frame = new FxFrame(state, ability, camera);
        collector.submitCustomGeometry(pose, RenderTypes.debugQuads(), (matrix, vertices) ->
                draw(frame, FxCanvas.OFF, FxCanvas.matter(matrix.pose(), vertices, frame)));
        collector.submitCustomGeometry(pose, RenderTypes.lightning(), (matrix, vertices) ->
                draw(frame, FxCanvas.glow(matrix.pose(), vertices, frame), FxCanvas.OFF));
    }

    private static void draw(FxFrame f, FxCanvas glow, FxCanvas matter) {
        switch (f.ability.specialization()) {
            case DIVINE -> DivineFx.draw(f, glow, matter);
            case UNHOLY -> UnholyFx.draw(f, glow, matter);
            case SUMMONER -> SummonFx.draw(f, glow, matter);
            case ELEMENTALIST -> {
                switch (f.ability.element()) {
                    case FIRE -> FireFx.draw(f, glow, matter);
                    case ICE -> IceFx.draw(f, glow, matter);
                    case ELECTRICITY -> StormFx.draw(f, glow, matter);
                }
            }
        }
    }

    @Override
    public void clientTick(PrayerVfxEntity entity, PrayerAbility ability, int fromTick, int toTick) {
        if (!FxEmit.worthEmitting(entity)) return;
        FxEmit emit = new FxEmit(entity, ability);
        for (int tick = fromTick; tick <= toTick; tick++) {
            switch (ability.specialization()) {
                case DIVINE -> DivineFx.tick(emit, tick);
                case UNHOLY -> UnholyFx.tick(emit, tick);
                case SUMMONER -> SummonFx.tick(emit, tick);
                case ELEMENTALIST -> {
                    switch (ability.element()) {
                        case FIRE -> FireFx.tick(emit, tick);
                        case ICE -> IceFx.tick(emit, tick);
                        case ELECTRICITY -> StormFx.tick(emit, tick);
                    }
                }
            }
        }
    }
}
