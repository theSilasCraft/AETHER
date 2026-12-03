package dev.aether.mods;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;

import dev.aether.core.Log;
import dev.aether.core.instance.Instance;
import dev.aether.core.mc.LoaderType;
import dev.aether.deps.DependencyResolver;
import dev.aether.download.DownloadManager;

/**
 * Unified mod engine: search aggregation, compatibility, dependency resolution, install,
 * enable/disable, removal and update detection. Files are verified by the download queue
 * before metadata is written, so a failed install never leaves a half-installed mod behind.
 */
public final class ModManager {

    public enum Compatibility { COMPATIBLE, VERSION_MISMATCH, LOADER_MISMATCH, NO_LOADER, UNKNOWN }

    public record Check(Compatibility status, String reason) {
        public boolean compatible() {
            return status == Compatibility.COMPATIBLE || status == Compatibility.UNKNOWN;
        }
    }

    public record InstallReport(List<InstalledMod> installed, List<String> warnings, String message) {
    }

    public record UpdateInfo(InstalledMod installed, ModVersion latest, boolean beta) {
    }

    @FunctionalInterface
    public interface Progress {
        void progress(String stage, int done, int total);
    }

    private final List<ModSource> sources = new ArrayList<>();
    private final DownloadManager downloads;

    public ModManager(DownloadManager downloads) {
        this.downloads = downloads;
    }

    public void register(ModSource source) {
        sources.removeIf(existing -> existing.id() == source.id());
        sources.add(source);
    }

    public List<ModSource> sources() {
        return List.copyOf(sources);
    }

    public Optional<ModSource> source(ModSourceId id) {
        return sources.stream().filter(s -> s.id() == id).findFirst();
    }

    public List<ModSource> configuredSources() {
        return sources.stream().filter(ModSource::configured).toList();
    }

    /* -------------------------------------------------------------------- search */

    public SearchPage search(SearchQuery query, Set<ModSourceId> enabled) {
        if (enabled == null || enabled.isEmpty()) {
            enabled = EnumSet.allOf(ModSourceId.class);
        }
        List<ModProject> hits = new ArrayList<>();
        long total = 0;
        int perSource = Math.max(8, query.limit());
        for (ModSource source : configuredSources()) {
            if (!enabled.contains(source.id())) continue;
            try {
                SearchQuery scoped = query.page(query.offset(), perSource);
                SearchPage page = source.search(scoped);
                hits.addAll(page.hits());
                total += page.total();
            } catch (RuntimeException e) {
                Log.warn(source.displayName() + " search failed: " + e.getMessage());
            }
        }
        switch (query.sort()) {
            case DOWNLOADS -> hits.sort((a, b) -> Long.compare(b.downloads(), a.downloads()));
            case NEWEST, UPDATED -> hits.sort((a, b) -> Long.compare(b.updatedAt(), a.updatedAt()));
            default -> hits.sort((a, b) -> Long.compare(b.downloads(), a.downloads()));
        }
        int from = Math.min(query.offset(), hits.size());
        int to = Math.min(hits.size(), from + query.limit());
        return new SearchPage(List.copyOf(hits.subList(from, to)), total, query.offset());
    }

    /* ------------------------------------------------------------- compatibility */

    public Check compatibility(Instance instance, ModVersion version) {
        if (instance.loader == LoaderType.VANILLA) {
            return new Check(Compatibility.NO_LOADER, "mods.requires_loader");
        }
        if (version == null) return new Check(Compatibility.UNKNOWN, "");
        if (!version.loaders().isEmpty() && !version.loaders().contains(instance.loader.id())) {
            return new Check(Compatibility.LOADER_MISMATCH, "mods.incompatible_loader");
        }
        if (!version.gameVersions().isEmpty() && !version.gameVersions().contains(instance.mcVersion)) {
            return new Check(Compatibility.VERSION_MISMATCH, "mods.incompatible_version");
        }
        return new Check(Compatibility.COMPATIBLE, "");
    }

    /* ------------------------------------------------------------------- install */

    public InstallReport install(Instance instance, ModProject project, ModVersion version) {
        return install(instance, project, version, true);
    }

    public InstallReport install(Instance instance, ModProject project, ModVersion version,
                                 boolean withDependencies) {
        if (instance.loader == LoaderType.VANILLA) {
            throw new ModInstallException("This instance has no mod loader — create a Fabric, Quilt, Forge or NeoForge instance first");
        }
        Check compatibility = compatibility(instance, version);
        if (!compatibility.compatible()) {
            throw new ModInstallException("Incompatible with this instance: " + compatibility.reason(),
                    project.pageUrl());
        }
        ModSource source = source(project.source()).orElseThrow(
                () -> new ModInstallException("Unknown project source"));
        List<String> warnings = new ArrayList<>();
        List<InstalledMod> installed = new ArrayList<>();
        Map<String, ModVersion> cache = new LinkedHashMap<>();
        cache.put(version.id(), version);

        DependencyResolver resolver = new DependencyResolver();
        DependencyResolver.Provider provider = new DependencyResolver.Provider() {
            @Override
            public Optional<DependencyResolver.Node> resolve(String projectId, String preferredVersionId) {
                ModVersion resolved = findVersion(source, projectId, preferredVersionId, instance, cache);
                return resolved == null ? Optional.empty()
                        : Optional.of(new DependencyResolver.Node(resolved.projectId(), resolved.id()));
            }

            @Override
            public List<DependencyResolver.Requirement> requirements(DependencyResolver.Node node) {
                ModVersion current = cache.get(node.versionId());
                if (current == null) {
                    current = source.version(node.projectId(), node.versionId()).orElse(null);
                    if (current != null) cache.put(node.versionId(), current);
                }
                if (current == null) return List.of();
                List<DependencyResolver.Requirement> requirements = new ArrayList<>();
                for (ModVersion.Dependency dependency : current.dependencies()) {
                    boolean required = dependency.type() == ModVersion.DependencyType.REQUIRED;
                    boolean incompatible = dependency.type() == ModVersion.DependencyType.INCOMPATIBLE;
                    if (!required && !incompatible) continue;
                    requirements.add(new DependencyResolver.Requirement(dependency.projectId(),
                            dependency.versionId(), true, incompatible));
                }
                return requirements;
            }
        };

        List<DependencyResolver.Node> order;
        if (withDependencies) {
            DependencyResolver.Result result = resolver.resolve(
                    new DependencyResolver.Node(project.id(), version.id()), provider);
            warnings.addAll(result.warnings());
            if (!result.incompatible().isEmpty()) {
                warnings.add("Declared incompatible with: " + String.join(", ", result.incompatible()));
            }
            order = result.order();
        } else {
            order = List.of(new DependencyResolver.Node(project.id(), version.id()));
        }

        ModMetadataStore store = new ModMetadataStore(instance);
        Path modsDir = instance.modsDir();
        try {
            Files.createDirectories(modsDir);
        } catch (IOException e) {
            throw new ModInstallException("Cannot create the mods directory: " + e.getMessage());
        }

        int done = 0;
        for (DependencyResolver.Node node : order) {
            ModVersion resolved = cache.get(node.versionId());
            if (resolved == null) {
                resolved = source.version(node.projectId(), node.versionId())
                        .orElseGet(() -> source.versions(node.projectId(), instance.mcVersion, instance.loader)
                                .stream().findFirst().orElse(null));
            }
            if (resolved == null) {
                warnings.add("Could not resolve " + node.projectId());
                continue;
            }
            Optional<InstalledMod> existing = store.byProject(resolved.projectId());
            if (existing.isPresent() && existing.get().versionId.equals(resolved.id())
                    && Files.isRegularFile(modsDir.resolve(existing.get().activeFileName()))) {
                installed.add(existing.get());
                continue;
            }
            try {
                ModProject resolvedProject = projectFor(source, project, resolved);
                InstalledMod mod = installFile(instance, source, resolvedProject, resolved, store, modsDir);
                installed.add(mod);
                done++;
                if (progress != null) progress.progress("install", done, order.size());
            } catch (ModInstallException e) {
                throw e;
            } catch (RuntimeException e) {
                warnings.add(resolved.projectId() + ": " + e.getMessage());
                Log.warn("Could not install " + resolved.projectId() + ": " + e.getMessage());
            }
        }
        store.save();
        String message = installed.size() == 1 ? "Installed " + project.title()
                : "Installed " + installed.size() + " files";
        return new InstallReport(List.copyOf(installed), List.copyOf(warnings), message);
    }

    private Progress progress;

    public void setProgressListener(Progress progress) {
        this.progress = progress;
    }

    private ModVersion findVersion(ModSource rootSource, String projectId, String preferredVersionId,
                                   Instance instance, Map<String, ModVersion> cache) {
        // Search the root source first, then other configured platforms.
        List<ModSource> candidates = new ArrayList<>();
        candidates.add(rootSource);
        for (ModSource source : configuredSources()) if (source != rootSource) candidates.add(source);
        for (ModSource source : candidates) {
            try {
                if (preferredVersionId != null && !preferredVersionId.isBlank()) {
                    Optional<ModVersion> pinned = source.version(projectId, preferredVersionId);
                    if (pinned.isPresent() && compatibility(instance, pinned.get()).compatible()) {
                        cache.put(pinned.get().id(), pinned.get());
                        return pinned.get();
                    }
                }
                List<ModVersion> versions = source.versions(projectId, instance.mcVersion, instance.loader);
                for (ModVersion version : versions) {
                    if (compatibility(instance, version).compatible()) {
                        cache.put(version.id(), version);
                        return version;
                    }
                }
            } catch (RuntimeException ignored) {
                // try the next platform
            }
        }
        return null;
    }

    private ModProject projectFor(ModSource source, ModProject root, ModVersion version) {
        if (root != null && root.id().equals(version.projectId())) return root;
        try {
            ModProject resolved = source.project(version.projectId());
            if (resolved != null) return resolved;
        } catch (RuntimeException ignored) {
            // Fall back to the version's own metadata; the dependency still installs safely.
        }
        return new ModProject(version.projectId(), source.id(), version.name(), "", "", "", 0,
                List.of(), version.loaders(), version.gameVersions(), "", "", "", "",
                List.of(), 0);
    }

    private InstalledMod installFile(Instance instance, ModSource source, ModProject project, ModVersion version,
                                     ModMetadataStore store, Path modsDir) {
        ModVersion.File file = version.primaryFile();
        if (file == null) throw new ModInstallException("This version has no downloadable file", project.pageUrl());
        if (!source.allowsDirectDownload(file)) {
            throw new ModInstallException("The author restricts direct downloads — open the official page",
                    project.pageUrl());
        }
        String name = sanitise(file.filename());
        if (!name.toLowerCase(Locale.ROOT).endsWith(".jar")) name += ".jar";
        Optional<InstalledMod> sameFile = store.byFile(name);
        if (sameFile.isPresent() && !sameFile.get().projectId.equals(project.id())) {
            name = name.substring(0, name.length() - 4) + "-" + project.id().substring(0, Math.min(6, project.id().length())) + ".jar";
        }
        Path target = modsDir.resolve(name);
        try {
            DownloadManager.Task task = downloads.submit(new DownloadManager.Request(file.url(), target,
                    file.hashes(), file.size(), name, source.displayName(), DownloadManager.Category.MOD)).get();
            if (task.state() != DownloadManager.State.COMPLETED) {
                throw new ModInstallException("Download failed: " + task.error(), project.pageUrl());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ModInstallException("Installation interrupted", project.pageUrl());
        } catch (ExecutionException e) {
            throw new ModInstallException("Download failed: " + e.getCause(), project.pageUrl());
        }
        String installedName = name;
        store.byProject(project.id()).ifPresent(old -> {
            // Reinstalling the same filename must not delete the file just downloaded.
            if (!old.activeFileName().equals(installedName)) deleteQuietly(modsDir, old);
        });
        InstalledMod mod = new InstalledMod();
        mod.projectId = project.id();
        mod.versionId = version.id();
        mod.source = project.source();
        mod.title = project.title();
        mod.versionNumber = version.versionNumber();
        mod.fileName = name;
        mod.enabled = true;
        mod.installedAt = System.currentTimeMillis();
        mod.iconUrl = project.iconUrl() == null ? "" : project.iconUrl();
        mod.pageUrl = project.pageUrl() == null ? "" : project.pageUrl();
        mod.gameVersions = version.gameVersions();
        mod.loaders = version.loaders();
        mod.dependencies = version.requiredDependencies().stream().map(ModVersion.Dependency::projectId).toList();
        mod.hashes = file.hashes().values().stream().toList();
        store.put(mod);
        Log.info("Installed " + project.title() + " " + version.versionNumber() + " into " + instance.id);
        return mod;
    }

    private String sanitise(String filename) {
        if (filename == null || filename.isBlank()) return "mod.jar";
        String clean = filename.replace('\\', '/');
        int slash = clean.lastIndexOf('/');
        if (slash >= 0) clean = clean.substring(slash + 1);
        clean = clean.replaceAll("[\\p{Cntrl}<>:\"|?*]", "_");
        return clean.isBlank() ? "mod.jar" : clean;
    }

    private void deleteQuietly(Path modsDir, InstalledMod old) {
        try {
            Files.deleteIfExists(modsDir.resolve(old.activeFileName()));
            Files.deleteIfExists(modsDir.resolve(old.disabledFileName()));
        } catch (IOException e) {
            Log.warn("Could not delete previous file " + old.fileName + ": " + e.getMessage());
        }
    }

    /* ------------------------------------------------------------ manage installed */

    public List<InstalledMod> installed(Instance instance) {
        return new ModMetadataStore(instance).all();
    }

    public void setEnabled(Instance instance, InstalledMod mod, boolean enabled) {
        ModMetadataStore store = new ModMetadataStore(instance);
        Path modsDir = instance.modsDir();
        try {
            Path active = modsDir.resolve(mod.activeFileName());
            Path disabled = modsDir.resolve(mod.disabledFileName());
            if (enabled) {
                if (Files.isRegularFile(disabled)) Files.move(disabled, active,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } else {
                if (Files.isRegularFile(active)) Files.move(active, disabled,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            mod.enabled = enabled;
            mod.fileName = enabled ? mod.activeFileName() : mod.disabledFileName();
            store.put(mod);
        } catch (IOException e) {
            throw new ModInstallException("Could not " + (enabled ? "enable" : "disable") + " "
                    + mod.title + ": " + e.getMessage());
        }
    }

    public void remove(Instance instance, InstalledMod mod) {
        ModMetadataStore store = new ModMetadataStore(instance);
        try {
            Files.deleteIfExists(instance.modsDir().resolve(mod.activeFileName()));
            Files.deleteIfExists(instance.modsDir().resolve(mod.disabledFileName()));
        } catch (IOException e) {
            throw new ModInstallException("Could not delete " + mod.fileName + ": " + e.getMessage());
        }
        store.remove(mod.projectId);
        Log.info("Removed mod " + mod.title + " from " + instance.id);
    }

    public List<UpdateInfo> updates(Instance instance, boolean allowBeta) {
        List<UpdateInfo> updates = new ArrayList<>();
        for (InstalledMod installed : installed(instance)) {
            ModSource source = source(installed.source).orElse(null);
            if (source == null || !source.configured()) continue;
            try {
                List<ModVersion> versions = source.versions(installed.projectId, instance.mcVersion, instance.loader);
                ModVersion best = null;
                for (ModVersion version : versions) {
                    if (!allowBeta && !version.stable()) continue;
                    best = version;
                    break;
                }
                if (best == null) best = versions.isEmpty() ? null : versions.get(0);
                if (best != null && !best.id().equals(installed.versionId)) {
                    updates.add(new UpdateInfo(installed, best, !best.stable()));
                }
            } catch (RuntimeException e) {
                Log.debug("Update check failed for " + installed.projectId + ": " + e.getMessage());
            }
        }
        return updates;
    }

    public Map<String, String> installedCounts(Instance instance) {
        Map<String, String> counts = new LinkedHashMap<>();
        List<InstalledMod> mods = installed(instance);
        counts.put("total", Integer.toString(mods.size()));
        counts.put("enabled", Long.toString(mods.stream().filter(m -> m.enabled).count()));
        counts.put("disabled", Long.toString(mods.stream().filter(m -> !m.enabled).count()));
        return counts;
    }

    public List<InstalledMod> searchInstalled(Instance instance, String query) {
        String q = query == null ? "" : query.toLowerCase(Locale.ROOT);
        return installed(instance).stream()
                .filter(m -> q.isBlank() || (m.title != null && m.title.toLowerCase(Locale.ROOT).contains(q))
                        || (m.projectId != null && m.projectId.toLowerCase(Locale.ROOT).contains(q)))
                .toList();
    }

    /** Categories used by the filter dropdown; merged from configured platforms. */
    public Set<String> categories() {
        Set<String> categories = new LinkedHashSet<>(List.of("adventure", "cursed", "decoration",
                "economy", "equipment", "food", "game-mechanics", "library", "magic", "optimization",
                "storage", "technology", "transportation", "utility", "worldgen"));
        return categories;
    }

    public List<ModSourceId> availableSources() {
        return sources.stream().map(ModSource::id).toList();
    }
}
