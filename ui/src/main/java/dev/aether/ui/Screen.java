package dev.aether.ui;

import java.awt.Graphics2D;

import dev.aether.render.Rect;

/** One navigation page inside the launcher window. */
public abstract class Screen {

    protected final UiContext ctx;
    protected Rect area = Rect.EMPTY;

    protected Screen(UiContext ctx) {
        this.ctx = ctx;
    }

    public abstract String id();

    public abstract String titleKey();

    public abstract String subtitleKey();

    public abstract String icon();

    public void setArea(Rect area) {
        this.area = area;
        layout();
    }

    public Rect area() {
        return area;
    }

    public abstract void layout();

    public abstract void paintContent(Graphics2D g);

    public void paint(Graphics2D g) {
        paintContent(g);
    }

    public void tick(float deltaSeconds) {
    }

    public boolean mouseMoved(float x, float y) {
        return false;
    }

    public boolean mousePressed(float x, float y, int button) {
        return false;
    }

    public boolean mouseReleased(float x, float y, int button) {
        return false;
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

    public void onShow() {
    }

    public void onHide() {
    }

    public void localeChanged() {
        layout();
    }

    public String searchPlaceholderKey() {
        return null;
    }

    public String searchText() {
        return "";
    }

    public void onSearch(String text) {
    }

    public Widget focusedWidget() {
        return null;
    }
}
