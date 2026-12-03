# Localization

## Files

- `localization/src/main/resources/assets/aether/lang/en_us.json`
- `localization/src/main/resources/assets/aether/lang/de_de.json`

Both catalogues currently contain **1,756 keys**. `LocalizationTest.bothLanguagesLoadCompletely`
fails the build on a count mismatch; `everyModuleSettingAndOptionIsTranslated` walks the module
registry and checks every module, setting and enum option key in both languages.

## Key conventions

```
launcher.*            shell/navigation
common.*              buttons and shared words
settings.*            settings application
module.<id>.name      module display name
module.<id>.description
module.<id>.setting.<setting>
module.<id>.setting.<setting>.option.<value>
settings.language.name
notifications.*
friends.*, cosmetics.*, modmanager.*, modpacks.*, downloads.*, account.*
```

External project names, mod descriptions and authors remain in their original language; only
AETHER-owned interface text is translated.

## Switching

`Localizer.setLanguage("de")` / `setLanguage("en")` notifies listeners. The shell rebuilds all
screen labels immediately; no launcher restart is required. The selected language is stored in
`config/aether.json` and applied during startup. English is the fallback for a missing key, and
a missing key in English is shown as the key only as a last resort (the test suite prevents that
for module/UI keys).

## Layout and encoding

All files are UTF-8. `Text`/`Fonts` use Unicode-capable logical fonts; German umlauts and ß are
covered by tests. Buttons and labels measure the rendered string and expand where the layout
allows; the Settings and module panels use wrapping/scroll regions for long German text. If you
add a very long translation, check the screen at 100% and 125% UI scale.

## Contributing a translation

1. Add the key to both JSON files.
2. Use natural Minecraft terminology (see the table in the original specification).
3. Run `./gradlew :tests:test`.
4. Do not leave an English sentence in the German file unless it is a proper name or a term
   that is conventionally kept in English.

The German catalogue is not a word-for-word machine translation: terms such as
*Einstellungen*, *Darstellung*, *Leistung*, *Freunde*, *Mod-Verwaltung*, *Tastenkombination* and
*Glass-Einstellungen* are used deliberately.
