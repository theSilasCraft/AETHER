package dev.aether.render;

import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.font.TextAttribute;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Font resolution for the premium UI. Prefers the platform's human-interface typeface and
 * falls back through a curated list, so German diacritics render correctly everywhere.
 */
public final class Fonts {

    private static final Set<String> AVAILABLE = new HashSet<>();
    private static final Map<String, Font> CACHE = new HashMap<>();
    private static String family = "SansSerif";
    private static boolean initialised;

    private Fonts() {
    }

    private static synchronized void init() {
        if (initialised) return;
        initialised = true;
        try {
            for (String name : GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .getAvailableFontFamilyNames(Locale.ROOT)) {
                AVAILABLE.add(name.toLowerCase(Locale.ROOT));
            }
        } catch (RuntimeException e) {
            AVAILABLE.clear();
        }
        String[] candidates = {
                "SF Pro Display", "SF Pro Text", "Helvetica Neue", "Inter", "Segoe UI Variable",
                "Segoe UI", "Arial", "DejaVu Sans", "Liberation Sans", "SansSerif"
        };
        for (String candidate : candidates) {
            if (AVAILABLE.contains(candidate.toLowerCase(Locale.ROOT))) {
                family = candidate;
                return;
            }
        }
    }

    public static String family() {
        init();
        return family;
    }

    public static Font ui(float size) {
        return base(size, Font.PLAIN);
    }

    public static Font medium(float size) {
        return base(size, Font.PLAIN);
    }

    public static Font semibold(float size) {
        return base(size, Font.BOLD);
    }

    public static Font bold(float size) {
        return base(size, Font.BOLD);
    }

    public static Font mono(float size) {
        init();
        String key = "mono-" + size;
        return CACHE.computeIfAbsent(key, k -> {
            Font font = new Font("JetBrains Mono", Font.PLAIN, 1);
            if (!AVAILABLE.contains("jetbrains mono")) {
                font = new Font(Font.MONOSPACED, Font.PLAIN, 1);
            }
            return font.deriveFont(size);
        });
    }

    private static Font base(float size, int style) {
        init();
        String key = family + "-" + style + "-" + size;
        return CACHE.computeIfAbsent(key, k -> new Font(family, style, 1).deriveFont(size));
    }

    /** Adds letter spacing (in pixels-per-em) for display headlines. */
    public static Font tracked(Font font, float tracking) {
        return font.deriveFont(Map.of(TextAttribute.TRACKING, tracking));
    }
}
