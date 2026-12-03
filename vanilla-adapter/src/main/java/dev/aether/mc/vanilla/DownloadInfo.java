package dev.aether.mc.vanilla;

import java.util.LinkedHashMap;
import java.util.Map;

import dev.aether.core.json.Json;

/** One downloadable file with optional hash and size. */
public record DownloadInfo(String path, String url, Map<String, String> hashes, long size) {

    public static DownloadInfo fromJson(Json json) {
        Map<String, String> hashes = new LinkedHashMap<>();
        if (json.get("sha1").asString("").length() == 40) hashes.put("sha1", json.get("sha1").asString());
        if (json.get("sha256").asString("").length() == 64) hashes.put("sha256", json.get("sha256").asString());
        if (json.get("sha512").asString("").length() == 128) hashes.put("sha512", json.get("sha512").asString());
        if (json.get("md5").asString("").length() == 32) hashes.put("md5", json.get("md5").asString());
        return new DownloadInfo(json.get("path").asString(""), json.get("url").asString(""),
                Map.copyOf(hashes), json.get("size").asLong(0));
    }

    public boolean valid() {
        return url != null && !url.isBlank();
    }

    /** Maven path for libraries that only carry a name and repository base. */
    public static String mavenPath(String coordinates) {
        String[] parts = coordinates.split(":");
        if (parts.length < 3) return "";
        String group = parts[0].replace('.', '/');
        String artifact = parts[1];
        String version = parts[2];
        String classifier = parts.length > 3 ? parts[3] : "";
        String extension = parts.length > 4 ? parts[4] : "jar";
        if (version.contains("@")) {
            String[] split = version.split("@", 2);
            version = split[0];
            extension = split[1];
        }
        String file = artifact + "-" + version + (classifier.isBlank() ? "" : "-" + classifier) + "." + extension;
        return group + "/" + artifact + "/" + version + "/" + file;
    }
}
