package dev.aether.tests;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import dev.aether.glass.GlassRenderer;
import dev.aether.glass.GlassStyle;
import dev.aether.glass.Theme;
import dev.aether.glass.ThemeCatalog;
import dev.aether.render.Colors;
import dev.aether.render.Rect;

class GlassRendererTest {

    private static final int W = 320;
    private static final int H = 220;
    private static final Rect PANEL = new Rect(40, 40, 240, 140);

    @Test
    void backdropArrivalAndVersionChangesReplaceCachedPanels() {
        GlassRenderer glass = new GlassRenderer();
        GlassStyle style = GlassStyle.defaults();
        Theme theme = ThemeCatalog.defaultTheme();

        int before = hash(render(glass, style, theme));
        glass.setBackdrop(solid(0xFF331111), 1, W, H);
        int withBackdrop = hash(render(glass, style, theme));
        assertNotEquals(before, withBackdrop, "a panel drawn before the backdrop must not stay solid");

        glass.setBackdrop(solid(0xFF113366), 2, W, H);
        int newVersion = hash(render(glass, style, theme));
        assertNotEquals(withBackdrop, newVersion, "a new backdrop version must invalidate cached panels");
    }

    @Test
    void themeAndExplicitInvalidationReplaceCachedPanels() {
        GlassRenderer glass = new GlassRenderer();
        GlassStyle style = GlassStyle.defaults();
        Theme theme = ThemeCatalog.defaultTheme();
        glass.setBackdrop(solid(0xFF113366), 1, W, H);

        int first = hash(render(glass, style, theme));
        int light = hash(render(glass, style, ThemeCatalog.byId("porcelain", false)));
        assertNotEquals(first, light, "a theme change must invalidate cached panels");

        // Same version and dimensions, different pixels: only invalidate() can force a new
        // blur here. Without it the original panel would still be served from the cache.
        glass.invalidate();
        glass.setBackdrop(solid(0xFF331111), 1, W, H);
        int afterInvalidate = hash(render(glass, style, theme));
        assertNotEquals(first, afterInvalidate, "invalidate must drop the old surfaces");
        assertNotEquals(light, afterInvalidate, "invalidate must drop the light-theme surfaces");
    }

    @Test
    void resizingTheBackdropRebuildsPanelsWithoutClipping() {
        GlassRenderer glass = new GlassRenderer();
        GlassStyle style = GlassStyle.defaults();
        Theme theme = ThemeCatalog.defaultTheme();
        glass.setBackdrop(solid(0xFF331111), 1, W, H);
        int before = render(glass, style, theme).getRGB(160, 110);

        int largerW = W + 40;
        int largerH = H + 40;
        glass.setBackdrop(solid(0xFF113366), 1, largerW, largerH);
        BufferedImage image = new BufferedImage(largerW, largerH, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = image.createGraphics();
        glass.drawPanel(g, PANEL, 14, style, theme, 1);
        g.dispose();

        assertTrue((image.getRGB(160, 110) >>> 24) > 0);
        assertNotEquals(before, image.getRGB(160, 110),
                "a resize with a different backdrop must rebuild the panel");
    }

    private static BufferedImage render(GlassRenderer glass, GlassStyle style, Theme theme) {
        BufferedImage image = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = image.createGraphics();
        glass.drawPanel(g, PANEL, 14, style, theme, 1);
        g.dispose();
        return image;
    }

    private static BufferedImage solid(int colour) {
        BufferedImage image = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = image.createGraphics();
        g.setColor(Colors.awt(colour));
        g.fillRect(0, 0, W, H);
        g.dispose();
        return image;
    }

    private static int hash(BufferedImage image) {
        int[] pixels = image.getRGB(0, 0, W, H, null, 0, W);
        return Arrays.hashCode(pixels);
    }
}
