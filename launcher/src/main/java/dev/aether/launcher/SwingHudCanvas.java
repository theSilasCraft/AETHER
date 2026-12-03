package dev.aether.launcher;

import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayDeque;
import java.util.Deque;

import dev.aether.core.client.HudCanvas;
import dev.aether.render.Colors;
import dev.aether.render.Fonts;
import dev.aether.render.Shapes;

/** Java2D implementation of the module HUD contract, in Minecraft GUI pixels. */
public final class SwingHudCanvas implements HudCanvas {

    private final Graphics2D g;
    private final Deque<Shape> clips = new ArrayDeque<>();

    public SwingHudCanvas(Graphics2D graphics) {
        this.g = graphics;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }

    public Graphics2D graphics() {
        return g;
    }

    private Font font(float size) {
        return Fonts.ui(size);
    }

    @Override
    public void text(String text, float x, float y, float size, int argb, boolean shadow) {
        if (text == null || text.isEmpty()) return;
        g.setFont(font(size));
        if (shadow) {
            g.setColor(Colors.awt(Colors.withAlpha(0xFF000000, Math.min(210, Colors.alpha(argb) + 20))));
            g.drawString(text, x + Math.max(1, size * 0.08f), y + Math.max(1, size * 0.1f));
        }
        g.setColor(Colors.awt(argb));
        g.drawString(text, x, y);
    }

    @Override
    public float textWidth(String text, float size) {
        if (text == null) return 0;
        g.setFont(font(size));
        return g.getFontMetrics().stringWidth(text);
    }

    @Override
    public float lineHeight(float size) {
        g.setFont(font(size));
        FontMetrics metrics = g.getFontMetrics();
        return metrics.getAscent() + metrics.getDescent();
    }

    @Override
    public void rect(float x, float y, float width, float height, float radius, int argb) {
        Shapes.fillRound(g, x, y, width, height, radius, argb);
    }

    @Override
    public void outline(float x, float y, float width, float height, float radius, float thickness, int argb) {
        Shapes.strokeRound(g, x, y, width, height, radius, thickness, argb);
    }

    @Override
    public void gradientV(float x, float y, float width, float height, float radius, int topArgb, int bottomArgb) {
        Shape shape = new RoundRectangle2D.Float(x, y, width, height, radius * 2, radius * 2);
        Shapes.verticalGradient(g, shape, y, y + height, topArgb, bottomArgb);
    }

    @Override
    public void circle(float centreX, float centreY, float radius, int argb) {
        Shapes.fill(g, new Ellipse2D.Float(centreX - radius, centreY - radius, radius * 2, radius * 2), argb);
    }

    @Override
    public void ring(float centreX, float centreY, float radius, float thickness, int argb) {
        g.setColor(Colors.awt(argb));
        g.setStroke(new BasicStroke(thickness, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Float(centreX - radius, centreY - radius, radius * 2, radius * 2));
    }

    @Override
    public void arc(float centreX, float centreY, float radius, float startDegrees, float sweepDegrees,
                    float thickness, int argb) {
        g.setColor(Colors.awt(argb));
        g.setStroke(new BasicStroke(Math.max(1, thickness), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Float(centreX - radius, centreY - radius, radius * 2, radius * 2,
                startDegrees, sweepDegrees, Arc2D.OPEN));
    }

    @Override
    public void line(float x1, float y1, float x2, float y2, float thickness, int argb) {
        g.setColor(Colors.awt(argb));
        g.setStroke(new BasicStroke(Math.max(1, thickness), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new java.awt.geom.Line2D.Float(x1, y1, x2, y2));
    }

    @Override
    public void item(String itemId, float x, float y, float size) {
        String raw = itemId == null ? "" : itemId;
        if (raw.startsWith("minecraft:")) raw = raw.substring("minecraft:".length());
        int hash = Math.abs(raw.hashCode());
        int hue = hash % 360;
        int base = java.awt.Color.HSBtoRGB(hue / 360f, 0.55f, 0.82f);
        Shapes.fillRound(g, x, y, size, size, size * 0.16f, 0xFF000000 | base);
        Shapes.strokeRound(g, x + 0.5f, y + 0.5f, size - 1, size - 1, size * 0.16f, 1,
                Colors.withAlpha(0xFFFFFFFF, 56));
        String glyph = raw.isBlank() ? "?" : raw.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
        g.setFont(Fonts.bold(size * 0.48f));
        FontMetrics metrics = g.getFontMetrics();
        int glyphWidth = metrics.stringWidth(glyph);
        int glyphHeight = metrics.getAscent();
        g.setColor(Colors.awt(Colors.withAlpha(0xFF000000, 90)));
        g.drawString(glyph, x + (size - glyphWidth) / 2f + 0.8f, y + (size + glyphHeight) / 2f - 1f);
        g.setColor(Colors.awt(0xFFFFFFFF));
        g.drawString(glyph, x + (size - glyphWidth) / 2f, y + (size + glyphHeight) / 2f - 2f);
    }

    @Override
    public void pushClip(float x, float y, float width, float height) {
        clips.push(g.getClip());
        g.clip(new java.awt.geom.Rectangle2D.Float(x, y, width, height));
    }

    @Override
    public void popClip() {
        if (clips.isEmpty()) return;
        Shape previous = clips.pop();
        g.setClip(previous);
    }
}
