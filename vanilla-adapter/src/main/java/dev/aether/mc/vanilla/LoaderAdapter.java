package dev.aether.mc.vanilla;

import java.util.List;

import dev.aether.core.instance.Instance;
import dev.aether.core.mc.LoaderType;
import dev.aether.mc.version.JavaRuntime;

/**
 * Contract every loader integration implements. Adapters never share a compiled binary:
 * each writes its own version profile and libraries for the selected Minecraft version.
 */
public interface LoaderAdapter {

    LoaderType type();

    /** Loader builds available for a Minecraft version, newest first. */
    List<LoaderVersion> versions(String minecraftVersion);

    /**
     * Installs the loader profile into the shared versions directory and updates the
     * instance. Returns the profile id that {@code VanillaInstaller} can resolve.
     */
    String install(Instance instance, String loaderVersion, JavaRuntime.Runtime java);

    record LoaderVersion(String version, String label, boolean stable, boolean recommended) {
        public static LoaderVersion of(String version, String label, boolean stable) {
            return new LoaderVersion(version, label, stable, false);
        }
    }
}
