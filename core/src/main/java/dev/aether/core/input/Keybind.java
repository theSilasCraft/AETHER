package dev.aether.core.input;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** A key plus modifiers, persisted as an unambiguous token such as {@code CTRL+SHIFT+F}. */
public record Keybind(Key key, boolean control, boolean shift, boolean alt) {

    public static final Keybind NONE = new Keybind(Key.NONE, false, false, false);

    public Keybind(Key key) {
        this(key == null ? Key.NONE : key, false, false, false);
    }

    public Keybind {
        if (key == null) key = Key.NONE;
    }

    public boolean isBound() {
        return key != Key.NONE;
    }

    public boolean isEmpty() {
        return !isBound();
    }

    public String token() {
        if (!isBound()) return "NONE";
        StringBuilder sb = new StringBuilder();
        if (control) sb.append("CTRL+");
        if (shift) sb.append("SHIFT+");
        if (alt) sb.append("ALT+");
        sb.append(key.name());
        return sb.toString();
    }

    public static Keybind parse(String token) {
        if (token == null || token.isBlank() || token.equalsIgnoreCase("NONE")) return NONE;
        boolean ctrl = false;
        boolean shift = false;
        boolean alt = false;
        String[] parts = token.split("\\+");
        Key key = Key.NONE;
        for (String raw : parts) {
            String part = raw.trim().toUpperCase(Locale.ROOT);
            switch (part) {
                case "CTRL", "CONTROL" -> ctrl = true;
                case "SHIFT" -> shift = true;
                case "ALT" -> alt = true;
                case "" -> {
                }
                default -> key = Key.byName(part);
            }
        }
        if (key == Key.NONE) return NONE;
        return new Keybind(key, ctrl, shift, alt);
    }

    public boolean conflictsWith(Keybind other) {
        return other != null && isBound() && other.isBound()
                && key == other.key && control == other.control && shift == other.shift && alt == other.alt;
    }

    /** Parts for localised rendering: modifiers first, key last. */
    public List<String> displayParts() {
        List<String> parts = new ArrayList<>(4);
        if (control) parts.add("CTRL");
        if (shift) parts.add("SHIFT");
        if (alt) parts.add("ALT");
        parts.add(key.name());
        return parts;
    }

    public String fallbackLabel() {
        if (!isBound()) return "—";
        StringBuilder sb = new StringBuilder();
        if (control) sb.append(controlModifier()).append('+');
        if (shift) sb.append("Shift+");
        if (alt) sb.append(altModifier()).append('+');
        sb.append(key.label());
        return sb.toString();
    }

    private static String controlModifier() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac") ? "⌃" : "Ctrl";
    }

    private static String altModifier() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac") ? "⌥" : "Alt";
    }

    public static Keybind of(Key key) {
        return new Keybind(key, false, false, false);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Keybind k && k.key == key && k.control == control
                && k.shift == shift && k.alt == alt;
    }

    @Override
    public int hashCode() {
        return Objects.hash(key, control, shift, alt);
    }
}
