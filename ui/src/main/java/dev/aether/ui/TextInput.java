package dev.aether.ui;

import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.util.function.Consumer;

import dev.aether.render.Colors;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;

/** Single-line editable text field with caret, selection-free editing and clipboard. */
public final class TextInput extends Widget {

    private String value;
    private final String placeholderKey;
    private final Consumer<String> onChange;
    private int caret;
    private boolean focused;
    private String icon;
    private int maxLength = 512;
    private boolean masked;
    private Consumer<String> onSubmit;

    public TextInput(String initial, String placeholderKey, Consumer<String> onChange) {
        this.value = initial == null ? "" : initial;
        this.placeholderKey = placeholderKey;
        this.onChange = onChange;
        this.caret = value.length();
        this.focusable = true;
    }

    public TextInput icon(String icon) {
        this.icon = icon;
        return this;
    }

    public TextInput maxLength(int maxLength) {
        this.maxLength = maxLength;
        return this;
    }

    public TextInput onSubmit(Consumer<String> onSubmit) {
        this.onSubmit = onSubmit;
        return this;
    }

    /** Masks the displayed value while keeping the real value for the callback. */
    public TextInput masked() {
        this.masked = true;
        return this;
    }

    public String value() {
        return value;
    }

    public boolean isFocused() {
        return focused;
    }

    public void setValue(String value) {
        this.value = value == null ? "" : value;
        caret = this.value.length();
    }

    @Override
    public void onFocusGained() {
        focused = true;
    }

    @Override
    public void onFocusLost() {
        focused = false;
    }

    @Override
    public boolean mousePressed(float x, float y, int button) {
        if (!super.mousePressed(x, y, button)) return false;
        caret = value.length();
        return true;
    }

    @Override
    public void paint(Graphics2D g, UiContext ctx) {
        float radius = Math.min(ctx.theme.radius * 0.6f, bounds.h() / 2f);
        ctx.panel(g, bounds, radius, 0);
        if (focused) {
            Shapes.strokeRound(g, bounds.x() + 0.5f, bounds.y() + 0.5f, bounds.w() - 1, bounds.h() - 1,
                    radius, 1.5f, Colors.withAlpha(ctx.theme.accent, 170));
        }
        float textX = bounds.x() + 12;
        if (icon != null) {
            dev.aether.render.Icons.draw(g, icon, textX, bounds.centerY() - 7, 14, ctx.theme.textMuted, 1.6f);
            textX += 21;
        }
        float size = 12;
        String shown = value.isEmpty() ? ctx.tr(placeholderKey)
                : masked ? "•".repeat(Math.min(48, value.length())) : value;
        int colour = value.isEmpty() ? ctx.theme.textMuted : ctx.theme.text;
        String visible = shown;
        float available = bounds.right() - textX - 10;
        while (ctx.width(visible, size) > available && visible.length() > 1) {
            visible = visible.substring(1);
            if (visible.startsWith("…")) break;
            visible = "…" + visible;
        }
        ctx.text(g, visible, textX, bounds.centerY() - 8, size, colour);
        if (focused && (System.currentTimeMillis() / 500) % 2 == 0) {
            float caretX = textX + ctx.width(shown.substring(0, Math.min(caret, shown.length())), size);
            g.setColor(Colors.awt(ctx.theme.accent));
            g.fillRect(Math.round(caretX), Math.round(bounds.centerY() - 8), 1, 16);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, char character) {
        if (!focused) return false;
        if (keyCode == KeyEvent.VK_BACK_SPACE) {
            if (caret > 0) {
                value = value.substring(0, caret - 1) + value.substring(caret);
                caret--;
                notifyChange();
            }
            return true;
        }
        if (keyCode == KeyEvent.VK_DELETE) {
            if (caret < value.length()) {
                value = value.substring(0, caret) + value.substring(caret + 1);
                notifyChange();
            }
            return true;
        }
        if (keyCode == KeyEvent.VK_LEFT) {
            caret = Math.max(0, caret - 1);
            return true;
        }
        if (keyCode == KeyEvent.VK_RIGHT) {
            caret = Math.min(value.length(), caret + 1);
            return true;
        }
        if (keyCode == KeyEvent.VK_HOME) {
            caret = 0;
            return true;
        }
        if (keyCode == KeyEvent.VK_END) {
            caret = value.length();
            return true;
        }
        if (keyCode == KeyEvent.VK_ENTER) {
            if (onSubmit != null) onSubmit.accept(value);
            return true;
        }
        if (character != KeyEvent.CHAR_UNDEFINED && !Character.isISOControl(character)) {
            if (value.length() < maxLength) {
                value = value.substring(0, caret) + character + value.substring(caret);
                caret++;
                notifyChange();
            }
            return true;
        }
        return false;
    }

    private void notifyChange() {
        if (onChange != null) onChange.accept(value);
    }

    public void paste(String text) {
        if (text == null) return;
        String clean = text.replaceAll("[\\r\\n\\t]", " ");
        if (value.length() + clean.length() > maxLength) {
            clean = clean.substring(0, Math.max(0, maxLength - value.length()));
        }
        value = value.substring(0, caret) + clean + value.substring(caret);
        caret += clean.length();
        notifyChange();
    }

    @Override
    public Cursor cursor() {
        return Cursor.getPredefinedCursor(Cursor.TEXT_CURSOR);
    }

    public void focus() {
        focused = true;
    }
}
