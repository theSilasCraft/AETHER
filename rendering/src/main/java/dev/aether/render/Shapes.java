package dev.aether.render;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.MultipleGradientPaint;
import java.awt.Paint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

/** Vector shape helpers: rounded rectangles, gradients, soft shadows and glass noise. */
public final class Shapes {

    private static final Map<String, BufferedImage> SHADOW_CACHE = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest) {
            return size() > 64;
        }
    };
    private static BufferedImage noise;

    private Shapes() {
    }

    public static Shape rounded(float x, float y, float w, float h, float radius) {
        float r = Math.max(0, Math.min(radius, Math.min(w, h) / 2f));
        return new RoundRectangle2D.Float(x, y, w, h, r * 2, r * 2);
    }

    public static Shape circle(float centreX, float centreY, float radius) {
        return new java.awt.geom.Ellipse2D.Float(centreX - radius, centreY - radius, radius * 2, radius * 2);
    }

    public static void fill(Graphics2D g, Shape shape, int color) {
        if ((color >>> 24) == 0) return;
        g.setColor(Colors.awt(color));
        g.fill(shape);
    }

    public static void fillRound(Graphics2D g, float x, float y, float w, float h, float r, int color) {
        fill(g, rounded(x, y, w, h, r), color);
    }

    public static void stroke(Graphics2D g, Shape shape, float thickness, int color) {
        if ((color >>> 24) == 0) return;
        g.setColor(Colors.awt(color));
        g.setStroke(new BasicStroke(thickness, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(shape);
    }

    public static void strokeRound(Graphics2D g, float x, float y, float w, float h, float r, float thickness,
                                   int color) {
        stroke(g, rounded(x, y, w, h, r), thickness, color);
    }

    public static void verticalGradient(Graphics2D g, Shape shape, float y1, float y2, int top, int bottom) {
        if (shape == null) return;
        Paint paint = new LinearGradientPaint(new Point2D.Float(0, y1), new Point2D.Float(0, y2),
                new float[]{0f, 1f}, new java.awt.Color[]{Colors.awt(top), Colors.awt(bottom)});
        g.setPaint(paint);
        g.fill(shape);
    }

    public static void linearGradient(Graphics2D g, Shape shape, float x1, float y1, float x2, float y2,
                                      float[] fractions, int... colors) {
        java.awt.Color[] awt = new java.awt.Color[colors.length];
        for (int i = 0; i < colors.length; i++) awt[i] = Colors.awt(colors[i]);
        Paint paint = new LinearGradientPaint(new Point2D.Float(x1, y1), new Point2D.Float(x2, y2),
                fractions, awt, MultipleGradientPaint.CycleMethod.NO_CYCLE);
        g.setPaint(paint);
        g.fill(shape);
    }

    public static void radial(Graphics2D g, Shape shape, float cx, float cy, float radius, int inner, int outer) {
        Paint paint = new RadialGradientPaint(new Point2D.Float(cx, cy), Math.max(1, radius),
                new float[]{0f, 1f}, new java.awt.Color[]{Colors.awt(inner), Colors.awt(outer)});
        g.setPaint(paint);
        g.fill(shape);
    }

    /** Cached soft drop shadow for a rounded rectangle. */
    public static void shadow(Graphics2D g, float x, float y, float w, float h, float radius,
                              float spread, int color) {
        if ((color >>> 24) == 0 || w <= 0 || h <= 0) return;
        int pad = Math.max(4, Math.round(spread));
        int bw = Math.max(1, Math.round(w + pad * 2));
        int bh = Math.max(1, Math.round(h + pad * 2));
        String key = bw + "x" + bh + ":" + Math.round(radius) + ":" + pad + ":" + Integer.toHexString(color);
        BufferedImage image;
        synchronized (SHADOW_CACHE) {
            image = SHADOW_CACHE.get(key);
        }
        if (image == null) {
            image = new BufferedImage(bw, bh, BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D sg = image.createGraphics();
            sg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            sg.setColor(Colors.awt(color));
            sg.fill(rounded(pad, pad, w, h, radius));
            sg.dispose();
            image = Blur.blur(image, Math.max(2, Math.round(spread * 1.4f)), 3);
            synchronized (SHADOW_CACHE) {
                SHADOW_CACHE.put(key, image);
            }
        }
        g.drawImage(image, Math.round(x - pad), Math.round(y - pad), null);
    }

    /** Subtle film grain; generated once and tiled. */
    public static void noise(Graphics2D g, Shape clip, float x, float y, float w, float h, int alpha) {
        if (alpha <= 0) return;
        BufferedImage tile;
        synchronized (Shapes.class) {
            if (noise == null) {
                noise = new BufferedImage(160, 160, BufferedImage.TYPE_INT_ARGB_PRE);
                java.util.Random random = new java.util.Random(42);
                for (int iy = 0; iy < 160; iy++) {
                    for (int ix = 0; ix < 160; ix++) {
                        int v = random.nextInt(255);
                        noise.setRGB(ix, iy, Colors.argb(alpha, v, v, v));
                    }
                }
            }
            tile = noise;
        }
        Shape previous = g.getClip();
        g.clip(clip);
        for (float ty = y; ty < y + h; ty += tile.getHeight()) {
            for (float tx = x; tx < x + w; tx += tile.getWidth()) {
                g.drawImage(tile, Math.round(tx), Math.round(ty), null);
            }
        }
        if (previous != null) g.setClip(previous);
        else g.setClip(null);
    }

    public static Path2D polyline(float... points) {
        Path2D.Float path = new Path2D.Float();
        if (points.length < 4) return path;
        path.moveTo(points[0], points[1]);
        for (int i = 2; i + 1 < points.length; i += 2) {
            path.lineTo(points[i], points[i + 1]);
        }
        return path;
    }

    public static void innerShadow(Graphics2D g, Shape shape, float x, float y, float w, float h, float radius,
                                   int color) {
        Shape previous = g.getClip();
        g.clip(shape);
        verticalGradient(g, new java.awt.geom.Rectangle2D.Float(x, y, w, Math.min(h, radius * 1.8f)),
                y, y + Math.min(h, radius * 1.8f), color, Colors.withAlpha(color, 0));
        if (previous != null) g.setClip(previous);
        else g.setClip(null);
    }
}
