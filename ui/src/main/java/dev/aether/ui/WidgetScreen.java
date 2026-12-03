package dev.aether.ui;

import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;

import dev.aether.render.Rect;

/** Screen backed by a flat list of widgets in painting order. */
public abstract class WidgetScreen extends Screen {

    protected final List<Widget> widgets = new ArrayList<>();
    private Widget focused;

    protected WidgetScreen(UiContext ctx) {
        super(ctx);
    }

    protected void add(Widget... widgets) {
        for (Widget widget : widgets) {
            if (widget != null) this.widgets.add(widget);
        }
    }

    protected void clearWidgets() {
        widgets.clear();
        focused = null;
    }

    @Override
    public void tick(float deltaSeconds) {
        for (Widget widget : widgets) widget.tick(deltaSeconds);
    }

    @Override
    public void paintContent(Graphics2D g) {
        for (Widget widget : widgets) if (widget.visible) widget.paint(g, ctx);
    }

    @Override
    public boolean mouseMoved(float x, float y) {
        boolean inside = false;
        for (Widget widget : widgets) {
            if (widget.visible && widget.mouseMoved(x, y)) inside = true;
        }
        return inside;
    }

    @Override
    public boolean mousePressed(float x, float y, int button) {
        for (int i = widgets.size() - 1; i >= 0; i--) {
            Widget widget = widgets.get(i);
            if (!widget.visible) continue;
            if (widget.mousePressed(x, y, button)) {
                if (widget.focusable) focus(widget);
                return true;
            }
        }
        focus(null);
        return false;
    }

    @Override
    public boolean mouseReleased(float x, float y, int button) {
        boolean consumed = false;
        for (int i = widgets.size() - 1; i >= 0; i--) {
            Widget widget = widgets.get(i);
            if (widget.visible && widget.mouseReleased(x, y, button)) consumed = true;
        }
        return consumed;
    }

    @Override
    public boolean mouseDragged(float x, float y, int button) {
        for (int i = widgets.size() - 1; i >= 0; i--) {
            Widget widget = widgets.get(i);
            if (widget.visible && widget.mouseDragged(x, y, button)) return true;
        }
        return false;
    }

    @Override
    public boolean mouseWheel(float x, float y, float delta) {
        for (int i = widgets.size() - 1; i >= 0; i--) {
            Widget widget = widgets.get(i);
            if (widget.visible && widget.mouseWheel(x, y, delta)) return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, char character) {
        if (focused != null && focused.keyPressed(keyCode, character)) return true;
        if (keyCode == java.awt.event.KeyEvent.VK_TAB) {
            cycleFocus(!java.awt.event.KeyEvent.getKeyModifiersText(0).contains("Shift"));
            return true;
        }
        return false;
    }

    protected void cycleFocus(boolean forward) {
        List<Widget> focusable = widgets.stream().filter(w -> w.focusable && w.visible && w.enabled).toList();
        if (focusable.isEmpty()) return;
        int index = focused == null ? -1 : focusable.indexOf(focused);
        int next = Math.floorMod(index + (forward ? 1 : -1), focusable.size());
        focus(focusable.get(next));
    }

    protected void focus(Widget widget) {
        if (focused == widget) return;
        if (focused != null) focused.onFocusLost();
        focused = widget;
        if (focused != null) focused.onFocusGained();
    }

    @Override
    public Widget focusedWidget() {
        return focused;
    }

    /** Called by the shell after the language changed. */
    @Override
    public void localeChanged() {
        for (Widget widget : widgets) {
            if (widget instanceof TextInput input) {
                // inputs keep user data, only placeholders change
                input.tick(0);
            }
        }
        layout();
    }

    protected Rect contentArea() {
        return area;
    }
}
