package dev.aether.mc.quilt;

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

/** Quilt: v3 meta API with its own launcher profile and libraries. */
public final class QuiltAdapter implements LoaderAdapter {

    private final Http http;

    public QuiltAdapter(Http http) {
        this.http = http;
    }

    @Override
    public LoaderType type() {
        return LoaderType.QUILT;
    }

    @Override
    public List<LoaderVersion> versions(String minecraftVersion) {
        String url = "https://meta.quiltmc.org/v3/versions/loader/" + Http.encodeQuery(minecraftVersion);
        Json json;
        try {
            json = http.cachedJson(url, Duration.ofMinutes(20), java.util.Map.of());
        } catch (Http.HttpException e) {
            throw new InstallException("Quilt loader metadata is unavailable: " + e.getMessage(), e);
        }
        List<LoaderVersion> versions = new ArrayList<>();
        for (Json entry : json.values()) {
            String version = entry.get("loader").get("version").asString("");
            if (version.isBlank()) continue;
            boolean stable = !version.contains("beta") && !version.contains("alpha") && !version.contains("rc");
            versions.add(new LoaderVersion(version, "Quilt " + version, stable, false));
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
        String url = "https://meta.quiltmc.org/v3/versions/loader/" + Http.encodeQuery(mc) + "/"
                + Http.encodeQuery(loaderVersion) + "/profile/json";
        Json profile = http.get(url).json();
        String id = profile.get("id").asString("");
        if (id.isBlank()) throw new InstallException("Quilt returned an invalid loader profile");
        Path dir = AetherPaths.versions().resolve(id);
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new InstallException("Cannot create the Quilt profile directory", e);
        }
        JsonFile.write(dir.resolve(id + ".json"), profile);
        instance.loaderProfileId = id;
        instance.loaderVersion = loaderVersion;
        instance.loader = LoaderType.QUILT;
        Log.info("Installed Quilt " + loaderVersion + " profile for " + mc);
        return id;
    }
}
