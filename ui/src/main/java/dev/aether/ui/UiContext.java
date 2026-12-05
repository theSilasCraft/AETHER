package dev.aether.ui;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import dev.aether.config.AppConfig;
import dev.aether.glass.GlassRenderer;
import dev.aether.glass.GlassStyle;
import dev.aether.glass.Theme;
import dev.aether.i18n.Localizer;
import dev.aether.render.Colors;
import dev.aether.render.Fonts;
import dev.aether.render.Rect;
import dev.aether.render.Text;

/** Everything a widget needs to paint: theme, glass, translations and animation policy. */
public final class UiContext {

    /** Measuring only needs a scratch Graphics2D; reuse one per thread instead of allocating. */
    private static final ThreadLocal<Graphics2D> MEASURE = ThreadLocal.withInitial(() ->
            new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics());

    public Theme theme;
    public GlassStyle glassStyle;
    public final GlassRenderer glass;
    public final Localizer loc;
    public final AppConfig config;

    public UiContext(Theme theme, GlassStyle glassStyle, GlassRenderer glass, Localizer loc, AppConfig config) {
        this.theme = theme;
        this.glassStyle = glassStyle;
        this.glass = glass;
        this.loc = loc;
        this.config = config;
    }

    public String tr(String key, Object... args) {
        return loc.tr(key, args);
    }

    public boolean animations() {
        return config.animations && !config.reducedMotion;
    }

    public float speed() {
        return animations() ? 1f : 30f;
    }

    public void panel(Graphics2D g, Rect rect, float radius, int elevation) {
        glass.drawPanel(g, rect, radius, glassStyle, theme, elevation);
    }

    public void card(Graphics2D g, Rect rect) {
        panel(g, rect, theme.radius * 0.8f, 1);
    }

    public void inset(Graphics2D g, Rect rect, float radius, float strength) {
        glass.drawInset(g, rect, radius, glassStyle, theme, strength);
    }

    public void glow(Graphics2D g, Rect rect, float intensity) {
        glass.drawGlow(g, rect, theme, intensity);
    }

    public void text(Graphics2D g, String text, float x, float y, float size, int colour) {
        Text.draw(g, text, x, y, Fonts.ui(size), colour);
    }

    public void textMedium(Graphics2D g, String text, float x, float y, float size, int colour) {
        Text.draw(g, text, x, y, Fonts.semibold(size), colour);
    }

    public void textKey(Graphics2D g, String key, float x, float y, float size, int colour) {
        text(g, tr(key), x, y, size, colour);
    }

    public void textCentred(Graphics2D g, String text, float centreX, float y, float size, int colour) {
        Text.drawCentered(g, text, centreX, y, Fonts.ui(size), colour);
    }

    public float width(String text, float size) {
        return Text.width(MEASURE.get(), text, Fonts.ui(size));
    }

    public float widthKey(String key, float size) {
        return width(tr(key), size);
    }

    public void divider(Graphics2D g, float x, float y, float width) {
        g.setColor(Colors.awt(theme.divider));
        g.fillRect(Math.round(x), Math.round(y), Math.round(width), 1);
    }

    public int accent() {
        return theme.accent;
    }

    public int text() {
        return theme.text;
    }

    public int secondary() {
        return theme.textSecondary;
    }

    public int muted() {
        return theme.textMuted;
    }

    public UiContext withTheme(Theme next) {
        return new UiContext(next, glassStyle, glass, loc, config);
    }
}
