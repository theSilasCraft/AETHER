package dev.aether.ui;

import java.awt.Cursor;
import java.awt.Graphics2D;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import dev.aether.render.Anim;
import dev.aether.render.Colors;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;

/** Animated switch bound to any boolean property. */
public final class Toggle extends Widget {

    private final BooleanSupplier getter;
    private final Consumer<Boolean> setter;
    private String labelKey;
    private final Anim knob = new Anim(0).speed(20);

    public Toggle(BooleanSupplier getter, Consumer<Boolean> setter) {
        this.getter = getter;
        this.setter = setter;
        knob.speed(22);
    }

    public Toggle label(String labelKey) {
        this.labelKey = labelKey;
        return this;
    }

    public boolean value() {
        return getter.getAsBoolean();
    }

    @Override
    public void tick(float deltaSeconds) {
        super.tick(deltaSeconds);
        knob.set(value() ? 1 : 0);
        knob.update(deltaSeconds);
    }

    @Override
    public void paint(Graphics2D g, UiContext ctx) {
        float labelWidth = labelKey == null ? 0 : ctx.widthKey(labelKey, 11) + 10;
        Rect track = new Rect(bounds.x(), bounds.centerY() - 11, 38, 22);
        if (labelKey != null) {
            // Track sits at the right edge of the widget; the row label is drawn by the screen.
            track = new Rect(bounds.right() - 38, bounds.centerY() - 11, 38, 22);
        }
        float radius = track.h() / 2f;
        int offColour = ctx.theme.light ? 0xFFCFD6E4 : 0x33FFFFFF;
        int onColour = ctx.theme.accent;
        int trackColour = Colors.mix(offColour, onColour, knob.get());
        Shapes.fillRound(g, track.x(), track.y(), track.w(), track.h(), radius, trackColour);
        Shapes.strokeRound(g, track.x() + 0.5f, track.y() + 0.5f, track.w() - 1, track.h() - 1, radius, 1f,
                Colors.withAlpha(0xFFFFFFFF, 34));
        float knobX = track.x() + 3 + (track.w() - 20) * knob.get();
        Shapes.fillRound(g, knobX, track.y() + 3, 16, 16, 8,
                knob.get() > 0.5f ? 0xFFFFFFFF : 0xFFF2F5FB);
        Shapes.shadow(g, knobX, track.y() + 3, 16, 16, 8, 2, Colors.withAlpha(0xFF000000, 60));
        if (labelKey != null) {
            ctx.textKey(g, labelKey, bounds.x(), track.centerY() - 7, 11,
                    enabled ? ctx.theme.text : ctx.theme.textMuted);
        }
    }

    @Override
    public boolean mouseReleased(float x, float y, int button) {
        boolean inside = bounds.contains(x, y);
        press.set(0);
        if (inside && enabled && button == 1) {
            setter.accept(!getter.getAsBoolean());
            return true;
        }
        return inside;
    }

    @Override
    public Cursor cursor() {
        return Cursor.getPredefinedCursor(Cursor.HAND_CURSOR);
    }
}
