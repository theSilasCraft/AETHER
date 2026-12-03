package dev.aether.core.input;

import java.util.Locale;

/**
 * Platform-neutral key tokens. Names mirror GLFW so an in-game adapter can map them with
 * a single switch without re-defining the user's saved binds.
 */
public enum Key {
    NONE(0),
    ESCAPE(256), ENTER(257), TAB(258), BACKSPACE(259), INSERT(260), DELETE(261),
    RIGHT(262), LEFT(263), DOWN(264), UP(265), PAGE_UP(266), PAGE_DOWN(267), HOME(268), END(269),
    CAPS_LOCK(280), SCROLL_LOCK(281), NUM_LOCK(282), PRINT_SCREEN(283), PAUSE(284),
    F1(290), F2(291), F3(292), F4(293), F5(294), F6(295), F7(296), F8(297), F9(298), F10(299),
    F11(300), F12(301),
    LEFT_SHIFT(340), LEFT_CONTROL(341), LEFT_ALT(342), LEFT_SUPER(343),
    RIGHT_SHIFT(344), RIGHT_CONTROL(345), RIGHT_ALT(346), RIGHT_SUPER(347),
    MENU(348),
    GRAVE(96), MINUS(45), EQUALS(61), LEFT_BRACKET(91), RIGHT_BRACKET(93), BACKSLASH(92),
    SEMICOLON(59), APOSTROPHE(39), COMMA(44), PERIOD(46), SLASH(47),
    SPACE(32),
    NUM_0(48), NUM_1(49), NUM_2(50), NUM_3(51), NUM_4(52), NUM_5(53), NUM_6(54), NUM_7(55),
    NUM_8(56), NUM_9(57),
    A(65), B(66), C(67), D(68), E(69), F(70), G(71), H(72), I(73), J(74), K(75), L(76), M(77),
    N(78), O(79), P(80), Q(81), R(82), S(83), T(84), U(85), V(86), W(87), X(88), Y(89), Z(90),
    MOUSE_LEFT(-1), MOUSE_RIGHT(-2), MOUSE_MIDDLE(-3),
    MOUSE_4(-4), MOUSE_5(-5);

    private final int code;

    Key(int code) {
        this.code = code;
    }

    public int glfwCode() {
        return code;
    }

    public String i18nKey() {
        return "key." + name().toLowerCase(Locale.ROOT);
    }

    /** Human-readable fallback when a translation is missing. */
    public String label() {
        String n = name();
        if (n.startsWith("MOUSE_")) return "M" + n.substring(6);
        if (n.length() == 1) return n;
        String[] parts = n.split("_");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.equals("NUM") && parts.length == 2) {
                sb.append(parts[1]);
                return sb.toString();
            }
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1).toLowerCase(Locale.ROOT));
        }
        return sb.toString();
    }

    public static Key byName(String name) {
        if (name == null || name.isBlank()) return NONE;
        try {
            return valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return NONE;
        }
    }

    public static Key byGlfwCode(int code) {
        for (Key k : values()) {
            if (k.code == code) return k;
        }
        return NONE;
    }

    public boolean isMouse() {
        return this == MOUSE_LEFT || this == MOUSE_RIGHT || this == MOUSE_MIDDLE
                || this == MOUSE_4 || this == MOUSE_5;
    }
}
