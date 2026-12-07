package com.github.ob_yekt.simpleskills.prayer.fx;

import com.github.ob_yekt.simpleskills.prayer.PrayerAbility;
import com.github.ob_yekt.simpleskills.prayer.PrayerAbilityVfx;
import com.github.ob_yekt.simpleskills.prayer.PrayerSoundtrack;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;

/** "Old Skills": os efeitos originais, sem alteração (PrayerAbilityVfx + impact frames 3D). */
final class LegacyPrayerVfxStyle implements PrayerVfxStyle {
    @Override
    public void submit(PrayerVfxRenderer.State state, PrayerAbility ability, PoseStack pose,
                       SubmitNodeCollector collector, CameraRenderState camera) {
        float age = state.age;
        collector.submitCustomGeometry(pose, RenderTypes.lightning(), (matrix, vertices) -> {
            PrayerAbilityVfx.draw(matrix.pose(), vertices, ability, state.hand, state.end, age, state.duration);
            PrayerSoundtrack.drawWorldFrames(matrix.pose(), vertices, ability, state.hand, state.end, age,
                    state.duration);
        });
    }
}
