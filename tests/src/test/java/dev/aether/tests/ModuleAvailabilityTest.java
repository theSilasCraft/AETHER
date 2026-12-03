package dev.aether.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.aether.core.module.Module;
import dev.aether.i18n.Localizer;
import dev.aether.modules.Modules;

class ModuleAvailabilityTest {

    @Test
    void inGameOnlyModulesAreHonestlyMarkedAndExplained() {
        List<Module> unavailable = Modules.createRegistry().all().stream()
                .filter(module -> !module.availableInLauncher()).toList();
        assertEquals(15, unavailable.size());
        Localizer localizer = new Localizer();
        for (Localizer.Language language : Localizer.Language.values()) {
            localizer.setLanguage(language);
            for (Module module : unavailable) {
                String key = module.launcherRequirementKey();
                assertFalse(key == null || key.isBlank(), module.id());
                assertTrue(localizer.has(key), language + " missing " + key);
                assertFalse(localizer.tr(key).equals(key), language + " unresolved " + key);
            }
        }
        localizer.setLanguage(Localizer.Language.EN_US);
        assertTrue(localizer.tr("client.unavailable_short").length() > 0);
    }
}
