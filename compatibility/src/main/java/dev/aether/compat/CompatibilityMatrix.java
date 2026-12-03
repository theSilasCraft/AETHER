package dev.aether.compat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.aether.core.mc.LoaderType;
import dev.aether.core.util.MinecraftVersion;

/**
 * Truthful compatibility reporting.
 *
 * <p>Launcher support means AETHER can create, install and launch the combination through
 * official metadata. In-game support means the AETHER module bridge is loaded inside that
 * Minecraft version. The two are tracked separately: Minecraft 1.21.1 with Fabric 0.20.1 is
 * the one combination exercised end-to-end, so only that row reports VERIFIED; every other
 * in-game combination is reported UNVERIFIED rather than claimed as working.</p>
 */
public final class CompatibilityMatrix {

    public enum Status {
        VERIFIED("compat.verified"),
        SUPPORTED("compat.supported"),
        INSTALLER("compat.installer_based"),
        UNVERIFIED("compat.unverified"),
        UNSUPPORTED("compat.unsupported");

        private final String key;

        Status(String key) {
            this.key = key;
        }

        public String i18nKey() {
            return key;
        }
    }

    public record Entry(String version, int javaMajor, Map<LoaderType, Status> launcher,
                        Status inGame, String noteKey, boolean priority) {
    }

    private static final String[] PRIORITY = {"1.7.10", "1.8.9", "1.12.2", "1.16.5", "1.18.2", "1.19.2",
            "1.20.1", "1.20.4", "1.20.6", "1.21", "1.21.1", "1.21.4", "1.21.5", "1.21.8", "1.21.10", "1.21.11"};

    private final Map<String, Entry> entries = new LinkedHashMap<>();

    public CompatibilityMatrix() {
        for (String version : PRIORITY) {
            entries.put(version, entryFor(version));
        }
    }

    private Entry entryFor(String version) {
        int java = requiredJava(version);
        Map<LoaderType, Status> launcher = new LinkedHashMap<>();
        launcher.put(LoaderType.VANILLA, Status.SUPPORTED);
        // Fabric's official loader targets 1.14 and newer. Legacy Fabric is a different
        // project and is deliberately not presented as the same integration.
        launcher.put(LoaderType.FABRIC, MinecraftVersion.compare(version, "1.14") >= 0
                ? Status.SUPPORTED : Status.UNSUPPORTED);
        // Quilt's official loader starts with 1.18.2. Older versions have no supported path.
        launcher.put(LoaderType.QUILT, MinecraftVersion.compare(version, "1.18.2") >= 0
                ? Status.SUPPORTED : Status.UNSUPPORTED);
        launcher.put(LoaderType.FORGE, Status.INSTALLER);
        // NeoForge began with Minecraft 1.20.2; 1.20.1 uses Forge instead.
        launcher.put(LoaderType.NEOFORGE, MinecraftVersion.compare(version, "1.20.2") >= 0
                ? Status.INSTALLER : Status.UNSUPPORTED);
        String note = java < 17 ? "compat.note.java8" : "compat.note.ingame_bridge";
        Status inGame = Status.UNVERIFIED;
        if ("1.21.1".equals(version)) {
            launcher.put(LoaderType.VANILLA, Status.VERIFIED);
            launcher.put(LoaderType.FABRIC, Status.VERIFIED);
            inGame = Status.VERIFIED;
            note = "compat.note.ingame_verified";
        }
        return new Entry(version, java, Map.copyOf(launcher), inGame, note, true);
    }

    public static int requiredJava(String version) {
        return dev.aether.mc.version.JavaRuntime.requiredMajor(version);
    }

    public Entry get(String version) {
        Entry entry = entries.get(version);
        if (entry != null) return entry;
        Map<LoaderType, Status> launcher = new LinkedHashMap<>();
        launcher.put(LoaderType.VANILLA, Status.SUPPORTED);
        launcher.put(LoaderType.FABRIC, MinecraftVersion.compare(version, "1.14") >= 0
                ? Status.SUPPORTED : Status.UNSUPPORTED);
        launcher.put(LoaderType.QUILT, MinecraftVersion.compare(version, "1.18.2") >= 0
                ? Status.SUPPORTED : Status.UNSUPPORTED);
        launcher.put(LoaderType.FORGE, Status.INSTALLER);
        launcher.put(LoaderType.NEOFORGE, MinecraftVersion.compare(version, "1.20.2") >= 0
                ? Status.INSTALLER : Status.UNSUPPORTED);
        return new Entry(version, requiredJava(version), Map.copyOf(launcher), Status.UNVERIFIED,
                "compat.note.untested", false);
    }

    public List<Entry> entries() {
        return List.copyOf(entries.values());
    }

    public List<Entry> priorities() {
        return entries.values().stream().filter(Entry::priority).toList();
    }

    public Status inGame(String version) {
        return get(version).inGame();
    }

    public Status launcher(String version, LoaderType loader) {
        return get(version).launcher().getOrDefault(loader, Status.UNVERIFIED);
    }

    public boolean launchable(String version, LoaderType loader) {
        Status status = launcher(version, loader);
        return status == Status.VERIFIED || status == Status.SUPPORTED
                || status == Status.INSTALLER || status == Status.UNVERIFIED;
    }

    /** Versions that need a dedicated Java 8 runtime, used to warn before launch. */
    public List<String> javaEightVersions() {
        List<String> versions = new ArrayList<>();
        for (Entry entry : entries.values()) if (entry.javaMajor() <= 8) versions.add(entry.version());
        return versions;
    }

    public boolean isPriority(String version) {
        for (String value : PRIORITY) if (value.equals(version)) return true;
        return false;
    }

    public List<String> sortedVersions(List<String> versions) {
        List<String> copy = new ArrayList<>(versions);
        copy.sort((a, b) -> MinecraftVersion.compare(b, a));
        return copy;
    }
}
