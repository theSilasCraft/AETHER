package dev.aether.core.setting;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import dev.aether.core.json.Json;

/**
 * A single typed, serialisable module or application setting.
 *
 * <p>Settings own their default, bounds, options and change listeners. Reading a stored
 * value is defensive: wrong types, unknown enum options and out-of-range numbers are
 * clamped or replaced by the default instead of corrupting the module.</p>
 */
public final class Setting<T> {

    public enum Type { BOOLEAN, INTEGER, DECIMAL, ENUM, TEXT, COLOR, KEY }

    private final String id;
    private final Type type;
    private final T defaultValue;
    private final List<Consumer<T>> listeners = new CopyOnWriteArrayList<>();
    private String nameKey = "";
    private String descriptionKey = "";
    private T value;
    private double min = 0;
    private double max = 0;
    private List<String> options = List.of();

    public Setting(String id, Type type, T defaultValue) {
        if (id == null || !id.matches("[a-z0-9_]{2,48}")) {
            throw new IllegalArgumentException("Invalid setting id: " + id);
        }
        this.id = id;
        this.type = type;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    public String id() {
        return id;
    }

    public Type type() {
        return type;
    }

    public T get() {
        return value;
    }

    public T defaultValue() {
        return defaultValue;
    }

    public double min() {
        return min;
    }

    public double max() {
        return max;
    }

    public List<String> options() {
        return options;
    }

    public String nameKey() {
        return nameKey;
    }

    public String descriptionKey() {
        return descriptionKey;
    }

    public Setting<T> label(String name, String description) {
        this.nameKey = name;
        this.descriptionKey = description;
        return this;
    }

    public Setting<T> range(double minimum, double maximum) {
        this.min = minimum;
        this.max = maximum;
        return this;
    }

    public Setting<T> options(String... values) {
        this.options = List.of(values);
        return this;
    }

    public Setting<T> options(List<String> values) {
        this.options = List.copyOf(values);
        return this;
    }

    public Setting<T> onChange(Consumer<T> listener) {
        if (listener != null) listeners.add(listener);
        return this;
    }

    /** Applies a value, clamping it and notifying listeners only on a real change. */
    public void set(T newValue) {
        T coerced = coerce(newValue);
        if (coerced == null) return;
        if (coerced.equals(value)) return;
        value = coerced;
        for (Consumer<T> listener : listeners) {
            try {
                listener.accept(value);
            } catch (RuntimeException ignored) {
                // Listener failures must not corrupt the setting.
            }
        }
    }

    @SuppressWarnings("unchecked")
    private T coerce(T candidate) {
        if (candidate == null) return defaultValue;
        if (type == Type.INTEGER) {
            int v = candidate instanceof Number n ? n.intValue() : ((Number) defaultValue).intValue();
            if (max > min) v = (int) Math.max(min, Math.min(max, v));
            return (T) Integer.valueOf(v);
        }
        if (type == Type.DECIMAL) {
            double v = candidate instanceof Number n ? n.doubleValue() : ((Number) defaultValue).doubleValue();
            if (max > min) v = Math.max(min, Math.min(max, v));
            return (T) Double.valueOf(v);
        }
        if (type == Type.ENUM) {
            String v = ((String) candidate).trim().toLowerCase(Locale.ROOT);
            if (!options.isEmpty() && !options.contains(v)) return defaultValue;
            return (T) v;
        }
        if (type == Type.TEXT) {
            String v = (String) candidate;
            return (T) (v.length() > 2048 ? v.substring(0, 2048) : v);
        }
        return candidate;
    }

    public void reset() {
        set(defaultValue);
    }

    public boolean isDefault() {
        return value.equals(defaultValue);
    }

    public Json write() {
        return switch (type) {
            case BOOLEAN -> Json.of((Boolean) value);
            case INTEGER -> Json.of((Integer) value);
            case DECIMAL -> Json.of((Double) value);
            case ENUM, TEXT -> Json.of((String) value);
            case COLOR -> Json.of(String.format(Locale.ROOT, "#%08X", (Integer) value));
            case KEY -> Json.of(((dev.aether.core.input.Key) value).name());
        };
    }

    @SuppressWarnings("unchecked")
    public void read(Json json) {
        if (json == null || json.isNull()) return;
        try {
            T parsed = switch (type) {
                case BOOLEAN -> (T) Boolean.valueOf(json.asBoolean((Boolean) defaultValue));
                case INTEGER -> (T) Integer.valueOf(json.asInt((Integer) defaultValue));
                case DECIMAL -> (T) Double.valueOf(json.asDouble((Double) defaultValue));
                case ENUM -> (T) json.asString((String) defaultValue).toLowerCase(Locale.ROOT);
                case TEXT -> (T) json.asString((String) defaultValue);
                case COLOR -> (T) Integer.valueOf(parseColor(json.asString("#FFFFFFFF"), (Integer) defaultValue));
                case KEY -> (T) dev.aether.core.input.Key.byName(json.asString("NONE"));
            };
            set(parsed);
        } catch (RuntimeException e) {
            set(defaultValue);
        }
    }

    private static int parseColor(String raw, int fallback) {
        if (raw == null) return fallback;
        String s = raw.trim();
        if (s.startsWith("#")) s = s.substring(1);
        if (s.length() == 6) s = "FF" + s;
        if (s.length() != 8) return fallback;
        try {
            return (int) Long.parseLong(s, 16);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public List<String> describeOptions() {
        return new ArrayList<>(options);
    }

    @Override
    public String toString() {
        return id + "=" + write();
    }
}
