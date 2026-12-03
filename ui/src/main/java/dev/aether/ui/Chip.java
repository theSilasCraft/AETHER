package dev.aether.ui;

import java.awt.Graphics2D;

import dev.aether.render.Colors;
import dev.aether.render.Shapes;

/** Compact label chip used for loaders, versions and status. */
public final class Chip extends Widget {

    public enum Tone { NEUTRAL, ACCENT, SUCCESS, WARNING, DANGER }

    private final String label;
    private Tone tone;
    private String icon;

    public Chip(String label) {
        this.label = label;
        this.enabled = false;
        this.clickable_ = false;
    }

    private boolean clickable_ = false;

    public Chip tone(Tone tone) {
        this.tone = tone;
        return this;
    }

    public Chip icon(String icon) {
        this.icon = icon;
        return this;
    }

    private int colour(UiContext ctx) {
        if (tone == null) return ctx.theme.textSecondary;
        return switch (tone) {
            case ACCENT -> ctx.theme.accent;
            case SUCCESS -> ctx.theme.success;
            case WARNING -> ctx.theme.warning;
            case DANGER -> ctx.theme.danger;
            default -> ctx.theme.textSecondary;
        };
    }

    public float preferredWidth(UiContext ctx) {
        return ctx.width(label, 10) + (icon == null ? 20 : 34);
    }

    @Override
    public void paint(Graphics2D g, UiContext ctx) {
        int colour = colour(ctx);
        Shapes.fillRound(g, bounds.x(), bounds.y(), bounds.w(), bounds.h(), bounds.h() / 2f,
                Colors.withAlpha(colour, 26));
        Shapes.strokeRound(g, bounds.x() + 0.5f, bounds.y() + 0.5f, bounds.w() - 1, bounds.h() - 1,
                bounds.h() / 2f, 1f, Colors.withAlpha(colour, 60));
        float textX = bounds.x() + 10;
        if (icon != null) {
            dev.aether.render.Icons.draw(g, icon, textX, bounds.centerY() - 5, 10, colour, 1.5f);
            textX += 14;
        }
        ctx.text(g, label, textX, bounds.centerY() - 6, 10, colour);
    }

    @Override
    public boolean clickable() {
        return clickable_;
    }
}
