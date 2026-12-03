package dev.aether.mc.neoforge;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.aether.core.AetherPaths;
import dev.aether.core.instance.Instance;
import dev.aether.core.mc.LoaderType;
import dev.aether.mc.vanilla.InstallException;
import dev.aether.mc.vanilla.InstallerRunner;
import dev.aether.mc.vanilla.LoaderAdapter;
import dev.aether.mc.version.JavaRuntime;
import dev.aether.net.Http;

/**
 * NeoForge publishes Maven metadata and an official installer. Version numbers encode the
 * Minecraft minor/patch (21.1.x → 1.21.1); 1.20.1 is served by Forge, not NeoForge.
 */
public final class NeoForgeAdapter implements LoaderAdapter {

    private static final String METADATA =
            "https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml";
    private final Http http;

    public NeoForgeAdapter(Http http) {
        this.http = http;
    }

    @Override
    public LoaderType type() {
        return LoaderType.NEOFORGE;
    }

    private String expectedPrefix(String minecraftVersion) {
        String base = dev.aether.core.util.MinecraftVersion.base(minecraftVersion);
        String[] parts = base.split("\\.");
        if (parts.length < 2) return "";
        String minor = parts[1];
        String patch = parts.length > 2 ? parts[2] : "0";
        return minor + "." + patch + ".";
    }

    @Override
    public List<LoaderVersion> versions(String minecraftVersion) {
        if (minecraftVersion.equals("1.20.1")) {
            throw new InstallException("NeoForge does not support 1.20.1 — use Forge for that version");
        }
        String prefix = expectedPrefix(minecraftVersion);
        String xml;
        try {
            xml = http.get(METADATA).body();
        } catch (Http.HttpException e) {
            throw new InstallException("NeoForge metadata is unavailable: " + e.getMessage(), e);
        }
        Matcher matcher = Pattern.compile("<version>([^<]+)</version>").matcher(xml);
        List<LoaderVersion> versions = new ArrayList<>();
        while (matcher.find()) {
            String version = matcher.group(1);
            if (!version.startsWith(prefix)) continue;
            if (version.contains("-beta") || version.contains("alpha")) continue;
            versions.add(new LoaderVersion(version, "NeoForge " + version, true, false));
        }
        versions.sort((a, b) -> dev.aether.core.util.MinecraftVersion.compare(b.version(), a.version()));
        if (versions.isEmpty()) {
            throw new InstallException("NeoForge has no published build for Minecraft " + minecraftVersion);
        }
        LoaderVersion best = versions.get(0);
        versions.set(0, new LoaderVersion(best.version(), best.label(), true, true));
        return versions;
    }

    @Override
    public String install(Instance instance, String loaderVersion, JavaRuntime.Runtime runtime) {
        String url = "https://maven.neoforged.net/releases/net/neoforged/neoforge/" + loaderVersion
                + "/neoforge-" + loaderVersion + "-installer.jar";
        Path installer = AetherPaths.cache("installers").resolve("neoforge-" + loaderVersion + "-installer.jar");
        if (!Files.isRegularFile(installer)) {
            Path part = installer.resolveSibling(installer.getFileName() + ".part");
            try {
                Files.createDirectories(installer.getParent());
                Files.write(part, http.bytes(url, java.util.Map.of()));
                String published = new String(http.bytes(url + ".sha1", java.util.Map.of()),
                        java.nio.charset.StandardCharsets.UTF_8).trim();
                String expected = published.split("\\s+")[0];
                String actual = dev.aether.core.util.Checksums.sha1(part);
                if (expected.isBlank() || !actual.equalsIgnoreCase(expected)) {
                    Files.deleteIfExists(part);
                    throw new InstallException("The NeoForge installer failed its SHA-1 verification");
                }
                Files.move(part, installer, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (java.io.IOException e) {
                throw new InstallException("Could not store the NeoForge installer: " + e.getMessage(), e);
            }
        }
        InstallerRunner.run(installer, runtime, null);
        String profile = InstallerRunner.findProfileId("neoforge-" + loaderVersion);
        instance.loaderProfileId = profile;
        instance.loaderVersion = loaderVersion;
        instance.loader = LoaderType.NEOFORGE;
        return profile;
    }
}
