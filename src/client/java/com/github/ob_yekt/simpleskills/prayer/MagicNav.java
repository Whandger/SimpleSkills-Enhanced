package com.github.ob_yekt.simpleskills.prayer;

import com.github.ob_yekt.simpleskills.prayer.grimoire.GrimoireItems;
import com.github.ob_yekt.simpleskills.summoning.ShadowGrimoireScreen;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Botões de navegação à direita do Magic Skillbook e da página de Summons: livro de magias em cima,
 * página de summons embaixo. O da página aberta fica destacado; o outro troca de tela.
 */
public final class MagicNav {
    public enum Page { SKILLBOOK, SUMMONS }

    public static final int SIZE = 28;
    private static final int GOLD = 0xFFFFD978, BORDER = 0xFF80612A;

    private MagicNav() {}

    /** Um botão em (x, y); devolve se o mouse está em cima e acrescenta a dica. */
    public static void draw(GuiGraphicsExtractor g, Page page, Page current, int x, int y, int mouseX, int mouseY,
                            List<Component> tooltip) {
        boolean selected = page == current;
        boolean hovered = inside(x, y, mouseX, mouseY);
        int accent = page == Page.SUMMONS ? PrayerSpecialization.SUMMONER.color() : GOLD;
        g.fill(x - 1, y - 1, x + SIZE + 1, y + SIZE + 1, selected ? accent : hovered ? 0xFFB08A3E : BORDER);
        g.fill(x, y, x + SIZE, y + SIZE, selected ? 0xFF49371F : hovered ? 0xFF3A2C1C : 0xFF211A13);
        if (page == Page.SKILLBOOK) {
            if (GrimoireItems.SPELL_GRIMOIRE != null) g.item(new ItemStack(GrimoireItems.SPELL_GRIMOIRE), x + 6, y + 6);
        } else {
            g.blit(RenderPipelines.GUI_TEXTURED, PrayerSpecialization.SUMMONER.icon(), x + 3, y + 3,
                    0, 0, 22, 22, 256, 256, 256, 256);
        }
        if (selected) g.fill(x + 2, y + SIZE - 3, x + SIZE - 2, y + SIZE - 1, accent);
        if (hovered && tooltip != null) {
            tooltip.add(PrayerText.text(page == Page.SKILLBOOK ? "gui.simpleskills.nav.skillbook" : "gui.simpleskills.nav.summons"));
        }
    }

    public static boolean inside(int x, int y, double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + SIZE && mouseY >= y && mouseY < y + SIZE;
    }

    /** Clique no botão da página: abre a outra tela (pedindo os dados ao servidor, como as teclas fazem). */
    public static boolean click(Page page, Page current, int x, int y, double mouseX, double mouseY) {
        if (!inside(x, y, mouseX, mouseY)) return false;
        if (page == current) return true;
        Minecraft minecraft = Minecraft.getInstance();
        if (page == Page.SUMMONS) {
            ShadowGrimoireScreen.requestOpen();
        } else if (ClientPlayNetworking.canSend(PrayerActionPayload.TYPE)) {
            PrayerClientState.requestOpen();
            ClientPlayNetworking.send(new PrayerActionPayload(PrayerActionPayload.OPEN, ""));
        } else if (minecraft.player != null) {
            minecraft.player.sendSystemMessage(PrayerText.text("gui.simpleskills.prayer.connection_required"));
        }
        return true;
    }
}
