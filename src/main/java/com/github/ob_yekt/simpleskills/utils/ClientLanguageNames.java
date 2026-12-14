package com.github.ob_yekt.simpleskills.utils;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;

/**
 * Renders one of this mod's translatable names the way a player's client shows it, in that player's language.
 * The server only knows English, so without this an anvil compares "Único Espada" (what a Portuguese client
 * typed back into the name box) with "Unique Sword" and wrongly treats an untouched name as a rename.
 * Only this mod's own language files are read: other keys fall back to the server's English text.
 */
public final class ClientLanguageNames {
    private static final Map<String, Map<String, String>> LANGUAGES = new ConcurrentHashMap<>();

    private ClientLanguageNames() {}

    public static String render(Component component, String language) {
        StringBuilder out = new StringBuilder();
        append(out, component, language == null ? "en_us" : language.toLowerCase(Locale.ROOT));
        return out.toString();
    }

    private static void append(StringBuilder out, Component component, String language) {
        if (component.getContents() instanceof TranslatableContents translatable) {
            String format = lookup(language, translatable.getKey());
            if (format == null) format = lookup("en_us", translatable.getKey());
            if (format == null) {
                out.append(MutableComponent.create(translatable).getString());
            } else {
                Object[] args = translatable.getArgs();
                Object[] rendered = new Object[args.length];
                for (int i = 0; i < args.length; i++) {
                    rendered[i] = args[i] instanceof Component arg ? render(arg, language) : String.valueOf(args[i]);
                }
                try {
                    out.append(String.format(Locale.ROOT, format, rendered));
                } catch (RuntimeException badFormat) {
                    out.append(format);
                }
            }
        } else {
            out.append(MutableComponent.create(component.getContents()).getString());
        }
        for (Component sibling : component.getSiblings()) append(out, sibling, language);
    }

    private static String lookup(String language, String key) {
        return LANGUAGES.computeIfAbsent(language, ClientLanguageNames::load).get(key);
    }

    private static Map<String, String> load(String language) {
        Map<String, String> entries = new HashMap<>();
        String path = "/assets/simpleskills/lang/" + language + ".json";
        try (InputStream in = ClientLanguageNames.class.getResourceAsStream(path)) {
            if (in == null) return entries;
            JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            json.entrySet().forEach(entry -> {
                if (entry.getValue().isJsonPrimitive()) entries.put(entry.getKey(), entry.getValue().getAsString());
            });
        } catch (Exception ignored) {
            // A missing or broken language file just means English is used for comparison.
        }
        return entries;
    }
}
