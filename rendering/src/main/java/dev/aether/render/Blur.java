package dev.aether.render;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * Separable box blur. Three passes approximate a Gaussian closely enough for frosted glass
 * at a fraction of the cost, which keeps the UI at 60 fps on integrated GPUs.
 */
public final class Blur {

    private Blur() {
    }

    public static BufferedImage blur(BufferedImage source, int radius, int passes) {
        if (source == null || radius <= 0) return source;
        BufferedImage current = copy(source);
        for (int i = 0; i < Math.max(1, passes); i++) {
            current = boxBlur(current, Math.max(1, radius / Math.max(1, passes)));
        }
        return current;
    }

    public static BufferedImage downscale(BufferedImage source, float scale) {
        int width = Math.max(1, Math.round(source.getWidth() * scale));
        int height = Math.max(1, Math.round(source.getHeight() * scale));
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = target.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(source, 0, 0, width, height, null);
        g.dispose();
        return target;
    }

    private static BufferedImage copy(BufferedImage source) {
        BufferedImage copy = new BufferedImage(source.getWidth(), source.getHeight(),
                BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = copy.createGraphics();
        g.drawImage(source, 0, 0, null);
        g.dispose();
        return copy;
    }

    private static BufferedImage boxBlur(BufferedImage source, int radius) {
        int width = source.getWidth();
        int height = source.getHeight();
        int[] pixels = new int[width * height];
        source.getRGB(0, 0, width, height, pixels, 0, width);
        int[] temp = new int[pixels.length];
        horizontal(pixels, temp, width, height, radius);
        vertical(temp, pixels, width, height, radius);
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
        result.setRGB(0, 0, width, height, pixels, 0, width);
        return result;
    }

    private static void horizontal(int[] in, int[] out, int width, int height, int radius) {
        int window = radius * 2 + 1;
        for (int y = 0; y < height; y++) {
            int row = y * width;
            long a = 0, r = 0, g = 0, b = 0;
            for (int i = -radius; i <= radius; i++) {
                int color = in[row + clamp(i, 0, width - 1)];
                a += (color >>> 24);
                r += (color >> 16) & 0xFF;
                g += (color >> 8) & 0xFF;
                b += color & 0xFF;
            }
            for (int x = 0; x < width; x++) {
                out[row + x] = ((int) (a / window) << 24) | ((int) (r / window) << 16)
                        | ((int) (g / window) << 8) | (int) (b / window);
                int remove = in[row + clamp(x - radius, 0, width - 1)];
                int add = in[row + clamp(x + radius + 1, 0, width - 1)];
                a += ((add >>> 24) - (remove >>> 24));
                r += (((add >> 16) & 0xFF) - ((remove >> 16) & 0xFF));
                g += (((add >> 8) & 0xFF) - ((remove >> 8) & 0xFF));
                b += ((add & 0xFF) - (remove & 0xFF));
            }
        }
    }

    private static void vertical(int[] in, int[] out, int width, int height, int radius) {
        int window = radius * 2 + 1;
        for (int x = 0; x < width; x++) {
            long a = 0, r = 0, g = 0, b = 0;
            for (int i = -radius; i <= radius; i++) {
                int color = in[clamp(i, 0, height - 1) * width + x];
                a += (color >>> 24);
                r += (color >> 16) & 0xFF;
                g += (color >> 8) & 0xFF;
                b += color & 0xFF;
            }
            for (int y = 0; y < height; y++) {
                out[y * width + x] = ((int) (a / window) << 24) | ((int) (r / window) << 16)
                        | ((int) (g / window) << 8) | (int) (b / window);
                int remove = in[clamp(y - radius, 0, height - 1) * width + x];
                int add = in[clamp(y + radius + 1, 0, height - 1) * width + x];
                a += ((add >>> 24) - (remove >>> 24));
                r += (((add >> 16) & 0xFF) - ((remove >> 16) & 0xFF));
                g += (((add >> 8) & 0xFF) - ((remove >> 8) & 0xFF));
                b += ((add & 0xFF) - (remove & 0xFF));
            }
        }
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : Math.min(value, max);
    }
}
