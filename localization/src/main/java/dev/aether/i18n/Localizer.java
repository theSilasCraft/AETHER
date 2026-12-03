package dev.aether.i18n;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import dev.aether.core.Log;
import dev.aether.core.json.Json;

/**
 * Central translation registry.
 *
 * <p>Both language files are loaded eagerly so switching is instant and layout can be
 * measured in either language. Missing keys fall back to English, then to the key itself;
 * the fallback is logged once so QA can spot gaps without spamming the log.</p>
 */
public final class Localizer {

    public enum Language {
        EN_US("en_us", "English", Locale.US),
        DE_DE("de_de", "Deutsch", Locale.GERMANY);

        private final String code;
        private final String nativeName;
        private final Locale locale;

        Language(String code, String nativeName, Locale locale) {
            this.code = code;
            this.nativeName = nativeName;
            this.locale = locale;
        }

        public String code() {
            return code;
        }

        public String nativeName() {
            return nativeName;
        }

        public Locale locale() {
            return locale;
        }

        public String i18nKey() {
            return "language." + code;
        }

        public static Language byCode(String code) {
            if (code == null) return EN_US;
            String normalised = code.trim().toLowerCase(Locale.ROOT).replace('-', '_');
            for (Language language : values()) {
                if (language.code.equals(normalised)) return language;
            }
            return EN_US;
        }
    }

    private final Map<Language, Map<String, String>> dictionaries = new HashMap<>();
    private final List<Consumer<Language>> listeners = new CopyOnWriteArrayList<>();
    private final Set<String> reportedMissing = Collections.synchronizedSet(new HashSet<>());
    private volatile Language language = Language.EN_US;

    public Localizer() {
        for (Language candidate : Language.values()) {
            dictionaries.put(candidate, load(candidate));
        }
        Log.info("Loaded translations: en=" + dictionaries.get(Language.EN_US).size()
                + ", de=" + dictionaries.get(Language.DE_DE).size());
    }

    private Map<String, String> load(Language language) {
        String path = "/assets/aether/lang/" + language.code() + ".json";
        try (InputStream in = Localizer.class.getResourceAsStream(path)) {
            if (in == null) {
                Log.warn("Missing language resource " + path);
                return Map.of();
            }
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            Json json = Json.parse(text);
            Map<String, String> map = new HashMap<>(json.size() * 2);
            for (Map.Entry<String, Json> entry : json.entries().entrySet()) {
                if (entry.getValue().isString()) {
                    map.put(entry.getKey(), entry.getValue().asString());
                }
            }
            return Map.copyOf(map);
        } catch (Exception e) {
            Log.error("Could not load language " + language.code() + ": " + e.getMessage());
            return Map.of();
        }
    }

    public Language language() {
        return language;
    }

    public void setLanguage(Language next) {
        if (next == null || next == language) return;
        language = next;
        Log.info("Language switched to " + next.code());
        for (Consumer<Language> listener : listeners) {
            try {
                listener.accept(next);
            } catch (RuntimeException e) {
                Log.error("Language listener failed", e);
            }
        }
    }

    public void onChange(Consumer<Language> listener) {
        if (listener != null) listeners.add(listener);
    }

    /** Translation with English fallback and optional {@link String#format} arguments. */
    public String tr(String key, Object... args) {
        if (key == null || key.isBlank()) return "";
        String value = dictionaries.get(language).get(key);
        if (value == null) {
            value = dictionaries.get(Language.EN_US).get(key);
            if (value == null) {
                if (reportedMissing.add(key)) Log.debug("Untranslated key: " + key);
                value = key;
            }
        }
        if (args == null || args.length == 0) return value;
        try {
            return String.format(language.locale(), value, args);
        } catch (IllegalArgumentException e) {
            return value;
        }
    }

    /** Convenience for module-scoped identifiers. */
    public String module(String moduleId, String suffix) {
        return tr("module." + moduleId + "." + suffix);
    }

    public String settingName(String moduleId, String settingId) {
        return tr("module." + moduleId + ".setting." + settingId + ".name");
    }

    public String settingDescription(String moduleId, String settingId) {
        return tr("module." + moduleId + ".setting." + settingId + ".description");
    }

    public String option(String moduleId, String settingId, String option) {
        String key = "module." + moduleId + ".setting." + settingId + ".option."
                + option.toLowerCase(Locale.ROOT);
        String value = tr(key);
        return value.equals(key) ? prettify(option) : value;
    }

    public String keyLabel(dev.aether.core.input.Key key) {
        if (key == null) return "—";
        String value = tr(key.i18nKey());
        return value.equals(key.i18nKey()) ? key.label() : value;
    }

    public String keybind(dev.aether.core.input.Keybind bind) {
        if (bind == null || !bind.isBound()) return tr("key.none");
        StringBuilder sb = new StringBuilder();
        for (String part : bind.displayParts()) {
            if (!sb.isEmpty()) sb.append(" + ");
            if (part.equals("CTRL")) sb.append(tr("key.ctrl"));
            else if (part.equals("SHIFT")) sb.append(tr("key.shift"));
            else if (part.equals("ALT")) sb.append(tr("key.alt"));
            else sb.append(keyLabel(dev.aether.core.input.Key.byName(part)));
        }
        return sb.toString();
    }

    public boolean has(String key) {
        return dictionaries.get(language).containsKey(key) || dictionaries.get(Language.EN_US).containsKey(key);
    }

    public Set<String> keys(Language target) {
        return Set.copyOf(dictionaries.get(target).keySet());
    }

    public List<String> missingKeys(Language target) {
        Set<String> reference = dictionaries.get(Language.EN_US).keySet();
        List<String> missing = new ArrayList<>();
        for (String key : reference) {
            if (!dictionaries.get(target).containsKey(key)) missing.add(key);
        }
        Collections.sort(missing);
        return missing;
    }

    public int size(Language target) {
        return dictionaries.get(target).size();
    }

    public String number(double value) {
        NumberFormat format = NumberFormat.getNumberInstance(language.locale());
        format.setMaximumFractionDigits(1);
        return format.format(value);
    }

    public String integer(long value) {
        return NumberFormat.getIntegerInstance(language.locale()).format(value);
    }

    public String date(Instant instant) {
        return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(language.locale())
                .withZone(ZoneId.systemDefault())
                .format(instant);
    }

    public String dateTime(Instant instant) {
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(language.locale())
                .withZone(ZoneId.systemDefault())
                .format(instant);
    }

    public String time(java.time.LocalTime time, boolean seconds, boolean twelveHour) {
        String pattern = (twelveHour ? "h:mm" : "HH:mm") + (seconds ? ":ss" : "") + (twelveHour ? " a" : "");
        return DateTimeFormatter.ofPattern(pattern, language.locale()).format(time);
    }

    public String plural(String key, long count) {
        String suffix = count == 1 ? ".one" : ".other";
        String translated = tr(key + suffix, count);
        return translated.equals(key + suffix) ? tr(key, count) : translated;
    }

    private static String prettify(String token) {
        String spaced = token.toLowerCase(Locale.ROOT).replace('_', ' ');
        if (spaced.isEmpty()) return token;
        return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }

    public static String formatBytes(long bytes) {
        return dev.aether.core.util.Fmt.bytes(bytes);
    }
}
