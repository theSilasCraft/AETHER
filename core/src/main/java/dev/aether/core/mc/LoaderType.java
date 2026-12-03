package dev.aether.core.mc;

import java.util.Locale;

/** The four loaders AETHER integrates, plus vanilla. */
public enum LoaderType {
    VANILLA("vanilla", "Vanilla", false),
    FABRIC("fabric", "Fabric", true),
    QUILT("quilt", "Quilt", true),
    FORGE("forge", "Forge", true),
    NEOFORGE("neoforge", "NeoForge", true);

    private final String id;
    private final String displayName;
    private final boolean mods;

    LoaderType(String id, String displayName, boolean mods) {
        this.id = id;
        this.displayName = displayName;
        this.mods = mods;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public String i18nKey() {
        return "loader." + id;
    }

    public boolean supportsMods() {
        return mods;
    }

    public static LoaderType byId(String id) {
        if (id == null) return VANILLA;
        String normalised = id.trim().toLowerCase(Locale.ROOT);
        for (LoaderType type : values()) {
            if (type.id.equals(normalised) || type.name().equalsIgnoreCase(normalised)) return type;
        }
        return VANILLA;
    }

    /** Modrinth uses "fabric"/"quilt"/"forge"/"neoforge" while CurseForge uses numeric ids. */
    public static LoaderType fromModrinthLoader(String loader) {
        return byId(loader);
    }
}
