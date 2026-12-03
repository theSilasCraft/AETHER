package dev.aether.ui;

import java.awt.Cursor;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import dev.aether.render.Colors;
import dev.aether.render.Shapes;

/** Horizontal tab bar with an animated selection pill. */
public final class TabBar extends Widget {

    public record Tab(String id, String labelKey) {
    }

    private final List<Tab> tabs;
    private String selected;
    private Consumer<String> onSelect;
    private float padX = 14;
    private float[] positions = new float[0];
    private float[] widths = new float[0];
    private boolean measured;

    public TabBar(List<Tab> tabs, String selected) {
        this.tabs = new ArrayList<>(tabs);
        this.selected = selected;
        this.enabled = false;
    }

    public TabBar onSelect(Consumer<String> listener) {
        this.onSelect = listener;
        return this;
    }

    public String selected() {
        return selected;
    }

    public void select(String id) {
        selected = id;
    }

    public void relabel(List<Tab> next) {
        tabs.clear();
        tabs.addAll(next);
        measured = false;
    }

    private void measure(UiContext ctx) {
        positions = new float[tabs.size()];
        widths = new float[tabs.size()];
        float x = bounds.x();
        for (int i = 0; i < tabs.size(); i++) {
            float width = ctx.widthKey(tabs.get(i).labelKey(), 11.5f) + padX * 2;
            positions[i] = x;
            widths[i] = width;
            x += width + 4;
        }
    }

    @Override
    public void paint(Graphics2D g, UiContext ctx) {
        measure(ctx);
        measured = true;
        float total = 0;
        for (float width : widths) total += width + 4;
        Shapes.fillRound(g, bounds.x() - 3, bounds.y(), Math.max(total, 100), bounds.h(), bounds.h() / 2f,
                Colors.withAlpha(ctx.theme.light ? 0xFF000000 : 0xFFFFFFFF, 14));
        for (int i = 0; i < tabs.size(); i++) {
            boolean active = tabs.get(i).id().equals(selected);
            if (active) {
                Shapes.fillRound(g, positions[i], bounds.y() + 3, widths[i], bounds.h() - 6,
                        (bounds.h() - 6) / 2f, ctx.theme.accent);
            }
            ctx.text(g, ctx.tr(tabs.get(i).labelKey()), positions[i] + padX,
                    bounds.centerY() - 6, 11.5f,
                    active ? Colors.contrasting(ctx.theme.accent) : ctx.theme.textSecondary);
        }
    }

    @Override
    public boolean mouseReleased(float x, float y, int button) {
        if (!bounds.contains(x, y) || button != 1 || !measured) return false;
        for (int i = 0; i < tabs.size() && i < positions.length; i++) {
            if (x >= positions[i] && x <= positions[i] + widths[i]) {
                selected = tabs.get(i).id();
                if (onSelect != null) onSelect.accept(selected);
                return true;
            }
        }
        return true;
    }

    @Override
    public Cursor cursor() {
        return Cursor.getPredefinedCursor(Cursor.HAND_CURSOR);
    }
}
