package dev.aether.ui;

import java.awt.Cursor;
import java.awt.Graphics2D;

import dev.aether.render.Colors;
import dev.aether.render.Icons;
import dev.aether.render.Shapes;

/** Round glass icon button. */
public final class IconButton extends Widget {

    private final String icon;
    private final Runnable action;
    private float size = 32;
    private int tint = -1;

    public IconButton(String icon, Runnable action) {
        this.icon = icon;
        this.action = action;
        this.focusable = true;
    }

    public IconButton size(float size) {
        this.size = size;
        return this;
    }

    public IconButton tint(int colour) {
        this.tint = colour;
        return this;
    }

    @Override
    public void paint(Graphics2D g, UiContext ctx) {
        float radius = Math.min(bounds.w(), bounds.h()) / 2f;
        Shapes.fillRound(g, bounds.x(), bounds.y(), bounds.w(), bounds.h(), radius,
                Colors.withAlpha(ctx.theme.light ? 0xFF000000 : 0xFFFFFFFF,
                        Math.round(12 + hover.get() * 16)));
        Shapes.strokeRound(g, bounds.x() + 0.5f, bounds.y() + 0.5f, bounds.w() - 1, bounds.h() - 1,
                radius, 1f, Colors.withAlpha(ctx.theme.light ? 0xFF000000 : 0xFFFFFFFF, 26));
        int colour = tint >= 0 ? tint : ctx.theme.textSecondary;
        float iconSize = Math.min(bounds.w(), bounds.h()) * 0.46f;
        Icons.draw(g, icon, bounds.centerX() - iconSize / 2f, bounds.centerY() - iconSize / 2f,
                iconSize, colour, 1.7f);
    }

    @Override
    public boolean mouseReleased(float x, float y, int button) {
        boolean inside = bounds.contains(x, y);
        press.set(0);
        if (inside && enabled && button == 1) {
            action.run();
            return true;
        }
        return inside;
    }

    @Override
    public Cursor cursor() {
        return Cursor.getPredefinedCursor(Cursor.HAND_CURSOR);
    }
}
