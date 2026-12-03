import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

import dev.aether.render.Colors;
import dev.aether.render.Icons;

/**
 * Renders the launcher's own brand mark (the gradient plate with the sparkles glyph drawn by
 * {@code AppWindow.paintBrand}) as packaging artwork. Writes PNGs at every size macOS and
 * Windows need plus a multi-resolution {@code AETHER.ico}.
 *
 * <p>Run with {@code java -cp rendering/build/libs/rendering-<version>.jar packaging/IconRenderer.java OUTDIR}.
 */
public final class IconRenderer {

    // Must match the "aether" accent pair in ThemeCatalog (0xFF8B7CFF / 0xFF5EEAD4).
    private static final int ACCENT = 0xFF8B7CFF;
    private static final int ACCENT_ALT = 0xFF5EEAD4;
    private static final int[] PNG_SIZES = {16, 32, 48, 64, 128, 256, 512, 1024};
    private static final int[] ICO_SIZES = {16, 32, 48, 64, 128, 256};

    private IconRenderer() {
    }

    public static void main(String[] args) throws IOException {
        Path out = Path.of(args.length > 0 ? args[0] : "build/icons");
        Files.createDirectories(out);
        for (int size : PNG_SIZES) {
            ImageIO.write(render(size), "png", out.resolve("AETHER-" + size + ".png").toFile());
        }
        writeIco(out.resolve("AETHER.ico"), out);
        System.out.println("Wrote packaging icons to " + out);
    }

    private static BufferedImage render(int size) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        float pad = size * 0.055f;
        float box = size - pad * 2;
        float radius = box * 0.225f;
        Shape plate = new RoundRectangle2D.Float(pad, pad, box, box, radius * 2, radius * 2);

        g.setPaint(new GradientPaint(pad, pad, Colors.awt(ACCENT),
                pad + box, pad + box, Colors.awt(ACCENT_ALT)));
        g.fill(plate);

        // Soft top sheen, clipped to the plate.
        g.setClip(plate);
        g.setPaint(new GradientPaint(0, pad, new Color(255, 255, 255, 58),
                0, pad + box * 0.55f, new Color(255, 255, 255, 0)));
        g.fillRect(0, 0, size, size);
        g.setClip(null);

        // The same glyph the title bar uses for the brand mark.
        float glyph = box * 0.62f;
        float offset = (size - glyph) / 2f;
        Icons.draw(g, "sparkles", offset, offset, glyph, 0xFFFFFFFF, 1.7f);

        g.setColor(new Color(255, 255, 255, 46));
        g.setStroke(new BasicStroke(Math.max(1f, size / 256f)));
        g.draw(plate);
        g.dispose();
        return image;
    }

    /** Writes a PNG-compressed ICO (supported by Windows Vista and later and by NSIS 3). */
    private static void writeIco(Path ico, Path dir) throws IOException {
        ByteArrayOutputStream pixels = new ByteArrayOutputStream();
        ByteBuffer table = ByteBuffer.allocate(16 * ICO_SIZES.length).order(ByteOrder.LITTLE_ENDIAN);
        int offset = 6 + 16 * ICO_SIZES.length;
        for (int size : ICO_SIZES) {
            byte[] png = Files.readAllBytes(dir.resolve("AETHER-" + size + ".png"));
            table.put((byte) (size >= 256 ? 0 : size));
            table.put((byte) (size >= 256 ? 0 : size));
            table.put((byte) 0);
            table.put((byte) 0);
            table.putShort((short) 1);
            table.putShort((short) 32);
            table.putInt(png.length);
            table.putInt(offset);
            offset += png.length;
            pixels.write(png);
        }
        try (OutputStream os = Files.newOutputStream(ico)) {
            ByteBuffer header = ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN);
            header.putShort((short) 0).putShort((short) 1).putShort((short) ICO_SIZES.length);
            os.write(header.array());
            os.write(table.array());
            os.write(pixels.toByteArray());
        }
    }
}
