package dev.aether.tests;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;

import org.junit.jupiter.api.Test;

import dev.aether.render.Blur;

class BlurTest {

    @Test
    void blurDoesNotMutateItsSourceAndKeepsAUniformOpaqueImage() {
        int size = 32;
        int colour = 0xFF336699;
        BufferedImage source = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB_PRE);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) source.setRGB(x, y, colour);
        }
        int[] before = source.getRGB(0, 0, size, size, null, 0, size);

        BufferedImage blurred = Blur.blur(source, 3, 2);

        assertNotSame(source, blurred);
        assertEquals(size, blurred.getWidth());
        assertEquals(size, blurred.getHeight());
        assertArrayEquals(before, source.getRGB(0, 0, size, size, null, 0, size));
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) assertEquals(colour, blurred.getRGB(x, y));
        }
    }

    @Test
    void blurHandlesSubimagesWithoutTouchingEitherRaster() {
        BufferedImage source = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB_PRE);
        source.setRGB(20, 20, 0xFFFFFFFF);
        int[] before = source.getRGB(0, 0, 64, 64, null, 0, 64);
        BufferedImage sub = source.getSubimage(16, 16, 32, 32);
        int[] subBefore = sub.getRGB(0, 0, 32, 32, null, 0, 32);

        BufferedImage blurred = Blur.blur(sub, 2, 2);

        assertEquals(32, blurred.getWidth());
        assertArrayEquals(subBefore, sub.getRGB(0, 0, 32, 32, null, 0, 32));
        assertArrayEquals(before, source.getRGB(0, 0, 64, 64, null, 0, 64));
        assertTrue((blurred.getRGB(4, 4) >>> 24) > 0);
    }

    @Test
    void blurSpreadsOnePixelSymmetrically() {
        int size = 32;
        BufferedImage source = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB_PRE);
        source.setRGB(8, 8, 0xFFFFFFFF);

        BufferedImage blurred = Blur.blur(source, 3, 1);

        assertEquals(blurred.getRGB(5, 8), blurred.getRGB(11, 8));
        assertTrue((blurred.getRGB(5, 8) >>> 24) > 0);
        assertEquals(0, blurred.getRGB(0, 0) >>> 24);
    }
}
