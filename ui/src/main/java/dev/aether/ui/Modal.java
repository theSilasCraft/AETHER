package dev.aether.ui;

import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;

import dev.aether.render.Colors;
import dev.aether.render.Icons;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;

/** Centered glass modal with a title, close button and routed child widgets. */
public abstract class Modal extends Widget {

    protected final String titleKey;
    protected final List<Widget> children = new ArrayList<>();
    protected Rect panel = Rect.EMPTY;
    private final IconButton close;
    private Runnable onClose;
    private PopupHost host;

    public Modal(String titleKey) {
        this.titleKey = titleKey;
        this.close = new IconButton("close", this::requestClose);
        this.visible = true;
    }

    public Modal onClose(Runnable onClose) {
        this.onClose = onClose;
        return this;
    }

    public void requestClose() {
        if (onClose != null) onClose.run();
    }

    public void bind(PopupHost host) {
        this.host = host;
        for (Widget child : children) {
            if (child instanceof Dropdown dropdown) dropdown.host(host);
        }
    }

    protected PopupHost host() {
        return host;
    }

    protected abstract float preferredWidth();

    protected abstract float preferredHeight();

    protected abstract void layoutContent(Rect content);

    protected abstract void paintContent(Graphics2D g, UiContext ctx, Rect content);

    public void prepare(UiContext ctx, Rect viewport) {
        float width = Math.min(preferredWidth(), viewport.w() - 60);
        float height = Math.min(preferredHeight(), viewport.h() - 60);
        panel = new Rect(viewport.centerX() - width / 2, viewport.centerY() - height / 2, width, height);
        close.bounds = new Rect(panel.right() - 42, panel.y() + 14, 28, 28);
        layoutContent(new Rect(panel.x() + 24, panel.y() + 60, panel.w() - 48, panel.h() - 84));
    }

    @Override
    public void paint(Graphics2D g, UiContext ctx) {
        g.setColor(Colors.awt(Colors.withAlpha(0xFF05070D, 150)));
        g.fillRect(0, 0, (int) Math.max(panel.right() + 200, 2000), (int) Math.max(panel.bottom() + 200, 2000));
        ctx.panel(g, panel, 20, 4);
        Shapes.strokeRound(g, panel.x() + 0.5f, panel.y() + 0.5f, panel.w() - 1, panel.h() - 1, 20, 1f,
                Colors.withAlpha(0xFFFFFFFF, 30));
        ctx.textMedium(g, ctx.tr(titleKey), panel.x() + 24, panel.y() + 20, 16, ctx.theme.text);
        ctx.divider(g, panel.x() + 24, panel.y() + 48, panel.w() - 48);
        close.paint(g, ctx);
        Rect content = new Rect(panel.x() + 24, panel.y() + 60, panel.w() - 48, panel.h() - 84);
        paintContent(g, ctx, content);
        for (Widget child : children) {
            if (child.visible) child.paint(g, ctx);
        }
    }

    @Override
    public void tick(float deltaSeconds) {
        close.tick(deltaSeconds);
        for (Widget child : children) child.tick(deltaSeconds);
    }

    @Override
    public boolean mouseMoved(float x, float y) {
        if (close.mouseMoved(x, y)) return true;
        for (Widget child : children) {
            if (child.visible && child.mouseMoved(x, y)) return true;
        }
        return panel.contains(x, y);
    }

    @Override
    public boolean mousePressed(float x, float y, int button) {
        if (close.mousePressed(x, y, button)) return true;
        for (int i = children.size() - 1; i >= 0; i--) {
            Widget child = children.get(i);
            if (child.visible && child.mousePressed(x, y, button)) return true;
        }
        return panel.contains(x, y);
    }

    @Override
    public boolean mouseDragged(float x, float y, int button) {
        for (int i = children.size() - 1; i >= 0; i--) {
            Widget child = children.get(i);
            if (child.visible && child.mouseDragged(x, y, button)) return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(float x, float y, int button) {
        if (close.mouseReleased(x, y, button)) return true;
        boolean consumed = panel.contains(x, y);
        for (int i = children.size() - 1; i >= 0; i--) {
            Widget child = children.get(i);
            if (child.visible && child.mouseReleased(x, y, button)) consumed = true;
        }
        if (!panel.contains(x, y)) requestClose();
        return consumed;
    }

    @Override
    public boolean mouseWheel(float x, float y, float delta) {
        for (int i = children.size() - 1; i >= 0; i--) {
            Widget child = children.get(i);
            if (child.visible && child.mouseWheel(x, y, delta)) return true;
        }
        return panel.contains(x, y);
    }

    @Override
    public boolean keyPressed(int keyCode, char character) {
        for (Widget child : children) if (child.keyPressed(keyCode, character)) return true;
        return false;
    }

    public Widget focusedChild() {
        for (Widget child : children) {
            if (child instanceof TextInput input) return input;
        }
        return null;
    }

    protected void add(Widget... widgets) {
        for (Widget widget : widgets) children.add(widget);
    }

    protected void drawIcon(Graphics2D g, UiContext ctx, String icon, int colour) {
        Icons.draw(g, icon, panel.centerX() - 16, panel.y() + 70, 32, colour, 1.8f);
    }
}
