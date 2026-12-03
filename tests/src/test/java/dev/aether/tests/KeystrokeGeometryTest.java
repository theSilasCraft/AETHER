package dev.aether.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import dev.aether.core.client.GameState;
import dev.aether.core.setting.Setting;
import dev.aether.modules.HudCoreModules.Keystrokes;

/** The module must report the bounds it actually draws, or the editor and HUD overlap. */
class KeystrokeGeometryTest {

    @SuppressWarnings("unchecked")
    private static void set(Keystrokes keys, String id, Object value) {
        ((Setting<Object>) keys.setting(id)).set(value);
    }

    @Test
    void stackedLayoutDeclaresAllFourRows() {
        Keystrokes keys = new Keystrokes();
        GameState state = new GameState();
        // 18px keys, 3px gaps, WASD + space + shift/mouse rows.
        assertEquals(81f, keys.height(null, state));
        assertEquals(81f, keys.width(null, state));
    }

    @Test
    void separateLayoutDeclaresTheSpaceBarRow() {
        Keystrokes keys = new Keystrokes();
        GameState state = new GameState();
        set(keys, "layout", "separate");
        // WASD (3 keys) then the space bar (2 keys) with a gap between the blocks.
        assertEquals(5 * 18f + 4 * 3f, keys.width(null, state));
        assertEquals(2 * 18f + 3f, keys.height(null, state));
    }
}
