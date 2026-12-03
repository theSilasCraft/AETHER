package dev.aether.mods;

/** Supported third-party project platforms. */
public enum ModSourceId {
    MODRINTH("modrinth"),
    CURSEFORGE("curseforge");

    private final String id;

    ModSourceId(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public String displayKey() {
        return "mods.source." + id;
    }

    public static ModSourceId byId(String id) {
        for (ModSourceId source : values()) {
            if (source.id.equalsIgnoreCase(id)) return source;
        }
        return MODRINTH;
    }
}
