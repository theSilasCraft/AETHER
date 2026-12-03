package dev.aether.mods.curseforge;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import dev.aether.core.json.Json;
import dev.aether.core.mc.LoaderType;
import dev.aether.mods.ModProject;
import dev.aether.mods.ModSource;
import dev.aether.mods.ModSourceId;
import dev.aether.mods.ModVersion;
import dev.aether.mods.SearchPage;
import dev.aether.mods.SearchQuery;
import dev.aether.net.Http;

/**
 * CurseForge official API client. CurseForge requires an author-issued API key; without one
 * the source reports itself unconfigured instead of showing invented data. Files whose
 * authors disable third-party downloads link to the official project page.
 */
public final class CurseForgeSource implements ModSource {

    private static final String BASE = "https://api.curseforge.com/v1";
    private static final int GAME_ID = 432;
    private static final int CLASS_MOD = 6;
    private static final int CLASS_MODPACK = 4471;
    private final Http http;
    private final Supplier<String> apiKey;

    public CurseForgeSource(Http http, Supplier<String> apiKey) {
        this.http = http;
        this.apiKey = apiKey;
    }

    @Override
    public ModSourceId id() {
        return ModSourceId.CURSEFORGE;
    }

    @Override
    public String displayName() {
        return "CurseForge";
    }

    @Override
    public boolean configured() {
        String key = apiKey.get();
        return key != null && !key.isBlank();
    }

    @Override
    public String setupHintKey() {
        return configured() ? "mods.curseforge.ready" : "mods.curseforge.key_required";
    }

    private Map<String, String> headers() {
        String key = apiKey.get();
        if (key == null || key.isBlank()) {
            throw new dev.aether.mods.ModInstallException(
                    "CurseForge requires an API key (Settings → Mods → CurseForge API key)");
        }
        return Map.of("x-api-key", key, "Accept", "application/json");
    }

    @Override
    public SearchPage search(SearchQuery query) {
        int classId = "modpack".equalsIgnoreCase(query.projectType()) ? CLASS_MODPACK : CLASS_MOD;
        StringBuilder url = new StringBuilder(BASE).append("/mods/search?gameId=").append(GAME_ID)
                .append("&classId=").append(classId)
                .append("&sortField=").append(sortField(query.sort()))
                .append("&sortOrder=desc")
                .append("&pageSize=").append(Math.max(1, Math.min(50, query.limit())))
                .append("&index=").append(Math.max(0, query.offset()));
        if (query.text() != null && !query.text().isBlank()) {
            url.append("&searchFilter=").append(Http.encodeQuery(query.text()));
        }
        if (query.gameVersion() != null && !query.gameVersion().isBlank()) {
            url.append("&gameVersion=").append(Http.encodeQuery(query.gameVersion()));
        }
        if (query.loader() != null && query.loader() != LoaderType.VANILLA) {
            url.append("&modLoaderType=").append(loaderType(query.loader()));
        }
        Json json = http.get(url.toString(), headers()).json();
        List<ModProject> hits = new ArrayList<>();
        for (Json entry : json.get("data").values()) hits.add(parseProject(entry));
        long total = json.get("pagination").get("totalCount").asLong(hits.size());
        return new SearchPage(List.copyOf(hits), total, query.offset());
    }

    private int sortField(SearchQuery.Sort sort) {
        return switch (sort) {
            case DOWNLOADS -> 6;
            case NEWEST -> 11;
            case UPDATED -> 3;
            case FOLLOWS -> 2;
            default -> 1;
        };
    }

    private int loaderType(LoaderType loader) {
        return switch (loader) {
            case FABRIC -> 4;
            case QUILT -> 5;
            case NEOFORGE -> 6;
            case FORGE -> 1;
            default -> 0;
        };
    }

    private ModProject parseProject(Json json) {
        String slug = json.get("slug").asString("");
        String page = json.get("links").get("websiteUrl").asString("https://www.curseforge.com/minecraft/mc-mods/" + slug);
        String author = "";
        if (json.get("authors").size() > 0) author = json.get("authors").at(0).get("name").asString("");
        List<String> categories = new ArrayList<>();
        for (Json category : json.get("categories").values()) {
            categories.add(category.get("slug").asString(category.get("name").asString("")));
        }
        List<String> gameVersions = new ArrayList<>();
        List<String> loaders = new ArrayList<>();
        for (Json index : json.get("latestFilesIndexes").values()) {
            String version = index.get("gameVersion").asString("");
            if (!version.isBlank() && !gameVersions.contains(version)) gameVersions.add(version);
            int modLoader = index.get("modLoader").asInt(0);
            String loader = switch (modLoader) {
                case 1 -> "forge";
                case 4 -> "fabric";
                case 5 -> "quilt";
                case 6 -> "neoforge";
                default -> "";
            };
            if (!loader.isBlank() && !loaders.contains(loader)) loaders.add(loader);
        }
        List<String> gallery = new ArrayList<>();
        for (Json screenshot : json.get("screenshots").values()) {
            String url = screenshot.get("thumbnailUrl").asString(screenshot.get("url").asString(""));
            if (!url.isBlank()) gallery.add(url);
        }
        return new ModProject(
                Integer.toString(json.get("id").asInt(0)),
                ModSourceId.CURSEFORGE,
                json.get("name").asString(""),
                json.get("summary").asString(""),
                author,
                json.get("logo").get("thumbnailUrl").asString(json.get("logo").get("url").asString("")),
                json.get("downloadCount").asLong(0),
                List.copyOf(categories),
                List.copyOf(loaders),
                List.copyOf(gameVersions),
                json.get("classId").asInt(CLASS_MOD) == CLASS_MODPACK ? "modpack" : "mod",
                page,
                slug,
                "",
                List.copyOf(gallery),
                parseInstant(json.get("dateModified").asString("")));
    }

    @Override
    public ModProject project(String projectId) {
        Json json = http.get(BASE + "/mods/" + Http.encodeQuery(projectId), headers()).json().get("data");
        return parseProject(json);
    }

    @Override
    public List<ModVersion> versions(String projectId, String gameVersion, LoaderType loader) {
        StringBuilder url = new StringBuilder(BASE).append("/mods/")
                .append(Http.encodeQuery(projectId)).append("/files?pageSize=50");
        if (gameVersion != null && !gameVersion.isBlank()) {
            url.append("&gameVersion=").append(Http.encodeQuery(gameVersion));
        }
        if (loader != null && loader != LoaderType.VANILLA) {
            url.append("&modLoaderType=").append(loaderType(loader));
        }
        Json json = http.get(url.toString(), headers()).json();
        List<ModVersion> versions = new ArrayList<>();
        for (Json entry : json.get("data").values()) versions.add(parseFile(projectId, entry));
        return versions;
    }

    @Override
    public Optional<ModVersion> version(String projectId, String versionId) {
        try {
            Json json = http.get(BASE + "/mods/" + Http.encodeQuery(projectId) + "/files/"
                    + Http.encodeQuery(versionId), headers()).json().get("data");
            return Optional.of(parseFile(projectId, json));
        } catch (Http.HttpException e) {
            if (e.notFound()) return Optional.empty();
            throw e;
        }
    }

    private ModVersion parseFile(String projectId, Json json) {
        Map<String, String> hashes = new LinkedHashMap<>();
        for (Json hash : json.get("hashes").values()) {
            int algo = hash.get("algo").asInt(0);
            String value = hash.get("value").asString("");
            if (algo == 1 && value.length() == 40) hashes.put("sha1", value);
            if (algo == 2 && value.length() == 32) hashes.put("md5", value);
        }
        List<ModVersion.Dependency> dependencies = new ArrayList<>();
        for (Json dependency : json.get("dependencies").values()) {
            int relation = dependency.get("relationType").asInt(0);
            ModVersion.DependencyType type = switch (relation) {
                case 3 -> ModVersion.DependencyType.REQUIRED;
                case 2 -> ModVersion.DependencyType.OPTIONAL;
                case 1 -> ModVersion.DependencyType.EMBEDDED;
                case 5 -> ModVersion.DependencyType.INCOMPATIBLE;
                default -> ModVersion.DependencyType.UNKNOWN;
            };
            int modId = dependency.get("modId").asInt(0);
            if (modId > 0) dependencies.add(new ModVersion.Dependency(Integer.toString(modId), "", type));
        }
        List<String> gameVersions = new ArrayList<>();
        List<String> loaders = new ArrayList<>();
        for (Json version : json.get("gameVersions").values()) {
            String value = version.asString("");
            String lower = value.toLowerCase(Locale.ROOT);
            if (lower.equals("forge") || lower.equals("fabric") || lower.equals("quilt")
                    || lower.equals("neoforge")) {
                loaders.add(lower);
            } else if (value.matches("\\d+(\\.\\d+){1,3}.*")) {
                gameVersions.add(value);
            }
        }
        String downloadUrl = json.get("downloadUrl").asString("");
        long size = json.get("fileLength").asLong(0);
        String fileName = json.get("fileName").asString("");
        String channel = switch (json.get("releaseType").asInt(1)) {
            case 2 -> "beta";
            case 3 -> "alpha";
            default -> "release";
        };
        ModVersion.File file = new ModVersion.File(fileName, downloadUrl,
                Map.copyOf(hashes), size, true);
        return new ModVersion(json.get("id").asInt(0) + "", projectId,
                json.get("displayName").asString(fileName), json.get("displayName").asString(""),
                List.copyOf(gameVersions), List.copyOf(loaders), List.of(file),
                List.copyOf(dependencies), "", parseInstant(json.get("fileDate").asString("")), channel);
    }

    private static long parseInstant(String value) {
        try {
            return Instant.parse(value).toEpochMilli();
        } catch (RuntimeException e) {
            return 0;
        }
    }
}
