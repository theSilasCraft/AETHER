package dev.aether.mods;

import java.util.List;

import dev.aether.core.json.Json;

/** Metadata for one mod file installed into an instance. */
public final class InstalledMod {
    public String projectId;
    public String versionId;
    public ModSourceId source = ModSourceId.MODRINTH;
    public String title;
    public String versionNumber;
    public String fileName;
    public boolean enabled = true;
    public long installedAt = System.currentTimeMillis();
    public String iconUrl = "";
    public String pageUrl = "";
    public List<String> gameVersions = List.of();
    public List<String> loaders = List.of();
    public List<String> dependencies = List.of();
    public List<String> hashes = List.of();

    public String disabledFileName() {
        return fileName.endsWith(".disabled") ? fileName : fileName + ".disabled";
    }

    public String activeFileName() {
        return fileName.endsWith(".disabled") ? fileName.substring(0, fileName.length() - 9) : fileName;
    }

    public Json write() {
        return Json.object()
                .put("projectId", projectId)
                .put("versionId", versionId)
                .put("source", source.id())
                .put("title", title)
                .put("versionNumber", versionNumber)
                .put("fileName", fileName)
                .put("enabled", enabled)
                .put("installedAt", installedAt)
                .put("iconUrl", iconUrl)
                .put("pageUrl", pageUrl)
                .put("gameVersions", toArray(gameVersions))
                .put("loaders", toArray(loaders))
                .put("dependencies", toArray(dependencies))
                .put("hashes", toArray(hashes));
    }

    private static Json toArray(List<String> values) {
        Json array = Json.array();
        if (values != null) values.forEach(array::add);
        return array;
    }

    private static List<String> fromArray(Json json) {
        return json.values().stream().map(Json::asString).filter(s -> !s.isBlank()).toList();
    }

    public static InstalledMod from(Json json) {
        InstalledMod mod = new InstalledMod();
        mod.projectId = json.get("projectId").asString("");
        mod.versionId = json.get("versionId").asString("");
        mod.source = ModSourceId.byId(json.get("source").asString("modrinth"));
        mod.title = json.get("title").asString("");
        mod.versionNumber = json.get("versionNumber").asString("");
        mod.fileName = json.get("fileName").asString("");
        mod.enabled = json.get("enabled").asBoolean(true);
        mod.installedAt = json.get("installedAt").asLong(System.currentTimeMillis());
        mod.iconUrl = json.get("iconUrl").asString("");
        mod.pageUrl = json.get("pageUrl").asString("");
        mod.gameVersions = fromArray(json.get("gameVersions"));
        mod.loaders = fromArray(json.get("loaders"));
        mod.dependencies = fromArray(json.get("dependencies"));
        mod.hashes = fromArray(json.get("hashes"));
        return mod;
    }
}
