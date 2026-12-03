package dev.aether.mc.vanilla;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import dev.aether.core.AetherPaths;
import dev.aether.core.Log;
import dev.aether.core.instance.Instance;
import dev.aether.core.json.Json;
import dev.aether.core.json.JsonFile;
import dev.aether.core.util.ZipSafety;
import dev.aether.download.DownloadManager;
import dev.aether.mc.version.JavaRuntime;

/**
 * Builds and executes a complete installation from Mojang metadata: client jar, libraries,
 * native archives, asset index, every referenced asset object and the log4j configuration.
 * All files are hash-verified by the download queue.
 */
public final class VanillaInstaller {

    public record Result(InstallPlan plan, int downloads, long bytes) {
    }

    private final MojangService mojang;
    private final VersionResolver resolver;
    private final DownloadManager downloads;

    public VanillaInstaller(MojangService mojang, DownloadManager downloads) {
        this.mojang = mojang;
        this.resolver = new VersionResolver(mojang);
        this.downloads = downloads;
    }

    public VersionResolver resolver() {
        return resolver;
    }

    public InstallPlan plan(Instance instance) {
        String profileId = instance.loaderProfileId != null && !instance.loaderProfileId.isBlank()
                ? instance.loaderProfileId : instance.mcVersion;
        Json resolved = resolver.resolve(profileId);
        Json base = mojang.versionJson(instance.mcVersion);
        InstallPlan plan = new InstallPlan();
        plan.profileId = profileId;
        plan.clientVersionId = instance.mcVersion;
        plan.resolved = resolved;
        plan.baseVersion = base;
        plan.mainClass = resolved.get("mainClass").asString(base.get("mainClass").asString("net.minecraft.client.main.Main"));
        int javaMajor = resolved.get("javaVersion").get("majorVersion").asInt(0);
        if (javaMajor <= 0) javaMajor = base.get("javaVersion").get("majorVersion").asInt(0);
        plan.requiredJavaMajor = javaMajor > 0 ? javaMajor : JavaRuntime.requiredMajor(instance.mcVersion);
        plan.nativesDirectory = instance.directory().resolve("natives");

        String clientVersion = plan.clientVersionId;
        plan.clientDownload = DownloadInfo.fromJson(base.get("downloads").get("client"));
        plan.clientJar = AetherPaths.versions().resolve(clientVersion).resolve(clientVersion + ".jar");
        if (!plan.clientDownload.valid()) {
            throw new InstallException("Mojang metadata has no client download for " + clientVersion);
        }

        RuleEvaluator.Features features = new RuleEvaluator.Features(false, false, false, false, Map.of());
        collectLibraries(resolved, features, plan);

        Json assetIndexJson = base.get("assetIndex");
        String assetIndexId = assetIndexJson.get("id").asString(base.get("assets").asString("legacy"));
        plan.assetsDirectory = AetherPaths.assets();
        plan.assetIndexFile = plan.assetsDirectory.resolve("indexes").resolve(assetIndexId + ".json");
        plan.assetIndexDownload = DownloadInfo.fromJson(assetIndexJson);
        if (Files.isRegularFile(plan.assetIndexFile)) {
            try {
                plan.assetIndex = AssetIndex.parse(assetIndexId,
                        Json.parse(Files.readString(plan.assetIndexFile)));
            } catch (IOException | RuntimeException e) {
                Log.warn("Asset index unreadable, it will be downloaded again: " + e.getMessage());
            }
        }
        Json logging = base.get("logging").get("client");
        if (logging.isObject()) {
            DownloadInfo info = DownloadInfo.fromJson(logging.get("file"));
            if (info.valid()) {
                plan.loggingDownload = info;
                String name = logging.get("file").get("id").asString("client-log4j.xml");
                plan.loggingConfig = AetherPaths.assets().resolve("log_configs").resolve(name);
            }
        }

        plan.estimatedBytes = estimate(plan);
        return plan;
    }

    private void collectLibraries(Json resolved, RuleEvaluator.Features features, InstallPlan plan) {
        String platform = AetherPaths.platform();
        String arch = AetherPaths.archToken();
        Map<String, InstallPlan.LibraryFile> dedupe = new LinkedHashMap<>();
        Map<String, InstallPlan.LibraryFile> nativeArchives = new LinkedHashMap<>();
        Map<String, InstallPlan.NativeFile> nativeFiles = new LinkedHashMap<>();
        for (Json library : resolved.get("libraries").values()) {
            if (!RuleEvaluator.allowed(library.get("rules"), features)) continue;
            String name = library.get("name").asString("");
            if (name.isBlank()) continue;
            Json downloads = library.get("downloads");
            DownloadInfo artifact = downloads.has("artifact")
                    ? DownloadInfo.fromJson(downloads.get("artifact")) : null;
            // 1.19+ metadata lists every native archive as its own library entry with a
            // "natives-<os>[-<arch>]" classifier. Mojang's rules only narrow the OS, so the
            // architecture is selected here; extracting the Intel and Apple Silicon archives
            // together would let the wrong liblwjgl.dylib win.
            String classifier = mavenClassifier(name);
            if (classifier.startsWith("natives-")) {
                if (nativesCompatible(classifier, platform, arch)) {
                    addNative(plan, library, name, artifact, nativeArchives, nativeFiles);
                }
                continue;
            }
            String path = artifact != null && artifact.valid() ? artifact.path()
                    : DownloadInfo.mavenPath(name);
            if (path.isBlank()) continue;
            Path target = AetherPaths.libraries().resolve(path);

            Json natives = library.get("natives");
            if (natives.isObject()) {
                String nativesId = natives.get(platform).asString("");
                if (nativesId.isBlank() && platform.equals("osx")) nativesId = natives.get("macos").asString("");
                if (nativesId.isBlank()) continue;
                nativesId = nativesId.replace("${arch}", arch.equals("arm64") ? "arm64" : "64");
                DownloadInfo nativeInfo = DownloadInfo.fromJson(downloads.get("classifiers").get(nativesId));
                addNative(plan, library, name + ":" + nativesId, nativeInfo,
                        nativeArchives, nativeFiles);
                continue;
            }

            DownloadInfo info = artifact;
            if (info == null || !info.valid()) {
                String baseUrl = library.get("url").asString("https://libraries.minecraft.net/");
                if (!baseUrl.endsWith("/")) baseUrl += "/";
                Map<String, String> hashes = new LinkedHashMap<>();
                String sha1 = library.get("sha1").asString("");
                if (sha1.length() == 40) hashes.put("sha1", sha1);
                info = new DownloadInfo(path, baseUrl + path, hashes, library.get("size").asLong(0));
            }
            InstallPlan.LibraryFile file = new InstallPlan.LibraryFile(target, info, true);
            dedupe.put(name, file);
        }
        plan.libraries.clear();
        plan.libraries.addAll(dedupe.values());
        // Native archives are part of the install: they must be downloaded before
        // extractNatives(), but they stay off the game classpath.
        plan.libraries.addAll(nativeArchives.values());
        plan.natives.clear();
        plan.natives.addAll(nativeFiles.values());
        if ("linux".equals(platform) && "x86".equals(arch)) {
            // Mojang publishes no 32-bit Linux build for modern versions; the plain
            // classifier is a 64-bit archive and may fail to load on a 32-bit JVM.
            Log.warn("32-bit Linux has no published LWJGL natives; using the 64-bit archive");
        }
        if (plan.natives.isEmpty()) {
            Log.warn("No native archives matched " + platform + "/" + arch
                    + "; the game may fail to load LWJGL");
        }
    }

    /** The classifier of a Maven coordinate, e.g. {@code natives-macos-arm64}; empty if none. */
    static String mavenClassifier(String coordinates) {
        String value = coordinates;
        int at = value.indexOf('@');
        if (at >= 0) value = value.substring(0, at);
        String[] parts = value.split(":");
        return parts.length > 3 ? parts[3] : "";
    }

    /**
     * The native archive for this OS and CPU, using the classifier names Mojang publishes.
     * The version metadata carries no {@code arch} rule, so this is what selects the
     * Apple Silicon dylibs instead of the Intel ones.
     */
    static String nativesClassifier(String platform, String arch) {
        return switch (platform) {
            case "osx" -> "arm64".equals(arch) ? "natives-macos-arm64" : "natives-macos";
            case "windows" -> "arm64".equals(arch) ? "natives-windows-arm64"
                    : ("x86".equals(arch) ? "natives-windows-x86" : "natives-windows");
            default -> "arm64".equals(arch) ? "natives-linux-arm64"
                    : ("arm32".equals(arch) ? "natives-linux-arm32" : "natives-linux");
        };
    }

    /** True only for archives whose binaries this JVM can load. */
    static boolean nativesCompatible(String classifier, String platform, String arch) {
        if (classifier.equals(nativesClassifier(platform, arch))) return true;
        // The FreeType patch build targets Intel macOS; Apple Silicon uses its own archive.
        return "osx".equals(platform) && !"arm64".equals(arch)
                && classifier.equals("natives-macos-patch");
    }

    private static void addNative(InstallPlan plan, Json library, String name, DownloadInfo artifact,
                                  Map<String, InstallPlan.LibraryFile> archives,
                                  Map<String, InstallPlan.NativeFile> files) {
        String path = artifact != null && artifact.valid() ? artifact.path()
                : DownloadInfo.mavenPath(name);
        if (path.isBlank()) return;
        DownloadInfo info = artifact;
        if (info == null || !info.valid()) {
            String baseUrl = library.get("url").asString("https://libraries.minecraft.net/");
            if (!baseUrl.endsWith("/")) baseUrl += "/";
            info = new DownloadInfo(path, baseUrl + path, Map.of(), 0);
        }
        Path target = AetherPaths.libraries().resolve(path);
        List<String> excludes = new ArrayList<>();
        excludes.add("META-INF/");
        for (Json exclude : library.get("extract").get("exclude").values()) {
            String value = exclude.asString("");
            if (!value.isBlank()) excludes.add(value);
        }
        archives.putIfAbsent(target.toString(), new InstallPlan.LibraryFile(target, info, false));
        files.putIfAbsent(target.toString(),
                new InstallPlan.NativeFile(target, plan.nativesDirectory, excludes));
    }

    private long estimate(InstallPlan plan) {
        long bytes = plan.clientDownload.size();
        for (InstallPlan.LibraryFile library : plan.libraries) bytes += library.info().size();
        if (plan.assetIndexDownload != null) bytes += plan.assetIndexDownload.size();
        if (plan.loggingDownload != null) bytes += plan.loggingDownload.size();
        if (plan.assetIndex != null) bytes += plan.assetIndex.totalBytes();
        return bytes;
    }

    /**
     * Downloads and installs everything, then extracts natives and maps legacy assets.
     * Blocking; call from a background thread.
     */
    public Result install(Instance instance, ProgressListener listener) {
        InstallPlan plan = plan(instance);
        try {
            Files.createDirectories(instance.directory());
            Files.createDirectories(AetherPaths.versions().resolve(plan.profileId));
            Files.createDirectories(plan.nativesDirectory);
        } catch (IOException e) {
            throw new InstallException("Could not create installation directories: " + e.getMessage(), e);
        }

        List<CompletableFuture<DownloadManager.Task>> futures = new ArrayList<>();
        futures.add(downloads.submit(new DownloadManager.Request(plan.clientDownload.url(), plan.clientJar,
                plan.clientDownload.hashes(), plan.clientDownload.size(),
                "Minecraft " + plan.clientVersionId + " client", "Mojang", DownloadManager.Category.GAME)));
        for (InstallPlan.LibraryFile library : plan.libraries) {
            futures.add(downloads.submit(new DownloadManager.Request(library.info().url(), library.path(),
                    library.info().hashes(), library.info().size(), library.path().getFileName().toString(),
                    "Mojang libraries", DownloadManager.Category.LIBRARY)));
        }
        if (plan.assetIndexDownload != null && plan.assetIndexDownload.valid()) {
            futures.add(downloads.submit(new DownloadManager.Request(plan.assetIndexDownload.url(),
                    plan.assetIndexFile, plan.assetIndexDownload.hashes(), plan.assetIndexDownload.size(),
                    "Asset index " + plan.assetIndexDownload.path(), "Mojang", DownloadManager.Category.ASSET)));
        }
        if (plan.loggingDownload != null && plan.loggingConfig != null) {
            futures.add(downloads.submit(new DownloadManager.Request(plan.loggingDownload.url(),
                    plan.loggingConfig, plan.loggingDownload.hashes(), plan.loggingDownload.size(),
                    "Logging configuration", "Mojang", DownloadManager.Category.ASSET)));
        }
        await(futures, "core files");

        // Read the downloaded asset index, then queue every object.
        if (plan.assetIndex == null && Files.isRegularFile(plan.assetIndexFile)) {
            try {
                String id = plan.assetIndexFile.getFileName().toString().replace(".json", "");
                plan.assetIndex = AssetIndex.parse(id, Json.parse(Files.readString(plan.assetIndexFile)));
            } catch (IOException | RuntimeException e) {
                throw new InstallException("Asset index is unreadable: " + e.getMessage(), e);
            }
        }
        if (plan.assetIndex == null) throw new InstallException("Could not read the asset index");
        if (listener != null) listener.stage("assets", 0, plan.assetIndex.objects().size());

        List<CompletableFuture<DownloadManager.Task>> assetFutures = new ArrayList<>();
        int index = 0;
        for (AssetIndex.Asset asset : plan.assetIndex.objects()) {
            Path target = plan.assetsDirectory.resolve("objects").resolve(asset.objectPath());
            assetFutures.add(downloads.submit(new DownloadManager.Request(
                    "https://resources.download.minecraft.net/" + asset.objectPath(), target,
                    Map.of("sha1", asset.hash()), asset.size(), asset.name(), "Mojang assets",
                    DownloadManager.Category.ASSET)));
            if (listener != null && ++index % 250 == 0) {
                listener.stage("assets", index, plan.assetIndex.objects().size());
            }
        }
        await(assetFutures, "assets");

        extractNatives(plan);
        if (plan.assetIndex.virtual()) {
            mapLegacyAssets(plan);
        }
        writeProfile(plan, instance);
        if (listener != null) listener.stage("done", 1, 1);
        Log.info("Installed " + instance.displayName() + ": " + plan.libraries.size() + " libraries, "
                + plan.assetIndex.objects().size() + " assets");
        return new Result(plan, futures.size() + assetFutures.size(), plan.estimatedBytes);
    }

    private void await(List<CompletableFuture<DownloadManager.Task>> futures, String stage) {
        if (futures.isEmpty()) return;
        try {
            CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InstallException("Installation interrupted", e);
        } catch (ExecutionException e) {
            String reason = e.getCause() == null ? e.getMessage() : e.getCause().getMessage();
            for (CompletableFuture<DownloadManager.Task> future : futures) {
                try {
                    DownloadManager.Task task = future.getNow(null);
                    if (task != null && task.state() == DownloadManager.State.FAILED) {
                        reason = task.request().label() + ": " + task.error();
                        break;
                    }
                } catch (RuntimeException ignored) {
                    // completed exceptionally; the allOf result already carries it
                }
            }
            throw new InstallException("Could not download " + stage + " — " + reason, e);
        }
    }

    private void extractNatives(InstallPlan plan) {
        try {
            Files.createDirectories(plan.nativesDirectory);
            try (var stream = Files.list(plan.nativesDirectory)) {
                for (Path path : stream.toList()) {
                    if (Files.isDirectory(path)) {
                        try (var inner = Files.walk(path)) {
                            inner.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                                try {
                                    Files.deleteIfExists(p);
                                } catch (IOException ignored) {
                                    // best effort
                                }
                            });
                        }
                    } else {
                        Files.deleteIfExists(path);
                    }
                }
            }
            for (InstallPlan.NativeFile nativeFile : plan.natives) {
                if (!Files.isRegularFile(nativeFile.archive())) {
                    Log.warn("Native archive missing: " + nativeFile.archive());
                    continue;
                }
                ZipSafety.extract(nativeFile.archive(), nativeFile.targetDirectory(), name -> {
                    if (name.endsWith("/")) return false;
                    for (String exclude : nativeFile.excludes()) {
                        if (!exclude.isBlank() && (name.startsWith(exclude) || name.contains(exclude))) return false;
                    }
                    return true;
                });
            }
        } catch (IOException e) {
            throw new InstallException("Could not extract native libraries: " + e.getMessage(), e);
        }
    }

    private void mapLegacyAssets(InstallPlan plan) {
        Path virtualRoot = plan.assetsDirectory.resolve("virtual")
                .resolve(plan.assetIndex.id());
        try {
            Files.createDirectories(virtualRoot);
            int copied = 0;
            for (AssetIndex.Asset asset : plan.assetIndex.objects()) {
                Path source = plan.assetsDirectory.resolve("objects").resolve(asset.objectPath());
                Path target = virtualRoot.resolve(asset.name());
                if (!Files.isRegularFile(source)) continue;
                if (Files.isRegularFile(target) && Files.size(target) == asset.size()) continue;
                Files.createDirectories(target.getParent());
                try {
                    Files.createLink(target, source);
                } catch (IOException | UnsupportedOperationException e) {
                    Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
                }
                copied++;
            }
            if (copied > 0) Log.info("Mapped " + copied + " legacy virtual assets");
        } catch (IOException e) {
            throw new InstallException("Could not map legacy assets: " + e.getMessage(), e);
        }
    }

    private void writeProfile(InstallPlan plan, Instance instance) {
        Path dir = AetherPaths.versions().resolve(plan.profileId);
        try {
            Files.createDirectories(dir);
            JsonFile.write(dir.resolve(plan.profileId + ".json"), plan.resolved);
            instance.loaderProfileId = plan.profileId;
        } catch (IOException e) {
            throw new InstallException("Could not write the version profile: " + e.getMessage(), e);
        }
    }

    @FunctionalInterface
    public interface ProgressListener {
        void stage(String stage, int done, int total);
    }
}
