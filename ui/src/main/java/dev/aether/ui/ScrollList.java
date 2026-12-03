package dev.aether.ui;

import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import dev.aether.render.Colors;
import dev.aether.render.Shapes;

/** Scrollable list that paints rows through a renderer and keeps its own smooth offset. */
public final class ScrollList<T> extends Widget {

    @FunctionalInterface
    public interface RowRenderer<T> {
        void paint(Graphics2D g, UiContext ctx, T item, dev.aether.render.Rect row, boolean hovered,
                   boolean selected);
    }

    private final List<T> items = new ArrayList<>();
    private final RowRenderer<T> renderer;
    private Consumer<T> onClick;
    private Consumer<T> onDoubleClick;
    private float rowHeight;
    private float offset;
    private float target;
    private int hovered = -1;
    private int selected = -1;
    private float gap = 6;
    private boolean dragging;
    private float dragStartY;
    private float dragStartOffset;

    public ScrollList(float rowHeight, RowRenderer<T> renderer) {
        this.rowHeight = rowHeight;
        this.renderer = renderer;
    }

    public ScrollList<T> items(List<T> items) {
        this.items.clear();
        if (items != null) this.items.addAll(items);
        if (selected >= this.items.size()) selected = -1;
        clamp();
        return this;
    }

    public ScrollList<T> onClick(Consumer<T> onClick) {
        this.onClick = onClick;
        return this;
    }

    public ScrollList<T> onDoubleClick(Consumer<T> onDoubleClick) {
        this.onDoubleClick = onDoubleClick;
        return this;
    }

    public ScrollList<T> gap(float gap) {
        this.gap = gap;
        return this;
    }

    public List<T> items() {
        return items;
    }

    public void select(int index) {
        selected = index;
    }

    public T selectedItem() {
        return selected >= 0 && selected < items.size() ? items.get(selected) : null;
    }

    public void clearSelection() {
        selected = -1;
    }

    public void scrollToTop() {
        offset = 0;
        target = 0;
    }

    private float contentHeight() {
        return items.size() * (rowHeight + gap);
    }

    private float maxOffset() {
        return Math.max(0, contentHeight() - bounds.h() + gap);
    }

    private void clamp() {
        offset = Math.max(0, Math.min(maxOffset(), offset));
        target = Math.max(0, Math.min(maxOffset(), target));
    }

    @Override
    public void tick(float deltaSeconds) {
        super.tick(deltaSeconds);
        offset += (target - offset) * Math.min(1, deltaSeconds * 20);
        if (Math.abs(target - offset) < 0.1f) offset = target;
    }

    @Override
    public void paint(Graphics2D g, UiContext ctx) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.clip(new Rectangle(Math.round(bounds.x()), Math.round(bounds.y()),
                Math.round(bounds.w()), Math.round(bounds.h())));
        float y = bounds.y() - offset;
        for (int i = 0; i < items.size(); i++) {
            if (y + rowHeight > bounds.y() - 2 && y < bounds.bottom() + 2) {
                dev.aether.render.Rect row = new dev.aether.render.Rect(bounds.x(), y, bounds.w() - 8, rowHeight);
                renderer.paint(g2, ctx, items.get(i), row, i == hovered, i == selected);
            }
            y += rowHeight + gap;
        }
        g2.dispose();
        if (contentHeight() > bounds.h() + 1) {
            float thumbHeight = Math.max(28, bounds.h() * bounds.h() / contentHeight());
            float progress = maxOffset() == 0 ? 0 : offset / maxOffset();
            float thumbY = bounds.y() + (bounds.h() - thumbHeight) * progress;
            Shapes.fillRound(g, bounds.right() - 4, bounds.y(), 3, bounds.h(), 1.5f,
                    Colors.withAlpha(ctx.theme.light ? 0xFF000000 : 0xFFFFFFFF, 16));
            Shapes.fillRound(g, bounds.right() - 4.5f, thumbY, 4, thumbHeight, 2,
                    Colors.withAlpha(ctx.theme.light ? 0xFF000000 : 0xFFFFFFFF, dragging ? 90 : 50));
        }
    }

    private int indexAt(float x, float y) {
        if (x < bounds.x() || x > bounds.right() - 8) return -1;
        float local = y - bounds.y() + offset;
        int index = (int) (local / (rowHeight + gap));
        if (index < 0 || index >= items.size()) return -1;
        float within = local - index * (rowHeight + gap);
        return within <= rowHeight ? index : -1;
    }

    @Override
    public boolean mouseMoved(float x, float y) {
        hovered = bounds.contains(x, y) ? indexAt(x, y) : -1;
        return bounds.contains(x, y);
    }

    @Override
    public boolean mousePressed(float x, float y, int button) {
        if (!bounds.contains(x, y) || button != 1) return false;
        if (x >= bounds.right() - 12) {
            dragging = true;
            dragStartY = y;
            dragStartOffset = offset;
            return true;
        }
        int index = indexAt(x, y);
        if (index >= 0) {
            selected = index;
            if (onClick != null) onClick.accept(items.get(index));
        }
        return true;
    }

    @Override
    public boolean mouseDragged(float x, float y, int button) {
        if (!dragging) return false;
        float thumbHeight = Math.max(28, bounds.h() * bounds.h() / Math.max(1, contentHeight()));
        float range = bounds.h() - thumbHeight;
        if (range > 0) {
            offset = Math.max(0, Math.min(maxOffset(), dragStartOffset + (y - dragStartY) / range * maxOffset()));
            target = offset;
        }
        return true;
    }

    @Override
    public boolean mouseReleased(float x, float y, int button) {
        boolean wasDragging = dragging;
        dragging = false;
        if (wasDragging) return true;
        if (button == 1 && bounds.contains(x, y) && onDoubleClick != null) {
            int index = indexAt(x, y);
            if (index >= 0) onDoubleClick.accept(items.get(index));
        }
        return bounds.contains(x, y);
    }

    @Override
    public boolean mouseWheel(float x, float y, float delta) {
        if (!bounds.contains(x, y)) return false;
        target = Math.max(0, Math.min(maxOffset(), target - delta * (rowHeight * 2)));
        return true;
    }

    @Override
    public Cursor cursor() {
        return Cursor.getPredefinedCursor(Cursor.HAND_CURSOR);
    }
}
