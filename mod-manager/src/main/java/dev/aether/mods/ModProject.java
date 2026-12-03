package dev.aether.mods;

import java.util.List;

/** Platform-neutral project summary rendered by the unified mod browser. */
public record ModProject(String id, ModSourceId source, String title, String description, String author,
                         String iconUrl, long downloads, List<String> categories, List<String> loaders,
                         List<String> gameVersions, String projectType, String pageUrl, String slug,
                         String latestVersion, List<String> gallery, long updatedAt) {

    public String shortDescription(int max) {
        return dev.aether.core.util.Fmt.truncate(description, max);
    }

    public boolean supports(String loader) {
        return loaders.isEmpty() || loaders.contains(loader);
    }
}
