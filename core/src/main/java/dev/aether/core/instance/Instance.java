package dev.aether.core.instance;

import java.nio.file.Path;
import java.util.Locale;

import dev.aether.core.AetherPaths;
import dev.aether.core.json.Json;
import dev.aether.core.mc.LoaderType;

/**
 * An isolated Minecraft installation. Every instance owns its game directory, mods,
 * configuration and screenshots while sharing the global versions/libraries/assets cache.
 */
public final class Instance {

    public String id;
    public String name;
    public String mcVersion = "1.21.11";
    public LoaderType loader = LoaderType.VANILLA;
    public String loaderVersion = "";
    public String loaderProfileId = "";
    public int memoryMb = 4096;
    public String javaPath = "";
    public String jvmArgs = "";
    public String gameArgs = "";
    public String serverAddress = "";
    public long createdAt = System.currentTimeMillis();
    public long lastPlayed;
    public long totalPlaySeconds;
    public String packId = "";
    public String packVersion = "";
    public String icon = "aether";
    public String notes = "";

    public Instance() {
    }

    public Instance(String id, String name, String mcVersion, LoaderType loader) {
        this.id = id;
        this.name = name;
        this.mcVersion = mcVersion;
        this.loader = loader;
    }

    public Path directory() {
        return AetherPaths.instance(id);
    }

    public Path gameDir() {
        return directory();
    }

    public Path modsDir() {
        return directory().resolve("mods");
    }

    public Path configDir() {
        return directory().resolve("config");
    }

    public Path savesDir() {
        return directory().resolve("saves");
    }

    public Path resourcePacksDir() {
        return directory().resolve("resourcepacks");
    }

    public Path shaderPacksDir() {
        return directory().resolve("shaderpacks");
    }

    public Path screenshotsDir() {
        return directory().resolve("screenshots");
    }

    public Path logsDir() {
        return directory().resolve("logs");
    }

    public Path optionsFile() {
        return directory().resolve("options.txt");
    }

    public Path metaFile() {
        return directory().resolve("aether-instance.json");
    }

    public String displayLoader() {
        if (loader == null || loader == LoaderType.VANILLA) return "Vanilla";
        return loader.displayName() + (loaderVersion.isBlank() ? "" : " " + loaderVersion);
    }

    public String displayName() {
        return name == null || name.isBlank() ? id : name;
    }

    public Json write() {
        return Json.object()
                .put("id", id)
                .put("name", name)
                .put("mcVersion", mcVersion)
                .put("loader", loader == null ? "vanilla" : loader.id())
                .put("loaderVersion", loaderVersion)
                .put("loaderProfileId", loaderProfileId)
                .put("memoryMb", memoryMb)
                .put("javaPath", javaPath)
                .put("jvmArgs", jvmArgs)
                .put("gameArgs", gameArgs)
                .put("serverAddress", serverAddress)
                .put("createdAt", createdAt)
                .put("lastPlayed", lastPlayed)
                .put("totalPlaySeconds", totalPlaySeconds)
                .put("packId", packId)
                .put("packVersion", packVersion)
                .put("icon", icon)
                .put("notes", notes);
    }

    public static Instance fromJson(Json json) {
        Instance instance = new Instance();
        instance.id = json.get("id").asString("");
        instance.name = json.get("name").asString(instance.id);
        instance.mcVersion = json.get("mcVersion").asString("1.21.11");
        instance.loader = LoaderType.byId(json.get("loader").asString("vanilla"));
        instance.loaderVersion = json.get("loaderVersion").asString("");
        instance.loaderProfileId = json.get("loaderProfileId").asString("");
        instance.memoryMb = json.get("memoryMb").asInt(4096);
        instance.javaPath = json.get("javaPath").asString("");
        instance.jvmArgs = json.get("jvmArgs").asString("");
        instance.gameArgs = json.get("gameArgs").asString("");
        instance.serverAddress = json.get("serverAddress").asString("");
        instance.createdAt = json.get("createdAt").asLong(System.currentTimeMillis());
        instance.lastPlayed = json.get("lastPlayed").asLong(0);
        instance.totalPlaySeconds = json.get("totalPlaySeconds").asLong(0);
        instance.packId = json.get("packId").asString("");
        instance.packVersion = json.get("packVersion").asString("");
        instance.icon = json.get("icon").asString("aether");
        instance.notes = json.get("notes").asString("");
        return instance;
    }

    public String versionLabel() {
        return mcVersion + " · " + displayLoader();
    }

    public String slug() {
        if (name == null) return "instance";
        String base = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        return base.isBlank() ? "instance" : base;
    }
}
