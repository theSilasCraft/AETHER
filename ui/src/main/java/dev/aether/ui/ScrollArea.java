package dev.aether.ui;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

import dev.aether.render.Colors;
import dev.aether.render.Shapes;

/** Smooth-scrolling clipped container. Children use content coordinates. */
public final class ScrollArea extends Widget {

    private final List<Widget> children = new ArrayList<>();
    private float contentHeight;
    private float offset;
    private float target;
    private boolean dragging;
    private float dragStartY;
    private float dragStartOffset;

    public ScrollArea add(Widget... widgets) {
        for (Widget widget : widgets) children.add(widget);
        return this;
    }

    public ScrollArea clear() {
        children.clear();
        return this;
    }

    public List<Widget> children() {
        return children;
    }

    public void setContentHeight(float height) {
        this.contentHeight = Math.max(0, height);
        clamp();
    }

    public float offset() {
        return offset;
    }

    public float contentHeight() {
        return contentHeight;
    }

    public void reset() {
        offset = 0;
        target = 0;
    }

    public void scrollTo(float value) {
        target = Math.max(0, Math.min(maxOffset(), value));
    }

    private float maxOffset() {
        return Math.max(0, contentHeight - bounds.h());
    }

    private void clamp() {
        offset = Math.max(0, Math.min(maxOffset(), offset));
        target = Math.max(0, Math.min(maxOffset(), target));
    }

    @Override
    public void tick(float deltaSeconds) {
        super.tick(deltaSeconds);
        for (Widget child : children) child.tick(deltaSeconds);
        offset += (target - offset) * Math.min(1, deltaSeconds * 18);
        if (Math.abs(target - offset) < 0.1f) offset = target;
    }

    @Override
    public void paint(Graphics2D g, UiContext ctx) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.clip(new Rectangle(Math.round(bounds.x()), Math.round(bounds.y()),
                Math.round(bounds.w()), Math.round(bounds.h())));
        g2.translate(0, -offset);
        for (Widget child : children) {
            if (child.visible) child.paint(g2, ctx);
        }
        g2.dispose();
        drawScrollbar(g, ctx);
    }

    private void drawScrollbar(Graphics2D g, UiContext ctx) {
        if (contentHeight <= bounds.h() + 1) return;
        float trackX = bounds.right() - 5;
        float trackHeight = bounds.h() - 8;
        float thumbHeight = Math.max(28, trackHeight * bounds.h() / contentHeight);
        float progress = maxOffset() == 0 ? 0 : offset / maxOffset();
        float thumbY = bounds.y() + 4 + (trackHeight - thumbHeight) * progress;
        Shapes.fillRound(g, trackX, bounds.y() + 4, 3, trackHeight, 1.5f,
                Colors.withAlpha(ctx.theme.light ? 0xFF000000 : 0xFFFFFFFF, 18));
        Shapes.fillRound(g, trackX - 0.5f, thumbY, 4, thumbHeight, 2,
                Colors.withAlpha(ctx.theme.light ? 0xFF000000 : 0xFFFFFFFF, dragging ? 90 : 50));
    }

    @Override
    public boolean mouseMoved(float x, float y) {
        if (!bounds.contains(x, y)) return false;
        for (Widget child : children) {
            child.mouseMoved(x, y + offset);
        }
        return true;
    }

    @Override
    public boolean mousePressed(float x, float y, int button) {
        if (!bounds.contains(x, y)) return false;
        float local = y - bounds.y();
        float progress = local / bounds.h();
        float thumbHeight = Math.max(28, (bounds.h() - 8) * bounds.h() / Math.max(1, contentHeight));
        float thumbY = 4 + (bounds.h() - 8 - thumbHeight) * (maxOffset() == 0 ? 0 : offset / maxOffset());
        if (x >= bounds.right() - 12 && local >= thumbY && local <= thumbY + thumbHeight) {
            dragging = true;
            dragStartY = y;
            dragStartOffset = offset;
            return true;
        }
        for (int i = children.size() - 1; i >= 0; i--) {
            Widget child = children.get(i);
            if (!child.visible) continue;
            if (child.mousePressed(x, y + offset, button)) return true;
        }
        return true;
    }

    @Override
    public boolean mouseDragged(float x, float y, int button) {
        if (dragging) {
            float range = bounds.h() - 8 - Math.max(28, (bounds.h() - 8) * bounds.h() / Math.max(1, contentHeight));
            if (range > 0) {
                float delta = (y - dragStartY) / range * maxOffset();
                offset = Math.max(0, Math.min(maxOffset(), dragStartOffset + delta));
                target = offset;
            }
            return true;
        }
        for (int i = children.size() - 1; i >= 0; i--) {
            Widget child = children.get(i);
            if (child.mouseDragged(x, y + offset, button)) return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(float x, float y, int button) {
        if (dragging) {
            dragging = false;
            return true;
        }
        boolean consumed = bounds.contains(x, y);
        for (int i = children.size() - 1; i >= 0; i--) {
            Widget child = children.get(i);
            if (child.mouseReleased(x, y + offset, button)) consumed = true;
        }
        return consumed;
    }

    @Override
    public boolean mouseWheel(float x, float y, float delta) {
        if (!bounds.contains(x, y)) return false;
        for (int i = children.size() - 1; i >= 0; i--) {
            Widget child = children.get(i);
            if (child.mouseWheel(x, y + offset, delta)) return true;
        }
        target = Math.max(0, Math.min(maxOffset(), target - delta * 46));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, char character) {
        for (Widget child : children) if (child.keyPressed(keyCode, character)) return true;
        return false;
    }
}
