package dev.aether.modules;

import dev.aether.core.client.HudCanvas;
import dev.aether.render.Colors;

/** Small shared helpers for HUD module rendering. */
final class HudUtil {

    private HudUtil() {
    }

    static final int GREEN = 0xFF4ADE80;
    static final int AMBER = 0xFFFBBF24;
    static final int RED = 0xFFFB7185;
    static final int WHITE = 0xFFF5F7FF;

    static int plate(int opacity) {
        return Colors.argb(Math.round(Math.max(0, Math.min(100, opacity)) * 2.0f), 0, 0, 0);
    }

    static void plate(HudCanvas canvas, float x, float y, float w, float h, float radius, boolean background,
                      int opacity) {
        if (!background) return;
        canvas.rect(x, y, w, h, radius, plate(opacity));
    }

    static int fpsColor(float fps, boolean thresholds) {
        if (!thresholds) return WHITE;
        if (fps >= 100) return GREEN;
        if (fps >= 45) return AMBER;
        return RED;
    }

    static int pingColor(int ping, boolean thresholds) {
        if (!thresholds) return WHITE;
        if (ping <= 60) return GREEN;
        if (ping <= 140) return AMBER;
        return RED;
    }

    static int durabilityColor(int percent, boolean thresholds) {
        if (!thresholds) return WHITE;
        if (percent > 60) return GREEN;
        if (percent > 25) return AMBER;
        return RED;
    }

    static String effectLevel(int amplifier) {
        return switch (amplifier) {
            case 0 -> "";
            case 1 -> "II";
            case 2 -> "III";
            case 3 -> "IV";
            default -> Integer.toString(amplifier + 1);
        };
    }

    static int effectColor(String id) {
        if (id == null) return WHITE;
        return switch (id) {
            case "speed" -> 0xFF7DD3FC;
            case "haste" -> 0xFFFBBF24;
            case "strength" -> 0xFFF87171;
            case "jump_boost" -> 0xFF86EFAC;
            case "regeneration" -> 0xFFFB7185;
            case "resistance", "absorption" -> 0xFFE2E8F0;
            case "fire_resistance" -> 0xFFFB923C;
            case "water_breathing" -> 0xFF60A5FA;
            case "invisibility" -> 0xFFCBD5E1;
            case "night_vision" -> 0xFFA78BFA;
            case "poison" -> 0xFF84CC16;
            case "weakness" -> 0xFF94A3B8;
            case "slowness" -> 0xFF64748B;
            default -> 0xFF7C8CFF;
        };
    }

    static String clock(long millis) {
        java.time.LocalTime time = java.time.LocalTime.now();
        java.time.format.DateTimeFormatter formatter =
                java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss", java.util.Locale.ROOT);
        return formatter.format(time);
    }

    static String duration(int totalSeconds) {
        int seconds = Math.max(0, totalSeconds);
        int minutes = seconds / 60;
        int rest = seconds % 60;
        return String.format(java.util.Locale.ROOT, "%d:%02d", minutes, rest);
    }

    static String percentBar(int percent, int width) {
        int filled = Math.max(0, Math.min(width, Math.round(width * percent / 100f)));
        StringBuilder sb = new StringBuilder(width);
        for (int i = 0; i < width; i++) sb.append(i < filled ? '|' : ' ');
        return sb.toString();
    }
}
