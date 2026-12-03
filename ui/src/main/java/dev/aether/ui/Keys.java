package dev.aether.ui;

import java.awt.event.KeyEvent;

import dev.aether.core.input.Key;

/** AWT → AETHER key mapping for keybind capture. */
public final class Keys {

    private Keys() {
    }

    public static Key fromAwt(int code) {
        if (code >= KeyEvent.VK_A && code <= KeyEvent.VK_Z) {
            return Key.valueOf(String.valueOf((char) ('A' + (code - KeyEvent.VK_A))));
        }
        if (code >= KeyEvent.VK_0 && code <= KeyEvent.VK_9) {
            return Key.valueOf("NUM_" + (code - KeyEvent.VK_0));
        }
        if (code >= KeyEvent.VK_F1 && code <= KeyEvent.VK_F12) {
            return Key.valueOf("F" + (code - KeyEvent.VK_F1 + 1));
        }
        return switch (code) {
            case KeyEvent.VK_ESCAPE -> Key.ESCAPE;
            case KeyEvent.VK_ENTER -> Key.ENTER;
            case KeyEvent.VK_TAB -> Key.TAB;
            case KeyEvent.VK_BACK_SPACE -> Key.BACKSPACE;
            case KeyEvent.VK_DELETE -> Key.DELETE;
            case KeyEvent.VK_INSERT -> Key.INSERT;
            case KeyEvent.VK_HOME -> Key.HOME;
            case KeyEvent.VK_END -> Key.END;
            case KeyEvent.VK_PAGE_UP -> Key.PAGE_UP;
            case KeyEvent.VK_PAGE_DOWN -> Key.PAGE_DOWN;
            case KeyEvent.VK_UP -> Key.UP;
            case KeyEvent.VK_DOWN -> Key.DOWN;
            case KeyEvent.VK_LEFT -> Key.LEFT;
            case KeyEvent.VK_RIGHT -> Key.RIGHT;
            case KeyEvent.VK_SHIFT -> Key.LEFT_SHIFT;
            case KeyEvent.VK_CONTROL -> Key.LEFT_CONTROL;
            case KeyEvent.VK_ALT -> Key.LEFT_ALT;
            case KeyEvent.VK_META -> Key.LEFT_SUPER;
            case KeyEvent.VK_SPACE -> Key.SPACE;
            case KeyEvent.VK_CAPS_LOCK -> Key.CAPS_LOCK;
            case KeyEvent.VK_MINUS -> Key.MINUS;
            case KeyEvent.VK_EQUALS -> Key.EQUALS;
            case KeyEvent.VK_OPEN_BRACKET -> Key.LEFT_BRACKET;
            case KeyEvent.VK_CLOSE_BRACKET -> Key.RIGHT_BRACKET;
            case KeyEvent.VK_BACK_SLASH -> Key.BACKSLASH;
            case KeyEvent.VK_SEMICOLON -> Key.SEMICOLON;
            case KeyEvent.VK_QUOTE -> Key.APOSTROPHE;
            case KeyEvent.VK_COMMA -> Key.COMMA;
            case KeyEvent.VK_PERIOD -> Key.PERIOD;
            case KeyEvent.VK_SLASH -> Key.SLASH;
            case KeyEvent.VK_BACK_QUOTE -> Key.GRAVE;
            default -> Key.NONE;
        };
    }
}
