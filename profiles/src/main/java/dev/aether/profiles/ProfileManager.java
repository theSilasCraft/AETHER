package dev.aether.profiles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import dev.aether.core.AetherPaths;
import dev.aether.core.Log;
import dev.aether.core.json.Json;
import dev.aether.core.json.JsonFile;

/**
 * Profiles live as individual validated JSON files. Import refuses files that are not
 * AETHER profiles or exceed a sane size, and every section is normalised to an object.
 */
public final class ProfileManager {

    private final Path directory;
    private final List<Profile> profiles = new ArrayList<>();
    private String defaultId = "";

    public ProfileManager() {
        this(AetherPaths.profiles());
    }

    public ProfileManager(Path directory) {
        this.directory = directory;
        load();
    }

    public void load() {
        profiles.clear();
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            Log.warn("Cannot create the profiles directory: " + e.getMessage());
            return;
        }
        try (var stream = Files.list(directory)) {
            for (Path file : stream.filter(p -> p.getFileName().toString().endsWith(".json")).toList()) {
                Json json = JsonFile.read(file);
                if (!json.isObject()) continue;
                if (!"aether-profile".equals(json.get("type").asString(""))) continue;
                Profile profile = Profile.fromJson(json);
                if (profile.id.isBlank()) continue;
                profiles.add(profile);
                if (profile.isDefault) defaultId = profile.id;
            }
        } catch (IOException e) {
            Log.warn("Could not scan profiles: " + e.getMessage());
        }
        profiles.sort(Comparator.comparing(p -> p.name.toLowerCase(Locale.ROOT)));
        if (defaultId.isBlank() && !profiles.isEmpty()) {
            defaultId = profiles.get(0).id;
            profiles.get(0).isDefault = true;
        }
    }

    public List<Profile> all() {
        return List.copyOf(profiles);
    }

    public Optional<Profile> find(String id) {
        return profiles.stream().filter(p -> p.id.equals(id)).findFirst();
    }

    public Profile defaultProfile() {
        return profiles.stream().filter(p -> p.id.equals(defaultId)).findFirst()
                .orElse(profiles.isEmpty() ? null : profiles.get(0));
    }

    public Profile create(String name) {
        Profile profile = Profile.create(uniqueId(Profile.sanitiseId(name)), Profile.sanitiseName(name));
        profiles.add(profile);
        save(profile);
        return profile;
    }

    public Profile duplicate(Profile source, String name) {
        Profile copy = source.copy(uniqueId(Profile.sanitiseId(name)), Profile.sanitiseName(name));
        profiles.add(copy);
        save(copy);
        return copy;
    }

    public void rename(Profile profile, String name) {
        profile.name = Profile.sanitiseName(name);
        save(profile.touch());
    }

    public void save(Profile profile) {
        profile.touch();
        if (profile.isDefault) {
            for (Profile other : profiles) if (other != profile) other.isDefault = false;
            defaultId = profile.id;
        }
        JsonFile.write(directory.resolve(profile.id + ".json"), profile.toJson());
    }

    public void delete(Profile profile) {
        if (profile == null) return;
        profiles.remove(profile);
        try {
            Files.deleteIfExists(directory.resolve(profile.id + ".json"));
        } catch (IOException e) {
            Log.warn("Could not delete profile file: " + e.getMessage());
        }
        if (profile.id.equals(defaultId)) {
            defaultId = profiles.isEmpty() ? "" : profiles.get(0).id;
            if (!profiles.isEmpty()) {
                profiles.get(0).isDefault = true;
                save(profiles.get(0));
            }
        }
    }

    public void setDefault(Profile profile) {
        for (Profile other : profiles) other.isDefault = other == profile;
        defaultId = profile.id;
        save(profile);
    }

    public void reset(Profile profile) {
        profile.modules = Json.object();
        profile.hud = Json.object();
        profile.theme = Json.object();
        profile.glass = Json.object();
        profile.performance = Json.object();
        profile.interfacePrefs = Json.object();
        profile.mods = Json.object();
        profile.language = "en_us";
        save(profile);
    }

    public Path exportProfile(Profile profile, Path target) {
        Path destination = target;
        if (destination == null) {
            destination = AetherPaths.exports().resolve(profile.id + ".aetherprofile.json");
        }
        JsonFile.write(destination, profile.toJson(), false);
        return destination;
    }

    /** Imports a profile file, returning a copy with a fresh id so nothing is overwritten. */
    public Profile importProfile(Path file) {
        try {
            if (!Files.isRegularFile(file)) throw new IllegalArgumentException("File not found");
            if (Files.size(file) > 4 * 1024 * 1024) throw new IllegalArgumentException("Profile file is too large");
            Json json = Json.parse(Files.readString(file));
            if (!"aether-profile".equals(json.get("type").asString(""))) {
                throw new IllegalArgumentException("Not an AETHER profile");
            }
            Profile imported = Profile.fromJson(json);
            imported.id = uniqueId(imported.id + "-imported");
            imported.name = Profile.sanitiseName(imported.name + " (imported)");
            imported.isDefault = false;
            imported.createdAt = System.currentTimeMillis();
            profiles.add(imported);
            save(imported);
            Log.info("Imported profile " + imported.name);
            return imported;
        } catch (IOException | RuntimeException e) {
            throw new IllegalArgumentException("Could not import profile: " + e.getMessage(), e);
        }
    }

    private String uniqueId(String base) {
        String id = Profile.sanitiseId(base);
        String candidate = id;
        int counter = 2;
        while (find(candidate).isPresent()) candidate = id + "-" + counter++;
        return candidate;
    }

    public int size() {
        return profiles.size();
    }
}
