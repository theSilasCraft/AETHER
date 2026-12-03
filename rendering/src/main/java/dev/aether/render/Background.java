package dev.aether.render;

import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;

/**
 * Procedural AETHER backdrop: layered aurora blobs over a deep gradient, with vignette,
 * light haze and film grain. Rendered at a reduced resolution and upscaled, so animation
 * stays cheap while the glass layers supply the perceived detail.
 */
public final class Background {

    public record Palette(int top, int bottom, int blobA, int blobB, int blobC, boolean light) {
    }

    private int width;
    private int height;
    private int paletteHash;
    private int quality;
    private int version;
    private BufferedImage image;

    public int version() {
        return version;
    }

    public BufferedImage image() {
        return image;
    }

    /**
     * @param quality 0 = performance, 1 = balanced, 2 = ultra
     */
    public BufferedImage render(int w, int h, float timeSeconds, Palette palette, int quality, boolean motion) {
        int safeW = Math.max(320, w);
        int safeH = Math.max(240, h);
        int paletteHash = palette.hashCode();
        boolean geometryChanged = safeW != width || safeH != height || quality != this.quality
                || paletteHash != this.paletteHash;
        if (!geometryChanged && image != null && !motion) return image;

        if (!geometryChanged) {
            // Animation: reuse the static base and only move the aurora layer.
            this.image = compose(safeW, safeH, timeSeconds, palette, quality, true);
            version++;
            return image;
        }

        width = safeW;
        height = safeH;
        this.quality = quality;
        this.paletteHash = paletteHash;
        image = compose(safeW, safeH, timeSeconds, palette, quality, motion);
        version++;
        return image;
    }

    private BufferedImage compose(int w, int h, float time, Palette palette, int quality, boolean motion) {
        float scale = quality == 0 ? 0.30f : quality == 1 ? 0.40f : 0.52f;
        int bw = Math.max(160, Math.round(w * scale));
        int bh = Math.max(120, Math.round(h * scale));
        BufferedImage buffer = new BufferedImage(bw, bh, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = buffer.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setPaint(new java.awt.GradientPaint(0, 0, Colors.awt(palette.top()), 0, bh, Colors.awt(palette.bottom())));
        g.fillRect(0, 0, bw, bh);

        float t = motion ? time : 0f;
        int blobs = quality == 0 ? 2 : 3;
        float[][] positions = {
                {0.22f + 0.06f * (float) Math.sin(t * 0.11), 0.24f + 0.05f * (float) Math.cos(t * 0.09), 0.55f},
                {0.78f + 0.05f * (float) Math.cos(t * 0.08), 0.30f + 0.06f * (float) Math.sin(t * 0.12), 0.62f},
                {0.52f + 0.04f * (float) Math.sin(t * 0.06 + 1.7), 0.82f + 0.04f * (float) Math.cos(t * 0.07), 0.70f}
        };
        int[] colors = {palette.blobA(), palette.blobB(), palette.blobC()};
        for (int i = 0; i < blobs; i++) {
            float cx = positions[i][0] * bw;
            float cy = positions[i][1] * bh;
            float radius = positions[i][2] * Math.max(bw, bh) * 0.72f;
            int core = Colors.withAlpha(colors[i], palette.light() ? 150 : 190);
            int edge = Colors.withAlpha(colors[i], 0);
            try {
                g.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), radius,
                        new float[]{0f, 0.55f, 1f},
                        new java.awt.Color[]{Colors.awt(core), Colors.awt(Colors.withAlpha(colors[i], 40)),
                                Colors.awt(edge)},
                        MultipleGradientPaint.CycleMethod.NO_CYCLE));
                g.fill(new java.awt.geom.Ellipse2D.Float(cx - radius, cy - radius, radius * 2, radius * 2));
            } catch (IllegalArgumentException ignored) {
                // radius can only be positive; guards degenerate window sizes
            }
        }

        // Refractive light band across the upper third.
        g.setPaint(new java.awt.GradientPaint(0, bh * 0.12f, Colors.awt(Colors.argb(26, 255, 255, 255)),
                0, bh * 0.42f, Colors.awt(Colors.argb(0, 255, 255, 255))));
        g.fillRect(0, 0, bw, bh);

        g.dispose();
        BufferedImage blurred = Blur.blur(buffer, quality == 0 ? 10 : quality == 1 ? 16 : 22, quality == 0 ? 2 : 3);

        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D og = out.createGraphics();
        og.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        og.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        og.drawImage(blurred, 0, 0, w, h, null);

        // Vignette for depth.
        float radius = Math.max(w, h) * 0.78f;
        og.setPaint(new RadialGradientPaint(new Point2D.Float(w / 2f, h * 0.45f), radius,
                new float[]{0f, 0.62f, 1f},
                new java.awt.Color[]{Colors.awt(Colors.argb(0, 0, 0, 0)), Colors.awt(Colors.argb(0, 0, 0, 0)),
                        Colors.awt(Colors.argb(palette.light() ? 42 : 150, 0, 0, 0))}));
        og.fillRect(0, 0, w, h);

        // Fine grain, kept extremely subtle.
        java.util.Random random = new java.util.Random(7);
        int grainAlpha = quality == 0 ? 3 : 5;
        int step = 2;
        for (int y = 0; y < h; y += step) {
            for (int x = 0; x < w; x += step) {
                int v = random.nextInt(256);
                og.setColor(new java.awt.Color(v, v, v, grainAlpha));
                og.fillRect(x, y, step, step);
            }
        }
        og.dispose();
        return out;
    }
}
