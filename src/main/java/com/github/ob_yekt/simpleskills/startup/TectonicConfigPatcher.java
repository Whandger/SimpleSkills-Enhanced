package com.github.ob_yekt.simpleskills.startup;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Patches Tectonic's persistent configuration before Tectonic initializes.
 *
 * Tectonic 3.0.31 reads config/tectonic.json from its ModInitializer. The
 * preLaunch entrypoint runs before regular mod initializers, so the modified
 * value is already present when Tectonic reads the file.
 */
public final class TectonicConfigPatcher implements PreLaunchEntrypoint {
    private static final Logger LOGGER = LoggerFactory.getLogger("simpleskills");

    private static final int ABYSS_MIN_Y = -256;
    private static final int DEFAULT_MAX_Y = 320;

    private static final Pattern MIN_Y_PROPERTY = Pattern.compile(
            "(?s)(\"min_y\"\\s*:\\s*)(-?\\d+)"
    );

    @Override
    public void onPreLaunch() {
        FabricLoader loader = FabricLoader.getInstance();
        if (!loader.isModLoaded("tectonic")) {
            return;
        }

        Path configFile = loader.getConfigDir().resolve("tectonic.json");
        try {
            Files.createDirectories(configFile.getParent());

            if (!Files.isRegularFile(configFile)) {
                createInitialConfig(configFile);
                LOGGER.info(
                        "Created Tectonic config with global_terrain.min_y={} for the SimpleSkills Abyss.",
                        ABYSS_MIN_Y
                );
                return;
            }

            String original = Files.readString(configFile, StandardCharsets.UTF_8);
            String updated = patchGlobalTerrainMinY(original);

            if (updated == null) {
                LOGGER.warn(
                        "Tectonic config exists at {}, but its global_terrain section could not be found. " +
                                "The file was left unchanged.",
                        configFile
                );
                return;
            }

            if (updated.equals(original)) {
                LOGGER.info(
                        "Tectonic config already has global_terrain.min_y={}: {}",
                        ABYSS_MIN_Y,
                        configFile
                );
                return;
            }

            writeAtomically(configFile, updated);
            LOGGER.info(
                    "Updated Tectonic config: global_terrain.min_y={} (max_y was preserved) at {}",
                    ABYSS_MIN_Y,
                    configFile
            );
        } catch (IOException | RuntimeException exception) {
            // A config patch failure must not prevent Minecraft from starting.
            LOGGER.error(
                    "Could not update Tectonic's min_y for the SimpleSkills Abyss. " +
                            "Expected config file: {}",
                    configFile,
                    exception
            );
        }
    }

    /**
     * Tectonic's config codec supplies defaults for omitted sections/fields.
     * Supplying both height bounds makes this minimal JSON5 config valid on a
     * first launch, before Tectonic has created its own config file.
     */
    private static void createInitialConfig(Path configFile) throws IOException {
        String content = "{\n" +
                "  \"global_terrain\": {\n" +
                "    \"min_y\": " + ABYSS_MIN_Y + ",\n" +
                "    \"max_y\": " + DEFAULT_MAX_Y + "\n" +
                "  }\n" +
                "}\n";
        writeAtomically(configFile, content);
    }

    /**
     * Updates only global_terrain.min_y, preserving all other Tectonic
     * settings, ordering, whitespace and JSON5 comments.
     *
     * Returns null when the expected section is not present.
     */
    private static String patchGlobalTerrainMinY(String source) {
        ObjectBounds bounds = findTopLevelObject(source, "global_terrain");
        if (bounds == null) {
            return null;
        }

        String section = source.substring(bounds.openBrace + 1, bounds.closeBrace);
        Matcher matcher = MIN_Y_PROPERTY.matcher(section);
        if (matcher.find()) {
            String oldValue = matcher.group(2);
            if (Integer.parseInt(oldValue) == ABYSS_MIN_Y) {
                return source;
            }

            String patchedSection = section.substring(0, matcher.start(2)) +
                    ABYSS_MIN_Y +
                    section.substring(matcher.end(2));
            return source.substring(0, bounds.openBrace + 1) +
                    patchedSection +
                    source.substring(bounds.closeBrace);
        }

        // Older/custom configs may have the section but omit min_y.
        String insertion = "\n    \"min_y\": " + ABYSS_MIN_Y;
        if (!section.isBlank()) {
            insertion += ",";
        }
        return source.substring(0, bounds.openBrace + 1) +
                insertion + section +
                source.substring(bounds.closeBrace);
    }

    /** Finds a named object property directly inside the root JSON5 object. */
    private static ObjectBounds findTopLevelObject(String source, String targetName) {
        int braceDepth = 0;
        int index = 0;

        while (index < source.length()) {
            char current = source.charAt(index);

            if (current == '/' && index + 1 < source.length()) {
                char next = source.charAt(index + 1);
                if (next == '/') {
                    index = skipLineComment(source, index + 2);
                    continue;
                }
                if (next == '*') {
                    index = skipBlockComment(source, index + 2);
                    continue;
                }
            }

            if (current == '\"' || current == '\'') {
                ParsedString parsed = readString(source, index);
                if (parsed == null) {
                    return null;
                }

                if (braceDepth == 1 && targetName.equals(parsed.value)) {
                    int cursor = skipWhitespaceAndComments(source, parsed.end);
                    if (cursor < source.length() && source.charAt(cursor) == ':') {
                        cursor = skipWhitespaceAndComments(source, cursor + 1);
                        if (cursor < source.length() && source.charAt(cursor) == '{') {
                            int close = findMatchingBrace(source, cursor);
                            if (close >= 0) {
                                return new ObjectBounds(cursor, close);
                            }
                        }
                    }
                }
                index = parsed.end;
                continue;
            }

            if (current == '{') {
                braceDepth++;
            } else if (current == '}') {
                braceDepth--;
                if (braceDepth < 0) {
                    return null;
                }
            }
            index++;
        }

        return null;
    }

    private static int findMatchingBrace(String source, int openBrace) {
        int depth = 0;
        int index = openBrace;

        while (index < source.length()) {
            char current = source.charAt(index);

            if (current == '/' && index + 1 < source.length()) {
                char next = source.charAt(index + 1);
                if (next == '/') {
                    index = skipLineComment(source, index + 2);
                    continue;
                }
                if (next == '*') {
                    index = skipBlockComment(source, index + 2);
                    continue;
                }
            }

            if (current == '\"' || current == '\'') {
                ParsedString parsed = readString(source, index);
                if (parsed == null) {
                    return -1;
                }
                index = parsed.end;
                continue;
            }

            if (current == '{') {
                depth++;
            } else if (current == '}') {
                depth--;
                if (depth == 0) {
                    return index;
                }
            }
            index++;
        }

        return -1;
    }

    private static ParsedString readString(String source, int quoteIndex) {
        char quote = source.charAt(quoteIndex);
        StringBuilder value = new StringBuilder();
        int index = quoteIndex + 1;

        while (index < source.length()) {
            char current = source.charAt(index++);
            if (current == quote) {
                return new ParsedString(value.toString(), index);
            }
            if (current == '\\' && index < source.length()) {
                char escaped = source.charAt(index++);
                value.append(escaped);
            } else {
                value.append(current);
            }
        }

        return null;
    }

    private static int skipWhitespaceAndComments(String source, int index) {
        while (index < source.length()) {
            char current = source.charAt(index);
            if (Character.isWhitespace(current)) {
                index++;
                continue;
            }
            if (current == '/' && index + 1 < source.length()) {
                char next = source.charAt(index + 1);
                if (next == '/') {
                    index = skipLineComment(source, index + 2);
                    continue;
                }
                if (next == '*') {
                    index = skipBlockComment(source, index + 2);
                    continue;
                }
            }
            break;
        }
        return index;
    }

    private static int skipLineComment(String source, int index) {
        while (index < source.length() && source.charAt(index) != '\n' && source.charAt(index) != '\r') {
            index++;
        }
        return index;
    }

    private static int skipBlockComment(String source, int index) {
        while (index + 1 < source.length()) {
            if (source.charAt(index) == '*' && source.charAt(index + 1) == '/') {
                return index + 2;
            }
            index++;
        }
        return source.length();
    }

    private static void writeAtomically(Path destination, String content) throws IOException {
        Path temporary = destination.resolveSibling(destination.getFileName() + ".simpleskills.tmp");
        try {
            Files.writeString(temporary, content, StandardCharsets.UTF_8);
            try {
                Files.move(
                        temporary,
                        destination,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE
                );
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private record ObjectBounds(int openBrace, int closeBrace) {}

    private record ParsedString(String value, int end) {}
}
