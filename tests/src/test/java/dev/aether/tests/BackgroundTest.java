package dev.aether.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.awt.image.BufferedImage;

import org.junit.jupiter.api.Test;

import dev.aether.render.Background;

/** The launcher's animated backdrop must stay safe for the Swing thread to retain. */
class BackgroundTest {

    private static final Background.Palette PALETTE = new Background.Palette(
            0xFF05070D, 0xFF02040A, 0xFF8C9EFF, 0xFF5EEAD4, 0xFFA78BFA, false);

    @Test
    void publishedFramesAreNeverMutated() {
        Background background = new Background();
        BufferedImage held = background.render(640, 400, 0f, PALETTE, 1, true);
        int hash = hash(held);
        for (int frame = 1; frame <= 8; frame++) {
            BufferedImage next = background.render(640, 400, frame * 0.2f, PALETTE, 1, true);
            assertNotSame(held, next, "each animated frame is a fresh image");
        }
        assertEquals(hash, hash(held),
                "a frame the window or glass renderer still holds must not be rewritten");
    }

    @Test
    void staticFramesAreCachedAndAnimationPublishesNewOnes() {
        Background background = new Background();
        BufferedImage first = background.render(640, 400, 0f, PALETTE, 1, false);
        int version = background.version();
        assertSame(first, background.render(640, 400, 5f, PALETTE, 1, false));
        assertEquals(version, background.version(), "a static request must not re-render");

        BufferedImage animated = background.render(640, 400, 1f, PALETTE, 1, true);
        assertNotSame(first, animated);
        assertEquals(version + 1, background.version());
    }

    @Test
    void geometryChangesRenderImmediatelyWithoutMotion() {
        Background background = new Background();
        BufferedImage small = background.render(640, 400, 0f, PALETTE, 1, false);
        BufferedImage large = background.render(800, 500, 0f, PALETTE, 1, false);
        assertNotSame(small, large);
        assertEquals(800, large.getWidth());
        assertEquals(500, large.getHeight());
    }

    private static int hash(BufferedImage image) {
        int width = image.getWidth();
        int[] pixels = image.getRGB(0, 0, width, image.getHeight(), null, 0, width);
        return java.util.Arrays.hashCode(pixels);
    }
}
