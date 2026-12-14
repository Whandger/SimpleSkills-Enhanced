package com.github.ob_yekt.simpleskills.prayer;

import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;

/**
 * Roda de 10 espaços para escolher a magia ativa: basta passar o mouse sobre um espaço.
 * Ao entrar num espaço, ele vira o ativo e a roda fecha. Para colocar magias nos espaços,
 * use o grimório (tecla B), que mostra o que há em cada espaço antes de trocar.
 */
public final class PrayerMagicWheelScreen extends Screen {
    private static PrayerMagicWheelScreen active;
    private PrayerMenuDataPayload state;

    // Geometria: os espaços são retângulos fixos e a área de seleção é exatamente o retângulo desenhado.
    // Um espaço em cima, um embaixo e quatro empilhados de cada lado, em arco: os dois do meio de cada
    // coluna ficam mais para fora. As colunas ficam uma largura inteira de espaço longe do centro, então
    // nunca encostam nos espaços de cima/baixo.
    private static final int SLOT_W = 112, SLOT_H = 28;
    private static final int GAP = 14;
    private static final int MAX_RX = SLOT_W + GAP + 44, MAX_RY = 112;
    private static final int MARGIN = 6, HINT_SPACE = 22;

    // Cores
    private static final int GOLD = 0xFFFFD978, GOLD_DIM = 0xFF80612A, TEXT = 0xFFF3E8D2, MUTED = 0xFFB7A88D;
    private static final int SLOT_BG = 0xFF1B150F, SLOT_ACTIVE = 0xFF3A2C18;

    private int cx, cy, rx, ry, outerX, step;
    // A seleção só vale depois que o cursor sai de um espaço. Assim a roda não fecha sozinha
    // se abrir com o mouse já em cima de um espaço.
    private boolean armed;
    // Espaço escolhido por passagem do mouse; a escolha é aplicada no próximo tick.
    private int pending = -1;
    private boolean closing;

    private PrayerMagicWheelScreen(PrayerMenuDataPayload state) {
        super(PrayerText.text("gui.simpleskills.prayer.wheel_title"));
        this.state = state;
    }

    public static void show(PrayerMenuDataPayload payload) {
        active = new PrayerMagicWheelScreen(payload);
        Minecraft.getInstance().gui.setScreen(active);
    }

    public static void updateIfOpen(PrayerMenuDataPayload payload) {
        if (active != null && Minecraft.getInstance().gui.screen() == active) active.state = payload;
    }

    public static void clearActive() { active = null; }

    @Override public void onClose() { active = null; super.onClose(); }

    /** Tela trocada (ex.: morte com a roda aberta): não deixa a referência presa. */
    @Override public void removed() {
        if (active == this) active = null;
        super.removed();
    }

    @Override public boolean isPauseScreen() { return false; }

    private void layout() {
        cx = width / 2;
        cy = height / 2;
        // Encolhe a elipse em telas pequenas, mantendo os espaços e a dica dentro da tela.
        rx = Math.max(SLOT_W / 2 + 8, Math.min(MAX_RX, width / 2 - SLOT_W / 2 - MARGIN));
        ry = Math.max(SLOT_H * 2, Math.min(MAX_RY, height / 2 - SLOT_H / 2 - HINT_SPACE));
        outerX = Math.max(SLOT_W / 2 + 8, rx - 30);
        // Passo vertical das colunas: o espaço de cima/baixo e os quatro de cada lado nunca se tocam.
        step = Math.max(SLOT_H + 2, Math.min(SLOT_H + GAP, (int) ((ry - SLOT_H - 4) / 1.5)));
    }

    private List<String> loadout() {
        List<String> values = new ArrayList<>();
        try {
            var array = JsonParser.parseString(state.loadoutJson()).getAsJsonArray();
            for (int i = 0; i < PrayerLoadout.SLOTS; i++) values.add(i < array.size() ? array.get(i).getAsString() : "");
        } catch (RuntimeException ignored) {
            for (int i = 0; i < PrayerLoadout.SLOTS; i++) values.add("");
        }
        return values;
    }

    /** Espaço 0 em cima, seguindo no sentido horário: 1-4 na direita, 5 embaixo, 6-9 na esquerda. */
    private int[] slotCenter(int slot) {
        int half = step / 2;
        return switch (slot) {
            case 0 -> new int[]{cx, cy - ry};
            case 1 -> new int[]{cx + outerX, cy - step - half};
            case 2 -> new int[]{cx + rx, cy - half};
            case 3 -> new int[]{cx + rx, cy + half};
            case 4 -> new int[]{cx + outerX, cy + step + half};
            case 5 -> new int[]{cx, cy + ry};
            case 6 -> new int[]{cx - outerX, cy + step + half};
            case 7 -> new int[]{cx - rx, cy + half};
            case 8 -> new int[]{cx - rx, cy - half};
            default -> new int[]{cx - outerX, cy - step - half};
        };
    }

    /** Espaço sob o mouse (o retângulo desenhado), ou -1. O centro da roda não seleciona nada. */
    private int slotAt(double mx, double my) {
        for (int slot = 0; slot < PrayerLoadout.SLOTS; slot++) {
            int[] c = slotCenter(slot);
            int x0 = c[0] - SLOT_W / 2, y0 = c[1] - SLOT_H / 2;
            if (mx >= x0 && mx < x0 + SLOT_W && my >= y0 && my < y0 + SLOT_H) return slot;
        }
        return -1;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        layout();

        int hovered = slotAt(mouseX, mouseY);
        if (hovered < 0) {
            armed = true;
        } else if (armed && pending < 0 && !closing) {
            pending = hovered;
        }

        drawRing(g, hovered);
        drawSlots(g, hovered);
        drawHint(g);
    }

    @Override
    public void tick() {
        super.tick();
        if (pending >= 0) choose(pending);
    }

    private void drawRing(GuiGraphicsExtractor g, int hovered) {
        // Contorno pontilhado ligando os espaços, mais um pequeno marcador no centro.
        for (int slot = 0; slot < PrayerLoadout.SLOTS; slot++) {
            int[] a = slotCenter(slot), b = slotCenter((slot + 1) % PrayerLoadout.SLOTS);
            double dx = b[0] - a[0], dy = b[1] - a[1];
            double len = Math.sqrt(dx * dx + dy * dy);
            for (double t = 0; t < len; t += 6) {
                int x = a[0] + (int) Math.round(dx / len * t);
                int y = a[1] + (int) Math.round(dy / len * t);
                g.fill(x - 1, y - 1, x + 1, y + 1, 0x5580612A);
            }
        }
        g.fill(cx - 2, cy - 2, cx + 2, cy + 2, GOLD_DIM);

        // Raio pontilhado do centro até o espaço sob o mouse: mostra para onde a seleção vai.
        if (hovered >= 0) {
            int[] c = slotCenter(hovered);
            double dx = c[0] - cx, dy = c[1] - cy;
            double len = Math.sqrt(dx * dx + dy * dy);
            for (double t = 6; t < len; t += 5) {
                int x = cx + (int) Math.round(dx / len * t);
                int y = cy + (int) Math.round(dy / len * t);
                g.fill(x - 1, y - 1, x + 1, y + 1, 0xCCB08A3E);
            }
        }
    }

    private void drawSlots(GuiGraphicsExtractor g, int hovered) {
        List<String> spells = loadout();
        int activeSlot = state.activeSlot();

        for (int slot = 0; slot < PrayerLoadout.SLOTS; slot++) {
            int[] c = slotCenter(slot);
            int x0 = c[0] - SLOT_W / 2, y0 = c[1] - SLOT_H / 2;
            boolean selected = slot == activeSlot;
            boolean hover = slot == hovered;
            PrayerAbility ability = findAbility(spells.get(slot));

            int school = ability != null ? schoolColor(ability) : 0;
            int border, fill, plate, number;
            if (ability == null) {
                // Espaço vazio: mantém o visual neutro de antes.
                border = selected ? GOLD : hover ? 0xFFB08A3E : 0xFF05070A;
                fill = selected ? SLOT_ACTIVE : hover ? 0xFF4A3A20 : SLOT_BG;
                plate = selected ? GOLD_DIM : 0xFF0A0806;
                number = selected ? GOLD : MUTED;
            } else {
                // A caixa toma a cor da escola da magia; passar o mouse e estar ativa só a deixam mais viva.
                border = selected ? school : mix(0xFF05070A, school, hover ? 0.85F : 0.55F);
                fill = mix(SLOT_BG, school, selected ? 0.42F : hover ? 0.32F : 0.2F);
                plate = mix(0xFF0A0806, school, selected ? 0.55F : 0.28F);
                number = selected ? 0xFFFFFFFF : mix(MUTED, school, 0.5F);
            }
            if (selected) {
                // Ativa: contorno extra dourado por fora, para continuar claro qual é a magia em uso.
                g.fill(x0 - 2, y0 - 2, x0 + SLOT_W + 2, y0 + SLOT_H + 2, GOLD);
            }
            g.fill(x0 - 1, y0 - 1, x0 + SLOT_W + 1, y0 + SLOT_H + 1, border);
            g.fill(x0, y0, x0 + SLOT_W, y0 + SLOT_H, fill);

            // Número do espaço numa "placa" à esquerda
            g.fill(x0 + 2, y0 + 2, x0 + 16, y0 + SLOT_H - 2, plate);
            g.centeredText(font, Component.literal(String.valueOf(slot + 1)), x0 + 9, y0 + (SLOT_H - 8) / 2,
                    number);

            int labelX = x0 + 20;
            if (ability != null) {
                g.blit(RenderPipelines.GUI_TEXTURED, ability.icon(), x0 + 20, y0 + (SLOT_H - 16) / 2,
                        0, 0, 16, 16, 128, 128, 128, 128);
                labelX = x0 + 40;
            }
            String label = ability == null
                    ? PrayerText.text("gui.simpleskills.prayer.empty_slot").getString()
                    : PrayerText.text(ability.translationKey()).getString();
            label = font.plainSubstrByWidth(label, x0 + SLOT_W - labelX - 4);
            g.text(font, Component.literal(label), labelX, y0 + (SLOT_H - 8) / 2,
                    ability == null ? (selected ? GOLD : MUTED) : (selected ? 0xFFFFFFFF : TEXT), false);
        }
    }

    /** Cor da escola: gelo azul-claro, eletricidade azul, fogo laranja, sagrado amarelo, profano roxo. */
    private static int schoolColor(PrayerAbility ability) {
        if (ability.element() != null) {
            return switch (ability.element()) {
                case ICE -> 0xFF9CE6FF;
                case ELECTRICITY -> 0xFF3D7BFF;
                case FIRE -> 0xFFFF7432;
            };
        }
        return switch (ability.specialization()) {
            case DIVINE -> 0xFFFFD447;
            case UNHOLY -> 0xFFA85CE6;
            case ELEMENTALIST -> 0xFF68D9F2;
            case SUMMONER -> 0xFF9B7BFF;
        };
    }

    /** Mistura duas cores ARGB opacas: t = 0 é a primeira, t = 1 é a segunda. */
    private static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int gr = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return 0xFF000000 | (r << 16) | (gr << 8) | bl;
    }

    private void drawHint(GuiGraphicsExtractor g) {
        g.centeredText(font, PrayerText.text("gui.simpleskills.prayer.wheel_hint",
                PrayerText.text("key.simpleskills.prayer_cast")), cx, cy + ry + SLOT_H / 2 + 8, MUTED);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int slot = slotAt(event.x(), event.y());
        if (slot >= 0) {
            choose(slot);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** Torna o espaço o ativo no servidor e fecha a roda. */
    private void choose(int slot) {
        if (closing) return;
        closing = true;
        pending = -1;
        if (ClientPlayNetworking.canSend(PrayerActionPayload.TYPE)) {
            ClientPlayNetworking.send(new PrayerActionPayload(PrayerActionPayload.SELECT_SLOT, Integer.toString(slot)));
            PrayerClientState.optimisticSelectSlot(slot);
        } else {
            connectionRequired();
        }
        onClose();
    }

    private void connectionRequired() {
        if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.sendSystemMessage(
                    PrayerText.text("gui.simpleskills.prayer.connection_required"));
        }
    }

    private static PrayerAbility findAbility(String id) {
        if (id == null || id.isEmpty()) return null;
        for (PrayerAbility ability : PrayerAbility.values()) if (ability.id().equals(id)) return ability;
        return null;
    }
}
