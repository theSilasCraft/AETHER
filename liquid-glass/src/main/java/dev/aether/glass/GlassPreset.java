package dev.aether.glass;

/** The five Liquid Glass materials. Each preset supplies optical defaults; sliders refine them. */
public enum GlassPreset {
    CLEAR("clear", 0.55f, 0.42f, 0.40f, 0.30f, 0.20f, 0x14FFFFFF, false),
    FROSTED("frosted", 0.32f, 0.80f, 0.48f, 0.55f, 0.34f, 0x2EFFFFFF, false),
    DARK("dark", 0.28f, 0.62f, 0.26f, 0.30f, 0.48f, 0xA80A0E16, true),
    TINTED("tinted", 0.36f, 0.58f, 0.44f, 0.50f, 0.36f, 0x3C7C8CFF, false),
    ULTRA("ultra", 0.26f, 1.0f, 0.82f, 0.82f, 0.60f, 0x22FFFFFF, false);

    private final String id;
    private final float transparency;
    private final float blur;
    private final float reflection;
    private final float edge;
    private final float shadow;
    private final int tint;
    private final boolean deep;

    GlassPreset(String id, float transparency, float blur, float reflection, float edge, float shadow,
                int tint, boolean deep) {
        this.id = id;
        this.transparency = transparency;
        this.blur = blur;
        this.reflection = reflection;
        this.edge = edge;
        this.shadow = shadow;
        this.tint = tint;
        this.deep = deep;
    }

    public String id() {
        return id;
    }

    public String i18nKey() {
        return "glass.preset." + id;
    }

    public String descriptionKey() {
        return "glass.preset." + id + ".description";
    }

    public float transparency() {
        return transparency;
    }

    public float blur() {
        return blur;
    }

    public float reflection() {
        return reflection;
    }

    public float edge() {
        return edge;
    }

    public float shadow() {
        return shadow;
    }

    public int tint() {
        return tint;
    }

    public boolean deep() {
        return deep;
    }

    public static GlassPreset byId(String id) {
        for (GlassPreset preset : values()) {
            if (preset.id.equalsIgnoreCase(id)) return preset;
        }
        return FROSTED;
    }
}
