package dev.aether.ui;

import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.Shape;

import dev.aether.render.Colors;
import dev.aether.render.Easing;
import dev.aether.render.Icons;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;

/** Glass button with primary, secondary, ghost and danger variants. */
public final class TextButton extends Widget {

    public enum Variant { PRIMARY, SECONDARY, GHOST, DANGER }

    private final String labelKey;
    private String textOverride;
    private final Runnable action;
    private Variant variant;
    private String icon;
    private float fontSize = 12f;
    private float minWidth;
    private float padding = 16f;

    public TextButton(String labelKey, Runnable action) {
        this(labelKey, Variant.SECONDARY, action);
    }

    public TextButton(String labelKey, Variant variant, Runnable action) {
        this.labelKey = labelKey;
        this.variant = variant;
        this.action = action;
        focusable = true;
    }

    public TextButton icon(String icon) {
        this.icon = icon;
        return this;
    }

    public TextButton fontSize(float size) {
        this.fontSize = size;
        return this;
    }

    public TextButton minWidth(float width) {
        this.minWidth = width;
        return this;
    }

    public TextButton variant(Variant variant) {
        this.variant = variant;
        return this;
    }

    public TextButton text(String text) {
        this.textOverride = text;
        return this;
    }

    public String label(UiContext ctx) {
        return textOverride != null ? textOverride : ctx.tr(labelKey);
    }

    public float preferredWidth(UiContext ctx) {
        float text = ctx.width(label(ctx), fontSize);
        float iconWidth = icon == null ? 0 : fontSize + 7;
        return Math.max(minWidth, text + iconWidth + padding * 2);
    }

    public float preferredHeight() {
        return 34;
    }

    @Override
    public void paint(Graphics2D g, UiContext ctx) {
        float scale = 1f - press.get() * 0.02f;
        Graphics2D g2 = (Graphics2D) g.create();
        g2.translate(bounds.centerX(), bounds.centerY());
        g2.scale(scale, scale);
        g2.translate(-bounds.centerX(), -bounds.centerY());
        Rect r = bounds;
        float radius = Math.min(ctx.theme.radius * 0.7f, r.h() / 2f);
        boolean primary = variant == Variant.PRIMARY;
        boolean danger = variant == Variant.DANGER;
        if (variant == Variant.GHOST) {
            if (hover.get() > 0.01f) {
                Shapes.fillRound(g2, r.x(), r.y(), r.w(), r.h(), radius,
                        Colors.withAlpha(ctx.theme.light ? 0xFF000000 : 0xFFFFFFFF,
                                Math.round(18 * hover.get())));
            }
        } else if (primary) {
            int base = danger ? ctx.theme.danger : ctx.theme.accent;
            int top = Colors.lighten(base, 0.12f + hover.get() * 0.12f);
            int bottom = Colors.darken(base, 0.08f);
            Shape shape = Shapes.rounded(r.x(), r.y(), r.w(), r.h(), radius);
            Shapes.verticalGradient(g2, shape, r.y(), r.bottom(), top, bottom);
            Shapes.strokeRound(g2, r.x() + 0.5f, r.y() + 0.5f, r.w() - 1, r.h() - 1, radius, 1f,
                    Colors.withAlpha(0xFFFFFFFF, 60));
            if (ctx.theme.light) {
                Shapes.strokeRound(g2, r.x() + 0.5f, r.y() + 0.5f, r.w() - 1, r.h() - 1, radius, 1f,
                        Colors.withAlpha(0xFF000000, 30));
            }
        } else if (danger) {
            Shapes.fillRound(g2, r.x(), r.y(), r.w(), r.h(), radius,
                    Colors.withAlpha(ctx.theme.danger, 26 + Math.round(hover.get() * 22)));
            Shapes.strokeRound(g2, r.x() + 0.5f, r.y() + 0.5f, r.w() - 1, r.h() - 1, radius, 1f,
                    Colors.withAlpha(ctx.theme.danger, 120));
        } else {
            ctx.panel(g2, r, radius, 0);
            if (hover.get() > 0.01f) {
                Shapes.fillRound(g2, r.x(), r.y(), r.w(), r.h(), radius,
                        Colors.withAlpha(ctx.theme.accent, Math.round(20 * hover.get())));
            }
        }
        int textColor = primary || danger && variant == Variant.DANGER && false
                ? Colors.contrasting(danger ? ctx.theme.danger : ctx.theme.accent)
                : (danger ? ctx.theme.danger : ctx.theme.text);
        if (primary) textColor = Colors.contrasting(ctx.theme.accent);
        float contentWidth = ctx.width(label(ctx), fontSize) + (icon == null ? 0 : fontSize + 7);
        float startX = r.centerX() - contentWidth / 2f;
        if (icon != null) {
            Icons.draw(g2, icon, startX, r.centerY() - fontSize / 2f, fontSize, textColor, 1.6f);
            startX += fontSize + 7;
        }
        ctx.text(g2, label(ctx), startX, r.centerY() - fontSize / 2f - 1, fontSize, textColor);
        if (focusable && isFocused) {
            Shapes.strokeRound(g2, r.x() - 2, r.y() - 2, r.w() + 4, r.h() + 4, radius + 2, 1.5f,
                    Colors.withAlpha(ctx.theme.accent, 160));
        }
        g2.dispose();
    }

    private boolean isFocused;

    @Override
    public void onFocusGained() {
        isFocused = true;
    }

    @Override
    public void onFocusLost() {
        isFocused = false;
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
