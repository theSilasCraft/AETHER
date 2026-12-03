package dev.aether.ui;

import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;

import dev.aether.render.Colors;
import dev.aether.render.Icons;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;

/** Bottom-right stack of transient notifications. */
public final class ToastCenter {

    public enum Tone { INFO, SUCCESS, WARNING, ERROR }

    public static final class Toast {
        private final String title;
        private final String body;
        private final Tone tone;
        private final long created = System.currentTimeMillis();
        private final long duration;
        private String actionLabel;
        private Runnable action;
        private boolean dismissed;

        Toast(String title, String body, Tone tone, long duration) {
            this.title = title;
            this.body = body;
            this.tone = tone;
            this.duration = duration;
        }

        public Toast action(String label, Runnable runnable) {
            this.actionLabel = label;
            this.action = runnable;
            return this;
        }

        public boolean expired() {
            return System.currentTimeMillis() - created > duration;
        }

        public float age() {
            return (System.currentTimeMillis() - created) / 1000f;
        }
    }

    /** Cosmetic entrance style: slide, fade or scale. */
    public volatile String style = "slide";

    private final List<Toast> toasts = new ArrayList<>();
    private final List<Rect> actionBounds = new ArrayList<>();
    private final List<Rect> closeBounds = new ArrayList<>();

    public Toast add(String title, String body, Tone tone) {
        return add(title, body, tone, 6000);
    }

    public Toast add(String title, String body, Tone tone, long durationMillis) {
        Toast toast = new Toast(title, body, tone, durationMillis);
        toasts.add(0, toast);
        while (toasts.size() > 4) toasts.remove(toasts.size() - 1);
        return toast;
    }

    public void clear() {
        toasts.clear();
    }

    public void tick() {
        toasts.removeIf(Toast::expired);
    }

    public void paint(Graphics2D g, UiContext ctx, Rect viewport) {
        toasts.removeIf(Toast::expired);
        actionBounds.clear();
        closeBounds.clear();
        float y = viewport.bottom() - 18;
        for (Toast toast : toasts) {
            float w = Math.min(360, viewport.w() - 40);
            float h = toast.body == null || toast.body.isBlank() ? 62 : 78;
            y -= h;
            Rect r = new Rect(viewport.right() - w - 18, y, w, h);
            y -= 10;
            float appear = Math.min(1, toast.age() / 0.24f);
            float slide = "slide".equals(style) ? (1 - appear) * 24 : 0;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.translate(slide, 0);
            if ("fade".equals(style)) {
                g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER,
                        Math.max(0.05f, appear)));
            } else if ("scale".equals(style)) {
                float s = 0.92f + appear * 0.08f;
                g2.translate(r.centerX(), r.centerY());
                g2.scale(s, s);
                g2.translate(-r.centerX(), -r.centerY());
            }
            int accent = switch (toast.tone) {
                case SUCCESS -> ctx.theme.success;
                case WARNING -> ctx.theme.warning;
                case ERROR -> ctx.theme.danger;
                default -> ctx.theme.accent;
            };
            ctx.panel(g2, r, 14, 3);
            Shapes.strokeRound(g2, r.x() + 0.5f, r.y() + 0.5f, r.w() - 1, r.h() - 1, 14, 1,
                    Colors.withAlpha(accent, 90));
            Shapes.fillRound(g2, r.x() + 2, r.y() + 12, 3, r.h() - 24, 1.5f, accent);
            Icons.draw(g2, switch (toast.tone) {
                case SUCCESS -> "check";
                case WARNING -> "warning";
                case ERROR -> "warning";
                default -> "info";
            }, r.x() + 16, r.y() + 16, 18, accent, 1.8f);
            ctx.textMedium(g2, toast.title, r.x() + 44, r.y() + 15, 12, ctx.theme.text);
            if (toast.body != null && !toast.body.isBlank()) {
                float bodyY = r.y() + 36;
                for (String line : Modals.wrap(ctx, toast.body, r.w() - 70, 10.5f)) {
                    if (bodyY > r.bottom() - 26) break;
                    ctx.text(g2, line, r.x() + 44, bodyY, 10.5f, ctx.theme.textSecondary);
                    bodyY += 15;
                }
            }
            Rect close = new Rect(r.right() - 26, r.y() + 8, 18, 18);
            closeBounds.add(close);
            Icons.draw(g2, "close", close.x() + 3, close.y() + 3, 12, ctx.theme.textMuted, 1.5f);
            if (toast.actionLabel != null) {
                float width = ctx.width(toast.actionLabel, 10) + 18;
                Rect action = new Rect(r.right() - width - 12, r.bottom() - 28, width, 20);
                actionBounds.add(action);
                ctx.text(g2, toast.actionLabel, action.x() + 9, action.y() + 4, 10, accent);
            } else {
                actionBounds.add(Rect.EMPTY);
            }
            g2.dispose();
        }
    }

    public boolean mousePressed(float x, float y) {
        for (int i = 0; i < toasts.size(); i++) {
            if (i < closeBounds.size() && closeBounds.get(i).contains(x, y)) {
                toasts.remove(i);
                return true;
            }
            if (i < actionBounds.size() && actionBounds.get(i).w() > 0
                    && actionBounds.get(i).contains(x, y)) {
                Toast toast = toasts.get(i);
                if (toast.action != null) toast.action.run();
                toasts.remove(i);
                return true;
            }
        }
        return false;
    }

    public int size() {
        return toasts.size();
    }
}
