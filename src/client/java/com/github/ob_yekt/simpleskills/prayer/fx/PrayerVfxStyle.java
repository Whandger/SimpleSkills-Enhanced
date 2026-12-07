package com.github.ob_yekt.simpleskills.prayer.fx;

import com.github.ob_yekt.simpleskills.prayer.PrayerAbility;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxEntity;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;

/**
 * Um sistema visual completo para as magias de Oração. Só apresentação: dano, alvos, tempos de golpe
 * e sons ficam fora daqui (servidor, {@link PrayerAbility} e PrayerSoundtrack), então uma versão nova
 * dos efeitos é só mais uma implementação registrada em {@link PrayerVfxStyles}.
 */
public interface PrayerVfxStyle {
    /** Desenha um frame da magia. A pose já está na posição da entidade (origem local do efeito). */
    void submit(PrayerVfxRenderer.State state, PrayerAbility ability, PoseStack pose,
                SubmitNodeCollector collector, CameraRenderState camera);

    /**
     * Chamado uma vez por tick de cliente com os ticks de vida ainda não processados (fromTick..toTick),
     * para emitir partículas. Padrão: nada.
     */
    default void clientTick(PrayerVfxEntity entity, PrayerAbility ability, int fromTick, int toTick) { }
}
