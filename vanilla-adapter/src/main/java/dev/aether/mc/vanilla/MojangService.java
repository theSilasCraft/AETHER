package dev.aether.mc.vanilla;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.aether.core.AetherPaths;
import dev.aether.core.json.Json;
import dev.aether.net.Http;

/** Access to Mojang's public version metadata. No credentials are involved. */
public final class MojangService {

    public static final String MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    private static final Duration MANIFEST_TTL = Duration.ofMinutes(45);

    public record GameVersion(String id, String type, String releaseTime, String url, String sha1) {
        public boolean release() {
            return "release".equalsIgnoreCase(type);
        }

        public boolean snapshot() {
            return "snapshot".equalsIgnoreCase(type);
        }

        public boolean old() {
            return type != null && type.startsWith("old_");
        }

        public String typeLabel() {
            if (type == null) return "release";
            return switch (type) {
                case "old_beta" -> "beta";
                case "old_alpha" -> "alpha";
                default -> type;
            };
        }
    }

    private final Http http;
    private volatile List<GameVersion> versions = List.of();

    public MojangService(Http http) {
        this.http = http;
    }

    public List<GameVersion> versions(boolean refresh) {
        if (!refresh && !versions.isEmpty()) return versions;
        Json manifest = refresh
                ? http.get(MANIFEST_URL).json()
                : http.cachedJson(MANIFEST_URL, MANIFEST_TTL, java.util.Map.of());
        List<GameVersion> parsed = new ArrayList<>();
        for (Json entry : manifest.get("versions").values()) {
            parsed.add(new GameVersion(entry.get("id").asString(""),
                    entry.get("type").asString("release"),
                    entry.get("releaseTime").asString(""),
                    entry.get("url").asString(""),
                    entry.get("sha1").asString("")));
        }
        versions = List.copyOf(parsed);
        return versions;
    }

    public Optional<GameVersion> find(String id) {
        return versions(false).stream().filter(v -> v.id().equalsIgnoreCase(id)).findFirst();
    }

    public Json versionJson(GameVersion version) {
        if (version == null || version.url().isBlank()) {
            throw new InstallException("Unknown Minecraft version");
        }
        return http.cachedJson(version.url(), Duration.ofDays(365), java.util.Map.of());
    }

    public Json versionJson(String id) {
        Optional<GameVersion> found = find(id);
        if (found.isEmpty()) throw new InstallException("Minecraft " + id + " is not in Mojang's manifest");
        return versionJson(found.get());
    }

    /** Loads an already installed version JSON, falling back to Mojang's manifest. */
    public Json installedOrRemote(String id) {
        java.nio.file.Path local = AetherPaths.versions().resolve(id).resolve(id + ".json");
        if (java.nio.file.Files.isRegularFile(local)) {
            return dev.aether.core.json.JsonFile.read(local);
        }
        return versionJson(id);
    }
}
