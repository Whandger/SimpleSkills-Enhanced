package com.github.ob_yekt.simpleskills.prayer.fx;

import com.github.ob_yekt.simpleskills.ClientConfig;
import com.github.ob_yekt.simpleskills.prayer.PrayerAbility;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxEntity;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxRenderer;
import com.github.ob_yekt.simpleskills.prayer.PrayerVisualEffects;

/**
 * Registro dos sistemas visuais das magias de Oração (tecla O > Oração > Efeitos visuais).
 *
 * Para criar uma versão nova dos efeitos: implemente {@link PrayerVfxStyle} e adicione uma constante
 * aqui. A config guarda o nome da constante; valor desconhecido cai em {@link #DEFAULT}.
 * Cada efeito trava o estilo no primeiro frame, então os dois sistemas nunca desenham a mesma magia.
 */
public enum PrayerVfxStyles {
    OLD_SKILLS("gui.simpleskills.settings.prayer.vfx.vanilla_like", "gui.simpleskills.settings.prayer.vfx.vanilla_like_desc", new LegacyPrayerVfxStyle()),
    NEW_SKILL("gui.simpleskills.settings.prayer.vfx.more_effects", "gui.simpleskills.settings.prayer.vfx.more_effects_desc", new ModernPrayerVfxStyle());

    public static final PrayerVfxStyles DEFAULT = OLD_SKILLS;

    private final String displayNameKey;
    private final String descriptionKey;
    private final PrayerVfxStyle style;

    PrayerVfxStyles(String displayNameKey, String descriptionKey, PrayerVfxStyle style) {
        this.displayNameKey = displayNameKey;
        this.descriptionKey = descriptionKey;
        this.style = style;
    }

    public String displayNameKey() { return displayNameKey; }
    public String descriptionKey() { return descriptionKey; }
    public PrayerVfxStyle style() { return style; }

    public PrayerVfxStyles next() {
        PrayerVfxStyles[] all = values();
        return all[(ordinal() + 1) % all.length];
    }

    /** Estilo escolhido na config. */
    public static PrayerVfxStyles active() {
        String saved = ClientConfig.getPrayerVfxStyle();
        if (saved != null) {
            for (PrayerVfxStyles candidate : values()) {
                if (candidate.name().equalsIgnoreCase(saved)) return candidate;
            }
        }
        return DEFAULT;
    }

    /** Estilo deste efeito: o ativo no momento em que ele apareceu pela primeira vez. */
    public static PrayerVfxStyles of(PrayerVfxEntity entity) {
        if (entity.clientVisualStyle instanceof PrayerVfxStyles latched) return latched;
        PrayerVfxStyles current = active();
        entity.clientVisualStyle = current;
        return current;
    }

    /** Liga o emissor de partículas do cliente às entidades de magia. */
    public static void registerClientHooks() {
        PrayerVfxEntity.clientTicker = entity -> {
            if (entity.style() == PrayerVisualEffects.STYLE_CRIMSON_SPARK) return;
            PrayerAbility ability = PrayerVfxRenderer.abilityOf(entity.style());
            if (ability == null) return;
            int life = entity.animLife();
            // No máximo 4 ticks de atraso (lag/ping): melhor pular partículas velhas do que despejar todas.
            int from = Math.max(entity.clientFxCursor + 1, life - 3);
            entity.clientFxCursor = life;
            if (from > life) return;
            of(entity).style().clientTick(entity, ability, from, life);
        };
    }
}
