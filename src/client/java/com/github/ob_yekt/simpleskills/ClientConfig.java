package com.github.ob_yekt.simpleskills;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;

public class ClientConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("simpleskills_client.json");

    public enum HudPosition {
        TOP_LEFT, TOP_CENTER, TOP_RIGHT,
        MIDDLE_LEFT, MIDDLE_CENTER, MIDDLE_RIGHT,
        BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT
    }

    public static class Config {
        public HudPosition hudPosition = HudPosition.TOP_LEFT; // Default position
        /** Painel de habilidades na tela. Desligado = HUD escondida. Padrão: ligada. */
        public boolean hudEnabled = true;
        /** Indicador de World Danger no canto da tela. Desligado = indicador escondido. Padrão: ligado. */
        public boolean worldDangerHudEnabled = true;
        /** Tela cheia de "equipamento forjado" ao craftar itens Unique ou superiores. Padrão: ligada. */
        public boolean craftingRevealEnabled = true;
        /** Minigame de luta da pesca. Desligado = pesca direta, como no vanilla. Padrão: ligado. */
        public boolean fishingMinigameEnabled = true;
        /** Minigame de infusão de runas. Desligado = encantamento resolvido automaticamente. Padrão: ligado. */
        public boolean enchantingMinigameEnabled = true;
        /** Aimbot das magias de Oração: trava no alvo e o persegue. Desligado = mira livre. Padrão: ligado. */
        public boolean prayerAimbotEnabled = true;
        /** Permite que as magias de Oração causem dano a outros jogadores. Padrão: desligado. */
        public boolean prayerFriendlyFireEnabled = false;
        /**
         * Sistema visual das magias de Oração ("OLD_SKILLS" ou "NEW_SKILL"; padrão: "OLD_SKILLS").
         * Texto em vez de enum: um valor desconhecido (versão futura/antiga) cai no padrão sem quebrar o arquivo.
         */
        public String prayerVfxStyle = "OLD_SKILLS";
        /** HUD das runas gravadas na espada da mão principal. Padrão: ligada. */
        public boolean runeHudEnabled = true;
        /** Deslocamento da HUD das runas, em pixels da interface, a partir da posição padrão. */
        public int runeHudOffsetX = 0;
        public int runeHudOffsetY = 0;
        /** Ícones maiores na HUD das runas. Padrão: desligado. */
        public boolean runeHudLargeIcons = false;
        /** Mostra os segundos de recarga sobre cada runa. Padrão: ligado. */
        public boolean runeHudShowCooldown = true;
    }

    private static Config config = new Config();

    public static void load() {
        if (Files.exists(CONFIG_PATH)) {
            try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
                Config loadedConfig = GSON.fromJson(reader, Config.class);
                if (loadedConfig != null) {
                    config = loadedConfig;
                }
            } catch (IOException e) {
                Simpleskills.LOGGER.error("Failed to load client config: {}", e.getMessage());
            }
        }
        save();
    }

    public static void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
                GSON.toJson(config, writer);
            }
        } catch (IOException e) {
            Simpleskills.LOGGER.error("Failed to save client config: {}", e.getMessage());
        }
    }

    public static HudPosition getHudPosition() {
        return config.hudPosition;
    }

    public static void setHudPosition(HudPosition position) {
        config.hudPosition = position;
        save();
    }

    public static void cycleHudPosition() {
        HudPosition[] positions = HudPosition.values();
        int currentIndex = config.hudPosition.ordinal();
        int nextIndex = (currentIndex + 1) % positions.length;
        config.hudPosition = positions[nextIndex];
        save();
    }

    public static boolean isHudEnabled() {
        return config.hudEnabled;
    }

    public static void setHudEnabled(boolean enabled) {
        config.hudEnabled = enabled;
        save();
    }

    public static boolean isWorldDangerHudEnabled() {
        return config.worldDangerHudEnabled;
    }

    public static void setWorldDangerHudEnabled(boolean enabled) {
        config.worldDangerHudEnabled = enabled;
        save();
    }

    public static boolean isCraftingRevealEnabled() {
        return config.craftingRevealEnabled;
    }

    public static void setCraftingRevealEnabled(boolean enabled) {
        config.craftingRevealEnabled = enabled;
        save();
    }

    public static boolean isFishingMinigameEnabled() {
        return config.fishingMinigameEnabled;
    }

    public static void setFishingMinigameEnabled(boolean enabled) {
        config.fishingMinigameEnabled = enabled;
        save();
    }

    public static boolean isEnchantingMinigameEnabled() {
        return config.enchantingMinigameEnabled;
    }

    public static void setEnchantingMinigameEnabled(boolean enabled) {
        config.enchantingMinigameEnabled = enabled;
        save();
    }

    public static boolean isPrayerAimbotEnabled() {
        return config.prayerAimbotEnabled;
    }

    public static void setPrayerAimbotEnabled(boolean enabled) {
        config.prayerAimbotEnabled = enabled;
        save();
    }

    public static boolean isPrayerFriendlyFireEnabled() {
        return config.prayerFriendlyFireEnabled;
    }

    public static void setPrayerFriendlyFireEnabled(boolean enabled) {
        config.prayerFriendlyFireEnabled = enabled;
        save();
    }

    public static boolean isRuneHudEnabled() { return config.runeHudEnabled; }
    public static void setRuneHudEnabled(boolean enabled) { config.runeHudEnabled = enabled; save(); }
    public static int getRuneHudOffsetX() { return config.runeHudOffsetX; }
    public static int getRuneHudOffsetY() { return config.runeHudOffsetY; }
    public static boolean isRuneHudLargeIcons() { return config.runeHudLargeIcons; }
    public static boolean isRuneHudShowCooldown() { return config.runeHudShowCooldown; }

    public static String getPrayerVfxStyle() {
        return config.prayerVfxStyle;
    }

    public static void setPrayerVfxStyle(String style) {
        config.prayerVfxStyle = style;
        save();
    }
}
