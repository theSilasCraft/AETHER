package dev.aether.core.util;

import java.util.Locale;

import dev.aether.core.mc.LoaderType;

/** Describes the runtime a module or the in-game bridge is asked to support. */
public record CompatContext(String minecraftVersion, LoaderType loader, boolean inGame) {

    public CompatContext {
        if (loader == null) loader = LoaderType.VANILLA;
    }

    public static CompatContext launcher(String minecraftVersion, LoaderType loader) {
        return new CompatContext(minecraftVersion, loader, false);
    }

    public static CompatContext ingame(String minecraftVersion, LoaderType loader) {
        return new CompatContext(minecraftVersion, loader, true);
    }

    public int major() {
        return MinecraftVersion.major(minecraftVersion);
    }

    public int minor() {
        return MinecraftVersion.minor(minecraftVersion);
    }

    public int patch() {
        return MinecraftVersion.patch(minecraftVersion);
    }

    public boolean atLeast(String version) {
        return MinecraftVersion.compare(minecraftVersion, version) >= 0;
    }

    public boolean olderThan(String version) {
        return MinecraftVersion.compare(minecraftVersion, version) < 0;
    }

    public boolean hasLoader() {
        return loader != LoaderType.VANILLA;
    }

    public String describe() {
        return minecraftVersion + " / " + loader.displayName() + (inGame ? " (in-game)" : " (launcher)");
    }

    @Override
    public String toString() {
        return describe() + " [" + minecraftVersion.toLowerCase(Locale.ROOT) + "]";
    }
}
