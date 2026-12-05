package dev.aether.render;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;

/**
 * Procedural AETHER backdrop: layered aurora blobs over a deep gradient, with vignette,
 * light haze and film grain.
 *
 * <p>The costly layers are static. They are composed once per geometry, palette and quality,
 * while an animated frame only redraws the small aurora layer and stacks the cached layers
 * underneath and on top. That keeps a full-window frame well under a tenth of a second instead
 * of the second the old per-pixel grain loop needed.</p>
 *
 * <p>{@link #render} is meant to be called from a single renderer thread (the window's
 * backdrop worker). Every published frame is a new image that is never written again, so
 * {@link #image()} can be drawn and retained safely from the Swing thread.</p>
 */
public final class Background {

    public record Palette(int top, int bottom, int blobA, int blobB, int blobC, boolean light) {
    }

    private int width;
    private int height;
    private int paletteHash;
    private int quality;
    private int version;
    private volatile BufferedImage image;

    private BufferedImage base;
    private BufferedImage overlay;
    private BufferedImage aurora;

    public int version() {
        return version;
    }

    public BufferedImage image() {
        return image;
    }

    /**
     * Renders one backdrop frame. When {@code motion} is false an existing frame is reused,
     * so callers can ask for a static backdrop as often as they like.
     *
     * @param quality 0 = performance, 1 = balanced, 2 = ultra
     */
    public BufferedImage render(int w, int h, float timeSeconds, Palette palette, int quality, boolean motion) {
        int safeW = Math.max(320, w);
        int safeH = Math.max(240, h);
        int paletteHash = palette.hashCode();
        boolean geometryChanged = safeW != width || safeH != height || quality != this.quality
                || paletteHash != this.paletteHash;

        if (geometryChanged) {
            buildStaticLayers(safeW, safeH, palette, quality);
        } else if (!motion && image != null) {
            return image;
        }

        composeFrame(safeW, safeH, motion ? timeSeconds : 0f, palette, quality);
        version++;
        // Commit the cache key only after a successful compose. A failure must be retried
        // with the old key, not served as a stale static frame.
        width = safeW;
        height = safeH;
        this.quality = quality;
        this.paletteHash = paletteHash;
        return image;
    }

    /** Builds the gradient base and the vignette/grain overlay once per geometry. */
    private void buildStaticLayers(int w, int h, Palette palette, int quality) {
        base = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D bg = base.createGraphics();
        bg.setPaint(new java.awt.GradientPaint(0, 0, Colors.awt(palette.top()),
                0, h, Colors.awt(palette.bottom())));
        bg.fillRect(0, 0, w, h);
        bg.dispose();

        overlay = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D og = overlay.createGraphics();
        og.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        // Vignette for depth.
        float radius = Math.max(w, h) * 0.78f;
        og.setPaint(new RadialGradientPaint(new Point2D.Float(w / 2f, h * 0.45f), radius,
                new float[]{0f, 0.62f, 1f},
                new java.awt.Color[]{Colors.awt(Colors.argb(0, 0, 0, 0)),
                        Colors.awt(Colors.argb(0, 0, 0, 0)),
                        Colors.awt(Colors.argb(palette.light() ? 42 : 150, 0, 0, 0))}));
        og.fillRect(0, 0, w, h);
        // Fine grain, kept extremely subtle and cached as a repeating tile.
        BufferedImage grain = grainTile(quality == 0 ? 3 : 5);
        for (int y = 0; y < h; y += grain.getHeight()) {
            for (int x = 0; x < w; x += grain.getWidth()) {
                og.drawImage(grain, x, y, null);
            }
        }
        og.dispose();
    }

    /** A 256 px film-grain tile with 2 px grains; generated once per quality. */
    private static BufferedImage grainTile(int alpha) {
        int size = 256;
        int step = 2;
        BufferedImage tile = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB_PRE);
        int[] pixels = new int[size * size];
        java.util.Random random = new java.util.Random(7);
        for (int y = 0; y < size; y += step) {
            int row = y * size;
            for (int x = 0; x < size; x += step) {
                int v = random.nextInt(256);
                int argb = Colors.argb(alpha, v, v, v);
                pixels[row + x] = argb;
                pixels[row + x + 1] = argb;
                pixels[row + size + x] = argb;
                pixels[row + size + x + 1] = argb;
            }
        }
        tile.setRGB(0, 0, size, size, pixels, 0, size);
        return tile;
    }

    private void composeFrame(int w, int h, float time, Palette palette, int quality) {
        float scale = quality == 0 ? 0.30f : quality == 1 ? 0.40f : 0.52f;
        int bw = Math.max(160, Math.round(w * scale));
        int bh = Math.max(120, Math.round(h * scale));
        if (aurora == null || aurora.getWidth() != bw || aurora.getHeight() != bh) {
            aurora = new BufferedImage(bw, bh, BufferedImage.TYPE_INT_ARGB_PRE);
        }
        Graphics2D ag = aurora.createGraphics();
        ag.setComposite(AlphaComposite.Clear);
        ag.fillRect(0, 0, bw, bh);
        ag.setComposite(AlphaComposite.SrcOver);
        ag.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        ag.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

        int blobs = quality == 0 ? 2 : 3;
        float[][] positions = {
                {0.22f + 0.06f * (float) Math.sin(time * 0.11), 0.24f + 0.05f * (float) Math.cos(time * 0.09), 0.55f},
                {0.78f + 0.05f * (float) Math.cos(time * 0.08), 0.30f + 0.06f * (float) Math.sin(time * 0.12), 0.62f},
                {0.52f + 0.04f * (float) Math.sin(time * 0.06 + 1.7), 0.82f + 0.04f * (float) Math.cos(time * 0.07), 0.70f}
        };
        int[] colors = {palette.blobA(), palette.blobB(), palette.blobC()};
        for (int i = 0; i < blobs; i++) {
            float cx = positions[i][0] * bw;
            float cy = positions[i][1] * bh;
            float radius = positions[i][2] * Math.max(bw, bh) * 0.72f;
            int core = Colors.withAlpha(colors[i], palette.light() ? 150 : 190);
            int edge = Colors.withAlpha(colors[i], 0);
            try {
                ag.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), radius,
                        new float[]{0f, 0.55f, 1f},
                        new java.awt.Color[]{Colors.awt(core), Colors.awt(Colors.withAlpha(colors[i], 40)),
                                Colors.awt(edge)},
                        MultipleGradientPaint.CycleMethod.NO_CYCLE));
                ag.fill(new java.awt.geom.Ellipse2D.Float(cx - radius, cy - radius, radius * 2, radius * 2));
            } catch (IllegalArgumentException ignored) {
                // radius can only be positive; guards degenerate window sizes
            }
        }

        // Refractive light band across the upper third.
        ag.setPaint(new java.awt.GradientPaint(0, bh * 0.12f, Colors.awt(Colors.argb(26, 255, 255, 255)),
                0, bh * 0.42f, Colors.awt(Colors.argb(0, 255, 255, 255))));
        ag.fillRect(0, 0, bw, bh);
        ag.dispose();

        // One wide box pass is enough for a backdrop that is already upscaled and frosted;
        // a second pass doubles the cost for a difference that is invisible behind glass.
        BufferedImage soft = Blur.blur(aurora, quality == 0 ? 8 : quality == 1 ? 14 : 20, 1);

        // A fresh image per frame: the window and the glass renderer keep the reference
        // while they draw, so a buffer must never be recycled underneath them.
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D og = out.createGraphics();
        og.setComposite(AlphaComposite.Src);
        og.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        og.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        og.drawImage(base, 0, 0, null);
        og.setComposite(AlphaComposite.SrcOver);
        og.drawImage(soft, 0, 0, w, h, null);
        og.drawImage(overlay, 0, 0, null);
        og.dispose();
        image = out;
    }
}
