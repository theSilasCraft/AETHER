package dev.aether.glass;

import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.MultipleGradientPaint;
import java.awt.Paint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

import dev.aether.render.Blur;
import dev.aether.render.Colors;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;

/**
 * Composites the frosted-glass surfaces.
 *
 * <p>The backdrop is blurred once per optical change (not per panel) and every panel samples
 * that shared layer, which is what makes five materials affordable at 60 fps. Panels layer:
 * shadow → blurred backdrop → tint → sheen → specular band → edge light → grain.</p>
 */
public final class GlassRenderer {

    private Image backdrop;
    private int backdropVersion = -1;
    private int width = 1;
    private int height = 1;
    private BufferedImage blurred;
    private String opticalKey = "";
    private int blurredVersion = -2;

    /** Panel surfaces change only on a blur/style/theme/bounds change, not every frame. */
    private final Map<String, BufferedImage> panelCache = new LinkedHashMap<>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest) {
            return size() > 48;
        }
    };
    private final Map<String, BufferedImage> glowCache = new LinkedHashMap<>(8, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest) {
            return size() > 12;
        }
    };

    public void setBackdrop(Image image, int version, int width, int height) {
        // A new glass version means a new blur source (or the first frame), so cached
        // surfaces that were built from the previous blur are no longer valid.
        if (version != this.backdropVersion || width != this.width || height != this.height) {
            panelCache.clear();
        }
        this.backdrop = image;
        this.backdropVersion = version;
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
    }

    /** Drops the screen-specific panel surfaces without touching the shared blur. */
    public void clearPanels() {
        panelCache.clear();
    }

    /** Drops every cached surface, for example after a theme or glass-style change. */
    public void invalidate() {
        panelCache.clear();
        glowCache.clear();
        blurred = null;
        blurredVersion = -2;
        opticalKey = "";
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    private BufferedImage ensureBlurred(GlassStyle style) {
        if (backdrop == null) return null;
        // Dimensions are part of the optical key: a resize can reuse the same backdrop
        // version while the old blurred image is now the wrong size.
        String key = style.quality.id() + "-" + Math.round(style.blur * 20) + "-" + width + "x" + height;
        if (blurred != null && backdropVersion == blurredVersion && key.equals(opticalKey)) return blurred;
        BufferedImage source;
        if (backdrop instanceof BufferedImage bi) {
            source = bi;
        } else {
            source = new BufferedImage(backdrop.getWidth(null), backdrop.getHeight(null),
                    BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D g = source.createGraphics();
            g.drawImage(backdrop, 0, 0, null);
            g.dispose();
        }
        BufferedImage scaled = Blur.downscale(source, style.quality.backdropScale());
        int radius = Math.max(1, Math.round(style.quality.blurRadius() * (0.35f + style.blur)));
        blurred = Blur.blur(scaled, radius, style.quality.blurPasses());
        blurredVersion = backdropVersion;
        opticalKey = key;
        panelCache.clear();
        return blurred;
    }

    /**
     * Draws one glass panel. Callers should draw their content afterwards.
     *
     * @param elevation 0 = flat chip, 1 = standard panel, 2 = raised modal
     */
    public void drawPanel(Graphics2D g, Rect bounds, float radius, GlassStyle style, Theme theme, int elevation) {
        if (bounds.w() <= 1 || bounds.h() <= 1) return;
        float r = Math.max(0, Math.min(radius, Math.min(bounds.w(), bounds.h()) / 2f));
        float shadowAlpha = style.shadow * (elevation >= 2 ? 0.55f : elevation == 1 ? 0.38f : 0.22f);
        int shadowOffset = elevation >= 2 ? 6 : 3;
        int pad = shadowAlpha > 0.01f ? Math.max(4, Math.round(10 + style.blur * 18)) : 0;

        String key = bounds.x() + "," + bounds.y() + "," + bounds.w() + "," + bounds.h()
                + "," + r + "," + elevation + "," + style.signature() + "," + theme.light
                + "," + Integer.toHexString(theme.accent);
        int ox = (int) Math.floor(bounds.x()) - pad;
        int oy = (int) Math.floor(bounds.y()) - pad;
        int iw = Math.max(1, (int) Math.ceil(bounds.right()) - ox + pad);
        int ih = Math.max(1, (int) Math.ceil(bounds.bottom()) - oy + pad
                + (shadowAlpha > 0.01f ? shadowOffset : 0));
        BufferedImage cached = panelCache.get(key);
        if (cached == null || cached.getWidth() != iw || cached.getHeight() != ih) {
            cached = new BufferedImage(iw, ih, BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D cg = cached.createGraphics();
            cg.translate(-ox, -oy);
            cg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            cg.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            if (shadowAlpha > 0.01f) {
                Shapes.shadow(cg, bounds.x(), bounds.y() + shadowOffset, bounds.w(), bounds.h(), r,
                        10 + style.blur * 18, Colors.argb(Math.round(shadowAlpha * 255), 0, 0, 0));
            }
            paintGlass(cg, bounds, r, style, theme, elevation);
            cg.dispose();
            panelCache.put(key, cached);
        }
        g.drawImage(cached, ox, oy, null);
    }

    /** Paints the glass material itself; callers cache the result per panel. */
    private void paintGlass(Graphics2D g, Rect bounds, float r, GlassStyle style, Theme theme,
                            int elevation) {
        Shape shape = Shapes.rounded(bounds.x(), bounds.y(), bounds.w(), bounds.h(), r);
        Graphics2D layer = (Graphics2D) g.create();
        layer.clip(shape);
        layer.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR);

        if (style.reducedTransparency) {
            layer.setColor(Colors.awt(theme.light ? 0xFFF7F9FC : 0xFF0B0F18));
            layer.fill(shape);
        } else {
            BufferedImage blur = ensureBlurred(style);
            if (blur != null) {
                drawBackdrop(layer, blur, bounds);
            } else {
                layer.setColor(Colors.awt(theme.light ? 0xFFE8ECF5 : 0xFF090D15));
                layer.fill(shape);
            }
        }

        // Tint: a single translucent material colour, accent-aware for the tinted preset.
        int tint = style.resolvedTint(theme);
        int tintAlpha = style.tintAlpha();
        if (presetIsDark(style)) {
            tint = Colors.withAlpha(theme.light ? 0xFF1A2233 : 0xFF050810, tintAlpha);
        } else {
            tint = Colors.withAlpha(tint, tintAlpha);
        }
        layer.setColor(Colors.awt(tint));
        layer.fill(shape);

        // Soft top sheen.
        float sheenHeight = Math.min(bounds.h(), 220);
        Shapes.verticalGradient(layer, new java.awt.geom.Rectangle2D.Float(bounds.x(), bounds.y(),
                        bounds.w(), sheenHeight), bounds.y(), bounds.y() + sheenHeight,
                Colors.withAlpha(0xFFFFFFFF, Math.round(style.reflection * 28)),
                Colors.withAlpha(0xFFFFFFFF, 0));

        // Specular band: a diagonal highlight suggesting a light source above-left.
        if (style.reflection > 0.12f && elevation > 0) {
            float alpha = style.reflection * (style.preset == GlassPreset.ULTRA ? 30 : 18);
            Paint paint = new java.awt.LinearGradientPaint(
                    new Point2D.Float(bounds.x(), bounds.y() + bounds.h()),
                    new Point2D.Float(bounds.x() + bounds.w() * 0.75f, bounds.y()),
                    new float[]{0f, 0.42f, 0.56f, 1f},
                    new java.awt.Color[]{
                            Colors.awt(Colors.withAlpha(0xFFFFFFFF, 0)),
                            Colors.awt(Colors.withAlpha(0xFFFFFFFF, 0)),
                            Colors.awt(Colors.withAlpha(0xFFFFFFFF, Math.round(alpha))),
                            Colors.awt(Colors.withAlpha(0xFFFFFFFF, 0))},
                    MultipleGradientPaint.CycleMethod.NO_CYCLE);
            layer.setPaint(paint);
            layer.fill(shape);
        }

        // Inner light along the top edge and a darker inner base for depth.
        if (style.edge > 0.02f) {
            float edgeAlpha = style.edge * (theme.light ? 26 : 42);
            Shapes.verticalGradient(layer, new java.awt.geom.Rectangle2D.Float(bounds.x(),
                            bounds.y() + bounds.h() - 48, bounds.w(), 48),
                    bounds.y() + bounds.h() - 48, bounds.y() + bounds.h(),
                    Colors.withAlpha(0xFF000000, 0), Colors.withAlpha(0xFF000000, Math.round(edgeAlpha)));
        }

        if (style.quality != GlassQuality.PERFORMANCE) {
            Shapes.noise(layer, shape, bounds.x(), bounds.y(), bounds.w(), bounds.h(),
                    style.quality == GlassQuality.ULTRA ? 8 : 5);
        }
        layer.dispose();

        // Outer edge with a brighter top-left bias.
        int border = Colors.withAlpha(theme.light ? 0xFF0B1020 : 0xFFFFFFFF,
                Math.round(style.edge * (theme.light ? 55 : 70)));
        Shapes.strokeRound(g, bounds.x() + 0.5f, bounds.y() + 0.5f, bounds.w() - 1, bounds.h() - 1, r, 1f, border);
        if (style.preset == GlassPreset.ULTRA) {
            Shapes.strokeRound(g, bounds.x() + 1.5f, bounds.y() + 1.5f, bounds.w() - 3, bounds.h() - 3,
                    Math.max(0, r - 1), 1f, Colors.withAlpha(theme.accent, 26));
        }
    }

    /**
     * Samples only the part of the shared blurred backdrop the panel covers. Drawing the
     * whole window image for every panel made each repaint scale with window area times the
     * number of glass surfaces; the clipped sub-image keeps the cost proportional to the
     * panel itself.
     */
    private void drawBackdrop(Graphics2D g, BufferedImage blur, Rect bounds) {
        // One destination pixel of slack keeps the rounded edge from sampling outside the
        // panel; both rectangles are padded so the mapping stays aligned.
        int pad = 1;
        int dx1 = Math.max(0, (int) Math.floor(bounds.x()) - pad);
        int dy1 = Math.max(0, (int) Math.floor(bounds.y()) - pad);
        int dx2 = Math.min(width, (int) Math.ceil(bounds.right()) + pad);
        int dy2 = Math.min(height, (int) Math.ceil(bounds.bottom()) + pad);
        if (dx2 <= dx1 || dy2 <= dy1) return;
        double sx = blur.getWidth() / (double) Math.max(1, width);
        double sy = blur.getHeight() / (double) Math.max(1, height);
        int bx1 = clamp((int) Math.floor(dx1 * sx), 0, blur.getWidth());
        int by1 = clamp((int) Math.floor(dy1 * sy), 0, blur.getHeight());
        int bx2 = clamp((int) Math.ceil(dx2 * sx), 0, blur.getWidth());
        int by2 = clamp((int) Math.ceil(dy2 * sy), 0, blur.getHeight());
        if (bx2 <= bx1 || by2 <= by1) return;
        g.drawImage(blur, dx1, dy1, dx2, dy2, bx1, by1, bx2, by2, null);
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : Math.min(value, max);
    }

    private boolean presetIsDark(GlassStyle style) {
        return style.preset == GlassPreset.DARK;
    }

    /** A lighter material for inputs, rows and hover states. */
    public void drawInset(Graphics2D g, Rect bounds, float radius, GlassStyle style, Theme theme, float strength) {
        int base = theme.light ? 0xFFFFFFFF : 0xFF000000;
        int alpha = Math.round((theme.light ? 120 : 90) * Math.max(0.2f, Math.min(1, strength)));
        Shapes.fillRound(g, bounds.x(), bounds.y(), bounds.w(), bounds.h(), radius,
                Colors.withAlpha(base, alpha));
        Shapes.strokeRound(g, bounds.x() + 0.5f, bounds.y() + 0.5f, bounds.w() - 1, bounds.h() - 1, radius, 1f,
                Colors.withAlpha(theme.light ? 0xFF0B1020 : 0xFFFFFFFF, 26));
    }

    /** Small accent glow used behind hero cards. */
    public void drawGlow(Graphics2D g, Rect bounds, Theme theme, float intensity) {
        int gw = Math.max(2, Math.round(bounds.w()));
        int gh = Math.max(2, Math.round(bounds.h()));
        String key = gw + "x" + gh + ":" + Integer.toHexString(theme.accent) + ":"
                + Math.round(intensity * 1000);
        BufferedImage image = glowCache.get(key);
        if (image == null) {
            image = new BufferedImage(gw, gh, BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D ig = image.createGraphics();
            ig.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            float cx = bounds.w() * 0.78f;
            float cy = bounds.h() * 0.18f;
            float radius = Math.max(bounds.w(), bounds.h()) * 0.65f;
            try {
                ig.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), radius,
                        new float[]{0f, 1f},
                        new java.awt.Color[]{Colors.awt(Colors.withAlpha(theme.accent,
                                Math.round(70 * intensity))), Colors.awt(Colors.withAlpha(theme.accent, 0))}));
                ig.fillRect(0, 0, image.getWidth(), image.getHeight());
            } catch (IllegalArgumentException ignored) {
                // degenerate bounds
            }
            ig.dispose();
            glowCache.put(key, image);
        }
        g.drawImage(image, Math.round(bounds.x()), Math.round(bounds.y()), null);
    }
}
