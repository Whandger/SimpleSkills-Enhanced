package com.github.ob_yekt.simpleskills.abyss;

import com.github.ob_yekt.simpleskills.SimpleSkillsSounds;
import java.util.Random;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/**
 * Sons ambiente da caverna do abismo: cristais ecoando, rachaduras e pedrinhas caindo.
 * Intervalos imprevisíveis: cada tipo tem um mínimo e uma cauda longa (às vezes silêncios de vários
 * minutos), quando o temporizador chega ao fim o som só toca em parte das vezes, e há uma pausa global
 * entre um som e outro. Só toca com o jogador dentro do abismo, e cada som sai de um ponto distante.
 */
public final class AbyssAmbience {
    private static final Random RANDOM = new Random();

    /** Intervalo de cada tipo em segundos: mínimo, média do excedente (distribuição exponencial) e máximo. */
    private static final int CRYSTAL_MIN = 40, CRYSTAL_EXTRA = 80, CRYSTAL_MAX = 300;
    private static final int CRACK_MIN = 60, CRACK_EXTRA = 100, CRACK_MAX = 300;
    private static final int PEBBLES_MIN = 50, PEBBLES_EXTRA = 90, PEBBLES_MAX = 260;
    /** Chance de tocar quando o temporizador chega ao fim (o resto é pulado). */
    private static final float PLAY_CHANCE = 0.7F;
    /** Pausa global mínima e máxima, em segundos, entre dois sons ambiente. */
    private static final int GLOBAL_GAP_MIN = 30, GLOBAL_GAP_MAX = 60;

    private static int cooldown = 0;
    private static int untilCrystal = -1, untilCrack = -1, untilPebbles = -1;

    private AbyssAmbience() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(AbyssAmbience::tick);
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            reset();
            return;
        }
        if (!AbyssWorldgen.isAbyssY(mc.player.blockPosition().getY())) return;

        if (untilCrystal < 0) untilCrystal = delay(CRYSTAL_MIN, CRYSTAL_EXTRA, CRYSTAL_MAX);
        if (untilCrack < 0) untilCrack = delay(CRACK_MIN, CRACK_EXTRA, CRACK_MAX);
        if (untilPebbles < 0) untilPebbles = delay(PEBBLES_MIN, PEBBLES_EXTRA, PEBBLES_MAX);

        // Os temporizadores continuam correndo mesmo durante a pausa global.
        untilCrystal--;
        untilCrack--;
        untilPebbles--;

        if (cooldown > 0) {
            cooldown--;
            return;
        }
        if (untilCrystal <= 0) {
            untilCrystal = delay(CRYSTAL_MIN, CRYSTAL_EXTRA, CRYSTAL_MAX);
            attempt(mc, SimpleSkillsSounds.ABYSS_CRYSTAL, 18, 30, -3, 3, 1.0F);
        } else if (untilCrack <= 0) {
            untilCrack = delay(CRACK_MIN, CRACK_EXTRA, CRACK_MAX);
            attempt(mc, SimpleSkillsSounds.ABYSS_CRACK, 14, 24, -2, 2, 1.0F);
        } else if (untilPebbles <= 0) {
            untilPebbles = delay(PEBBLES_MIN, PEBBLES_EXTRA, PEBBLES_MAX);
            // Pedrinhas caem do teto, longe do jogador: o som vem de cima e chega molhado de eco.
            attempt(mc, SimpleSkillsSounds.ABYSS_PEBBLES, 12, 18, 4, 8, 1.0F);
        }
    }

    /** Tenta tocar o som: em parte das vezes ele é pulado. Se toca, começa a pausa global. */
    private static void attempt(Minecraft mc, SoundEvent event, double minDist, double maxDist,
                                double minDy, double maxDy, float volume) {
        if (RANDOM.nextFloat() >= PLAY_CHANCE) return;
        play(mc, mc.player, event, minDist, maxDist, minDy, maxDy, volume);
        int gap = GLOBAL_GAP_MIN + RANDOM.nextInt(GLOBAL_GAP_MAX - GLOBAL_GAP_MIN + 1);
        cooldown = gap * 20;
    }

    /**
     * Próximo intervalo em ticks: mínimo + excedente exponencial (cauda longa), limitado ao máximo.
     * Muitos intervalos curtos, mas alguns bem longos, então o ritmo não fica previsível.
     */
    private static int delay(int minSec, int extraMeanSec, int maxSec) {
        double extra = -extraMeanSec * Math.log(1.0 - RANDOM.nextDouble());
        return (int) (Math.min(minSec + extra, maxSec) * 20);
    }

    /** Toca o som num ponto sorteado ao redor do jogador, com distância horizontal e altura entre os limites dados. */
    private static void play(Minecraft mc, Player player, SoundEvent event,
                             double minDist, double maxDist, double minDy, double maxDy, float volume) {
        double angle = RANDOM.nextDouble() * Math.PI * 2.0;
        double dist = minDist + RANDOM.nextDouble() * (maxDist - minDist);
        double dy = minDy + RANDOM.nextDouble() * (maxDy - minDy);
        double x = player.getX() + Math.cos(angle) * dist;
        double y = player.getY() + dy;
        double z = player.getZ() + Math.sin(angle) * dist;
        float pitch = 0.9F + RANDOM.nextFloat() * 0.2F;
        mc.level.playLocalSound(x, y, z, event, SoundSource.AMBIENT, volume, pitch, false);
    }

    private static void reset() {
        cooldown = 0;
        untilCrystal = -1;
        untilCrack = -1;
        untilPebbles = -1;
    }
}
