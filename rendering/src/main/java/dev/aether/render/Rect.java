package dev.aether.render;

/** Immutable float rectangle used by the UI layout engine. */
public record Rect(float x, float y, float w, float h) {

    public static final Rect EMPTY = new Rect(0, 0, 0, 0);

    public boolean contains(float px, float py) {
        return px >= x && py >= y && px < x + w && py < y + h;
    }

    public float right() {
        return x + w;
    }

    public float bottom() {
        return y + h;
    }

    public float centerX() {
        return x + w / 2;
    }

    public float centerY() {
        return y + h / 2;
    }

    public Rect inset(float amount) {
        return new Rect(x + amount, y + amount, Math.max(0, w - amount * 2), Math.max(0, h - amount * 2));
    }

    public Rect inset(float horizontal, float vertical) {
        return new Rect(x + horizontal, y + vertical,
                Math.max(0, w - horizontal * 2), Math.max(0, h - vertical * 2));
    }

    public Rect offset(float dx, float dy) {
        return new Rect(x + dx, y + dy, w, h);
    }

    public Rect withWidth(float width) {
        return new Rect(x, y, width, h);
    }

    public Rect withHeight(float height) {
        return new Rect(x, y, w, height);
    }

    public Rect bottomSlice(float height) {
        return new Rect(x, y + h - height, w, height);
    }

    public Rect topSlice(float height) {
        return new Rect(x, y, w, height);
    }

    public Rect leftSlice(float width) {
        return new Rect(x, y, width, h);
    }

    public Rect rightSlice(float width) {
        return new Rect(x + w - width, y, width, h);
    }

    public Rect intersect(Rect other) {
        float nx = Math.max(x, other.x);
        float ny = Math.max(y, other.y);
        float nr = Math.min(right(), other.right());
        float nb = Math.min(bottom(), other.bottom());
        return new Rect(nx, ny, Math.max(0, nr - nx), Math.max(0, nb - ny));
    }

    public boolean intersects(Rect other) {
        return x < other.right() && right() > other.x && y < other.bottom() && bottom() > other.y;
    }

    public static Rect ofSize(float x, float y, float w, float h) {
        return new Rect(x, y, w, h);
    }
}
