package dev.aether.launcher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.aether.auth.AccountStore;
import dev.aether.auth.MicrosoftAuth;
import dev.aether.core.AetherPaths;
import dev.aether.core.Log;
import dev.aether.core.instance.Instance;
import dev.aether.core.json.JsonFile;
import dev.aether.core.mc.LoaderType;
import dev.aether.mc.version.JavaRuntime;
import dev.aether.mc.version.OptionsPatcher;
import dev.aether.mc.vanilla.GameLauncher;
import dev.aether.mc.vanilla.InstallException;
import dev.aether.mc.vanilla.InstallPlan;
import dev.aether.mc.vanilla.LoaderAdapter;
import dev.aether.mc.vanilla.VanillaInstaller;

/** Turns a stored instance into a verified installation and a running Minecraft process. */
public final class LaunchService {

    @FunctionalInterface
    public interface Progress {
        void stage(String key, int done, int total);
    }

    private final AetherApp app;
    private final List<LoaderAdapter> adapters = new ArrayList<>();

    public LaunchService(AetherApp app) {
        this.app = app;
        adapters.add(new dev.aether.mc.vanilla.VanillaLoaderAdapter());
        adapters.add(new dev.aether.mc.fabric.FabricAdapter(app.http));
        adapters.add(new dev.aether.mc.quilt.QuiltAdapter(app.http));
        adapters.add(new dev.aether.mc.forge.ForgeAdapter(app.http));
        adapters.add(new dev.aether.mc.neoforge.NeoForgeAdapter(app.http));
    }

    public LoaderAdapter adapter(LoaderType type) {
        for (LoaderAdapter adapter : adapters) if (adapter.type() == type) return adapter;
        return adapters.get(0);
    }

    public List<LoaderAdapter> adapters() {
        return List.copyOf(adapters);
    }

    public List<LoaderAdapter.LoaderVersion> loaderVersions(Instance instance) {
        return adapter(instance.loader).versions(instance.mcVersion);
    }

    /**
     * Ensures the whole installation exists. {@code force} re-verifies every file and is the
     * Repair action; otherwise a completed marker lets launch skip the expensive scan.
     */
    public void install(Instance instance, boolean force, Progress progress) {
        Path marker = instance.directory().resolve("aether-install.json");
        String expected = instance.mcVersion + "|" + instance.loader.id() + "|" + instance.loaderVersion
                + "|" + instance.loaderProfileId;
        boolean complete = !force && Files.isRegularFile(marker)
                && expected.equals(JsonFile.read(marker).get("key").asString(""));
        if (complete && installationLooksSane(instance)) {
            progress.stage("launch.ready", 1, 1);
            applyGameOptions(instance);
            return;
        }
        JavaRuntime.Runtime java = runtimeFor(instance, JavaRuntime.requiredMajor(instance.mcVersion));
        progress.stage("launch.loader", 0, 3);
        installLoaderProfile(instance, java);
        progress.stage("launch.files", 1, 3);
        try {
            VanillaInstaller.Result result = app.installer.install(instance, (stage, done, total) ->
                    progress.stage("launch." + stage, done, total));
            app.instances.update(instance);
            JsonFile.write(marker, dev.aether.core.json.Json.object()
                    .put("key", instance.mcVersion + "|" + instance.loader.id() + "|"
                            + instance.loaderVersion + "|" + instance.loaderProfileId)
                    .put("profile", instance.loaderProfileId)
                    .put("installedAt", System.currentTimeMillis())
                    .put("estimatedBytes", result.bytes()));
            applyGameOptions(instance);
            progress.stage("launch.ready", 3, 3);
            Log.info("Installation ready for " + instance.id);
        } catch (RuntimeException e) {
            throw e;
        }
    }

    private boolean installationLooksSane(Instance instance) {
        String profile = instance.loaderProfileId == null || instance.loaderProfileId.isBlank()
                ? instance.mcVersion : instance.loaderProfileId;
        Path json = AetherPaths.versions().resolve(profile).resolve(profile + ".json");
        Path client = AetherPaths.versions().resolve(instance.mcVersion).resolve(instance.mcVersion + ".jar");
        return Files.isRegularFile(json) && Files.isRegularFile(client);
    }

    private void installLoaderProfile(Instance instance, JavaRuntime.Runtime java) {
        if (instance.loader == LoaderType.VANILLA) return;
        String profile = instance.loaderProfileId;
        Path json = profile == null || profile.isBlank() ? null
                : AetherPaths.versions().resolve(profile).resolve(profile + ".json");
        boolean missing = json == null || !Files.isRegularFile(json);
        if (missing) {
            if (instance.loaderVersion == null || instance.loaderVersion.isBlank()) {
                List<LoaderAdapter.LoaderVersion> versions = adapter(instance.loader).versions(instance.mcVersion);
                if (versions.isEmpty()) {
                    throw new InstallException("No " + instance.loader.displayName()
                            + " build exists for Minecraft " + instance.mcVersion);
                }
                instance.loaderVersion = versions.get(0).version();
            }
            adapter(instance.loader).install(instance, instance.loaderVersion, java);
            app.instances.update(instance);
        }
    }

    public JavaRuntime.Runtime runtimeFor(Instance instance, int requiredMajor) {
        if (instance.javaPath != null && !instance.javaPath.isBlank()) {
            JavaRuntime.Runtime custom = JavaRuntime.probe(Path.of(instance.javaPath));
            if (custom != null && custom.major() >= requiredMajor) return custom;
        }
        if (app.config.javaPath != null && !app.config.javaPath.isBlank()) {
            JavaRuntime.Runtime custom = JavaRuntime.probe(Path.of(app.config.javaPath));
            if (custom != null && custom.major() >= requiredMajor) return custom;
        }
        List<JavaRuntime.Runtime> runtimes = app.ensureJavaRuntimes();
        JavaRuntime.Runtime best = null;
        for (JavaRuntime.Runtime runtime : runtimes) {
            if (runtime.major() < requiredMajor) continue;
            if (best == null || runtime.major() < best.major()) best = runtime;
        }
        if (best == null) {
            throw new InstallException("Minecraft " + instance.mcVersion + " requires Java " + requiredMajor
                    + " or newer. Install a matching Java runtime or set its path in Settings → Launcher.");
        }
        return best;
    }

    public GameLauncher.GameProcess start(Instance instance, java.util.function.Consumer<String> output,
                                          java.util.function.Consumer<Integer> exit) {
        InstallPlan plan = app.installer.plan(instance);
        JavaRuntime.Runtime java = runtimeFor(instance, plan.requiredJavaMajor);
        GameLauncher.Credentials credentials = credentials(instance);
        String jvm = (app.config.jvmArgs + " " + nullToEmpty(instance.jvmArgs)).trim();
        String gameArgs = (app.config.gameArgs + " " + nullToEmpty(instance.gameArgs)).trim();
        GameLauncher.Command command = app.gameLauncher.build(instance, plan, credentials, java, jvm, gameArgs);
        long startedAt = System.currentTimeMillis();
        return app.gameLauncher.launch(command, output, code -> {
            app.instances.markPlayed(instance.id, (System.currentTimeMillis() - startedAt) / 1000);
            if (exit != null) exit.accept(code);
        });
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    public GameLauncher.Credentials credentials(Instance instance) {
        AccountStore.Account account = app.accounts.selected();
        if (account == null) {
            return GameLauncher.Credentials.offline(app.config.offlineName);
        }
        if (account.expired() && account.refreshToken != null && !account.refreshToken.isBlank()
                && app.config.microsoftClientId != null && !app.config.microsoftClientId.isBlank()) {
            try {
                MicrosoftAuth.Session session = app.auth.refresh(app.config.microsoftClientId,
                        account.refreshToken);
                AccountStore.Account refreshed = app.accounts.add(session);
                app.config.selectedAccount = refreshed.id;
                app.configStore.saveSoon();
                account = refreshed;
            } catch (RuntimeException e) {
                throw new InstallException("Your Microsoft session expired and could not be refreshed. "
                        + "Sign in again under Account. (" + e.getMessage() + ")");
            }
        }
        if (account.expired()) {
            throw new InstallException("Your Microsoft session expired. Sign in again under Account.");
        }
        return new GameLauncher.Credentials(account.name, account.id, account.accessToken,
                "msa", account.xuid == null ? "" : account.xuid);
    }

    public void applyGameOptions(Instance instance) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("renderDistance", Integer.toString(app.config.gameRenderDistance));
        values.put("simulationDistance", Integer.toString(app.config.gameSimulationDistance));
        values.put("maxFps", Integer.toString(app.config.gameMaxFramerate));
        values.put("enableVsync", Boolean.toString(app.config.gameVsync));
        values.put("graphicsMode", app.config.gameGraphics);
        values.put("guiScale", Integer.toString(app.config.gameGuiScale));
        values.put("fov", Double.toString(app.config.gameFov));
        values.put("fullscreen", Boolean.toString(app.config.gameFullscreen));
        dev.aether.core.module.Module renderDistance = app.modules.find("render_distance").orElse(null);
        if (renderDistance instanceof dev.aether.modules.PerformanceModules.RenderDistance rd && rd.isEnabled()) {
            values.put("renderDistance", Integer.toString(rd.effectiveDistance()));
            if (rd.performanceMode.get()) {
                values.put("graphics", "fast");
                values.put("ao", "false");
                values.put("entityShadows", "false");
            }
        }
        dev.aether.core.module.Module particles = app.modules.find("particle_quality").orElse(null);
        if (particles instanceof dev.aether.modules.PerformanceModules.ParticleQuality pq && pq.isEnabled()) {
            values.put("particles", pq.optionsValue());
        }
        OptionsPatcher.apply(instance.optionsFile(), values);
    }

    public boolean installed(Instance instance) {
        return Files.isRegularFile(instance.directory().resolve("aether-install.json"))
                && installationLooksSane(instance);
    }

    public long installationBytes(Instance instance) {
        Path marker = instance.directory().resolve("aether-install.json");
        if (!Files.isRegularFile(marker)) return 0;
        return JsonFile.read(marker).get("estimatedBytes").asLong(0);
    }

    public void ensureRuntimeList() {
        app.refreshJava();
    }

    public InstallPlan plan(Instance instance) {
        return app.installer.plan(instance);
    }

    public void openInstanceFolder(Instance instance) {
        try {
            Files.createDirectories(instance.directory());
            java.awt.Desktop.getDesktop().open(instance.directory().toFile());
        } catch (IOException | UnsupportedOperationException e) {
            throw new InstallException("Could not open the instance folder: " + e.getMessage());
        }
    }
}
