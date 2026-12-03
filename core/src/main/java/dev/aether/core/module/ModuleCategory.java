package dev.aether.core.module;

/** Functional grouping used by the ClickGUI sidebar and the module registry. */
public enum ModuleCategory {
    HUD("hud"),
    VISUAL("visual"),
    UTILITY("utility"),
    PERFORMANCE("performance"),
    INTERFACE("interface");

    private final String token;

    ModuleCategory(String token) {
        this.token = token;
    }

    public String token() {
        return token;
    }

    public String nameKey() {
        return "module.category." + token;
    }

    public String descriptionKey() {
        return "module.category." + token + ".description";
    }

    public static ModuleCategory byToken(String token) {
        for (ModuleCategory c : values()) {
            if (c.token.equalsIgnoreCase(token)) return c;
        }
        return HUD;
    }
}
