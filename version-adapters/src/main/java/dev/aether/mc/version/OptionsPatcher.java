package dev.aether.mc.version;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.aether.core.Log;

/**
 * Rewrites individual lines of a Minecraft {@code options.txt} without disturbing the rest of
 * the file. Unknown keys are appended only when the game already wrote the file, so a fresh
 * instance is not polluted with options from a newer version.
 */
public final class OptionsPatcher {

    private OptionsPatcher() {
    }

    public static void apply(Path optionsFile, Map<String, String> values) {
        if (optionsFile == null || values.isEmpty()) return;
        try {
            if (!Files.isRegularFile(optionsFile)) {
                // Nothing to patch yet; the game writes options on first launch.
                return;
            }
            List<String> lines = Files.readAllLines(optionsFile, StandardCharsets.UTF_8);
            Map<String, String> remaining = new LinkedHashMap<>(values);
            List<String> output = new ArrayList<>(lines.size() + values.size());
            for (String line : lines) {
                int colon = line.indexOf(':');
                if (colon > 0) {
                    String key = line.substring(0, colon);
                    if (remaining.containsKey(key)) {
                        output.add(key + ":" + remaining.remove(key));
                        continue;
                    }
                }
                output.add(line);
            }
            for (Map.Entry<String, String> entry : remaining.entrySet()) {
                output.add(entry.getKey() + ":" + entry.getValue());
            }
            Files.write(optionsFile, output, StandardCharsets.UTF_8);
            Log.info("Applied " + values.size() + " option(s) to " + optionsFile.getFileName());
        } catch (IOException e) {
            Log.warn("Could not patch options.txt: " + e.getMessage());
        }
    }

    public static String read(Path optionsFile, String key, String fallback) {
        if (!Files.isRegularFile(optionsFile)) return fallback;
        try {
            for (String line : Files.readAllLines(optionsFile, StandardCharsets.UTF_8)) {
                int colon = line.indexOf(':');
                if (colon > 0 && line.substring(0, colon).equals(key)) {
                    return line.substring(colon + 1);
                }
            }
        } catch (IOException ignored) {
            // fall through
        }
        return fallback;
    }
}
