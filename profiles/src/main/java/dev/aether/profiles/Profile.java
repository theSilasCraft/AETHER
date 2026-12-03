package dev.aether.profiles;

import java.util.Locale;

import dev.aether.core.json.Json;

/** One complete client configuration. Sections are opaque JSON owned by their subsystems. */
public final class Profile {
    public String id = "";
    public String name = "Profile";
    public String language = "en_us";
    public boolean isDefault;
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
    public Json modules = Json.object();
    public Json hud = Json.object();
    public Json theme = Json.object();
    public Json glass = Json.object();
    public Json performance = Json.object();
    public Json interfacePrefs = Json.object();
    public Json mods = Json.object();

    public static Profile create(String id, String name) {
        Profile profile = new Profile();
        profile.id = id;
        profile.name = name;
        return profile;
    }

    public Profile copy(String newId, String newName) {
        Profile copy = fromJson(toJson());
        copy.id = newId;
        copy.name = newName;
        copy.isDefault = false;
        copy.createdAt = System.currentTimeMillis();
        copy.updatedAt = copy.createdAt;
        return copy;
    }

    public Json toJson() {
        return Json.object()
                .put("schema", 1)
                .put("type", "aether-profile")
                .put("id", id)
                .put("name", name)
                .put("language", language)
                .put("default", isDefault)
                .put("createdAt", createdAt)
                .put("updatedAt", updatedAt)
                .put("modules", modules)
                .put("hud", hud)
                .put("theme", theme)
                .put("glass", glass)
                .put("performance", performance)
                .put("interface", interfacePrefs)
                .put("mods", mods);
    }

    public static Profile fromJson(Json json) {
        Profile profile = new Profile();
        profile.id = sanitiseId(json.get("id").asString(""));
        profile.name = sanitiseName(json.get("name").asString("Profile"));
        profile.language = json.get("language").asString("en_us");
        profile.isDefault = json.get("default").asBoolean(false);
        profile.createdAt = json.get("createdAt").asLong(System.currentTimeMillis());
        profile.updatedAt = json.get("updatedAt").asLong(System.currentTimeMillis());
        profile.modules = objectOrEmpty(json.get("modules"));
        profile.hud = objectOrEmpty(json.get("hud"));
        profile.theme = objectOrEmpty(json.get("theme"));
        profile.glass = objectOrEmpty(json.get("glass"));
        profile.performance = objectOrEmpty(json.get("performance"));
        profile.interfacePrefs = objectOrEmpty(json.get("interface"));
        profile.mods = objectOrEmpty(json.get("mods"));
        return profile;
    }

    private static Json objectOrEmpty(Json json) {
        return json.isObject() ? json : Json.object();
    }

    public static String sanitiseId(String id) {
        String slug = id == null ? "" : id.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "-")
                .replaceAll("^-|-$", "");
        return slug.isBlank() ? "profile" : slug;
    }

    public static String sanitiseName(String name) {
        String clean = name == null ? "" : name.replaceAll("[\\p{Cntrl}]", "").trim();
        if (clean.isBlank()) clean = "Profile";
        return clean.length() > 48 ? clean.substring(0, 48) : clean;
    }

    public Profile touch() {
        updatedAt = System.currentTimeMillis();
        return this;
    }
}
