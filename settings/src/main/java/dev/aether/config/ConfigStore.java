package dev.aether.config;

import java.nio.file.Path;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import dev.aether.core.AetherPaths;
import dev.aether.core.Log;
import dev.aether.core.json.Json;
import dev.aether.core.json.JsonFile;

/** Loads and saves {@link AppConfig} atomically, coalescing rapid UI changes. */
public final class ConfigStore {

    private final Path file;
    private final AppConfig config;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "aether-config");
        thread.setDaemon(true);
        return thread;
    });
    private ScheduledFuture<?> pending;

    public ConfigStore() {
        this(AetherPaths.config().resolve("aether.json"));
    }

    public ConfigStore(Path file) {
        this.file = file;
        this.config = new AppConfig();
        load();
    }

    public AppConfig config() {
        return config;
    }

    public void load() {
        config.read(JsonFile.read(file));
        config.clamp();
    }

    public synchronized void saveSoon() {
        if (pending != null) pending.cancel(false);
        pending = scheduler.schedule(this::saveNow, 450, TimeUnit.MILLISECONDS);
    }

    public synchronized void saveNow() {
        config.clamp();
        JsonFile.write(file, config.write());
    }

    public void close() {
        saveNow();
        scheduler.shutdownNow();
    }

    public Path file() {
        return file;
    }

    public void reset() {
        JsonFile.write(file, Json.object());
        load();
        Log.info("Configuration reset to defaults");
    }
}
