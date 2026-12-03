package dev.aether.mods;

import java.util.List;
import java.util.Optional;

/** One project platform (Modrinth, CurseForge). */
public interface ModSource {

    ModSourceId id();

    String displayName();

    /** False when required credentials are missing; the UI explains setup instead of faking data. */
    boolean configured();

    String setupHintKey();

    SearchPage search(SearchQuery query);

    ModProject project(String projectId);

    List<ModVersion> versions(String projectId, String gameVersion, dev.aether.core.mc.LoaderType loader);

    Optional<ModVersion> version(String projectId, String versionId);

    /** Platform terms or licensing can forbid direct downloads; UI must then open the page. */
    default boolean allowsDirectDownload(ModVersion.File file) {
        return file != null && file.downloadable();
    }
}
