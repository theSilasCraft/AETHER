package dev.aether.mc.version;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import dev.aether.core.AetherPaths;
import dev.aether.core.Log;

/**
 * Discovers installed Java runtimes and reports their major version. Minecraft 1.7.10–1.16.5
 * require Java 8; 1.17+ require 17; 1.20.5+ require 21. AETHER never pretends a runtime works
 * for a version it cannot run.
 */
public final class JavaRuntime {

    public record Runtime(String path, int major, String vendor, String rawVersion) {
        public String display() {
            return "Java " + major + (vendor.isBlank() ? "" : " · " + vendor);
        }
    }

    private JavaRuntime() {
    }

    public static List<Runtime> discover() {
        Set<Path> candidates = new LinkedHashSet<>();
        String javaHome = System.getenv("JAVA_HOME");
        if (javaHome != null && !javaHome.isBlank()) {
            candidates.add(Path.of(javaHome, "bin", executable()));
        }
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            for (String dir : pathEnv.split(java.io.File.pathSeparator)) {
                if (dir.isBlank()) continue;
                Path candidate = Path.of(dir, executable());
                if (Files.isExecutable(candidate)) candidates.add(candidate);
            }
        }
        Path managed = AetherPaths.runtimes();
        if (Files.isDirectory(managed)) {
            try (var stream = Files.list(managed)) {
                for (Path dir : stream.toList()) {
                    Path candidate = dir.resolve("bin").resolve(executable());
                    if (Files.isExecutable(candidate)) candidates.add(candidate);
                }
            } catch (IOException ignored) {
                // optional
            }
        }
        List<Path> roots = List.of(
                Path.of("/Library/Java/JavaVirtualMachines"),
                Path.of("/usr/lib/jvm"),
                Path.of(System.getProperty("user.home"), ".jdks"),
                Path.of(System.getProperty("user.home"), ".sdkman", "candidates", "java"));
        for (Path root : roots) {
            if (!Files.isDirectory(root)) continue;
            try (var stream = Files.list(root)) {
                for (Path dir : stream.toList()) {
                    Path candidate = dir.resolve("Contents").resolve("Home").resolve("bin").resolve(executable());
                    if (!Files.isExecutable(candidate)) candidate = dir.resolve("bin").resolve(executable());
                    if (Files.isExecutable(candidate)) candidates.add(candidate);
                }
            } catch (IOException ignored) {
                // optional
            }
        }
        List<Runtime> runtimes = new ArrayList<>();
        for (Path candidate : candidates) {
            Runtime runtime = probe(candidate);
            if (runtime != null) runtimes.add(runtime);
        }
        return runtimes;
    }

    public static Runtime probe(Path javaExecutable) {
        if (javaExecutable == null || !Files.isExecutable(javaExecutable)) return null;
        try {
            Process process = new ProcessBuilder(javaExecutable.toString(), "-XshowSettings:properties", "-version")
                    .redirectErrorStream(true)
                    .start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            process.waitFor(8, TimeUnit.SECONDS);
            String version = "";
            String vendor = "";
            for (String line : output.split("\n")) {
                String trimmed = line.trim();
                if (trimmed.startsWith("java.specification.version =")) {
                    version = trimmed.substring(trimmed.indexOf('=') + 1).trim();
                } else if (trimmed.startsWith("java.vendor =")) {
                    vendor = trimmed.substring(trimmed.indexOf('=') + 1).trim();
                }
            }
            int major = parseMajor(version);
            if (major <= 0) return null;
            return new Runtime(javaExecutable.toAbsolutePath().toString(), major, vendor, version);
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            return null;
        }
    }

    public static int parseMajor(String version) {
        if (version == null || version.isBlank()) return 0;
        try {
            if (version.startsWith("1.")) {
                return Integer.parseInt(version.substring(2, Math.min(3, version.length())));
            }
            int dot = version.indexOf('.');
            String major = dot > 0 ? version.substring(0, dot) : version;
            return Integer.parseInt(major.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static int requiredMajor(String minecraftVersion) {
        if (minecraftVersion == null) return 21;
        int[] segments = new int[3];
        String base = dev.aether.core.util.MinecraftVersion.base(minecraftVersion);
        String[] parts = base.split("\\.");
        for (int i = 0; i < Math.min(3, parts.length); i++) {
            try {
                segments[i] = Integer.parseInt(parts[i].replaceAll("[^0-9]", ""));
            } catch (NumberFormatException ignored) {
                segments[i] = 0;
            }
        }
        if (segments[0] > 1) return 21;
        if (segments[1] > 20 || (segments[1] == 20 && segments[2] >= 5)) return 21;
        if (segments[1] >= 18) return 17;
        if (segments[1] == 17) return 16;
        return 8;
    }

    public static String executable() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win") ? "java.exe" : "java";
    }

    /** Picks the best runtime: exact required major, else the closest higher major. */
    public static Runtime bestFor(String minecraftVersion, List<Runtime> runtimes) {
        int required = requiredMajor(minecraftVersion);
        Runtime best = null;
        for (Runtime runtime : runtimes) {
            if (runtime.major() < required) continue;
            if (best == null || runtime.major() < best.major()) best = runtime;
        }
        if (best == null) Log.warn("No Java " + required + "+ runtime found for Minecraft " + minecraftVersion);
        return best;
    }
}
