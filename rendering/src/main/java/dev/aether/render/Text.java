package dev.aether.render;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;

/** Text drawing with consistent baselines, measuring, ellipsis and wrapping. */
public final class Text {

    private Text() {
    }

    public static void prepare(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    public static float width(Graphics2D g, String text, Font font) {
        if (text == null || text.isEmpty()) return 0;
        FontMetrics metrics = g.getFontMetrics(font);
        return metrics.stringWidth(text);
    }

    public static float ascent(Graphics2D g, Font font) {
        return g.getFontMetrics(font).getAscent();
    }

    public static float height(Graphics2D g, Font font) {
        return g.getFontMetrics(font).getHeight();
    }

    /** Draws with y as the text's top edge. */
    public static void draw(Graphics2D g, String text, float x, float y, Font font, int color) {
        if (text == null || text.isEmpty() || (color >>> 24) == 0) return;
        g.setFont(font);
        g.setColor(Colors.awt(color));
        g.drawString(text, x, y + g.getFontMetrics(font).getAscent());
    }

    public static void drawShadow(Graphics2D g, String text, float x, float y, Font font, int color,
                                  int shadowColor) {
        draw(g, text, x + 1, y + 1, font, shadowColor);
        draw(g, text, x, y, font, color);
    }

    public static void drawCentered(Graphics2D g, String text, float centreX, float y, Font font, int color) {
        float w = width(g, text, font);
        draw(g, text, centreX - w / 2f, y, font, color);
    }

    public static void drawRight(Graphics2D g, String text, float rightX, float y, Font font, int color) {
        float w = width(g, text, font);
        draw(g, text, rightX - w, y, font, color);
    }

    public static String ellipsize(Graphics2D g, String text, Font font, float maxWidth) {
        if (text == null) return "";
        if (width(g, text, font) <= maxWidth) return text;
        String ellipsis = "…";
        float ellipsisWidth = width(g, ellipsis, font);
        int low = 0;
        int high = text.length();
        while (low < high) {
            int mid = (low + high + 1) / 2;
            String candidate = text.substring(0, mid);
            if (width(g, candidate, font) + ellipsisWidth <= maxWidth) low = mid;
            else high = mid - 1;
        }
        return text.substring(0, Math.max(0, low)).stripTrailing() + ellipsis;
    }

    public static List<String> wrap(Graphics2D g, String text, Font font, float maxWidth) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isBlank()) return lines;
        for (String paragraph : text.split("\\n")) {
            if (paragraph.isBlank()) {
                lines.add("");
                continue;
            }
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.split(" ")) {
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (width(g, candidate, font) <= maxWidth) {
                    line.setLength(0);
                    line.append(candidate);
                } else {
                    if (!line.isEmpty()) lines.add(line.toString());
                    if (width(g, word, font) > maxWidth) {
                        // Hard-break a long token (URLs, mod ids).
                        String rest = word;
                        while (width(g, rest, font) > maxWidth && rest.length() > 1) {
                            int cut = rest.length();
                            while (cut > 1 && width(g, rest.substring(0, cut), font) > maxWidth) cut--;
                            lines.add(rest.substring(0, cut));
                            rest = rest.substring(cut);
                        }
                        line.setLength(0);
                        line.append(rest);
                    } else {
                        line.setLength(0);
                        line.append(word);
                    }
                }
            }
            if (!line.isEmpty()) lines.add(line.toString());
        }
        return lines;
    }
}
