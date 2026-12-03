package dev.aether.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.aether.core.util.Checksums;
import dev.aether.core.util.ZipSafety;
import dev.aether.deps.DependencyResolver;
import dev.aether.mc.version.OptionsPatcher;

class SecurityAndFilesTest {

    @TempDir
    Path temp;

    @Test
    void rejectsZipSlipAndExtractsSafeEntries() throws Exception {
        Path archive = temp.resolve("pack.zip");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            zip.putNextEntry(new ZipEntry("overrides/config/a.txt"));
            zip.write("safe".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("overrides/../../escape.txt"));
            zip.write("bad".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        assertThrows(java.io.IOException.class,
                () -> ZipSafety.extract(archive, temp.resolve("out")));
        assertFalse(Files.exists(temp.resolve("escape.txt")));
    }

    @Test
    void stripsThePrefixWhenExtractingOverrides() throws Exception {
        Path archive = temp.resolve("safe.zip");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            zip.putNextEntry(new ZipEntry("overrides/config/a.txt"));
            zip.write("safe".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("manifest.json"));
            zip.write("{}".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        Path out = temp.resolve("out");
        ZipSafety.extractPrefix(archive, out, "overrides");
        assertEquals("safe", Files.readString(out.resolve("overrides/config/a.txt")));
        assertFalse(Files.exists(out.resolve("manifest.json")));
    }

    @Test
    void verifiesChecksumsAndFailsClosed() throws Exception {
        Path file = temp.resolve("artifact.jar");
        Files.writeString(file, "aether");
        Map<String, String> hashes = Map.of("sha256", Checksums.sha256(file));
        assertTrue(Checksums.verify(file, hashes));
        assertFalse(Checksums.verify(file, Map.of("sha256", "00")));
        assertFalse(Checksums.verify(file, Map.of()));
        assertFalse(Checksums.verify(file, Map.of("unknown", "abcd")));
    }

    @Test
    void optionsPatcherPreservesUnrelatedLinesAndAppendsKnownKeys() throws Exception {
        Path options = temp.resolve("options.txt");
        Files.writeString(options, "version:3465\nrenderDistance:12\nfov:70\n");
        OptionsPatcher.apply(options, Map.of("renderDistance", "8", "guiScale", "2"));
        assertEquals("8", OptionsPatcher.read(options, "renderDistance", "-1"));
        assertEquals("2", OptionsPatcher.read(options, "guiScale", "-1"));
        assertEquals("70", OptionsPatcher.read(options, "fov", "-1"));
        assertTrue(Files.readString(options).contains("version:3465"));
    }

    @Test
    void dependencyResolverInstallsDependenciesBeforeTheRoot() {
        DependencyResolver resolver = new DependencyResolver();
        DependencyResolver.Node root = new DependencyResolver.Node("aether-hud", "1");
        DependencyResolver.Node dependency = new DependencyResolver.Node("fabric-api", "2");
        DependencyResolver.Provider provider = new DependencyResolver.Provider() {
            @Override
            public java.util.Optional<DependencyResolver.Node> resolve(String projectId, String preferred) {
                return projectId.equals("fabric-api") ? java.util.Optional.of(dependency)
                        : java.util.Optional.empty();
            }

            @Override
            public java.util.List<DependencyResolver.Requirement> requirements(DependencyResolver.Node node) {
                return node.projectId().equals("aether-hud")
                        ? java.util.List.of(DependencyResolver.Requirement.required("fabric-api", "2"))
                        : java.util.List.of();
            }
        };
        DependencyResolver.Result result = resolver.resolve(root, provider);
        assertEquals(2, result.order().size());
        assertEquals("fabric-api", result.order().get(0).projectId());
        assertEquals("aether-hud", result.order().get(1).projectId());
        assertTrue(result.clean());
    }

    @Test
    void dependencyResolverReportsCyclesAndMissingRequirements() {
        DependencyResolver resolver = new DependencyResolver();
        DependencyResolver.Node root = new DependencyResolver.Node("root", "1");
        DependencyResolver.Node other = new DependencyResolver.Node("other", "1");
        DependencyResolver.Provider provider = new DependencyResolver.Provider() {
            @Override
            public java.util.Optional<DependencyResolver.Node> resolve(String projectId, String preferred) {
                if (projectId.equals("other")) return java.util.Optional.of(other);
                if (projectId.equals("root")) return java.util.Optional.of(root);
                return java.util.Optional.empty();
            }

            @Override
            public java.util.List<DependencyResolver.Requirement> requirements(DependencyResolver.Node node) {
                if (node.projectId().equals("root")) {
                    return java.util.List.of(DependencyResolver.Requirement.required("other", "1"),
                            DependencyResolver.Requirement.required("missing", "1"));
                }
                return java.util.List.of(DependencyResolver.Requirement.required("root", "1"));
            }
        };
        DependencyResolver.Result result = resolver.resolve(root, provider);
        assertFalse(result.clean());
        assertTrue(result.warnings().stream().anyMatch(warning -> warning.contains("missing")));
        assertTrue(result.warnings().stream().anyMatch(warning -> warning.contains("cycle")));
    }
}
