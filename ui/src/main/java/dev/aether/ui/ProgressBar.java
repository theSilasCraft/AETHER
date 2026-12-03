package dev.aether.ui;

import java.awt.Graphics2D;

import dev.aether.render.Colors;
import dev.aether.render.Shapes;

/** Thin glass progress bar with an animated indeterminate state. */
public final class ProgressBar extends Widget {

    private float value;
    private boolean indeterminate;
    private long start = System.currentTimeMillis();

    public ProgressBar() {
        this.enabled = false;
    }

    public void setValue(float value) {
        this.value = Math.max(0, Math.min(1, value));
    }

    public void setIndeterminate(boolean indeterminate) {
        this.indeterminate = indeterminate;
    }

    @Override
    public void paint(Graphics2D g, UiContext ctx) {
        float radius = Math.min(bounds.h() / 2f, 6);
        Shapes.fillRound(g, bounds.x(), bounds.y(), bounds.w(), bounds.h(), radius,
                Colors.withAlpha(ctx.theme.light ? 0xFF0B1020 : 0xFFFFFFFF, 24));
        float fraction = value;
        float offset = 0;
        if (indeterminate) {
            float phase = ((System.currentTimeMillis() - start) % 1800) / 1800f;
            fraction = 0.28f;
            offset = (bounds.w() - bounds.w() * fraction) * phase;
        }
        if (fraction > 0.001f) {
            Shapes.fillRound(g, bounds.x() + offset, bounds.y(), bounds.w() * fraction, bounds.h(), radius,
                    ctx.theme.accent);
        }
    }
}
