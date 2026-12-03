package dev.aether.modpacks;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import dev.aether.core.AetherPaths;
import dev.aether.core.Log;
import dev.aether.core.instance.Instance;
import dev.aether.core.instance.InstanceStore;
import dev.aether.core.json.Json;
import dev.aether.core.json.JsonFile;
import dev.aether.core.mc.LoaderType;
import dev.aether.core.util.Checksums;
import dev.aether.core.util.ZipSafety;
import dev.aether.download.DownloadManager;
import dev.aether.mods.InstalledMod;
import dev.aether.mods.ModInstallException;
import dev.aether.mods.ModMetadataStore;
import dev.aether.mods.ModProject;
import dev.aether.mods.ModSource;
import dev.aether.mods.ModSourceId;
import dev.aether.mods.ModVersion;

/**
 * Modpacks are installed into their own isolated instance. Modrinth packs use the public
 * {@code .mrpack} format; CurseForge zips are resolved through the official API and require
 * the user's own key. Packs whose authors forbid third-party downloads are refused with the
 * official page rather than bypassed.
 */
public final class ModpackManager {

    public record Entry(String path, Map<String, String> hashes, List<String> downloads, long size,
                        boolean clientSupported) {
    }

    public record PackIndex(String name, String summary, String versionId, String minecraftVersion,
                            LoaderType loader, String loaderVersion, List<Entry> files, long totalBytes) {
    }

    public record InstalledPack(String instanceId, String name, String version, String projectId,
                               ModSourceId source, String minecraftVersion, LoaderType loader, int files) {
    }

    @FunctionalInterface
    public interface Progress {
        void progress(String stage, int done, int total);
    }

    private final InstanceStore instances;
    private final DownloadManager downloads;

    public ModpackManager(InstanceStore instances, DownloadManager downloads) {
        this.instances = instances;
        this.downloads = downloads;
    }

    /* ------------------------------------------------------------------- reading */

    public PackIndex readIndex(Path zip) {
        try (ZipFile file = new ZipFile(zip.toFile())) {
            ZipEntry indexEntry = file.getEntry("modrinth.index.json");
            if (indexEntry == null) throw new ModInstallException("This archive has no modrinth.index.json");
            Json index;
            try (InputStream in = file.getInputStream(indexEntry)) {
                index = Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
            Json dependencies = index.get("dependencies");
            String mc = dependencies.get("minecraft").asString("1.20.1");
            LoaderType loader = LoaderType.VANILLA;
            String loaderVersion = "";
            if (dependencies.has("fabric-loader")) {
                loader = LoaderType.FABRIC;
                loaderVersion = dependencies.get("fabric-loader").asString("");
            } else if (dependencies.has("quilt-loader")) {
                loader = LoaderType.QUILT;
                loaderVersion = dependencies.get("quilt-loader").asString("");
            } else if (dependencies.has("neoforge")) {
                loader = LoaderType.NEOFORGE;
                loaderVersion = dependencies.get("neoforge").asString("");
            } else if (dependencies.has("forge")) {
                loader = LoaderType.FORGE;
                loaderVersion = dependencies.get("forge").asString("");
            }
            List<Entry> entries = new ArrayList<>();
            long total = 0;
            for (Json entry : index.get("files").values()) {
                String path = entry.get("path").asString("");
                if (path.isBlank()) continue;
                Map<String, String> hashes = new LinkedHashMap<>();
                for (String key : entry.get("hashes").keys()) {
                    hashes.put(key, entry.get("hashes").get(key).asString(""));
                }
                List<String> urls = new ArrayList<>();
                for (Json url : entry.get("downloads").values()) {
                    String value = url.asString("");
                    if (!value.isBlank()) urls.add(value);
                }
                boolean client = !"unsupported".equalsIgnoreCase(entry.get("env").get("client").asString("required"));
                long size = entry.get("fileSize").asLong(0);
                entries.add(new Entry(path, Map.copyOf(hashes), List.copyOf(urls), size, client));
                total += size;
            }
            return new PackIndex(index.get("name").asString("Modpack"),
                    index.get("summary").asString(""), index.get("versionId").asString("1"),
                    mc, loader, loaderVersion, List.copyOf(entries), total);
        } catch (IOException e) {
            throw new ModInstallException("Could not read the modpack: " + e.getMessage());
        }
    }

    /* ------------------------------------------------------------------ install */

    public Instance installMrpack(Path zip, String requestedName, Progress progress) {
        return installMrpack(zip, requestedName, progress, "", "");
    }

    /** Installs a downloaded pack and records its platform project identity before metadata is written. */
    public Instance installMrpack(Path zip, String requestedName, Progress progress,
                                  String projectId, String versionId) {
        PackIndex index = readIndex(zip);
        Instance instance = createInstance(index, requestedName);
        instance.packId = projectId == null ? "" : projectId;
        instance.packVersion = versionId == null || versionId.isBlank() ? index.versionId() : versionId;
        instances.update(instance);
        applyMrpack(instance, zip, index, false, progress);
        return instance;
    }

    public Instance installFromSource(ModSource source, ModProject project, ModVersion version,
                                      String requestedName, Progress progress) {
        ModVersion.File file = version.primaryFile();
        if (file == null || !file.downloadable()) {
            throw new ModInstallException("This modpack cannot be downloaded automatically", project.pageUrl());
        }
        Path target = AetherPaths.cache("packs").resolve(project.id() + "-" + version.id() + ".mrpack");
        DownloadManager.Task task;
        try {
            task = downloads.submit(new DownloadManager.Request(file.url(), target, file.hashes(),
                    file.size(), file.filename(), project.title(), DownloadManager.Category.MODPACK)).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ModInstallException("Modpack download interrupted");
        } catch (ExecutionException e) {
            throw new ModInstallException("Modpack download failed: " + e.getCause());
        }
        if (task.state() != DownloadManager.State.COMPLETED) {
            throw new ModInstallException("Modpack download failed: " + task.error(), project.pageUrl());
        }
        Instance instance = installMrpack(target, requestedName, progress, project.id(), version.id());
        instances.update(instance);
        return instance;
    }

    private Instance createInstance(PackIndex index, String name) {
        String instanceName = name == null || name.isBlank() ? index.name() : name;
        Instance instance = instances.create(instanceName, index.minecraftVersion(), index.loader(),
                index.loaderVersion());
        instance.packId = "";
        instance.packVersion = index.versionId();
        instances.update(instance);
        return instance;
    }

    private void applyMrpack(Instance instance, Path zip, PackIndex index, boolean removeOld, Progress progress) {
        Path root = instance.directory().toAbsolutePath().normalize();
        Set<String> previousFiles = new LinkedHashSet<>();
        Json pack = JsonFile.read(instance.directory().resolve("aether-pack.json"));
        for (Json file : pack.get("files").values()) previousFiles.add(file.asString(""));

        List<Path> written = new ArrayList<>();
        int total = index.files().size();
        int done = 0;
        List<java.util.concurrent.CompletableFuture<DownloadManager.Task>> futures = new ArrayList<>();
        List<Path> targets = new ArrayList<>();
        for (Entry entry : index.files()) {
            if (!entry.clientSupported()) continue;
            Path target = root.resolve(entry.path()).normalize();
            if (!target.startsWith(root)) {
                throw new ModInstallException("Blocked modpack path outside the instance: " + entry.path());
            }
            targets.add(target);
            if (entry.downloads().isEmpty()) {
                throw new ModInstallException("This pack contains a file with no permitted download: " + entry.path());
            }
            if (Files.isRegularFile(target)) {
                boolean valid;
                try {
                    valid = entry.hashes().isEmpty() || Checksums.verify(target, entry.hashes());
                } catch (IOException e) {
                    valid = false;
                }
                if (valid) {
                    written.add(target);
                    done++;
                    continue;
                }
            }
            DownloadManager.Request request = new DownloadManager.Request(entry.downloads().get(0), target,
                    entry.hashes(), entry.size(), entry.path(), "Modpack", DownloadManager.Category.MODPACK);
            futures.add(downloads.submit(request));
            written.add(target);
        }
        for (var future : futures) {
            try {
                DownloadManager.Task task = future.get();
                if (task.state() != DownloadManager.State.COMPLETED) {
                    throw new ModInstallException("Could not download " + task.request().label() + ": "
                            + task.error());
                }
                done++;
                if (progress != null && done % 5 == 0) progress.progress("modpack", done, total);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ModInstallException("Modpack installation interrupted");
            } catch (ExecutionException e) {
                throw new ModInstallException("Modpack download failed: " + e.getCause());
            }
        }
        try {
            ZipSafety.extractPrefix(zip, instance.directory(), "overrides");
            ZipSafety.extractPrefix(zip, instance.directory(), "client-overrides");
        } catch (IOException e) {
            throw new ModInstallException("Could not apply pack overrides: " + e.getMessage());
        }
        // Flatten the extracted prefixes: files land under overrides/, move them to the root.
        moveOverrides(instance.directory().resolve("overrides"), root);
        moveOverrides(instance.directory().resolve("client-overrides"), root);

        if (removeOld) {
            for (String old : previousFiles) {
                if (!old.isBlank() && index.files().stream().noneMatch(entry -> entry.path().equals(old))) {
                    Path target = root.resolve(old).normalize();
                    if (target.startsWith(root)) {
                        try {
                            Files.deleteIfExists(target);
                        } catch (IOException ignored) {
                            // best effort
                        }
                    }
                }
            }
        }
        writePackMetadata(instance, ModSourceId.MODRINTH, instance.packId, index.versionId(), index.name(),
                index.versionId(), index.files().stream().map(Entry::path).toList());
        instance.packVersion = index.versionId();
        instances.update(instance);
        if (progress != null) progress.progress("modpack", total, total);
        Log.info("Installed modpack " + index.name() + " (" + index.files().size() + " files) into " + instance.id);
    }

    private void moveOverrides(Path source, Path root) {
        if (!Files.isDirectory(source)) return;
        try (var stream = Files.walk(source)) {
            for (Path path : stream.filter(Files::isRegularFile).toList()) {
                Path relative = source.relativize(path);
                Path target = root.resolve(relative).normalize();
                if (!target.startsWith(root)) continue;
                Files.createDirectories(target.getParent());
                Files.copy(path, target, StandardCopyOption.REPLACE_EXISTING);
            }
            try (var walk = Files.walk(source)) {
                walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                    try {
                        Files.deleteIfExists(p);
                    } catch (IOException ignored) {
                        // best effort
                    }
                });
            }
        } catch (IOException e) {
            Log.warn("Could not move pack overrides: " + e.getMessage());
        }
    }

    /* ------------------------------------------------------------- curseforge */

    public Instance importCursePack(Path zip, ModSource curseForge, String requestedName, Progress progress) {
        if (curseForge == null || !curseForge.configured()) {
            throw new ModInstallException("CurseForge modpack import needs a CurseForge API key (Settings → Mods)");
        }
        Json manifest;
        String name;
        String version;
        String mc;
        String loaderId;
        try (ZipFile file = new ZipFile(zip.toFile())) {
            ZipEntry entry = file.getEntry("manifest.json");
            if (entry == null) throw new ModInstallException("This archive is not a CurseForge modpack");
            try (InputStream in = file.getInputStream(entry)) {
                manifest = Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
            mc = manifest.get("minecraft").get("version").asString("1.20.1");
            loaderId = manifest.get("minecraft").get("modLoaders").at(0).get("id").asString("");
            name = manifest.get("name").asString("CurseForge Pack");
            version = manifest.get("version").asString("1.0");
        } catch (IOException e) {
            throw new ModInstallException("Could not read the CurseForge pack: " + e.getMessage());
        }
        LoaderType loader = LoaderType.VANILLA;
        String loaderVersion = "";
        String lower = loaderId.toLowerCase(Locale.ROOT);
        if (lower.startsWith("forge-")) {
            loader = LoaderType.FORGE;
            loaderVersion = loaderId.substring(6);
        } else if (lower.startsWith("fabric-")) {
            loader = LoaderType.FABRIC;
            loaderVersion = loaderId.substring(7);
        } else if (lower.startsWith("neoforge-")) {
            loader = LoaderType.NEOFORGE;
            loaderVersion = loaderId.substring(9);
        } else if (lower.startsWith("quilt-")) {
            loader = LoaderType.QUILT;
            loaderVersion = loaderId.substring(6);
        }
        Instance instance = instances.create(requestedName == null || requestedName.isBlank() ? name : requestedName,
                mc, loader, loaderVersion);
        List<Path> targets = new ArrayList<>();
        int total = manifest.get("files").size();
        int done = 0;
        for (Json file : manifest.get("files").values()) {
            String projectId = Integer.toString(file.get("projectID").asInt(0));
            String fileId = Integer.toString(file.get("fileID").asInt(0));
            Optional<ModVersion> resolved = curseForge.version(projectId, fileId);
            if (resolved.isEmpty()) {
                Log.warn("CurseForge file " + projectId + "/" + fileId + " is unavailable");
                continue;
            }
            ModVersion.File modFile = resolved.get().primaryFile();
            if (modFile == null || !modFile.downloadable()) {
                continue;
            }
            Path target = instance.modsDir().resolve(sanitise(modFile.filename()));
            targets.add(target);
            try {
                DownloadManager.Task task = downloads.submit(new DownloadManager.Request(modFile.url(), target,
                        modFile.hashes(), modFile.size(), modFile.filename(), "CurseForge",
                        DownloadManager.Category.MODPACK)).get();
                if (task.state() == DownloadManager.State.COMPLETED) done++;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ModInstallException("Import interrupted");
            } catch (ExecutionException e) {
                throw new ModInstallException("Could not download pack file: " + e.getCause());
            }
            if (progress != null) progress.progress("modpack", done, total);
        }
        try {
            ZipSafety.extractPrefix(zip, instance.directory(), "overrides");
        } catch (IOException e) {
            throw new ModInstallException("Could not apply pack overrides: " + e.getMessage());
        }
        moveOverrides(instance.directory().resolve("overrides"), instance.directory());
        writePackMetadata(instance, ModSourceId.CURSEFORGE, "", version, name, version,
                targets.stream().map(p -> instance.directory().relativize(p).toString()).toList());
        instance.packVersion = version;
        instances.update(instance);
        return instance;
    }

    /* -------------------------------------------------------------------- export */

    public Path exportMrpack(Instance instance) {
        ModMetadataStore store = new ModMetadataStore(instance);
        List<InstalledMod> mods = store.all();
        if (mods.isEmpty()) throw new ModInstallException("This instance has no installed mods to export");
        for (InstalledMod mod : mods) {
            if (mod.source != ModSourceId.MODRINTH || mod.projectId == null || mod.projectId.isBlank()
                    || mod.versionId == null || mod.versionId.isBlank()) {
                throw new ModInstallException("Only instances whose mods all come from Modrinth can be exported");
            }
        }
        Path target = AetherPaths.exports().resolve(instance.slug() + "-" + System.currentTimeMillis() + ".mrpack");
        Json index = Json.object()
                .put("formatVersion", 1)
                .put("game", "minecraft")
                .put("versionId", "1.0.0")
                .put("name", instance.displayName())
                .put("summary", "Exported from AETHER");
        Json dependencies = Json.object().put("minecraft", instance.mcVersion);
        if (instance.loader != LoaderType.VANILLA && !instance.loaderVersion.isBlank()) {
            dependencies.put(instance.loader == LoaderType.NEOFORGE ? "neoforge" : instance.loader.id() + "-loader",
                    instance.loaderVersion);
        }
        index.put("dependencies", dependencies);
        Json files = Json.array();
        for (InstalledMod mod : mods) {
            Path file = instance.modsDir().resolve(mod.activeFileName());
            if (!Files.isRegularFile(file)) continue;
            Map<String, String> hashes = new LinkedHashMap<>();
            try {
                hashes.put("sha1", Checksums.sha1(file));
                hashes.put("sha512", Checksums.sha512(file));
            } catch (IOException e) {
                throw new ModInstallException("Could not hash " + mod.fileName);
            }
            Json hashNode = Json.object();
            hashes.forEach(hashNode::put);
            files.add(Json.object()
                    .put("path", "mods/" + mod.activeFileName())
                    .put("hashes", hashNode)
                    .put("downloads", Json.array().add("https://cdn.modrinth.com/data/" + mod.projectId
                            + "/versions/" + mod.versionId + "/" + mod.activeFileName()))
                    .put("fileSize", fileSize(file)));
        }
        index.put("files", files);
        try {
            Files.createDirectories(target.getParent());
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(target))) {
                zip.putNextEntry(new ZipEntry("modrinth.index.json"));
                zip.write(index.pretty().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
                Path config = instance.configDir();
                if (Files.isDirectory(config)) {
                    try (var stream = Files.walk(config)) {
                        for (Path path : stream.filter(Files::isRegularFile).toList()) {
                            String entryName = "overrides/" + config.relativize(path);
                            zip.putNextEntry(new ZipEntry(entryName));
                            zip.write(Files.readAllBytes(path));
                            zip.closeEntry();
                        }
                    }
                }
            }
        } catch (IOException e) {
            throw new ModInstallException("Could not write the modpack: " + e.getMessage());
        }
        Log.info("Exported modpack to " + target);
        return target;
    }

    private long fileSize(Path path) {
        try {
            return Files.size(path);
        } catch (IOException e) {
            return 0;
        }
    }

    /* ------------------------------------------------------------------- update */

    public void update(Instance instance, ModSource source, Progress progress) {
        Json pack = JsonFile.read(instance.directory().resolve("aether-pack.json"));
        String projectId = pack.get("projectId").asString("");
        if (projectId.isBlank()) throw new ModInstallException("This instance is not managed by a pack");
        List<ModVersion> versions = source.versions(projectId, instance.mcVersion, instance.loader);
        if (versions.isEmpty()) throw new ModInstallException("No pack version is available for this instance");
        ModVersion latest = versions.get(0);
        if (latest.id().equals(pack.get("versionId").asString(""))) {
            throw new ModInstallException("This modpack is already up to date");
        }
        ModVersion.File file = latest.primaryFile();
        if (file == null || !file.downloadable()) throw new ModInstallException("The updated pack cannot be downloaded");
        Path temp = AetherPaths.cache("packs").resolve(projectId + "-" + latest.id() + ".mrpack");
        try {
            Files.createDirectories(temp.getParent());
            DownloadManager.Task task = downloads.submit(new DownloadManager.Request(file.url(), temp,
                    file.hashes(), file.size(), file.filename(), "Modpack update",
                    DownloadManager.Category.MODPACK)).get();
            if (task.state() != DownloadManager.State.COMPLETED) {
                throw new ModInstallException("Update download failed: " + task.error());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ModInstallException("Update interrupted");
        } catch (ExecutionException e) {
            throw new ModInstallException("Update failed: " + e.getCause());
        } catch (IOException e) {
            throw new ModInstallException("Could not prepare the update: " + e.getMessage());
        }
        PackIndex index = readIndex(temp);
        applyMrpack(instance, temp, index, true, progress);
    }

    /* ----------------------------------------------------------------- metadata */

    private void writePackMetadata(Instance instance, ModSourceId source, String projectId, String versionId,
                                   String name, String indexVersion, List<String> files) {
        Json fileArray = Json.array();
        for (String file : files) if (!file.isBlank()) fileArray.add(file);
        JsonFile.write(instance.directory().resolve("aether-pack.json"), Json.object()
                .put("schema", 1)
                .put("source", source.id())
                .put("projectId", projectId == null ? "" : projectId)
                .put("versionId", versionId == null ? "" : versionId)
                .put("name", name == null ? instance.displayName() : name)
                .put("indexVersion", indexVersion)
                .put("installedAt", System.currentTimeMillis())
                .put("files", fileArray));
    }

    public List<InstalledPack> installed() {
        List<InstalledPack> packs = new ArrayList<>();
        for (Instance instance : instances.all()) {
            Path meta = instance.directory().resolve("aether-pack.json");
            if (!Files.isRegularFile(meta)) continue;
            Json json = JsonFile.read(meta);
            packs.add(new InstalledPack(instance.id, json.get("name").asString(instance.displayName()),
                    json.get("versionId").asString(""), json.get("projectId").asString(""),
                    ModSourceId.byId(json.get("source").asString("modrinth")), instance.mcVersion,
                    instance.loader, json.get("files").size()));
        }
        return packs;
    }

    public boolean hasPack(Instance instance) {
        return Files.isRegularFile(instance.directory().resolve("aether-pack.json"));
    }

    private String sanitise(String filename) {
        String clean = filename.replace('\\', '/');
        int slash = clean.lastIndexOf('/');
        if (slash >= 0) clean = clean.substring(slash + 1);
        clean = clean.replaceAll("[\\p{Cntrl}<>:\"|?*]", "_");
        return clean.isBlank() ? "file.jar" : clean;
    }
}
