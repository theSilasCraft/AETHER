package dev.aether.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.aether.core.module.Module;
import dev.aether.core.setting.Setting;
import dev.aether.i18n.Localizer;
import dev.aether.modules.Modules;

class LocalizationTest {

    private final Localizer localizer = new Localizer();

    @Test
    void bothLanguagesLoadCompletely() {
        assertTrue(localizer.size(Localizer.Language.EN_US) > 1600);
        assertTrue(localizer.size(Localizer.Language.DE_DE) > 1600);
        assertEquals(Set.copyOf(localizer.keys(Localizer.Language.EN_US)),
                Set.copyOf(localizer.keys(Localizer.Language.DE_DE)));
        assertTrue(localizer.missingKeys(Localizer.Language.DE_DE).isEmpty());
    }

    @Test
    void germanUsesNaturalTermsAndUmlauts() {
        localizer.setLanguage(Localizer.Language.DE_DE);
        assertEquals("Einstellungen", localizer.tr("settings.title"));
        assertEquals("Freunde", localizer.tr("friends.title"));
        assertEquals("Sprache", localizer.tr("settings.language.name"));
        assertTrue(localizer.tr("module.fps.description").contains("Bildrate"));
        assertTrue(localizer.tr("home.lead").contains("anpassbares"));
        assertTrue(localizer.tr("settings.saved").contains("gespeichert"));
        assertTrue(localizer.tr("key.space").contains("Leertaste"));
    }

    @Test
    void everyModuleSettingAndOptionIsTranslated() {
        for (Module module : Modules.createRegistry().all()) {
            assertTranslated(module.nameKey());
            assertTranslated(module.descriptionKey());
            assertTranslated(module.category().nameKey());
            for (Setting<?> setting : module.settings()) {
                assertTranslated(module.settingNameKey(setting));
                assertTranslated(module.settingDescriptionKey(setting));
                for (String option : setting.options()) assertTranslated(module.optionKey(setting, option));
            }
        }
    }

    @Test
    void everyNavigationLabelIsTranslated() {
        for (String key : java.util.List.of(
                "nav.home", "nav.play", "nav.versions", "nav.mods", "nav.modpacks", "nav.client",
                "nav.hud_editor", "nav.friends", "nav.cosmetics", "nav.profiles", "nav.downloads",
                "nav.settings", "nav.account")) {
            assertTranslated(key);
        }
    }

    @Test
    void fallbackIsEnglishWhenGermanIsMissing() {
        localizer.setLanguage(Localizer.Language.DE_DE);
        assertEquals("not.a.real.key", localizer.tr("not.a.real.key"));
        assertTrue(localizer.has("common.apply"));
    }

    @Test
    void switchingLanguageIsImmediateAndKeepsEnglishAvailable() {
        localizer.setLanguage(Localizer.Language.DE_DE);
        assertEquals("Spielen", localizer.tr("play.title"));
        localizer.setLanguage(Localizer.Language.EN_US);
        assertEquals("Play", localizer.tr("play.title"));
        assertEquals("Deutsch", localizer.tr("language.de_de"));
    }

    private void assertTranslated(String key) {
        assertTrue(localizer.has(key), "Missing translation: " + key);
        assertFalse(localizer.tr(key).equals(key), "Unresolved translation: " + key);
    }
}
