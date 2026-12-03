package dev.aether.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.util.function.IntConsumer;

import dev.aether.render.Colors;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;

/** Saturation/value field, hue slider, alpha slider, hex entry and presets. */
public final class ColorPicker extends Modal {

    private final IntConsumer onPick;
    private final TextInput hex;
    private float hue;
    private float saturation;
    private float brightness;
    private int alpha;
    private int original;
    private boolean dragSV;
    private boolean dragHue;
    private boolean dragAlpha;

    private static final int[] PRESETS = {0xFF8C9EFF, 0xFFA855F7, 0xFF22D3EE, 0xFF34D399, 0xFFFBBF24,
            0xFFFB7185, 0xFFF97316, 0xFFE4E4E7};

    public ColorPicker(int initial, IntConsumer onPick) {
        super("colour.title");
        this.onPick = onPick;
        this.original = initial;
        this.alpha = (initial >>> 24) & 0xFF;
        float[] hsv = Color.RGBtoHSB((initial >> 16) & 0xFF, (initial >> 8) & 0xFF, initial & 0xFF, null);
        hue = hsv[0];
        saturation = hsv[1];
        brightness = hsv[2];
        hex = new TextInput(String.format("#%06X", initial & 0xFFFFFF), "colour.hex", value -> {
        }).maxLength(7).onSubmit(value -> applyHex());
        add(hex);
    }

    private Rect svArea = Rect.EMPTY;
    private Rect hueBar = Rect.EMPTY;
    private Rect alphaBar = Rect.EMPTY;
    private final Rect[] presets = new Rect[8];

    @Override
    protected float preferredWidth() {
        return 460;
    }

    @Override
    protected float preferredHeight() {
        return 470;
    }

    @Override
    protected void layoutContent(Rect content) {
        svArea = new Rect(content.x(), content.y(), content.w(), 180);
        hueBar = new Rect(content.x(), svArea.bottom() + 14, content.w(), 12);
        alphaBar = new Rect(content.x(), hueBar.bottom() + 14, content.w(), 12);
        float size = (content.w() - 7 * 8) / 8f;
        for (int i = 0; i < presets.length; i++) {
            presets[i] = new Rect(content.x() + i * (size + 8), alphaBar.bottom() + 20, size, 24);
        }
        hex.bounds = new Rect(content.x(), presets[0].bottom() + 22, 120, 34);
        TextButton apply = new TextButton("common.apply", TextButton.Variant.PRIMARY, () -> {
            onPick.accept(colour());
            requestClose();
        });
        TextButton cancel = new TextButton("common.cancel", this::requestClose);
        float rowY = hex.bounds.y();
        apply.bounds = new Rect(content.right() - 110, rowY, 110, 34);
        cancel.bounds = new Rect(content.right() - 218, rowY, 96, 34);
        add(apply, cancel);
    }

    private int colour() {
        int rgb = Color.HSBtoRGB(hue, saturation, brightness);
        return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
    }

    @Override
    protected void paintContent(Graphics2D g, UiContext ctx, Rect content) {
        for (int x = 0; x < svArea.w(); x += 2) {
            for (int y = 0; y < svArea.h(); y += 2) {
                int rgb = Color.HSBtoRGB(hue, x / svArea.w(), 1 - y / svArea.h());
                g.setColor(new Color(rgb));
                g.fillRect((int) (svArea.x() + x), (int) (svArea.y() + y), 2, 2);
            }
        }
        Shapes.strokeRound(g, svArea.x(), svArea.y(), svArea.w(), svArea.h(), 8, 1,
                Colors.withAlpha(0xFFFFFFFF, 30));
        float knobX = svArea.x() + saturation * svArea.w();
        float knobY = svArea.y() + (1 - brightness) * svArea.h();
        Shapes.fill(g, Shapes.circle(knobX, knobY, 7), 0xFFFFFFFF);
        Shapes.fill(g, Shapes.circle(knobX, knobY, 5), colour());

        for (int x = 0; x < hueBar.w(); x += 2) {
            g.setColor(new Color(Color.HSBtoRGB(x / hueBar.w(), 0.9f, 1f)));
            g.fillRect((int) (hueBar.x() + x), (int) hueBar.y(), 2, (int) hueBar.h());
        }
        Shapes.fillRound(g, hueBar.x(), hueBar.y(), hueBar.w(), hueBar.h(), 6, 0);
        Shapes.fill(g, Shapes.circle(hueBar.x() + hue * hueBar.w(), hueBar.centerY(), 7), 0xFFFFFFFF);

        for (int x = 0; x < alphaBar.w(); x += 2) {
            for (int y = 0; y < alphaBar.h(); y += 6) {
                g.setColor(((x / 6 + y / 6) % 2 == 0) ? new Color(0xFF3A3F4B) : new Color(0xFF22252E));
                g.fillRect((int) (alphaBar.x() + x), (int) (alphaBar.y() + y), 2, 6);
            }
        }
        java.awt.GradientPaint alphaPaint = new java.awt.GradientPaint(alphaBar.x(), alphaBar.y(),
                new Color((colour() & 0xFFFFFF) | 0x00000000, true), alphaBar.right(), alphaBar.y(),
                new Color(colour() | 0xFF000000, true));
        g.setPaint(alphaPaint);
        Shapes.fillRound(g, alphaBar.x(), alphaBar.y(), alphaBar.w(), alphaBar.h(), 6, 0xFFFFFFFF);
        Shapes.fill(g, Shapes.circle(alphaBar.x() + (alpha / 255f) * alphaBar.w(), alphaBar.centerY(), 7),
                0xFFFFFFFF);

        for (int i = 0; i < presets.length; i++) {
            Shapes.fillRound(g, presets[i].x(), presets[i].y(), presets[i].w(), presets[i].h(), 7,
                    PRESETS[i]);
            Shapes.strokeRound(g, presets[i].x() + 0.5f, presets[i].y() + 0.5f, presets[i].w() - 1,
                    presets[i].h() - 1, 7, 1, Colors.withAlpha(0xFFFFFFFF, 40));
        }
        ctx.textKey(g, "colour.hex", hex.bounds.x(), hex.bounds.y() - 17, 10, ctx.theme.textMuted);
    }

    private void applyHex() {
        try {
            String value = hex.value().replace("#", "").trim();
            if (value.length() == 6) {
                int rgb = Integer.parseInt(value, 16);
                float[] hsv = Color.RGBtoHSB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, null);
                hue = hsv[0];
                saturation = hsv[1];
                brightness = hsv[2];
            }
        } catch (NumberFormatException ignored) {
            // keep the previous colour
        }
    }

    @Override
    public boolean mousePressed(float x, float y, int button) {
        super.mousePressed(x, y, button);
        if (svArea.contains(x, y)) {
            dragSV = true;
            updateSV(x, y);
            return true;
        }
        if (hueBar.inset(-4).contains(x, y)) {
            dragHue = true;
            hue = clamp01((x - hueBar.x()) / hueBar.w());
            return true;
        }
        if (alphaBar.inset(-4).contains(x, y)) {
            dragAlpha = true;
            alpha = Math.round(clamp01((x - alphaBar.x()) / alphaBar.w()) * 255);
            return true;
        }
        for (int i = 0; i < presets.length; i++) {
            if (presets[i].contains(x, y)) {
                int rgb = PRESETS[i];
                float[] hsv = Color.RGBtoHSB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, null);
                hue = hsv[0];
                saturation = hsv[1];
                brightness = hsv[2];
                hex.setValue(String.format("#%06X", rgb & 0xFFFFFF));
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(float x, float y, int button) {
        if (dragSV) updateSV(x, y);
        else if (dragHue) hue = clamp01((x - hueBar.x()) / hueBar.w());
        else if (dragAlpha) alpha = Math.round(clamp01((x - alphaBar.x()) / alphaBar.w()) * 255);
        else return super.mouseDragged(x, y, button);
        return true;
    }

    @Override
    public boolean mouseReleased(float x, float y, int button) {
        dragSV = false;
        dragHue = false;
        dragAlpha = false;
        return super.mouseReleased(x, y, button);
    }

    private void updateSV(float x, float y) {
        saturation = clamp01((x - svArea.x()) / svArea.w());
        brightness = 1 - clamp01((y - svArea.y()) / svArea.h());
        hex.setValue(String.format("#%06X", colour() & 0xFFFFFF));
    }

    private float clamp01(float value) {
        return Math.max(0, Math.min(1, value));
    }
}
