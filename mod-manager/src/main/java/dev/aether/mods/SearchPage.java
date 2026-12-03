package dev.aether.mods;

import java.util.List;

/** Search result page with totals for pagination. */
public record SearchPage(List<ModProject> hits, long total, int offset) {

    public static SearchPage empty() {
        return new SearchPage(List.of(), 0, 0);
    }

    public boolean isEmpty() {
        return hits.isEmpty();
    }
}
