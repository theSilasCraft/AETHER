package dev.aether.ui;

import java.awt.Cursor;
import java.awt.Graphics2D;

import dev.aether.render.Anim;
import dev.aether.render.Rect;

/** Base class for every custom-drawn control. Coordinates are logical UI pixels. */
public abstract class Widget {

    public Rect bounds = Rect.EMPTY;
    public boolean visible = true;
    public boolean enabled = true;
    public boolean focusable;
    public String tooltipKey;
    public String tooltipText;
    public final Anim hover = new Anim(0).speed(18);
    public final Anim press = new Anim(0).speed(28);

    public void tick(float deltaSeconds) {
        if (!enabled || !visible) hover.set(0);
        hover.update(deltaSeconds);
        press.update(deltaSeconds);
    }

    public void paint(Graphics2D g, UiContext ctx) {
    }

    /** Returns true when the pointer is over the widget (used for tooltips and cursors). */
    public boolean mouseMoved(float x, float y) {
        boolean inside = visible && enabled && bounds.contains(x, y);
        hover.set(inside ? 1 : 0);
        return inside;
    }

    public boolean mousePressed(float x, float y, int button) {
        if (!visible || !enabled || button != 1 || !bounds.contains(x, y)) return false;
        press.snap(1);
        return true;
    }

    public boolean mouseReleased(float x, float y, int button) {
        boolean inside = visible && enabled && bounds.contains(x, y);
        press.set(0);
        return inside;
    }

    public boolean mouseDragged(float x, float y, int button) {
        return false;
    }

    public boolean mouseWheel(float x, float y, float delta) {
        return false;
    }

    public boolean keyPressed(int keyCode, char character) {
        return false;
    }

    public void onFocusGained() {
    }

    public void onFocusLost() {
    }

    public Cursor cursor() {
        return Cursor.getDefaultCursor();
    }

    public boolean clickable() {
        return true;
    }

    public String resolvedTooltip(UiContext ctx) {
        if (tooltipText != null) return tooltipText;
        return tooltipKey == null ? null : ctx.tr(tooltipKey);
    }

    protected float eased(float value) {
        return value;
    }
}
