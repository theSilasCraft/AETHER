package dev.aether.glass;

/** Rendering cost presets from the specification: performance, balanced and ultra. */
public enum GlassQuality {
    PERFORMANCE("performance", 0.24f, 9, 2, 1),
    BALANCED("balanced", 0.34f, 16, 3, 2),
    ULTRA("ultra", 0.46f, 24, 4, 3);

    private final String id;
    private final float backdropScale;
    private final int blurRadius;
    private final int blurPasses;
    private final int backgroundQuality;

    GlassQuality(String id, float backdropScale, int blurRadius, int blurPasses, int backgroundQuality) {
        this.id = id;
        this.backdropScale = backdropScale;
        this.blurRadius = blurRadius;
        this.blurPasses = blurPasses;
        this.backgroundQuality = backgroundQuality;
    }

    public String id() {
        return id;
    }

    public String i18nKey() {
        return "glass.quality." + id;
    }

    public String descriptionKey() {
        return "glass.quality." + id + ".description";
    }

    public float backdropScale() {
        return backdropScale;
    }

    public int blurRadius() {
        return blurRadius;
    }

    public int blurPasses() {
        return blurPasses;
    }

    public int backgroundQuality() {
        return backgroundQuality;
    }

    public static GlassQuality byId(String id) {
        for (GlassQuality quality : values()) {
            if (quality.id.equalsIgnoreCase(id)) return quality;
        }
        return BALANCED;
    }
}
