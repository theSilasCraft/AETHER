package dev.aether.mc.fabric;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import dev.aether.core.AetherPaths;
import dev.aether.core.Log;
import dev.aether.core.instance.Instance;
import dev.aether.core.json.Json;
import dev.aether.core.json.JsonFile;
import dev.aether.core.mc.LoaderType;
import dev.aether.mc.vanilla.InstallException;
import dev.aether.mc.vanilla.LoaderAdapter;
import dev.aether.mc.version.JavaRuntime;
import dev.aether.net.Http;

/** Fabric: official meta API, official launcher profile, official maven libraries. */
public final class FabricAdapter implements LoaderAdapter {

    private static final String META = "https://meta.fabricmc.net/v2/versions/loader/";
    private final Http http;

    public FabricAdapter(Http http) {
        this.http = http;
    }

    @Override
    public LoaderType type() {
        return LoaderType.FABRIC;
    }

    @Override
    public List<LoaderVersion> versions(String minecraftVersion) {
        Json json;
        try {
            json = http.cachedJson(META + Http.encodeQuery(minecraftVersion), Duration.ofMinutes(20), java.util.Map.of());
        } catch (Http.HttpException e) {
            throw new InstallException("Fabric loader metadata is unavailable: " + e.getMessage(), e);
        }
        List<LoaderVersion> versions = new ArrayList<>();
        for (Json entry : json.values()) {
            Json loader = entry.get("loader");
            String version = loader.get("version").asString("");
            if (version.isBlank()) continue;
            boolean stable = loader.get("stable").asBoolean(true);
            versions.add(new LoaderVersion(version, "Fabric " + version, stable, false));
        }
        if (!versions.isEmpty()) {
            LoaderVersion first = versions.get(0);
            versions.set(0, new LoaderVersion(first.version(), first.label(), first.stable(), true));
        }
        return versions;
    }

    @Override
    public String install(Instance instance, String loaderVersion, JavaRuntime.Runtime java) {
        String mc = instance.mcVersion;
        String url = "https://meta.fabricmc.net/v2/versions/loader/" + Http.encodeQuery(mc) + "/"
                + Http.encodeQuery(loaderVersion) + "/profile/json";
        Json profile = http.get(url).json();
        String id = profile.get("id").asString("");
        if (id.isBlank()) throw new InstallException("Fabric returned an invalid loader profile");
        Path dir = AetherPaths.versions().resolve(id);
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new InstallException("Cannot create the Fabric profile directory", e);
        }
        JsonFile.write(dir.resolve(id + ".json"), profile);
        instance.loaderProfileId = id;
        instance.loaderVersion = loaderVersion;
        instance.loader = LoaderType.FABRIC;
        Log.info("Installed Fabric " + loaderVersion + " profile for " + mc);
        return id;
    }
}
