package dev.aether.glass;

import java.util.Locale;

import dev.aether.core.json.Json;
import dev.aether.render.Colors;

/**
 * User-tunable glass optics. Every value is clamped on read, and a signature identifies the
 * optical state so the renderer only re-blurs when something actually changed.
 */
public final class GlassStyle {

    public GlassPreset preset = GlassPreset.FROSTED;
    public float transparency = 0.32f;
    public float blur = 0.80f;
    public float reflection = 0.48f;
    public float edge = 0.55f;
    public float shadow = 0.34f;
    public float radius = 20f;
    public float animationSpeed = 1f;
    public boolean reducedTransparency;
    public GlassQuality quality = GlassQuality.BALANCED;
    public int tint = 0x2EFFFFFF;

    public static GlassStyle defaults() {
        return new GlassStyle();
    }

    public static GlassStyle of(GlassPreset preset) {
        GlassStyle style = new GlassStyle();
        style.applyPreset(preset);
        return style;
    }

    public void applyPreset(GlassPreset next) {
        if (next == null) return;
        preset = next;
        transparency = next.transparency();
        blur = next.blur();
        reflection = next.reflection();
        edge = next.edge();
        shadow = next.shadow();
        tint = next.tint();
    }

    public GlassStyle copy() {
        GlassStyle copy = new GlassStyle();
        copy.preset = preset;
        copy.transparency = transparency;
        copy.blur = blur;
        copy.reflection = reflection;
        copy.edge = edge;
        copy.shadow = shadow;
        copy.radius = radius;
        copy.animationSpeed = animationSpeed;
        copy.reducedTransparency = reducedTransparency;
        copy.quality = quality;
        copy.tint = tint;
        return copy;
    }

    public void clamp() {
        transparency = clamp(transparency);
        blur = clamp(blur);
        reflection = clamp(reflection);
        edge = clamp(edge);
        shadow = clamp(shadow);
        radius = Math.max(0, Math.min(40, radius));
        animationSpeed = Math.max(0, Math.min(2.5f, animationSpeed));
    }

    private static float clamp(float value) {
        return Math.max(0, Math.min(1, value));
    }

    /** Tint colour including the theme accent for the tinted material. */
    public int resolvedTint(Theme theme) {
        if (preset == GlassPreset.TINTED) {
            return Colors.withAlpha(theme.accent, Math.round(28 + transparency * 70));
        }
        int baseAlpha = (tint >>> 24);
        return Colors.withAlpha(tint, Math.round(baseAlpha * (0.55f + transparency)));
    }

    public int tintAlpha() {
        return (int) (transparency * (preset == GlassPreset.DARK ? 205 : 150));
    }

    public String signature() {
        return String.format(Locale.ROOT, "%s-%.2f-%.2f-%.2f-%.2f-%.2f-%d-%b-%s",
                preset.id(), transparency, blur, reflection, edge, shadow, tint, reducedTransparency, quality.id());
    }

    public Json write() {
        return Json.object()
                .put("preset", preset.id())
                .put("transparency", transparency)
                .put("blur", blur)
                .put("reflection", reflection)
                .put("edge", edge)
                .put("shadow", shadow)
                .put("radius", radius)
                .put("animationSpeed", animationSpeed)
                .put("reducedTransparency", reducedTransparency)
                .put("quality", quality.id())
                .put("tint", String.format(Locale.ROOT, "#%08X", tint));
    }

    public void read(Json json) {
        if (json == null || !json.isObject()) return;
        preset = GlassPreset.byId(json.get("preset").asString(preset.id()));
        transparency = clamp(json.get("transparency").asFloat(transparency));
        blur = clamp(json.get("blur").asFloat(blur));
        reflection = clamp(json.get("reflection").asFloat(reflection));
        edge = clamp(json.get("edge").asFloat(edge));
        shadow = clamp(json.get("shadow").asFloat(shadow));
        radius = Math.max(0, Math.min(40, json.get("radius").asFloat(radius)));
        animationSpeed = Math.max(0, Math.min(2.5f, json.get("animationSpeed").asFloat(animationSpeed)));
        reducedTransparency = json.get("reducedTransparency").asBoolean(reducedTransparency);
        quality = GlassQuality.byId(json.get("quality").asString(quality.id()));
        tint = Colors.parse(json.get("tint").asString("#2EFFFFFF"), tint);
        clamp();
    }

    public GlassStyle withQuality(GlassQuality next) {
        GlassStyle copy = copy();
        copy.quality = next;
        return copy;
    }
}
