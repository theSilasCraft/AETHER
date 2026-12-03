package dev.aether.ui;

import java.awt.Cursor;
import java.awt.Graphics2D;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;

import dev.aether.render.Colors;
import dev.aether.render.Shapes;

/** Horizontal slider with optional suffix and snap step. */
public final class Slider extends Widget {

    private final DoubleSupplier getter;
    private final DoubleConsumer setter;
    private final double min;
    private final double max;
    private double step;
    private String suffix = "";
    private boolean dragging;
    private String valueLabel;

    public Slider(DoubleSupplier getter, DoubleConsumer setter, double min, double max) {
        this.getter = getter;
        this.setter = setter;
        this.min = min;
        this.max = max;
    }

    public Slider step(double step) {
        this.step = step;
        return this;
    }

    public Slider suffix(String suffix) {
        this.suffix = suffix == null ? "" : suffix;
        return this;
    }

    public Slider valueLabel(String label) {
        this.valueLabel = label;
        return this;
    }

    private float fraction() {
        double value = Math.max(min, Math.min(max, getter.getAsDouble()));
        return (float) ((value - min) / (max - min));
    }

    @Override
    public void paint(Graphics2D g, UiContext ctx) {
        float labelWidth = valueLabel == null ? 0 : ctx.width(valueDisplay(), 10) + 12;
        float trackX = bounds.x() + 2;
        float trackW = bounds.w() - labelWidth - 4;
        float trackY = bounds.centerY() - 2;
        Shapes.fillRound(g, trackX, trackY, trackW, 4, 2,
                Colors.withAlpha(ctx.theme.light ? 0xFF0B1020 : 0xFFFFFFFF, 28));
        float fill = fraction();
        Shapes.fillRound(g, trackX, trackY, Math.max(4, trackW * fill), 4, 2, ctx.theme.accent);
        float knobX = trackX + trackW * fill;
        Shapes.fill(g, Shapes.circle(knobX, trackY + 2, 7 + hover.get() * 1.5f),
                Colors.withAlpha(0xFFFFFFFF, 240));
        Shapes.fill(g, Shapes.circle(knobX, trackY + 2, 3.2f), ctx.theme.accent);
        if (valueLabel != null) {
            ctx.text(g, valueDisplay(), bounds.right() - labelWidth + 8, bounds.centerY() - 7, 10,
                    ctx.theme.textSecondary);
        }
    }

    public String valueDisplay() {
        if (valueLabel != null) return valueLabel;
        double value = getter.getAsDouble();
        String text = step >= 1 || Math.abs(value - Math.rint(value)) < 0.0001
                ? Long.toString(Math.round(value)) : String.format(java.util.Locale.ROOT, "%.2f", value);
        return text + suffix;
    }

    private void apply(float x) {
        float trackX = bounds.x() + 2;
        float labelWidth = valueLabel == null ? 0 : 52;
        float trackW = Math.max(1, bounds.w() - labelWidth - 4);
        double fraction = Math.max(0, Math.min(1, (x - trackX) / trackW));
        double value = min + fraction * (max - min);
        if (step > 0) value = Math.round(value / step) * step;
        setter.accept(Math.max(min, Math.min(max, value)));
    }

    @Override
    public boolean mousePressed(float x, float y, int button) {
        if (!super.mousePressed(x, y, button)) return false;
        dragging = true;
        apply(x);
        return true;
    }

    @Override
    public boolean mouseDragged(float x, float y, int button) {
        if (!dragging) return false;
        apply(x);
        return true;
    }

    @Override
    public boolean mouseReleased(float x, float y, int button) {
        dragging = false;
        return super.mouseReleased(x, y, button);
    }

    @Override
    public Cursor cursor() {
        return Cursor.getPredefinedCursor(Cursor.HAND_CURSOR);
    }
}
