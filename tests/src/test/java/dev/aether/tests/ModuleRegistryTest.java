package dev.aether.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.aether.core.input.Key;
import dev.aether.core.input.Keybind;
import dev.aether.core.module.Module;
import dev.aether.core.module.ModuleRegistry;
import dev.aether.core.setting.Setting;
import dev.aether.modules.Modules;

class ModuleRegistryTest {

    private final ModuleRegistry registry = Modules.createRegistry();

    @Test
    void shipsTheCompleteCatalogueWithUniqueIds() {
        assertEquals(47, registry.all().size());
        Set<String> ids = new HashSet<>();
        for (Module module : registry.all()) {
            assertTrue(module.id().matches("[a-z0-9_]{2,40}"), module.id());
            assertTrue(ids.add(module.id()), "Duplicate module id: " + module.id());
            assertNotNull(module.category());
            assertFalse(module.nameKey().isBlank());
            assertFalse(module.descriptionKey().isBlank());
        }
    }

    @Test
    void everySettingHasAValidDefaultAndBounds() {
        for (Module module : registry.all()) {
            Set<String> settingIds = new HashSet<>();
            for (Setting<?> setting : module.settings()) {
                assertTrue(settingIds.add(setting.id()), module.id() + "." + setting.id());
                assertNotNull(setting.get());
                assertFalse(module.settingNameKey(setting).isBlank());
                if (setting.type() == Setting.Type.INTEGER || setting.type() == Setting.Type.DECIMAL) {
                    assertTrue(setting.max() > setting.min(), module.id() + "." + setting.id());
                    double value = setting.get() instanceof Integer i ? i : (Double) setting.get();
                    assertTrue(value >= setting.min() && value <= setting.max(),
                            module.id() + "." + setting.id() + " default outside range");
                }
                if (setting.type() == Setting.Type.ENUM) {
                    assertTrue(setting.options().contains((String) setting.get()),
                            module.id() + "." + setting.id() + " default is not an option");
                }
            }
        }
    }

    @Test
    void settingsClampAndIgnoreUnknownEnumValues() {
        Module anim = registry.find("animations").orElseThrow();
        @SuppressWarnings("unchecked")
        Setting<Double> speed = (Setting<Double>) anim.setting("global_speed");
        speed.set(9999.0);
        assertTrue(speed.get() <= speed.max());
        @SuppressWarnings("unchecked")
        Setting<String> theme = (Setting<String>) registry.find("main_menu").orElseThrow()
                .setting("background");
        theme.set("NOT_A_REAL_OPTION");
        assertEquals(theme.defaultValue(), theme.get());
        @SuppressWarnings("unchecked")
        Setting<String> fpsMode = (Setting<String>) registry.find("fps").orElseThrow()
                .setting("display_mode");
        fpsMode.set("BAR");
        assertEquals("bar", fpsMode.get(), "enum values must stay lowercase for consumers");
        @SuppressWarnings("unchecked")
        Setting<String> preset = (Setting<String>) registry.find("render_distance").orElseThrow()
                .setting("preset");
        preset.set("HIGH");
        assertEquals(16, ((dev.aether.modules.PerformanceModules.RenderDistance)
                registry.find("render_distance").orElseThrow()).effectiveDistance());
    }

    @Test
    void persistenceKeepsValuesAndKeybinds() {
        Module module = registry.find("fps").orElseThrow();
        module.setEnabled(true);
        module.setKeybind(new Keybind(Key.F6));
        @SuppressWarnings("unchecked")
        Setting<Integer> fontSize = (Setting<Integer>) module.setting("font_size");
        fontSize.set((int) fontSize.min() + 1);
        String serialised = module.write().write();

        Module copy = Modules.createRegistry().find("fps").orElseThrow();
        copy.read(dev.aether.core.json.Json.parse(serialised));
        assertTrue(copy.isEnabled());
        assertEquals(Key.F6, copy.keybind().key());
        assertEquals(fontSize.get(), copy.setting("font_size").get());
        copy.reset();
        assertFalse(copy.isEnabled());
        assertEquals(copy.setting("font_size").defaultValue(), copy.setting("font_size").get());
    }

    @Test
    void declaredConflictsExistAndAreOneSidedOrMutual() {
        for (Module module : registry.all()) {
            for (String conflict : module.conflicts()) {
                assertTrue(registry.find(conflict).isPresent(), module.id() + " refers to missing " + conflict);
            }
        }
    }

    @Test
    void defaultLayoutEnablesOnlyRealModules() {
        ModuleRegistry fresh = Modules.createRegistry();
        Modules.applyDefaultLayout(fresh);
        List<Module> enabled = fresh.all().stream().filter(Module::isEnabled).toList();
        assertFalse(enabled.isEmpty());
        assertTrue(enabled.size() < fresh.all().size());
        assertTrue(fresh.find("fps").orElseThrow().isEnabled());
    }
}
