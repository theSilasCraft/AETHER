package dev.aether.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;

/**
 * Single source of truth for every AETHER directory.
 *
 * <p>Layout:</p>
 * <pre>
 *   home/
 *     config/        aether.json, modules.json, profiles/
 *     instances/     one isolated game directory per installation
 *     shared/        versions, libraries, assets and Java runtimes shared by instances
 *     cache/         metadata and icon cache
 *     logs/
 *     downloads/     in-flight download temp files
 *     exports/       profiles, modpacks and reports the user exported
 *     backups/
 * </pre>
 */
public final class AetherPaths {

    private static volatile Path homeOverride;

    private AetherPaths() {
    }

    /** Test hook: redirects every path below a temporary directory. */
    public static synchronized void overrideHome(Path path) {
        homeOverride = path;
    }

    public static synchronized void clearOverride() {
        homeOverride = null;
    }

    public static Path home() {
        Path override = homeOverride;
        if (override != null) return override;
        String property = System.getProperty("aether.home");
        if (property != null && !property.isBlank()) return Paths.get(property);
        String env = System.getenv("AETHER_HOME");
        if (env != null && !env.isBlank()) return Paths.get(env);
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String userHome = System.getProperty("user.home");
        if (os.contains("mac")) return Paths.get(userHome, "Library", "Application Support", "AETHER");
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            if (appData != null && !appData.isBlank()) return Paths.get(appData, "AETHER");
            return Paths.get(userHome, "AppData", "Roaming", "AETHER");
        }
        String xdg = System.getenv("XDG_DATA_HOME");
        if (xdg != null && !xdg.isBlank()) return Paths.get(xdg, "aether");
        return Paths.get(userHome, ".aether");
    }

    public static Path config() {
        return ensure(home().resolve("config"));
    }

    public static Path profiles() {
        return ensure(config().resolve("profiles"));
    }

    public static Path instances() {
        return ensure(home().resolve("instances"));
    }

    public static Path instance(String id) {
        return ensure(instances().resolve(id));
    }

    public static Path shared() {
        return ensure(home().resolve("shared"));
    }

    public static Path versions() {
        return ensure(shared().resolve("versions"));
    }

    public static Path libraries() {
        return ensure(shared().resolve("libraries"));
    }

    public static Path assets() {
        return ensure(shared().resolve("assets"));
    }

    public static Path runtimes() {
        return ensure(shared().resolve("runtimes"));
    }

    public static Path cache() {
        return ensure(home().resolve("cache"));
    }

    public static Path cache(String sub) {
        return ensure(cache().resolve(sub));
    }

    public static Path logs() {
        return ensure(home().resolve("logs"));
    }

    public static Path downloads() {
        return ensure(home().resolve("downloads"));
    }

    public static Path exports() {
        return ensure(home().resolve("exports"));
    }

    public static Path backups() {
        return ensure(home().resolve("backups"));
    }

    public static Path ensure(Path path) {
        try {
            Files.createDirectories(path);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create directory " + path + ": " + e.getMessage(), e);
        }
        return path;
    }

    public static String osName() {
        return System.getProperty("os.name", "Unknown");
    }

    public static String osArch() {
        return System.getProperty("os.arch", "unknown");
    }

    /** Normalised platform token used by Mojang's rule evaluator. */
    public static String platform() {
        String os = osName().toLowerCase(Locale.ROOT);
        if (os.contains("win")) return "windows";
        if (os.contains("mac")) return "osx";
        return "linux";
    }

    public static String archToken() {
        String arch = osArch().toLowerCase(Locale.ROOT);
        if (arch.contains("aarch64") || arch.contains("arm64")) return "arm64";
        if (arch.startsWith("arm") || arch.contains("aarch32")) return "arm32";
        if (arch.contains("64")) return "x86_64";
        return "x86";
    }
}
