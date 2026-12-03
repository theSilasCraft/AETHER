package dev.aether.launcher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.function.Supplier;

import dev.aether.core.Log;
import dev.aether.core.json.Json;
import dev.aether.core.json.JsonFile;
import dev.aether.core.module.ModuleRegistry;
import dev.aether.hud.HudLayout;
import dev.aether.modules.Modules;

/**
 * Owns the module and HUD state of exactly one installation.
 *
 * <p>Enabling or resetting a module notifies the registry's listeners, and the launcher's
 * listener persists the current state. Without a guard a load would write the freshly
 * reset defaults over the file it is about to read. After switching installations that
 * file belongs to the newly selected installation, so the defaults would also land in
 * the wrong installation.</p>
 *
 * <p>Saves are suppressed while loading, and state may only be written back to the file
 * it was loaded from. Deleting the selected installation, duplicating one or opening
 * another therefore cannot leak the old state into the new installation; the caller
 * loads the new installation's state afterwards, which re-establishes the link.</p>
 */
public final class ModuleStatePersistence {

    private final ModuleRegistry modules;
    private final HudLayout hud;
    private final Supplier<Path> modulesFile;
    private final Supplier<Path> hudFile;
    private final Consumer<RuntimeException> onSaveFailure;
    private boolean loading;
    private Path loadedFrom;

    public ModuleStatePersistence(ModuleRegistry modules, HudLayout hud,
                                  Supplier<Path> modulesFile, Supplier<Path> hudFile) {
        this(modules, hud, modulesFile, hudFile, null);
    }

    public ModuleStatePersistence(ModuleRegistry modules, HudLayout hud,
                                  Supplier<Path> modulesFile, Supplier<Path> hudFile,
                                  Consumer<RuntimeException> onSaveFailure) {
        if (modules == null) throw new IllegalArgumentException("A module registry is required");
        if (hud == null) throw new IllegalArgumentException("A HUD layout is required");
        if (modulesFile == null) throw new IllegalArgumentException("A module state file is required");
        if (hudFile == null) throw new IllegalArgumentException("A HUD state file is required");
        this.modules = modules;
        this.hud = hud;
        this.modulesFile = modulesFile;
        this.hudFile = hudFile;
        this.onSaveFailure = onSaveFailure;
        modules.addListener(module -> {
            if (!loading) save();
        });
    }

    /** Whether a load is in progress and listener-triggered saves are suppressed. */
    public boolean isLoading() {
        return loading;
    }

    /**
     * Resets every module to the curated default layout, loads the module state and then
     * the matching HUD layout for the installation currently selected. Nothing is written.
     */
    public void load() {
        Path target = modulesFile.get();
        loading = true;
        try {
            modules.resetAll();
            Modules.applyDefaultLayout(modules);
            Json json = JsonFile.read(target);
            if (json.isObject() && json.size() > 0) modules.load(json);
            hud.read(HudLayout.defaults(modules).write());
            Json hudJson = JsonFile.read(hudFile.get());
            if (hudJson.isObject() && hudJson.size() > 0) hud.read(hudJson);
            loadedFrom = target;
        } finally {
            loading = false;
        }
    }

    /**
     * Writes module and HUD state for the installation it was loaded from. A save after
     * the selection changed without an intervening load is ignored instead of copying
     * one installation's state into another.
     */
    public void save() {
        if (loading) return;
        Path target = modulesFile.get();
        if (loadedFrom == null || !loadedFrom.equals(target)) return;
        Path hudTarget = hudFile.get();
        boolean modulesExisted = Files.isRegularFile(target);
        boolean hudExisted = Files.isRegularFile(hudTarget);
        Json previousModules = JsonFile.read(target);
        Json previousHud = JsonFile.read(hudTarget);
        try {
            JsonFile.writeChecked(target, modules.save());
            JsonFile.writeChecked(hudTarget, hud.write());
        } catch (RuntimeException e) {
            // Two files cannot be replaced in one atomic operation; restore the first one so
            // the installation is never left with modules from this save and an older HUD.
            restore(target, previousModules, modulesExisted);
            restore(hudTarget, previousHud, hudExisted);
            Log.error("Could not save installation state", e);
            if (onSaveFailure != null) onSaveFailure.accept(e);
        }
    }

    private void restore(Path path, Json previous, boolean existed) {
        try {
            if (existed) JsonFile.write(path, previous);
            else Files.deleteIfExists(path);
        } catch (IOException e) {
            Log.error("Could not roll back " + path.getFileName() + ": " + e.getMessage());
        }
    }
}
