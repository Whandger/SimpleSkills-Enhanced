package com.github.ob_yekt.simpleskills.prayer;

import com.github.ob_yekt.simpleskills.prayer.grimoire.GrimoireRunes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

/**
 * Grimório aberto em primeira pessoa, no layout da concept art:
 * página esquerda = moldura de runas com a ilustração a lápis da magia, centrada;
 * página direita = título, descrição, "TEMPO DE RECARGA" com barra e uma linha de runas própria da magia,
 * na cor do elemento.
 * O livro fica na mão direita (ou na do braço principal), com capa conforme as runas encaixadas.
 */
public final class GrimoireBookRenderer {
    private static final String NS = "simpleskills";
    private static final Identifier PAGE_LEFT = tex("page_left");
    private static final Identifier PAGE_RIGHT = tex("page_right");
    private static final Identifier PAGE_BLANK = tex("page_blank");
    private static final Identifier PAGE_EDGE = tex("page_edge");
    private static final Identifier GLYPHS = tex("glyphs");
    private static final Identifier WHITE = tex("white");

    /** Página em unidades do livro (textura 256x320 px) e capa (288x352 px, metade direita, lombada em x=0). */
    private static final float PW = 130.0F, PH = 162.5F;
    private static final float CW = 144.0F, CH = 176.0F;
    private static final float THICK = 4.0F;
    private static final float OPEN_DEG = 11.0F;
    private static final float SCALE = 0.0025F;
    private static final int INK = 0xFF3A2C1C;
    private static final Map<String, Boolean> TITLE_EXISTS = new HashMap<>();

    private GrimoireBookRenderer() {}

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath(NS, "textures/gui/grimoire/" + name + ".png");
    }

    /** Desenha o livro; a pose chega no espaço da câmera (como em submitArmWithItem). */
    public static void submit(PoseStack pose, SubmitNodeCollector collector, ItemStack grimoire, HumanoidArm arm,
                              float inverseArmHeight, float attack, int lightCoords, float partialTicks) {
        int light = readableLight(lightCoords);
        float invert = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        PrayerAbility ability = GrimoireClient.currentAbility();

        pose.pushPose();
        float sqrtAttack = Mth.sqrt(attack);
        float swing = Mth.sin(sqrtAttack * (float) Math.PI);
        // discreto, no canto da tela do lado da mão, segurado por baixo como o mapa de uma mão
        pose.translate(invert * 0.27F, -0.10F + inverseArmHeight * -1.2F - 0.04F * swing, -0.80F - 0.05F * swing);
        pose.rotateDegrees(Axis.XP, -26.0F + swing * 6.0F);
        pose.rotateDegrees(Axis.YP, invert * -12.0F);
        pose.rotateDegrees(Axis.ZP, invert * 3.0F);
        // mesmo referencial do mapa: x para a direita, y para baixo, z para longe da câmera
        pose.rotateDegrees(Axis.YP, 180.0F);
        pose.rotateDegrees(Axis.ZP, 180.0F);
        pose.scale(SCALE, SCALE, SCALE);

        boolean crimson = GrimoireRunes.has(grimoire, GrimoireRunes.CRIMSON);
        boolean celestial = GrimoireRunes.has(grimoire, GrimoireRunes.CELESTIAL);
        String leftCover = crimson ? "crimson" : celestial ? "celestial" : "base";
        String rightCover = celestial ? "celestial" : crimson ? "crimson" : "base";

        // ---------------------------------------------------------------- capa + páginas
        for (int side = -1; side <= 1; side += 2) {
            pose.pushPose();
            pose.rotateDegrees(Axis.YP, side * OPEN_DEG);
            Identifier cover = tex("cover_" + (side < 0 ? leftCover : rightCover));
            float x0 = side < 0 ? -CW : 0.0F, x1 = side < 0 ? 0.0F : CW;
            quad(collector, 0, pose, cover, x0, -CH / 2, x1, CH / 2, 1.5F, side < 0 ? 1 : 0, 0, side < 0 ? 0 : 1, 1, -1, light);
            // bloco de folhas: listras visíveis na borda de baixo e na lateral, como na concept
            float px0 = side < 0 ? -PW - 3 : 0.0F, px1 = side < 0 ? 0.0F : PW + 3;
            quad(collector, 0, pose, PAGE_EDGE, px0, PH / 2 - 1, px1, PH / 2 + 4, 0.6F, 0, 0, 1, 0.4F, -1, light);
            float sx0 = side < 0 ? -PW - 3 : PW, sx1 = side < 0 ? -PW : PW + 3;
            quadRotUv(collector, pose, PAGE_EDGE, sx0, -PH / 2 + 2, sx1, PH / 2 + 4, 0.6F, light);
            Identifier page = side < 0 ? PAGE_LEFT : PAGE_RIGHT;
            float gx0 = side < 0 ? -PW : 0.0F, gx1 = side < 0 ? 0.0F : PW;
            quad(collector, 0, pose, page, gx0, -PH / 2, gx1, PH / 2, -THICK, 0, 0, 1, 1, -1, light);
            pose.popPose();
        }

        // ---------------------------------------------------------------- conteúdo
        pagePose(pose, -1);
        drawLeftContent(pose, collector, ability, light);
        pose.popPose();
        pagePose(pose, 1);
        drawRightContent(pose, collector, ability, grimoire, light);
        pose.popPose();

        // virar de página: uma folha em branco gira pela lombada
        float flip = GrimoireClient.flipProgress();
        int dir = GrimoireClient.flipDirection();
        if (flip < 1.0F && dir != 0) {
            float eased = flip * flip * (3.0F - 2.0F * flip);
            float angle = dir > 0 ? Mth.lerp(eased, OPEN_DEG, 180.0F - OPEN_DEG) : Mth.lerp(eased, 180.0F - OPEN_DEG, OPEN_DEG);
            pose.pushPose();
            pose.rotateDegrees(Axis.YP, angle);
            quad(collector, 3, pose, PAGE_BLANK, 0.0F, -PH / 2, PW, PH / 2, -THICK - 1.0F, 0, 0, 1, 1, -1, light);
            quadBack(collector, 3, pose, PAGE_BLANK, 0.0F, -PH / 2, PW, PH / 2, -THICK - 1.0F, light);
            pose.popPose();
        }

        pose.popPose();
    }

    /** Pose de uma página: (0,0) no canto superior esquerdo, unidades = pixels da textura (256x320). */
    private static void pagePose(PoseStack pose, int side) {
        pose.pushPose();
        pose.rotateDegrees(Axis.YP, side * OPEN_DEG);
        pose.translate(side < 0 ? -PW : 0.0F, -PH / 2, -THICK - 0.15F);
        pose.scale(PW / 256.0F, PH / 320.0F, 1.0F);
    }

    // ------------------------------------------------------------------ left page

    private static void drawLeftContent(PoseStack pose, SubmitNodeCollector collector, PrayerAbility ability, int light) {
        if (ability == null) {
            centeredText(pose, collector, PrayerText.text("gui.simpleskills.grimoire.empty_title"), 128, 150, 1.4F, INK, light);
            return;
        }
        Identifier art = Identifier.fromNamespaceAndPath(NS, "textures/gui/grimoire/spells/" + ability.id() + ".png");
        // só a ilustração, centrada na moldura de runas (o nome já está na página direita)
        quad(collector, 1, pose, art, 30, 62, 226, 258, -0.2F, 0, 0, 1, 1, -1, light);
    }

    // ----------------------------------------------------------------- right page

    private static void drawRightContent(PoseStack pose, SubmitNodeCollector collector, PrayerAbility ability,
                                         ItemStack grimoire, int light) {
        Font font = Minecraft.getInstance().font;
        if (ability == null) {
            List<FormattedCharSequence> lines = font.split(PrayerText.text("gui.simpleskills.grimoire.empty_hint"), 170);
            float y = 90;
            for (FormattedCharSequence line : lines) {
                text(pose, collector, line, 30, y, 1.1F, INK, light);
                y += 12;
            }
            return;
        }
        title(pose, collector, ability, 20, 28, 236, 58, light);

        // descrição (até 8 linhas)
        float scale = 1.05F;
        Component desc = PrayerText.text(ability.translationKey() + ".desc");
        List<FormattedCharSequence> lines = font.split(desc, (int) (194 / scale));
        float y = 84;
        for (int i = 0; i < Math.min(8, lines.size()); i++) {
            text(pose, collector, lines.get(i), 31, y, scale, INK, light);
            y += 11;
        }

        // a linha de runas é a recarga: acendem da esquerda para a direita; todas coloridas = pronta
        int remaining = GrimoireClient.remainingTicks(ability);
        int duration = Math.max(1, GrimoireClient.durationTicks(ability));
        float charge = remaining > 0 ? Mth.clamp(1.0F - remaining / (float) duration, 0.0F, 1.0F) : 1.0F;
        drawGlyphs(pose, collector, ability, charge, light);
    }

    /** Cor dos glifos: fogo vermelho, eletricidade azul, gelo azul-bebê; Divina dourada, Profana roxa. */
    static int glyphColor(PrayerAbility ability) {
        if (ability.element() != null) {
            return switch (ability.element()) {
                case FIRE -> 0xFFE8432C;
                case ELECTRICITY -> 0xFF2F7DFF;
                case ICE -> 0xFF8ED8FF;
            };
        }
        return switch (ability.specialization()) {
            case DIVINE -> 0xFFE6A532;
            case UNHOLY -> 0xFF9C4BDA;
            case ELEMENTALIST -> 0xFF68D9F2;
            case SUMMONER -> 0xFF9B7BFF;
        };
    }

    /** Cor das runas apagadas (ainda recarregando): grafite, como o resto da página. */
    private static final int GLYPH_DIM = 0xB0605448;

    /**
     * Linha de runas própria de cada magia (sempre as mesmas para a mesma magia). Elas acendem na cor do
     * elemento conforme a magia recarrega; apagadas ficam em grafite, sem brilho.
     */
    private static void drawGlyphs(PoseStack pose, SubmitNodeCollector collector, PrayerAbility ability,
                                   float charge, int light) {
        java.util.Random random = new java.util.Random(ability.id().hashCode() * 31L + 7L);
        int first = 5 + random.nextInt(2), second = 4 + random.nextInt(3);
        int count = first + second;
        float advance = 16.0F, gap = 12.0F;
        float total = count * advance + gap;
        float x = 128.0F - total / 2.0F;
        int color = glyphColor(ability);
        float lit = charge * count;
        for (int i = 0; i < count; i++) {
            if (i == first) x += gap;
            int glyph = random.nextInt(14);
            float u0 = glyph / 14.0F, u1 = (glyph + 1) / 14.0F;
            float t = Mth.clamp(lit - i, 0.0F, 1.0F);
            int tint = ARGB.srgbLerp(t, GLYPH_DIM, color);
            int glyphLight = t >= 1.0F ? 0xF000F0 : light;
            quad(collector, 2, pose, GLYPHS, x - 3.0F, 188.0F, x + 19.0F, 221.0F, -0.25F, u0, 0, u1, 1, tint, glyphLight);
            x += advance;
        }
    }

    // ------------------------------------------------------------------ helpers

    /** Nome da magia em capitulares serifadas (textura por idioma); senão, a fonte do jogo. */
    private static void title(PoseStack pose, SubmitNodeCollector collector, PrayerAbility ability,
                              float x0, float y0, float x1, float y1, int light) {
        String lang = Minecraft.getInstance().getLanguageManager().getSelected();
        Identifier plate = Identifier.fromNamespaceAndPath(NS, "textures/gui/grimoire/title/" + lang + "/" + ability.id() + ".png");
        boolean exists = TITLE_EXISTS.computeIfAbsent(plate.toString(),
                key -> Minecraft.getInstance().getResourceManager().getResource(plate).isPresent());
        if (exists) {
            // a placa tem 512x64 (proporção 8:1): encaixa centrada na caixa
            float w = x1 - x0, h = w / 8.0F;
            float cy = (y0 + y1) / 2.0F;
            quad(collector, 2, pose, plate, x0, cy - h / 2, x1, cy + h / 2, -0.3F, 0, 0, 1, 1, -1, light);
            return;
        }
        Component name = PrayerText.text(ability.translationKey());
        Component upper = Component.literal(name.getString().toUpperCase(Locale.ROOT)).withStyle(s -> s.withBold(true));
        Font font = Minecraft.getInstance().font;
        float scale = Math.min(1.6F, (x1 - x0) / Math.max(1, font.width(upper)));
        centeredText(pose, collector, upper, (x0 + x1) / 2, (y0 + y1) / 2 - 4.5F * scale, scale, INK, light);
    }

    private static void centeredText(PoseStack pose, SubmitNodeCollector collector, Component text,
                                     float cx, float y, float scale, int color, int light) {
        Font font = Minecraft.getInstance().font;
        text(pose, collector, text.getVisualOrderText(), cx - font.width(text) * scale / 2.0F, y, scale, color, light);
    }

    private static void text(PoseStack pose, SubmitNodeCollector collector, FormattedCharSequence line,
                             float x, float y, float scale, int color, int light) {
        pose.pushPose();
        pose.translate(x, y, -0.4F);
        pose.scale(scale, scale, -1.0F);
        collector.order(3).submitText(pose, 0.0F, 0.0F, line, false, Font.DisplayMode.NORMAL, light, color, 0, 0);
        pose.popPose();
    }

    /** Quad texturizado de frente para a câmera (mesma ordem de vértices do mapa). */
    private static void quad(SubmitNodeCollector collector, int order, PoseStack pose, Identifier texture,
                             float x0, float y0, float x1, float y1, float z,
                             float u0, float v0, float u1, float v1, int color, int light) {
        collector.order(order).submitCustomGeometry(pose, RenderTypes.text(texture), (p, buffer) -> {
            buffer.addVertex(p, x0, y1, z).setColor(color).setUv(u0, v1).setLight(light);
            buffer.addVertex(p, x1, y1, z).setColor(color).setUv(u1, v1).setLight(light);
            buffer.addVertex(p, x1, y0, z).setColor(color).setUv(u1, v0).setLight(light);
            buffer.addVertex(p, x0, y0, z).setColor(color).setUv(u0, v0).setLight(light);
        });
    }

    /** Verso de um quad (para a folha que vira mostrar as duas faces). */
    private static void quadBack(SubmitNodeCollector collector, int order, PoseStack pose, Identifier texture,
                                 float x0, float y0, float x1, float y1, float z, int light) {
        collector.order(order).submitCustomGeometry(pose, RenderTypes.text(texture), (p, buffer) -> {
            buffer.addVertex(p, x0, y0, z).setColor(-1).setUv(1, 0).setLight(light);
            buffer.addVertex(p, x1, y0, z).setColor(-1).setUv(0, 0).setLight(light);
            buffer.addVertex(p, x1, y1, z).setColor(-1).setUv(0, 1).setLight(light);
            buffer.addVertex(p, x0, y1, z).setColor(-1).setUv(1, 1).setLight(light);
        });
    }

    /** Faixa lateral do bloco de folhas: listras da textura giradas para ficarem verticais. */
    private static void quadRotUv(SubmitNodeCollector collector, PoseStack pose, Identifier texture,
                                  float x0, float y0, float x1, float y1, float z, int light) {
        collector.order(0).submitCustomGeometry(pose, RenderTypes.text(texture), (p, buffer) -> {
            buffer.addVertex(p, x0, y1, z).setColor(-1).setUv(1, 0).setLight(light);
            buffer.addVertex(p, x1, y1, z).setColor(-1).setUv(1, 0.4F).setLight(light);
            buffer.addVertex(p, x1, y0, z).setColor(-1).setUv(0, 0.4F).setLight(light);
            buffer.addVertex(p, x0, y0, z).setColor(-1).setUv(0, 0).setLight(light);
        });
    }

    /** Garante luz de bloco mínima para o texto continuar legível no escuro. */
    private static int readableLight(int packed) {
        int block = Math.max((packed & 0xFFFF) >> 4, 11);
        return (packed & 0xFFFF0000) | (block << 4);
    }
}
