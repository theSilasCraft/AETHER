package dev.aether.glass;

import java.util.Locale;

import dev.aether.core.json.Json;
import dev.aether.render.Background;
import dev.aether.render.Colors;

/** Immutable semantic colour system shared by every AETHER surface. */
public final class Theme {

    public final String id;
    public final String nameKey;
    public final boolean light;
    public final int bgTop;
    public final int bgBottom;
    public final int blobA;
    public final int blobB;
    public final int blobC;
    public final int accent;
    public final int accentAlt;
    public final int text;
    public final int textSecondary;
    public final int textMuted;
    public final int border;
    public final int divider;
    public final int panelSolid;
    public final int input;
    public final int success;
    public final int warning;
    public final int danger;
    public final int info;
    public final float radius;
    public final float density;

    public Theme(String id, String nameKey, boolean light, int bgTop, int bgBottom, int blobA, int blobB,
                 int blobC, int accent, int accentAlt, int text, int textSecondary, int textMuted,
                 int border, int divider, int panelSolid, int input, int success, int warning, int danger,
                 int info, float radius, float density) {
        this.id = id;
        this.nameKey = nameKey;
        this.light = light;
        this.bgTop = bgTop;
        this.bgBottom = bgBottom;
        this.blobA = blobA;
        this.blobB = blobB;
        this.blobC = blobC;
        this.accent = accent;
        this.accentAlt = accentAlt;
        this.text = text;
        this.textSecondary = textSecondary;
        this.textMuted = textMuted;
        this.border = border;
        this.divider = divider;
        this.panelSolid = panelSolid;
        this.input = input;
        this.success = success;
        this.warning = warning;
        this.danger = danger;
        this.info = info;
        this.radius = radius;
        this.density = density;
    }

    public Background.Palette palette() {
        return new Background.Palette(bgTop, bgBottom, blobA, blobB, blobC, light);
    }

    public int textOnAccent() {
        return Colors.contrasting(accent);
    }

    public int accentSoft() {
        return Colors.withAlpha(accent, light ? 38 : 52);
    }

    public int accentMuted() {
        return Colors.withAlpha(accent, 22);
    }

    public Theme withAccent(int newAccent) {
        return new Theme(id, nameKey, light, bgTop, bgBottom, blobA, blobB, blobC, newAccent,
                Colors.mix(newAccent, blobB, 0.38f), text, textSecondary, textMuted, border, divider,
                panelSolid, input, success, warning, danger, info, radius, density);
    }

    public Theme withRadius(float newRadius) {
        return new Theme(id, nameKey, light, bgTop, bgBottom, blobA, blobB, blobC, accent, accentAlt,
                text, textSecondary, textMuted, border, divider, panelSolid, input, success, warning,
                danger, info, newRadius, density);
    }

    public Theme withDensity(float newDensity) {
        return new Theme(id, nameKey, light, bgTop, bgBottom, blobA, blobB, blobC, accent, accentAlt,
                text, textSecondary, textMuted, border, divider, panelSolid, input, success, warning,
                danger, info, radius, newDensity);
    }

    /** High-contrast accessibility variant: raised text contrast and stronger borders. */
    public Theme highContrast() {
        int strongText = light ? 0xFF000000 : 0xFFFFFFFF;
        int strongSecondary = light ? 0xFF1F2430 : 0xFFDCE2F0;
        int strongBorder = light ? 0xFF5A6273 : 0xFF8A93A8;
        return new Theme(id + "_hc", nameKey, light, bgTop, bgBottom, blobA, blobB, blobC, accent,
                accentAlt, strongText, strongSecondary, strongSecondary, strongBorder,
                Colors.withAlpha(strongBorder, 120), panelSolid, input, success, warning, danger, info,
                radius, density);
    }

    public float scale() {
        return density <= 0 ? 1f : density;
    }

    public Json write() {
        return Json.object()
                .put("theme", id)
                .put("accent", String.format(Locale.ROOT, "#%08X", accent))
                .put("radius", radius)
                .put("density", density);
    }

    public static Theme fromJson(Json json, Theme fallback) {
        if (json == null || !json.isObject()) return fallback;
        Theme base = ThemeCatalog.byId(json.get("theme").asString(fallback.id), fallback.light);
        int accent = Colors.parse(json.get("accent").asString(""), base.accent);
        return base.withAccent(accent)
                .withRadius(json.get("radius").asFloat(base.radius))
                .withDensity(json.get("density").asFloat(base.density));
    }
}
