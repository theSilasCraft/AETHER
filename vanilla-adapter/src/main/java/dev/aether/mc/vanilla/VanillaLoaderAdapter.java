package dev.aether.mc.vanilla;

import java.util.List;

import dev.aether.core.instance.Instance;
import dev.aether.core.mc.LoaderType;
import dev.aether.mc.version.JavaRuntime;

/** Vanilla Java Edition: no loader profile, the version id itself is launched. */
public final class VanillaLoaderAdapter implements LoaderAdapter {

    @Override
    public LoaderType type() {
        return LoaderType.VANILLA;
    }

    @Override
    public List<LoaderVersion> versions(String minecraftVersion) {
        return List.of(new LoaderVersion("vanilla", "Vanilla", true, true));
    }

    @Override
    public String install(Instance instance, String loaderVersion, JavaRuntime.Runtime java) {
        instance.loaderVersion = "";
        instance.loaderProfileId = "";
        return instance.mcVersion;
    }
}
