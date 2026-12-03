package dev.aether.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.aether.core.module.ModuleRegistry;
import dev.aether.core.json.Json;
import dev.aether.hud.HudLayout;
import dev.aether.modules.Modules;

class HudLayoutTest {

    private final ModuleRegistry registry = Modules.createRegistry();

    @Test
    void createsDefaultsForEveryHudModule() {
        HudLayout layout = HudLayout.defaults(registry);
        assertTrue(layout.size() >= 17);
        assertTrue(layout.has("fps"));
        assertTrue(layout.has("keystrokes"));
        assertFalse(layout.has("click_gui"));
        for (float x : List.of(-1f, 2f)) {
            layout.move("fps", x, x);
            assertTrue(layout.get("fps").x >= 0f && layout.get("fps").x <= 1f);
        }
    }

    @Test
    void snapsAndPersistsLayouts() {
        HudLayout layout = HudLayout.defaults(registry);
        assertEquals(0.5f, layout.snap(0.505f, List.of(0.5f), 0.01f));
        assertEquals(0.51f, layout.snap(0.51f, List.of(0.5f), 0.001f));
        layout.move("fps", 0.12f, 0.34f);
        layout.setScale("fps", 1.4f);
        layout.setOpacity("fps", 0.6f);
        HudLayout copy = new HudLayout();
        copy.read(Json.parse(layout.write().write()));
        assertEquals(0.12f, copy.get("fps").x, 0.0001);
        assertEquals(0.34f, copy.get("fps").y, 0.0001);
        assertEquals(1.4f, copy.get("fps").scale, 0.0001);
        assertEquals(0.6f, copy.get("fps").opacity, 0.0001);
    }

    @Test
    void undoAndRedoRestorePlacementHistory() {
        HudLayout layout = HudLayout.defaults(registry);
        float original = layout.get("fps").x;
        layout.snapshots();
        layout.move("fps", 0.9f, 0.9f);
        assertTrue(layout.undo());
        assertEquals(original, layout.get("fps").x, 0.0001);
        assertTrue(layout.redo());
        assertEquals(0.9f, layout.get("fps").x, 0.0001);
        assertFalse(layout.canRedo());
    }

    @Test
    void presetsDoNotEscapeTheScreen() {
        HudLayout layout = HudLayout.defaults(registry);
        layout.applyPreset(registry, "pvp");
        for (String id : List.of("keystrokes", "cps", "armor_status", "potion_effects")) {
            HudLayout.Placement placement = layout.get(id);
            assertTrue(placement.x >= 0f && placement.x <= 1f);
            assertTrue(placement.y >= 0f && placement.y <= 1f);
        }
    }

    @Test
    void minimalHidesSecondaryElementsAndStreamerIsReal() {
        HudLayout layout = HudLayout.defaults(registry);
        layout.applyPreset(registry, "minimal");
        assertEquals(0f, layout.get("keystrokes").opacity);
        assertEquals(1f, layout.get("fps").opacity);
        layout.applyPreset(registry, "streamer");
        assertEquals(0.9f, layout.get("fps").scale, 0.0001);
        assertTrue(layout.get("fps").x <= 0.05f);
    }
}
