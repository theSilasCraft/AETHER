package dev.aether.mods;

import java.util.List;
import java.util.Map;

/** A concrete downloadable version of a project. */
public record ModVersion(String id, String projectId, String name, String versionNumber,
                         List<String> gameVersions, List<String> loaders, List<File> files,
                         List<Dependency> dependencies, String changelog, long publishedAt, String channel) {

    public record File(String filename, String url, Map<String, String> hashes, long size, boolean primary) {
        public boolean downloadable() {
            return url != null && !url.isBlank();
        }
    }

    public enum DependencyType { REQUIRED, OPTIONAL, INCOMPATIBLE, EMBEDDED, UNKNOWN }

    public record Dependency(String projectId, String versionId, DependencyType type) {
    }

    public File primaryFile() {
        for (File file : files) if (file.primary()) return file;
        return files.isEmpty() ? null : files.get(0);
    }

    public boolean compatible(String minecraftVersion, dev.aether.core.mc.LoaderType loader) {
        if (!loaders.isEmpty() && !loaders.contains(loader.id())) return false;
        if (minecraftVersion != null && !minecraftVersion.isBlank()
                && !gameVersions.isEmpty() && !gameVersions.contains(minecraftVersion)) return false;
        return true;
    }

    public boolean stable() {
        return "release".equalsIgnoreCase(channel) || "RELEASE".equalsIgnoreCase(channel);
    }

    public List<Dependency> requiredDependencies() {
        return dependencies.stream().filter(d -> d.type() == DependencyType.REQUIRED).toList();
    }
}
