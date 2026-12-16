package com.github.ob_yekt.simpleskills.prayer;

import com.github.ob_yekt.simpleskills.prayer.grimoire.GrimoireRunes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;

/**
 * Controles e estado de cliente do Grimório (só agem com o grimório na mão principal e sem tela aberta):
 * rodinha = página (um espaço da roda por página, pulando vazios), clique esquerdo = menu de magias,
 * clique direito = conjura a magia da página. A página aberta é o espaço ativo da roda.
 */
public final class GrimoireClient {
    /** Duração da animação de virar página, em ms. */
    static final long FLIP_MS = 260L;

    private static final Map<String, long[]> COOLDOWNS = new HashMap<>();
    private static long lastCastMs, lastMenuMs, flipStartMs;
    private static int flipDirection;

    private GrimoireClient() {}

    /** Grimório na mão principal, sem tela aberta e fora do modo espectador. */
    public static boolean isActive() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        return player != null && mc.gui.screen() == null && !player.isSpectator()
                && GrimoireRunes.isGrimoire(player.getMainHandItem());
    }

    // ----------------------------------------------------------------- pages

    /** Espaços (0..7) com magia, na ordem dos espaços. */
    static List<Integer> pages() {
        List<Integer> pages = new ArrayList<>();
        List<String> loadout = loadout();
        for (int i = 0; i < loadout.size(); i++) {
            if (find(loadout.get(i)) != null) pages.add(i);
        }
        return pages;
    }

    static List<String> loadout() {
        List<String> values = new ArrayList<>();
        PrayerMenuDataPayload state = PrayerClientState.state();
        try {
            if (state != null) {
                var array = com.google.gson.JsonParser.parseString(state.loadoutJson()).getAsJsonArray();
                for (int i = 0; i < PrayerLoadout.SLOTS; i++) values.add(i < array.size() ? array.get(i).getAsString() : "");
                return values;
            }
        } catch (RuntimeException ignored) {
            values.clear();
        }
        for (int i = 0; i < PrayerLoadout.SLOTS; i++) values.add("");
        return values;
    }

    /** Espaço da página aberta: o espaço ativo, se tiver magia; senão o primeiro com magia; -1 se nenhum. */
    static int currentSlot() {
        List<Integer> pages = pages();
        if (pages.isEmpty()) return -1;
        PrayerMenuDataPayload state = PrayerClientState.state();
        int active = state == null ? -1 : state.activeSlot();
        return pages.contains(active) ? active : pages.getFirst();
    }

    static PrayerAbility currentAbility() {
        int slot = currentSlot();
        return slot < 0 ? null : find(loadout().get(slot));
    }

    /** Progresso da animação de virar página (0..1) e direção (+1 avança, -1 volta); 1 = parada. */
    static float flipProgress() {
        long elapsed = System.currentTimeMillis() - flipStartMs;
        return flipDirection == 0 ? 1.0F : Math.min(1.0F, elapsed / (float) FLIP_MS);
    }

    static int flipDirection() { return flipDirection; }

    /** Rodinha do mouse com o grimório: passa uma página por magia, sem trocar o item da hotbar. */
    public static void onScroll(int wheel) {
        List<Integer> pages = pages();
        if (pages.size() < 2 || wheel == 0) return;
        int index = Math.max(0, pages.indexOf(currentSlot()));
        int step = wheel > 0 ? -1 : 1; // rodinha para baixo avança, como a hotbar
        int next = pages.get(Math.floorMod(index + step, pages.size()));
        if (ClientPlayNetworking.canSend(PrayerActionPayload.TYPE)) {
            ClientPlayNetworking.send(new PrayerActionPayload(PrayerActionPayload.SELECT_SLOT, Integer.toString(next)));
        }
        PrayerClientState.optimisticSelectSlot(next);
        flipDirection = step;
        flipStartMs = System.currentTimeMillis();
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.8F, 0.9F + player.getRandom().nextFloat() * 0.2F);
    }

    /** Clique direito: conjura a magia da página aberta pelo fluxo normal do servidor. */
    public static void onUse() {
        long now = System.currentTimeMillis();
        if (now - lastCastMs < 250L) return;
        lastCastMs = now;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        int slot = currentSlot();
        PrayerAbility ability = currentAbility();
        if (slot < 0 || ability == null) {
            player.sendOverlayMessage(PrayerText.text("gui.simpleskills.grimoire.empty_hint"));
            return;
        }
        if (!ClientPlayNetworking.canSend(PrayerActionPayload.TYPE)) {
            player.sendSystemMessage(PrayerText.text("gui.simpleskills.prayer.connection_required"));
            return;
        }
        // sem animação de soco: o jogador só segura o livro aberto
        ClientPlayNetworking.send(new PrayerActionPayload(PrayerActionPayload.GRIMOIRE_CAST, slot + ":" + ability.id()));
    }

    /** Clique esquerdo: abre o menu de magias que já existe (o mesmo da tecla do livro). */
    public static void onAttack() {
        long now = System.currentTimeMillis();
        if (now - lastMenuMs < 250L) return;
        lastMenuMs = now;
        if (!ClientPlayNetworking.canSend(PrayerActionPayload.TYPE)) return;
        PrayerClientState.requestOpen();
        ClientPlayNetworking.send(new PrayerActionPayload(PrayerActionPayload.OPEN, ""));
    }

    // ------------------------------------------------------------- cooldowns

    public static void acceptCooldown(PrayerCooldownPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        long now = mc.level == null ? 0 : mc.level.getGameTime();
        COOLDOWNS.put(payload.abilityId(), new long[] { now, Math.max(1, Math.min(72_000, payload.cooldownTicks())) });
    }

    /** Ticks que faltam para a magia voltar (0 = pronta). */
    static int remainingTicks(PrayerAbility ability) {
        long[] entry = ability == null ? null : COOLDOWNS.get(ability.id());
        Minecraft mc = Minecraft.getInstance();
        if (entry == null || mc.level == null) return 0;
        return (int) Math.max(0, entry[0] + entry[1] - mc.level.getGameTime());
    }

    /** Duração total da última recarga recebida (para a barra), ou a recarga base pelo nível. */
    static int durationTicks(PrayerAbility ability) {
        long[] entry = ability == null ? null : COOLDOWNS.get(ability.id());
        if (entry != null) return (int) entry[1];
        PrayerMenuDataPayload state = PrayerClientState.state();
        return ability == null ? 1 : PrayerScaling.cooldownTicks(ability, state == null ? 1 : state.level());
    }

    static PrayerAbility find(String id) {
        if (id == null || id.isEmpty()) return null;
        for (PrayerAbility ability : PrayerAbility.values()) if (ability.id().equals(id)) return ability;
        return null;
    }

    public static void reset() {
        COOLDOWNS.clear();
        flipDirection = 0;
    }
}
