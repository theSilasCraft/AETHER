package dev.aether.mods;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.aether.core.instance.Instance;
import dev.aether.core.json.Json;
import dev.aether.core.json.JsonFile;

/** {@code <instance>/aether-mods.json}: the source of truth for installed files. */
public final class ModMetadataStore {

    private final Path file;
    private final List<InstalledMod> mods = new ArrayList<>();

    public ModMetadataStore(Instance instance) {
        this.file = instance.directory().resolve("aether-mods.json");
        load();
    }

    public void load() {
        mods.clear();
        if (!Files.isRegularFile(file)) return;
        Json root = JsonFile.read(file);
        for (Json entry : root.get("mods").values()) {
            InstalledMod mod = InstalledMod.from(entry);
            if (mod.fileName != null && !mod.fileName.isBlank()) mods.add(mod);
        }
    }

    public void save() {
        Json array = Json.array();
        for (InstalledMod mod : mods) array.add(mod.write());
        JsonFile.write(file, Json.object().put("schema", 1).put("mods", array));
    }

    public List<InstalledMod> all() {
        return List.copyOf(mods);
    }

    public Optional<InstalledMod> byProject(String projectId) {
        return mods.stream().filter(m -> m.projectId.equals(projectId)).findFirst();
    }

    public Optional<InstalledMod> byFile(String fileName) {
        return mods.stream().filter(m -> m.activeFileName().equals(fileName)).findFirst();
    }

    public void put(InstalledMod mod) {
        mods.removeIf(m -> m.projectId.equals(mod.projectId));
        mods.add(mod);
        save();
    }

    public void remove(String projectId) {
        mods.removeIf(m -> m.projectId.equals(projectId));
        save();
    }

    public int count() {
        return mods.size();
    }
}
