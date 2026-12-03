package dev.aether.mods.modrinth;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.aether.core.json.Json;
import dev.aether.mods.ModProject;
import dev.aether.mods.ModSource;
import dev.aether.mods.ModSourceId;
import dev.aether.mods.ModVersion;
import dev.aether.mods.SearchPage;
import dev.aether.mods.SearchQuery;
import dev.aether.net.Http;

/**
 * Modrinth API v2 client. Sends the required User-Agent, encodes facets explicitly and never
 * bypasses download restrictions: when a file has no URL the project page is returned instead.
 */
public final class ModrinthSource implements ModSource {

    private static final String BASE = "https://api.modrinth.com/v2";
    private final Http http;

    public ModrinthSource(Http http) {
        this.http = http;
    }

    @Override
    public ModSourceId id() {
        return ModSourceId.MODRINTH;
    }

    @Override
    public String displayName() {
        return "Modrinth";
    }

    @Override
    public boolean configured() {
        return true;
    }

    @Override
    public String setupHintKey() {
        return "mods.modrinth.ready";
    }

    @Override
    public SearchPage search(SearchQuery query) {
        StringBuilder url = new StringBuilder(BASE).append("/search?limit=")
                .append(Math.max(1, Math.min(100, query.limit())))
                .append("&offset=").append(Math.max(0, query.offset()))
                .append("&index=").append(index(query.sort()));
        if (query.text() != null && !query.text().isBlank()) {
            url.append("&query=").append(Http.encodeQuery(query.text()));
        }
        Json facets = Json.array();
        if (query.projectType() != null && !query.projectType().isBlank()) {
            facets.add(Json.array().add("project_type:" + query.projectType()));
        }
        if (query.gameVersion() != null && !query.gameVersion().isBlank()) {
            facets.add(Json.array().add("versions:" + query.gameVersion()));
        }
        if (query.loader() != null && query.loader() != dev.aether.core.mc.LoaderType.VANILLA) {
            facets.add(Json.array().add("categories:" + query.loader().id()));
        }
        if (query.category() != null && !query.category().isBlank()) {
            facets.add(Json.array().add("categories:" + query.category()));
        }
        if (facets.size() > 0) {
            url.append("&facets=").append(Http.encodeQuery(facets.write()));
        }
        Json json = http.get(url.toString()).json();
        List<ModProject> hits = new ArrayList<>();
        for (Json hit : json.get("hits").values()) {
            hits.add(parseHit(hit));
        }
        return new SearchPage(List.copyOf(hits), json.get("total_hits").asLong(hits.size()), query.offset());
    }

    private String index(SearchQuery.Sort sort) {
        return switch (sort) {
            case DOWNLOADS -> "downloads";
            case NEWEST -> "newest";
            case UPDATED -> "updated";
            case FOLLOWS -> "follows";
            default -> "relevance";
        };
    }

    private ModProject parseHit(Json hit) {
        String type = hit.get("project_type").asString("mod");
        String slug = hit.get("slug").asString(hit.get("project_id").asString(""));
        return new ModProject(
                hit.get("project_id").asString(""),
                ModSourceId.MODRINTH,
                hit.get("title").asString(""),
                hit.get("description").asString(""),
                hit.get("author").asString(""),
                hit.get("icon_url").asString(""),
                hit.get("downloads").asLong(0),
                strings(hit.get("categories")),
                strings(hit.get("loaders")),
                strings(hit.get("versions")),
                type,
                "https://modrinth.com/" + type + "/" + slug,
                slug,
                hit.get("latest_version").asString(""),
                List.of(),
                parseInstant(hit.get("date_modified").asString("")));
    }

    @Override
    public ModProject project(String projectId) {
        Json json = http.get(BASE + "/project/" + Http.encodeQuery(projectId)).json();
        String type = json.get("project_type").asString("mod");
        String slug = json.get("slug").asString(projectId);
        List<String> gallery = new ArrayList<>();
        for (Json image : json.get("gallery").values()) {
            String url = image.get("url").asString("");
            if (!url.isBlank()) gallery.add(url);
        }
        String author = "";
        try {
            Json members = http.get(BASE + "/project/" + Http.encodeQuery(projectId) + "/members").json();
            if (members.size() > 0) author = members.at(0).get("user").get("username").asString("");
        } catch (RuntimeException ignored) {
            // author is cosmetic
        }
        return new ModProject(
                json.get("id").asString(projectId),
                ModSourceId.MODRINTH,
                json.get("title").asString(""),
                json.get("description").asString(""),
                author,
                json.get("icon_url").asString(""),
                json.get("downloads").asLong(0),
                strings(json.get("categories")),
                strings(json.get("loaders")),
                strings(json.get("game_versions")),
                type,
                "https://modrinth.com/" + type + "/" + slug,
                slug,
                "",
                List.copyOf(gallery),
                parseInstant(json.get("updated").asString("")));
    }

    @Override
    public List<ModVersion> versions(String projectId, String gameVersion, dev.aether.core.mc.LoaderType loader) {
        StringBuilder url = new StringBuilder(BASE).append("/project/")
                .append(Http.encodeQuery(projectId)).append("/version?");
        if (gameVersion != null && !gameVersion.isBlank()) {
            url.append("game_versions=").append(Http.encodeQuery("[\"" + gameVersion + "\"]")).append("&");
        }
        if (loader != null && loader != dev.aether.core.mc.LoaderType.VANILLA) {
            url.append("loaders=").append(Http.encodeQuery("[\"" + loader.id() + "\"]"));
        }
        String trimmed = url.toString();
        if (trimmed.endsWith("?") || trimmed.endsWith("&")) trimmed = trimmed.substring(0, trimmed.length() - 1);
        Json json = http.get(trimmed).json();
        List<ModVersion> versions = new ArrayList<>();
        for (Json entry : json.values()) versions.add(parseVersion(entry));
        return versions;
    }

    @Override
    public Optional<ModVersion> version(String projectId, String versionId) {
        try {
            return Optional.of(parseVersion(http.get(BASE + "/version/" + Http.encodeQuery(versionId)).json()));
        } catch (Http.HttpException e) {
            if (e.notFound()) return Optional.empty();
            throw e;
        }
    }

    private ModVersion parseVersion(Json json) {
        List<ModVersion.File> files = new ArrayList<>();
        for (Json file : json.get("files").values()) {
            Map<String, String> hashes = new LinkedHashMap<>();
            Json hashNode = file.get("hashes");
            for (String key : hashNode.keys()) {
                hashes.put(key, hashNode.get(key).asString(""));
            }
            files.add(new ModVersion.File(file.get("filename").asString(""),
                    file.get("url").asString(""), Map.copyOf(hashes), file.get("size").asLong(0),
                    file.get("primary").asBoolean(false)));
        }
        List<ModVersion.Dependency> dependencies = new ArrayList<>();
        for (Json dependency : json.get("dependencies").values()) {
            String type = dependency.get("dependency_type").asString("required");
            ModVersion.DependencyType dependencyType = switch (type.toLowerCase(java.util.Locale.ROOT)) {
                case "required" -> ModVersion.DependencyType.REQUIRED;
                case "optional" -> ModVersion.DependencyType.OPTIONAL;
                case "incompatible" -> ModVersion.DependencyType.INCOMPATIBLE;
                case "embedded" -> ModVersion.DependencyType.EMBEDDED;
                default -> ModVersion.DependencyType.UNKNOWN;
            };
            String projectId = dependency.get("project_id").asString("");
            if (projectId.isBlank()) continue;
            dependencies.add(new ModVersion.Dependency(projectId,
                    dependency.get("version_id").asString(""), dependencyType));
        }
        return new ModVersion(json.get("id").asString(""), json.get("project_id").asString(""),
                json.get("name").asString(""), json.get("version_number").asString(""),
                strings(json.get("game_versions")), strings(json.get("loaders")), List.copyOf(files),
                List.copyOf(dependencies), json.get("changelog").asString(""),
                parseInstant(json.get("date_published").asString("")),
                json.get("version_type").asString("release"));
    }

    private static List<String> strings(Json json) {
        List<String> values = new ArrayList<>();
        for (Json value : json.values()) {
            String text = value.asString("");
            if (!text.isBlank()) values.add(text);
        }
        return List.copyOf(values);
    }

    private static long parseInstant(String value) {
        try {
            return Instant.parse(value).toEpochMilli();
        } catch (RuntimeException e) {
            return 0;
        }
    }
}
