package dev.aether.render;

import java.awt.Color;
import java.util.Locale;

/** ARGB colour helpers. AETHER stores every colour as a packed int (0xAARRGGBB). */
public final class Colors {

    private Colors() {
    }

    public static int argb(int a, int r, int g, int b) {
        return ((a & 0xFF) << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    public static int rgb(int r, int g, int b) {
        return argb(255, r, g, b);
    }

    public static int alpha(int color) {
        return (color >>> 24) & 0xFF;
    }

    public static int red(int color) {
        return (color >>> 16) & 0xFF;
    }

    public static int green(int color) {
        return (color >>> 8) & 0xFF;
    }

    public static int blue(int color) {
        return color & 0xFF;
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((Math.max(0, Math.min(255, alpha)) & 0xFF) << 24);
    }

    public static int withAlphaF(int color, float alpha) {
        return withAlpha(color, Math.round(alpha * 255));
    }

    public static int opaque(int color) {
        return color | 0xFF000000;
    }

    public static int mix(int a, int b, float t) {
        float clamped = Math.max(0, Math.min(1, t));
        int alpha = Math.round(alpha(a) + (alpha(b) - alpha(a)) * clamped);
        int r = Math.round(red(a) + (red(b) - red(a)) * clamped);
        int g = Math.round(green(a) + (green(b) - green(a)) * clamped);
        int bl = Math.round(blue(a) + (blue(b) - blue(a)) * clamped);
        return argb(alpha, r, g, bl);
    }

    public static int lighten(int color, float amount) {
        return mix(color, withAlpha(0xFFFFFFFF, alpha(color)), amount);
    }

    public static int darken(int color, float amount) {
        return mix(color, withAlpha(0xFF000000, alpha(color)), amount);
    }

    public static int saturate(int color, float factor) {
        float[] hsb = Color.RGBtoHSB(red(color), green(color), blue(color), null);
        hsb[1] = Math.max(0, Math.min(1, hsb[1] * factor));
        int rgb = Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]);
        return withAlpha(rgb, alpha(color));
    }

    public static int multiplyAlpha(int color, float factor) {
        return withAlpha(color, Math.round(alpha(color) * factor));
    }

    public static int parse(String hex, int fallback) {
        if (hex == null) return fallback;
        String s = hex.trim();
        if (s.startsWith("#")) s = s.substring(1);
        if (s.startsWith("0x") || s.startsWith("0X")) s = s.substring(2);
        try {
            if (s.length() == 3) {
                int r = Integer.parseInt(s.substring(0, 1).repeat(2), 16);
                int g = Integer.parseInt(s.substring(1, 2).repeat(2), 16);
                int b = Integer.parseInt(s.substring(2, 3).repeat(2), 16);
                return rgb(r, g, b);
            }
            if (s.length() == 6) return (int) (0xFF000000L | Long.parseLong(s, 16));
            if (s.length() == 8) return (int) Long.parseLong(s, 16);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
        return fallback;
    }

    public static String hex(int color) {
        return String.format(Locale.ROOT, "#%08X", color);
    }

    public static String hexRgb(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF);
    }

    /** Chooses black or white text for legibility on a surface. */
    public static int contrasting(int background) {
        double luminance = luminance(background);
        return luminance > 0.55 ? 0xFF0B0D12 : 0xFFFFFFFF;
    }

    public static double luminance(int color) {
        double r = linear(red(color) / 255.0);
        double g = linear(green(color) / 255.0);
        double b = linear(blue(color) / 255.0);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double linear(double channel) {
        return channel <= 0.03928 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
    }

    public static double contrastRatio(int a, int b) {
        double la = luminance(a) + 0.05;
        double lb = luminance(b) + 0.05;
        return la > lb ? la / lb : lb / la;
    }

    public static Color awt(int argb) {
        return new Color(argb, true);
    }

    public static int fromAwt(Color color) {
        return color.getRGB();
    }

    public static int hsv(float hue, float saturation, float brightness, int alpha) {
        return withAlpha(Color.HSBtoRGB(hue, saturation, brightness), alpha);
    }
}
