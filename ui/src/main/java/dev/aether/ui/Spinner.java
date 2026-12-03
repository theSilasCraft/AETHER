package dev.aether.ui;

import java.awt.BasicStroke;
import java.awt.Graphics2D;

import dev.aether.render.Colors;
import dev.aether.render.Rect;

/** Indeterminate arc spinner. */
public final class Spinner extends Widget {

    public Spinner() {
        this.enabled = false;
    }

    @Override
    public void paint(Graphics2D g, UiContext ctx) {
        float size = Math.min(bounds.w(), bounds.h());
        float phase = (System.currentTimeMillis() % 1100) / 1100f;
        g.setColor(Colors.awt(Colors.withAlpha(ctx.theme.accent, 45)));
        g.setStroke(new BasicStroke(Math.max(2, size * 0.09f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawArc((int) bounds.x(), (int) bounds.y(), (int) size, (int) size, 0, 360);
        g.setColor(Colors.awt(Colors.opaque(ctx.theme.accent)));
        g.drawArc((int) bounds.x(), (int) bounds.y(), (int) size, (int) size,
                Math.round(phase * 360), 100);
    }

    public void paintAt(Graphics2D g, UiContext ctx, float x, float y, float size) {
        Rect previous = bounds;
        bounds = new Rect(x, y, size, size);
        paint(g, ctx);
        bounds = previous;
    }
}
