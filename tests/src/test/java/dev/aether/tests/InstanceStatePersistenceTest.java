package dev.aether.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.aether.core.module.Module;
import dev.aether.core.module.ModuleRegistry;
import dev.aether.core.setting.Setting;
import dev.aether.hud.HudLayout;
import dev.aether.launcher.ModuleStatePersistence;
import dev.aether.modules.Modules;

class InstanceStatePersistenceTest {

    @Test
    void eachInstallationKeepsItsOwnModuleState(@TempDir Path home) {
        ModuleRegistry modules = Modules.createRegistry();
        HudLayout hud = HudLayout.defaults(modules);
        Path installationA = home.resolve("a").resolve("aether-modules.json");
        Path installationB = home.resolve("b").resolve("aether-modules.json");
        Path[] selected = {installationA};
        ModuleStatePersistence state = persistence(modules, hud, selected);

        state.load();
        Setting<Integer> fpsSize = fpsFontSize(modules);
        int defaults = fpsSize.get();
        fpsSize.set(defaults == 22 ? 21 : 22);
        int custom = fpsSize.get();
        assertNotEquals(defaults, custom);
        assertTrue(Files.exists(installationA), "adding a setting must persist the installation");

        // Selecting a second installation must neither inherit the first one's state nor write
        // the reset defaults over the first installation's file.
        selected[0] = installationB;
        state.load();
        assertEquals(defaults, fpsSize.get(), "a new installation starts from the default layout");

        // Switching back must restore the first installation's own value.
        selected[0] = installationA;
        state.load();
        assertEquals(custom, fpsSize.get(), "switching back must not lose the stored state");
    }

    @Test
    void loadingLeavesTheTargetFileUntouched(@TempDir Path home) throws Exception {
        ModuleRegistry modules = Modules.createRegistry();
        HudLayout hud = HudLayout.defaults(modules);
        Path file = home.resolve("aether-modules.json");
        Path[] selected = {file};
        ModuleStatePersistence state = persistence(modules, hud, selected);
        state.load();
        fpsFontSize(modules).set(23);
        byte[] saved = Files.readAllBytes(file);

        state.load();
        assertFalse(state.isLoading(), "a completed load must not stay in loading mode");
        assertEquals(new String(saved, java.nio.charset.StandardCharsets.UTF_8),
                new String(Files.readAllBytes(file), java.nio.charset.StandardCharsets.UTF_8),
                "loading must not rewrite its own input file");
    }

    @Test
    void removalNeverLeaksStateIntoTheNextInstallation(@TempDir Path home) {
        ModuleRegistry modules = Modules.createRegistry();
        HudLayout hud = HudLayout.defaults(modules);
        Path installationA = home.resolve("a").resolve("aether-modules.json");
        Path installationB = home.resolve("b").resolve("aether-modules.json");
        Path[] selected = {installationA};
        ModuleStatePersistence state = persistence(modules, hud, selected);
        state.load();
        Setting<Integer> fpsSize = fpsFontSize(modules);
        int defaults = fpsSize.get();
        fpsSize.set(defaults == 22 ? 21 : 22);
        int custom = fpsSize.get();

        // Deleting or duplicating the selected installation changes the selected id before
        // the next state is loaded. A stray save in that window must not copy A's state
        // (or HUD layout) into B.
        selected[0] = installationB;
        state.save();
        assertFalse(Files.exists(installationB), "the removed state must not leak into the next one");
        assertFalse(Files.exists(home.resolve("b").resolve("aether-hud.json")),
                "the removed HUD layout must not leak into the next one");

        state.load();
        assertEquals(defaults, fpsSize.get(), "the next installation starts from its defaults");
        selected[0] = installationA;
        state.load();
        assertEquals(custom, fpsSize.get(), "the stored installation is still intact");
    }

    @Test
    void failedHudWriteRollsBackTheModuleFile(@TempDir Path home) throws Exception {
        ModuleRegistry modules = Modules.createRegistry();
        HudLayout hud = HudLayout.defaults(modules);
        Path modulesFile = home.resolve("aether-modules.json");
        Path hudDirectory = home.resolve("hud-not-a-file");
        Files.createDirectories(hudDirectory);
        AtomicBoolean reported = new AtomicBoolean();
        ModuleStatePersistence state = new ModuleStatePersistence(modules, hud,
                () -> modulesFile, () -> hudDirectory, error -> reported.set(true));
        state.load();
        fpsFontSize(modules).set(18);
        assertTrue(reported.get(), "a failed HUD write must be reported");
        assertFalse(Files.exists(modulesFile),
                "the module file must be rolled back instead of keeping a half-saved state");
    }

    private static ModuleStatePersistence persistence(ModuleRegistry modules, HudLayout hud,
                                                       Path[] selected) {
        return new ModuleStatePersistence(modules, hud, () -> selected[0],
                () -> selected[0].resolveSibling("aether-hud.json"));
    }

    @SuppressWarnings("unchecked")
    private static Setting<Integer> fpsFontSize(ModuleRegistry modules) {
        Module fps = modules.require("fps");
        return (Setting<Integer>) fps.setting("font_size");
    }
}
