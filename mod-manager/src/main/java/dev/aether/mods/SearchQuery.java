package dev.aether.mods;

import dev.aether.core.mc.LoaderType;

/** Unified search filters shared by both platforms. */
public record SearchQuery(String text, String gameVersion, LoaderType loader, String category,
                          String projectType, Sort sort, int limit, int offset) {

    public enum Sort { RELEVANCE, DOWNLOADS, NEWEST, UPDATED, FOLLOWS }

    public static SearchQuery defaults() {
        return new SearchQuery("", "", LoaderType.VANILLA, "", "mod", Sort.RELEVANCE, 20, 0);
    }

    public SearchQuery withText(String value) {
        return new SearchQuery(value, gameVersion, loader, category, projectType, sort, limit, offset);
    }

    public SearchQuery withGameVersion(String value) {
        return new SearchQuery(text, value, loader, category, projectType, sort, limit, offset);
    }

    public SearchQuery withLoader(LoaderType value) {
        return new SearchQuery(text, gameVersion, value, category, projectType, sort, limit, offset);
    }

    public SearchQuery withCategory(String value) {
        return new SearchQuery(text, gameVersion, loader, value, projectType, sort, limit, offset);
    }

    public SearchQuery withProjectType(String value) {
        return new SearchQuery(text, gameVersion, loader, category, value, sort, limit, offset);
    }

    public SearchQuery withSort(Sort value) {
        return new SearchQuery(text, gameVersion, loader, category, projectType, value, limit, offset);
    }

    public SearchQuery page(int newOffset, int newLimit) {
        return new SearchQuery(text, gameVersion, loader, category, projectType, sort, newLimit, newOffset);
    }
}
