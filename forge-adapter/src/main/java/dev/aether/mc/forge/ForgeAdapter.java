package dev.aether.mc.forge;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.aether.core.AetherPaths;
import dev.aether.core.instance.Instance;
import dev.aether.core.json.Json;
import dev.aether.core.mc.LoaderType;
import dev.aether.mc.vanilla.InstallException;
import dev.aether.mc.vanilla.InstallerRunner;
import dev.aether.mc.vanilla.LoaderAdapter;
import dev.aether.mc.version.JavaRuntime;
import dev.aether.net.Http;

/**
 * Forge has no launcher profile API; the official installer is the supported path. AETHER
 * downloads it from the Forge maven, runs it headlessly against the shared directory and
 * then launches the profile it produced. Installation requires Java and network access.
 */
public final class ForgeAdapter implements LoaderAdapter {

    private static final String PROMOTIONS =
            "https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json";
    private final Http http;

    public ForgeAdapter(Http http) {
        this.http = http;
    }

    @Override
    public LoaderType type() {
        return LoaderType.FORGE;
    }

    @Override
    public List<LoaderVersion> versions(String minecraftVersion) {
        Json json;
        try {
            json = http.cachedJson(PROMOTIONS, Duration.ofHours(6), Map.of());
        } catch (Http.HttpException e) {
            throw new InstallException("Forge promotions are unavailable: " + e.getMessage(), e);
        }
        Json promos = json.get("promos");
        Map<String, String> unique = new LinkedHashMap<>();
        String recommended = promos.get(minecraftVersion + "-recommended").asString("");
        String latest = promos.get(minecraftVersion + "-latest").asString("");
        if (!recommended.isBlank()) unique.put(recommended, "Forge " + recommended + " (recommended)");
        if (!latest.isBlank() && !latest.equals(recommended)) unique.put(latest, "Forge " + latest);
        List<LoaderVersion> versions = new ArrayList<>();
        for (Map.Entry<String, String> entry : unique.entrySet()) {
            versions.add(new LoaderVersion(entry.getKey(), entry.getValue(), true,
                    entry.getKey().equals(recommended)));
        }
        if (versions.isEmpty()) {
            throw new InstallException("Forge has no published build for Minecraft " + minecraftVersion);
        }
        return versions;
    }

    @Override
    public String install(Instance instance, String loaderVersion, JavaRuntime.Runtime java) {
        String mc = instance.mcVersion;
        String full = mc + "-" + loaderVersion;
        String url = "https://maven.minecraftforge.net/net/minecraftforge/forge/" + full
                + "/forge-" + full + "-installer.jar";
        Path installer = AetherPaths.cache("installers").resolve("forge-" + full + "-installer.jar");
        if (!Files.isRegularFile(installer)) {
            Path part = installer.resolveSibling(installer.getFileName() + ".part");
            try {
                Files.createDirectories(installer.getParent());
                Files.write(part, http.bytes(url, Map.of()));
                String published = new String(http.bytes(url + ".sha1", Map.of()),
                        StandardCharsets.UTF_8).trim();
                String expected = published.split("\\s+")[0];
                String actual = dev.aether.core.util.Checksums.sha1(part);
                if (expected.isBlank() || !actual.equalsIgnoreCase(expected)) {
                    Files.deleteIfExists(part);
                    throw new InstallException("The Forge installer failed its SHA-1 verification");
                }
                Files.move(part, installer, StandardCopyOption.REPLACE_EXISTING);
            } catch (java.io.IOException e) {
                throw new InstallException("Could not store the Forge installer: " + e.getMessage(), e);
            }
        }
        InstallerRunner.run(installer, java, null);
        String profile = InstallerRunner.findProfileId(full);
        instance.loaderProfileId = profile;
        instance.loaderVersion = loaderVersion;
        instance.loader = LoaderType.FORGE;
        return profile;
    }
}
