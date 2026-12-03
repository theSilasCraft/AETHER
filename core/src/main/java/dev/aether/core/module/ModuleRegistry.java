package dev.aether.core.module;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Function;

import dev.aether.core.Log;
import dev.aether.core.json.Json;

/** Owns every module instance, enforces id uniqueness and conflict rules, persists state. */
public final class ModuleRegistry {

    private final Map<String, Module> modules = new LinkedHashMap<>();
    private final List<Consumer<Module>> listeners = new CopyOnWriteArrayList<>();

    public void register(Module module) {
        if (module == null) throw new IllegalArgumentException("module was null");
        if (modules.containsKey(module.id())) {
            throw new IllegalStateException("Duplicate module id: " + module.id());
        }
        modules.put(module.id(), module);
        module.onChange(() -> {
            for (Consumer<Module> listener : listeners) {
                try {
                    listener.accept(module);
                } catch (RuntimeException ignored) {
                    // UI listeners are isolated.
                }
            }
        });
    }

    public void addListener(Consumer<Module> listener) {
        if (listener != null) listeners.add(listener);
    }

    public List<Module> all() {
        return List.copyOf(modules.values());
    }

    public List<Module> byCategory(ModuleCategory category) {
        return modules.values().stream().filter(m -> m.category() == category).toList();
    }

    public List<Module> enabled() {
        return modules.values().stream().filter(Module::isEnabled).toList();
    }

    public List<Module> enabledByCategory(ModuleCategory category) {
        return modules.values().stream().filter(m -> m.category() == category && m.isEnabled()).toList();
    }

    public Optional<Module> find(String id) {
        return Optional.ofNullable(modules.get(id == null ? "" : id));
    }

    public Module require(String id) {
        Module m = modules.get(id);
        if (m == null) throw new IllegalArgumentException("Unknown module " + id);
        return m;
    }

    public int size() {
        return modules.size();
    }

    /**
     * Enables or disables a module while honouring declared conflicts: enabling one
     * disables every active module it conflicts with, in both directions.
     */
    public void setEnabled(Module module, boolean enabled) {
        if (module == null) return;
        if (enabled) {
            for (Module other : modules.values()) {
                if (other == module || !other.isEnabled()) continue;
                if (module.conflicts().contains(other.id()) || other.conflicts().contains(module.id())) {
                    other.setEnabled(false);
                    Log.info("Disabled " + other.id() + " because it conflicts with " + module.id());
                }
            }
        }
        module.setEnabled(enabled);
    }

    public void toggle(Module module) {
        if (module != null) setEnabled(module, !module.isEnabled());
    }

    public List<Module> conflictsFor(Module module) {
        List<Module> result = new ArrayList<>();
        for (Module other : modules.values()) {
            if (other == module) continue;
            if (module.conflicts().contains(other.id()) || other.conflicts().contains(module.id())) {
                result.add(other);
            }
        }
        return result;
    }

    public void resetAll() {
        for (Module m : modules.values()) m.reset();
    }

    public List<Module> search(String query, Function<Module, String> textProvider) {
        String q = query == null ? "" : query.trim().toLowerCase();
        if (q.isEmpty()) return all();
        return modules.values().stream()
                .filter(m -> {
                    String text = textProvider == null ? m.id() : textProvider.apply(m);
                    return text != null && text.toLowerCase().contains(q);
                })
                .sorted(Comparator.comparing(Module::id))
                .toList();
    }

    public Json save() {
        Json out = Json.object();
        for (Module m : modules.values()) out.put(m.id(), m.write());
        return out;
    }

    public void load(Json root) {
        if (root == null || !root.isObject()) return;
        Json state = root.has("modules") ? root.get("modules") : root;
        for (Module m : modules.values()) {
            Json stored = state.get(m.id());
            if (!stored.isNull()) m.read(stored);
            else m.reset();
        }
    }

    public void tick(dev.aether.core.client.GameState state, float deltaSeconds) {
        for (Module m : modules.values()) {
            if (!m.isEnabled()) continue;
            try {
                m.tick(state, deltaSeconds);
            } catch (RuntimeException e) {
                Log.error("Module " + m.id() + " failed while ticking", e);
            }
        }
    }
}
