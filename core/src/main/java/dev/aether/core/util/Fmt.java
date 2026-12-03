package dev.aether.core.util;

import java.time.Duration;
import java.util.Locale;

/** Formatting helpers shared by UI, download cards and logs. */
public final class Fmt {

    private Fmt() {
    }

    public static String bytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double value = bytes;
        String[] units = {"KB", "MB", "GB", "TB"};
        int unit = -1;
        do {
            value /= 1024;
            unit++;
        } while (value >= 1024 && unit < units.length - 1);
        if (value >= 100) return String.format(Locale.ROOT, "%.0f %s", value, units[unit]);
        if (value >= 10) return String.format(Locale.ROOT, "%.1f %s", value, units[unit]);
        return String.format(Locale.ROOT, "%.2f %s", value, units[unit]);
    }

    public static String speed(double bytesPerSecond) {
        if (bytesPerSecond <= 0) return "—";
        return bytes((long) bytesPerSecond) + "/s";
    }

    public static String duration(long seconds) {
        if (seconds < 0) return "—";
        if (seconds < 60) return seconds + "s";
        long minutes = seconds / 60;
        long secs = seconds % 60;
        if (minutes < 60) return minutes + "m " + secs + "s";
        long hours = minutes / 60;
        minutes %= 60;
        return hours + "h " + minutes + "m";
    }

    public static String duration(Duration duration) {
        return duration == null ? "—" : duration(duration.getSeconds());
    }

    public static String count(long value) {
        if (value >= 1_000_000_000L) return trim(value / 1_000_000_000.0) + "B";
        if (value >= 1_000_000L) return trim(value / 1_000_000.0) + "M";
        if (value >= 1_000L) return trim(value / 1_000.0) + "K";
        return Long.toString(value);
    }

    private static String trim(double value) {
        if (value >= 100) return String.format(Locale.ROOT, "%.0f", value);
        if (value >= 10) return String.format(Locale.ROOT, "%.1f", value).replace(".0", "");
        return String.format(Locale.ROOT, "%.1f", value).replace(".0", "");
    }

    public static String percent(double fraction) {
        return String.format(Locale.ROOT, "%.0f%%", Math.max(0, Math.min(1, fraction)) * 100);
    }

    public static String shortId(String id) {
        if (id == null) return "";
        return id.length() <= 8 ? id : id.substring(0, 8);
    }

    public static String coords(double x, double y, double z, int decimals) {
        String fmt = "%." + Math.max(0, Math.min(6, decimals)) + "f";
        return String.format(Locale.ROOT, fmt, x) + ", " + String.format(Locale.ROOT, fmt, y)
                + ", " + String.format(Locale.ROOT, fmt, z);
    }

    public static String truncate(String text, int max) {
        if (text == null) return "";
        String clean = text.replaceAll("\\s+", " ").trim();
        if (clean.length() <= max) return clean;
        return clean.substring(0, Math.max(0, max - 1)) + "…";
    }

    public static String stripMarkdown(String markdown) {
        if (markdown == null) return "";
        String text = markdown
                .replaceAll("```[\\s\\S]*?```", " ")
                .replaceAll("!\\[[^]]*]\\([^)]*\\)", " ")
                .replaceAll("\\[([^]]*)]\\([^)]*\\)", "$1")
                .replaceAll("[#*_>`|-]+", " ")
                .replaceAll("<[^>]+>", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return text;
    }

    public static String capitalize(String word) {
        if (word == null || word.isEmpty()) return "";
        return Character.toUpperCase(word.charAt(0)) + word.substring(1);
    }
}
