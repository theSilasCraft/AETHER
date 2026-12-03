package dev.aether.ui;

import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.util.function.Consumer;

import dev.aether.core.input.Key;
import dev.aether.core.input.Keybind;
import dev.aether.render.Colors;
import dev.aether.render.Shapes;

/** Click, then press a key. Escape cancels; Delete clears the binding. */
public final class KeyCapture extends Widget {

    private final Keybind keybind;
    private final Consumer<Keybind> onChange;
    private boolean capturing;

    public KeyCapture(Keybind keybind, Consumer<Keybind> onChange) {
        this.keybind = keybind;
        this.onChange = onChange;
        this.focusable = true;
    }

    public boolean capturing() {
        return capturing;
    }

    @Override
    public void paint(Graphics2D g, UiContext ctx) {
        float radius = Math.min(ctx.theme.radius * 0.55f, bounds.h() / 2f);
        ctx.panel(g, bounds, radius, 0);
        if (capturing) {
            Shapes.strokeRound(g, bounds.x() + 0.5f, bounds.y() + 0.5f, bounds.w() - 1, bounds.h() - 1,
                    radius, 1.4f, Colors.withAlpha(ctx.theme.accent, 180));
        }
        String label = capturing ? ctx.tr("keybind.press") : keybind.fallbackLabel();
        ctx.textCentred(g, label, bounds.centerX(), bounds.centerY() - 7, 11,
                capturing ? ctx.theme.accent : ctx.theme.text);
    }

    @Override
    public boolean mouseReleased(float x, float y, int button) {
        if (!bounds.contains(x, y)) return false;
        if (button == 3) {
            onChange.accept(new Keybind(Key.NONE));
            capturing = false;
            return true;
        }
        capturing = true;
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, char character) {
        if (!capturing) return false;
        if (keyCode == KeyEvent.VK_ESCAPE) {
            capturing = false;
            return true;
        }
        Keybind updated;
        if (keyCode == KeyEvent.VK_DELETE || keyCode == KeyEvent.VK_BACK_SPACE) {
            updated = new Keybind(Key.NONE);
        } else {
            Key key = Keys.fromAwt(keyCode);
            if (key == Key.NONE) return true;
            updated = new Keybind(key);
        }
        capturing = false;
        onChange.accept(updated);
        return true;
    }

    @Override
    public Cursor cursor() {
        return Cursor.getPredefinedCursor(Cursor.HAND_CURSOR);
    }
}
