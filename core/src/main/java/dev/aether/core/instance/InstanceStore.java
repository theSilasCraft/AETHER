package dev.aether.core.instance;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import dev.aether.core.AetherPaths;
import dev.aether.core.Log;
import dev.aether.core.json.Json;
import dev.aether.core.json.JsonFile;
import dev.aether.core.mc.LoaderType;

/** Persists installations in {@code config/instances.json} and owns their directories. */
public final class InstanceStore {

    private final Path file;
    private final Map<String, Instance> instances = new LinkedHashMap<>();
    private String selectedId = "";

    public InstanceStore() {
        this(AetherPaths.config().resolve("instances.json"));
    }

    public InstanceStore(Path file) {
        this.file = file;
        load();
    }

    public synchronized void load() {
        instances.clear();
        Json root = JsonFile.read(file);
        selectedId = root.get("selected").asString("");
        for (Json entry : root.get("instances").values()) {
            Instance instance = Instance.fromJson(entry);
            if (instance.id != null && !instance.id.isBlank()) instances.put(instance.id, instance);
        }
        if (selectedId.isBlank() && !instances.isEmpty()) {
            selectedId = instances.keySet().iterator().next();
        }
    }

    public synchronized void save() {
        Json root = Json.object().put("selected", selectedId);
        Json array = Json.array();
        for (Instance instance : instances.values()) array.add(instance.write());
        root.put("instances", array);
        JsonFile.write(file, root);
        for (Instance instance : instances.values()) {
            try {
                Files.createDirectories(instance.directory());
                JsonFile.write(instance.metaFile(), instance.write());
            } catch (IOException e) {
                Log.warn("Could not write instance metadata for " + instance.id + ": " + e.getMessage());
            }
        }
    }

    public synchronized List<Instance> all() {
        return List.copyOf(instances.values());
    }

    public synchronized List<Instance> sorted() {
        List<Instance> list = new ArrayList<>(instances.values());
        list.sort(Comparator.comparingLong((Instance i) -> i.lastPlayed).reversed()
                .thenComparing(i -> i.name == null ? "" : i.name.toLowerCase(Locale.ROOT)));
        return list;
    }

    public synchronized Optional<Instance> find(String id) {
        return Optional.ofNullable(instances.get(id));
    }

    public synchronized Instance get(String id) {
        return instances.get(id);
    }

    public synchronized boolean isEmpty() {
        return instances.isEmpty();
    }

    public synchronized int size() {
        return instances.size();
    }

    public synchronized String selectedId() {
        return selectedId;
    }

    public synchronized Instance selected() {
        Instance selected = instances.get(selectedId);
        if (selected != null) return selected;
        return instances.values().stream().findFirst().orElse(null);
    }

    public synchronized void select(String id) {
        if (instances.containsKey(id)) {
            selectedId = id;
            save();
        }
    }

    /**
     * Creates an instance with a unique slug derived from the display name. The directory
     * is created immediately so mod installs have a target before the first launch.
     */
    public synchronized Instance create(String name, String mcVersion, LoaderType loader, String loaderVersion) {
        String cleanName = sanitiseName(name);
        String id = uniqueId(cleanName);
        Instance instance = new Instance(id, cleanName, mcVersion, loader == null ? LoaderType.VANILLA : loader);
        instance.loaderVersion = loaderVersion == null ? "" : loaderVersion;
        try {
            Files.createDirectories(instance.directory());
            for (Path dir : List.of(instance.modsDir(), instance.configDir(), instance.savesDir(),
                    instance.resourcePacksDir(), instance.shaderPacksDir(), instance.screenshotsDir(), instance.logsDir())) {
                Files.createDirectories(dir);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not create instance directory: " + e.getMessage(), e);
        }
        instances.put(id, instance);
        selectedId = id;
        save();
        Log.info("Created instance " + id + " (" + mcVersion + ", " + instance.displayLoader() + ")");
        return instance;
    }

    public synchronized void update(Instance instance) {
        if (instance == null || instance.id == null) return;
        instances.put(instance.id, instance);
        save();
    }

    public synchronized Instance duplicate(Instance source, String newName) {
        Instance copy = create(newName, source.mcVersion, source.loader, source.loaderVersion);
        copy.memoryMb = source.memoryMb;
        copy.javaPath = source.javaPath;
        copy.jvmArgs = source.jvmArgs;
        copy.gameArgs = source.gameArgs;
        copy.loaderProfileId = source.loaderProfileId;
        copy.icon = source.icon;
        copy.notes = source.notes;
        try (var stream = Files.list(source.directory())) {
            for (Path path : stream.toList()) {
                String fileName = path.getFileName().toString();
                if (fileName.equals("aether-instance.json") || fileName.equals("logs")) continue;
                copyRecursively(path, copy.directory().resolve(fileName));
            }
        } catch (IOException e) {
            Log.warn("Could not fully duplicate instance " + source.id + ": " + e.getMessage());
        }
        save();
        return copy;
    }

    private void copyRecursively(Path from, Path to) throws IOException {
        if (Files.isDirectory(from)) {
            Files.createDirectories(to);
            try (var stream = Files.list(from)) {
                for (Path child : stream.toList()) copyRecursively(child, to.resolve(child.getFileName().toString()));
            }
        } else {
            Files.createDirectories(to.getParent());
            Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Removing an installation archives its directory under {@code backups/} instead of
     * destroying saves. Files are kept until the user deletes the backup themselves.
     */
    public synchronized boolean delete(String id, boolean archiveFiles) {
        Instance instance = instances.remove(id);
        if (instance == null) return false;
        if (archiveFiles && Files.isDirectory(instance.directory())) {
            Path target = AetherPaths.backups().resolve(id + "-" + Instant.now().toEpochMilli());
            try {
                Files.createDirectories(target.getParent());
                Files.move(instance.directory(), target, StandardCopyOption.REPLACE_EXISTING);
                Log.info("Archived instance directory to " + target);
            } catch (IOException e) {
                Log.warn("Could not archive instance directory: " + e.getMessage());
            }
        }
        if (id.equals(selectedId)) {
            selectedId = instances.keySet().stream().findFirst().orElse("");
        }
        save();
        return true;
    }

    public synchronized int markPlayed(String id, long seconds) {
        Instance instance = instances.get(id);
        if (instance == null) return 0;
        instance.lastPlayed = System.currentTimeMillis();
        instance.totalPlaySeconds += Math.max(0, seconds);
        save();
        return (int) instance.totalPlaySeconds;
    }

    private String sanitiseName(String name) {
        String clean = name == null ? "" : name.replaceAll("[\\p{Cntrl}]", "").trim();
        if (clean.isEmpty()) clean = "New Instance";
        if (clean.length() > 48) clean = clean.substring(0, 48);
        return clean;
    }

    private String uniqueId(String name) {
        String base = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (base.isBlank()) base = "instance";
        String candidate = base;
        int counter = 2;
        while (instances.containsKey(candidate)) {
            candidate = base + "-" + counter++;
        }
        return candidate;
    }
}
