package dev.aether.hud;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.aether.core.client.HudModule;
import dev.aether.core.json.Json;
import dev.aether.core.module.Module;
import dev.aether.core.module.ModuleRegistry;

/**
 * HUD element placement in normalised screen coordinates. Normalised coordinates make a
 * layout resolution-independent: the same profile renders correctly at 1080p, 1440p or 4K
 * and at any Minecraft GUI scale.
 */
public final class HudLayout {

    public static final class Placement {
        public float x;
        public float y;
        public float scale = 1f;
        public float opacity = 1f;
        public boolean locked;

        public Placement(float x, float y) {
            this.x = clamp(x);
            this.y = clamp(y);
        }

        public Placement copy() {
            Placement p = new Placement(x, y);
            p.scale = scale;
            p.opacity = opacity;
            p.locked = locked;
            return p;
        }

        private static float clamp(float value) {
            return Math.max(0f, Math.min(1f, value));
        }
    }

    private final Map<String, Placement> placements = new LinkedHashMap<>();
    private final Deque<String> undo = new ArrayDeque<>();
    private final Deque<String> redo = new ArrayDeque<>();

    public static HudLayout defaults(ModuleRegistry registry) {
        HudLayout layout = new HudLayout();
        for (Module module : registry.all()) {
            if (module instanceof HudModule hud) {
                layout.placements.put(module.id(), new Placement(hud.defaultX(), hud.defaultY()));
            }
        }
        return layout;
    }

    public Placement get(String moduleId) {
        return placements.computeIfAbsent(moduleId, id -> new Placement(0.5f, 0.5f));
    }

    public boolean has(String moduleId) {
        return placements.containsKey(moduleId);
    }

    public void move(String moduleId, float x, float y) {
        Placement placement = get(moduleId);
        placement.x = Placement.clamp(x);
        placement.y = Placement.clamp(y);
    }

    public void setScale(String moduleId, float scale) {
        get(moduleId).scale = Math.max(0.6f, Math.min(2.2f, scale));
    }

    public void setOpacity(String moduleId, float opacity) {
        get(moduleId).opacity = Math.max(0.1f, Math.min(1f, opacity));
    }

    public void resetElement(HudModule module) {
        Placement placement = get(module.id());
        placement.x = module.defaultX();
        placement.y = module.defaultY();
        placement.scale = 1f;
        placement.opacity = 1f;
    }

    public void resetAll(ModuleRegistry registry) {
        snapshots();
        placements.clear();
        for (Module module : registry.all()) {
            if (module instanceof HudModule hud) {
                placements.put(module.id(), new Placement(hud.defaultX(), hud.defaultY()));
            }
        }
    }

    /** Clamp placements so no element starts fully outside the screen. */
    public void normalise(ModuleRegistry registry) {
        for (Map.Entry<String, Placement> entry : placements.entrySet()) {
            Placement p = entry.getValue();
            p.x = Math.max(0.0f, Math.min(0.96f, p.x));
            p.y = Math.max(0.0f, Math.min(0.96f, p.y));
        }
    }

    public float snap(float value, List<Float> guides, float threshold) {
        for (float guide : guides) {
            if (Math.abs(value - guide) <= threshold) return guide;
        }
        return value;
    }

    public Json write() {
        Json elements = Json.object();
        for (Map.Entry<String, Placement> entry : placements.entrySet()) {
            Placement p = entry.getValue();
            elements.put(entry.getKey(), Json.object()
                    .put("x", p.x)
                    .put("y", p.y)
                    .put("scale", p.scale)
                    .put("opacity", p.opacity)
                    .put("locked", p.locked));
        }
        return Json.object().put("elements", elements);
    }

    public void read(Json json) {
        if (json == null || !json.isObject()) return;
        Json elements = json.get("elements");
        placements.clear();
        for (String key : elements.keys()) {
            Json node = elements.get(key);
            Placement placement = new Placement(node.get("x").asFloat(0.5f), node.get("y").asFloat(0.5f));
            placement.scale = Math.max(0.6f, Math.min(2.2f, node.get("scale").asFloat(1f)));
            placement.opacity = Math.max(0.1f, Math.min(1f, node.get("opacity").asFloat(1f)));
            placement.locked = node.get("locked").asBoolean(false);
            placements.put(key, placement);
        }
    }

    public HudLayout copy() {
        HudLayout copy = new HudLayout();
        for (Map.Entry<String, Placement> entry : placements.entrySet()) {
            copy.placements.put(entry.getKey(), entry.getValue().copy());
        }
        return copy;
    }

    /* -------------------------------------------------------------------- history */

    public void snapshots() {
        undo.push(write().write());
        while (undo.size() > 40) undo.removeLast();
        redo.clear();
    }

    public boolean undo() {
        if (undo.isEmpty()) return false;
        redo.push(write().write());
        read(Json.parse(undo.pop()));
        return true;
    }

    public boolean redo() {
        if (redo.isEmpty()) return false;
        undo.push(write().write());
        read(Json.parse(redo.pop()));
        return true;
    }

    public boolean canUndo() {
        return !undo.isEmpty();
    }

    public boolean canRedo() {
        return !redo.isEmpty();
    }

    public void clearHistory() {
        undo.clear();
        redo.clear();
    }

    /** Curated presets used by the editor's "Presets" control. */
    public void applyPreset(ModuleRegistry registry, String preset) {
        snapshots();
        placements.clear();
        for (Module module : registry.all()) {
            if (!(module instanceof HudModule hud)) continue;
            Placement placement = new Placement(hud.defaultX(), hud.defaultY());
            switch (preset) {
                case "minimal" -> {
                    if (!List.of("fps", "coordinates", "watermark", "crosshair").contains(module.id())) {
                        // A true minimal layout hides secondary elements instead of parking
                        // them half-off-screen; the editor still shows them dimmed.
                        placement.opacity = 0f;
                    }
                }
                case "streamer" -> {
                    placement.scale = 0.9f;
                    switch (module.id()) {
                        case "fps", "cps" -> {
                            placement.x = 0.012f;
                            placement.y = 0.012f;
                        }
                        case "coordinates", "ping" -> {
                            placement.x = 0.80f;
                            placement.y = 0.012f;
                        }
                        case "keystrokes" -> {
                            placement.x = 0.012f;
                            placement.y = 0.70f;
                        }
                        case "armor_status", "potion_effects" -> {
                            placement.x = 0.84f;
                            placement.y = 0.62f;
                        }
                        default -> {
                            placement.x = 0.84f;
                            placement.y = 0.20f;
                        }
                    }
                }
                case "pvp" -> {
                    switch (module.id()) {
                        case "keystrokes" -> {
                            placement.x = 0.012f;
                            placement.y = 0.72f;
                        }
                        case "cps" -> {
                            placement.x = 0.012f;
                            placement.y = 0.66f;
                        }
                        case "armor_status" -> {
                            placement.x = 0.86f;
                            placement.y = 0.72f;
                        }
                        case "potion_effects" -> {
                            placement.x = 0.86f;
                            placement.y = 0.08f;
                        }
                        case "session_statistics" -> {
                            placement.x = 0.012f;
                            placement.y = 0.30f;
                        }
                        default -> {
                        }
                    }
                }
                case "compact" -> {
                    placement.scale = 0.85f;
                }
                default -> {
                }
            }
            placements.put(module.id(), placement);
        }
    }

    public int size() {
        return placements.size();
    }
}
