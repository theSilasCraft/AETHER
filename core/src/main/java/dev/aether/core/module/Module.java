package dev.aether.core.module;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import dev.aether.core.input.Key;
import dev.aether.core.input.Keybind;
import dev.aether.core.json.Json;
import dev.aether.core.setting.Setting;

/**
 * Base class for every AETHER module: identity, enable state, keybind, typed settings,
 * persistence and lifecycle hooks. Concrete modules only declare settings and behaviour.
 */
public abstract class Module {

    private final String id;
    private final ModuleCategory category;
    private final ModuleScope scope;
    private final List<Setting<?>> settings = new ArrayList<>();
    private final List<String> conflicts = new ArrayList<>();
    private final List<Runnable> changeListeners = new CopyOnWriteArrayList<>();
    private boolean enabled;
    private Keybind keybind = Keybind.NONE;

    protected Module(String id, ModuleCategory category, ModuleScope scope) {
        if (id == null || !id.matches("[a-z0-9_]{2,40}")) {
            throw new IllegalArgumentException("Invalid module id: " + id);
        }
        this.id = id;
        this.category = category;
        this.scope = scope;
    }

    /* ------------------------------------------------------------------ identity */

    public final String id() {
        return id;
    }

    public final ModuleCategory category() {
        return category;
    }

    public final ModuleScope scope() {
        return scope;
    }

    public final String nameKey() {
        return "module." + id + ".name";
    }

    public final String descriptionKey() {
        return "module." + id + ".description";
    }

    public final String settingNameKey(Setting<?> setting) {
        return "module." + id + ".setting." + setting.id() + ".name";
    }

    public final String settingDescriptionKey(Setting<?> setting) {
        return "module." + id + ".setting." + setting.id() + ".description";
    }

    public final String optionKey(Setting<?> setting, String option) {
        return "module." + id + ".setting." + setting.id() + ".option." + option.toLowerCase(Locale.ROOT);
    }

    /* ------------------------------------------------------------------- settings */

    protected Setting<Boolean> bool(String settingId, boolean def) {
        return add(new Setting<>(settingId, Setting.Type.BOOLEAN, def));
    }

    protected Setting<Integer> integer(String settingId, int def, int min, int max) {
        Setting<Integer> s = new Setting<>(settingId, Setting.Type.INTEGER, def);
        s.range(min, max);
        return add(s);
    }

    protected Setting<Double> decimal(String settingId, double def, double min, double max) {
        Setting<Double> s = new Setting<>(settingId, Setting.Type.DECIMAL, def);
        s.range(min, max);
        return add(s);
    }

    protected Setting<String> choice(String settingId, String def, String... options) {
        Setting<String> s = new Setting<>(settingId, Setting.Type.ENUM, def.toLowerCase(Locale.ROOT));
        s.options(java.util.Arrays.stream(options).map(o -> o.toLowerCase(Locale.ROOT)).toList());
        return add(s);
    }

    protected Setting<String> text(String settingId, String def) {
        return add(new Setting<>(settingId, Setting.Type.TEXT, def));
    }

    protected Setting<Integer> color(String settingId, int def) {
        return add(new Setting<>(settingId, Setting.Type.COLOR, def));
    }

    protected Setting<Key> keySetting(String settingId, Key def) {
        return add(new Setting<>(settingId, Setting.Type.KEY, def));
    }

    private <S extends Setting<?>> S add(S setting) {
        for (Setting<?> existing : settings) {
            if (existing.id().equals(setting.id())) {
                throw new IllegalStateException("Duplicate setting " + id + "." + setting.id());
            }
        }
        setting.onChange(v -> fireChanged());
        settings.add(setting);
        return setting;
    }

    public final List<Setting<?>> settings() {
        return java.util.Collections.unmodifiableList(settings);
    }

    public final Setting<?> setting(String settingId) {
        for (Setting<?> s : settings) {
            if (s.id().equals(settingId)) return s;
        }
        return null;
    }

    /* ------------------------------------------------------------------ lifecycle */

    public final boolean isEnabled() {
        return enabled;
    }

    public final void setEnabled(boolean value) {
        if (enabled == value) return;
        if (value && !conflicts.isEmpty()) {
            // Conflicts are validated by the registry which can disable the opposing module.
        }
        enabled = value;
        try {
            if (value) onEnable();
            else onDisable();
        } catch (RuntimeException e) {
            dev.aether.core.Log.error("Module " + id + " failed in state change", e);
        }
        fireChanged();
    }

    public final void toggle() {
        setEnabled(!enabled);
    }

    protected void onEnable() {
    }

    protected void onDisable() {
    }

    /** Called from the UI/preview loop; modules must stay cheap. */
    public void tick(dev.aether.core.client.GameState state, float deltaSeconds) {
    }

    public final Keybind keybind() {
        return keybind;
    }

    public final void setKeybind(Keybind bind) {
        this.keybind = bind == null ? Keybind.NONE : bind;
        fireChanged();
    }

    public final void reset() {
        enabled = false;
        keybind = Keybind.NONE;
        for (Setting<?> s : settings) s.reset();
    }

    public final List<String> conflicts() {
        return List.copyOf(conflicts);
    }

    protected final void conflictWith(String... moduleIds) {
        conflicts.addAll(List.of(moduleIds));
    }

    /** Modules can declare version/loader restrictions instead of pretending to work. */
    public boolean available(dev.aether.core.util.CompatContext context) {
        return true;
    }

    /** Optional translation key explaining the restriction when unavailable. */
    public String availabilityNoteKey() {
        return null;
    }

    /**
     * Whether this build has a real consumer for the module's settings. Modules that only
     * configure an unbuilt in-game surface return false; the UI then disables their controls
     * instead of pretending the values do something.
     */
    public boolean availableInLauncher() {
        return true;
    }

    public String launcherRequirementKey() {
        return "client.unavailable.in_game";
    }

    /* --------------------------------------------------------------- serialisation */

    public final Json write() {
        Json values = Json.object();
        for (Setting<?> s : settings) values.put(s.id(), s.write());
        return Json.object()
                .put("enabled", enabled)
                .put("keybind", keybind.token())
                .put("values", values);
    }

    public final void read(Json state) {
        if (state == null || !state.isObject()) return;
        Json values = state.get("values");
        for (Setting<?> s : settings) {
            Json stored = values.get(s.id());
            if (!stored.isNull()) s.read(stored);
        }
        keybind = Keybind.parse(state.get("keybind").asString("NONE"));
        boolean wanted = state.get("enabled").asBoolean(false);
        enabled = wanted;
        fireChanged();
    }

    public final void onChange(Runnable listener) {
        if (listener != null) changeListeners.add(listener);
    }

    protected final void fireChanged() {
        for (Runnable r : changeListeners) {
            try {
                r.run();
            } catch (RuntimeException ignored) {
                // ignore broken UI listeners
            }
        }
    }

    /* -------------------------------------------------------------------- helpers */

    @SuppressWarnings("unchecked")
    protected <T> T value(Setting<T> setting) {
        return (T) setting.get();
    }

    protected int colorValue(Setting<Integer> setting) {
        Integer v = setting.get();
        return v == null ? 0xFFFFFFFF : v;
    }

    @Override
    public String toString() {
        return id + (enabled ? " [on]" : " [off]");
    }
}
