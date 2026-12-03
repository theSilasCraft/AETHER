package dev.aether.launcher.screens;

import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.RoundRectangle2D;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;

import dev.aether.launcher.AetherApp;
import dev.aether.launcher.AppWindow;
import dev.aether.render.Colors;
import dev.aether.render.Fonts;
import dev.aether.render.Icons;
import dev.aether.render.Rect;
import dev.aether.render.Text;
import dev.aether.ui.Spinner;
import dev.aether.ui.TextButton;
import dev.aether.ui.ToastCenter;
import dev.aether.ui.WidgetScreen;

/** Base page with shared cards, empty states and background task helpers. */
public abstract class LauncherScreen extends WidgetScreen {

    protected final AetherApp app;
    protected AppWindow shell;
    protected final Spinner spinner = new Spinner();
    protected boolean loading;

    protected LauncherScreen(AetherApp app) {
        super(app.ui);
        this.app = app;
    }

    public void setShell(AppWindow shell) {
        this.shell = shell;
        layout();
    }

    protected dev.aether.ui.PopupHost host() {
        return shell;
    }

    protected void navigate(String id) {
        if (shell != null) shell.navigate(id);
    }

    protected void addButton(TextButton button, float x, float y, float width, float height) {
        button.bounds = new Rect(x, y, width, height);
        add(button);
    }

    protected void card(Graphics2D g, Rect rect) {
        ctx.card(g, rect);
        Shape clip = new RoundRectangle2D.Float(rect.x(), rect.y(), rect.w(), rect.h(),
                Math.min(ctx.theme.radius * 0.8f, Math.min(rect.w(), rect.h()) / 2f) * 2,
                Math.min(ctx.theme.radius * 0.8f, Math.min(rect.w(), rect.h()) / 2f) * 2);
        java.awt.Shape previous = g.getClip();
        g.clip(clip);
        g.setColor(Colors.awt(Colors.withAlpha(0xFFFFFFFF, 4)));
        g.fillRect((int) rect.x(), (int) rect.y(), (int) rect.w(), (int) rect.h());
        if (previous != null) g.setClip(previous);
    }

    protected void title(Graphics2D g, String key, float x, float y) {
        Text.draw(g, ctx.tr(key), x, y, Fonts.semibold(15), ctx.theme.text);
    }

    protected void caption(Graphics2D g, String key, float x, float y) {
        Text.draw(g, ctx.tr(key), x, y, Fonts.ui(10), ctx.theme.textMuted);
    }

    protected void body(Graphics2D g, String text, float x, float y, float width, float size) {
        float row = y;
        for (String line : dev.aether.ui.Modals.wrap(ctx, text, width, size)) {
            Text.draw(g, line, x, row, Fonts.ui(size), ctx.theme.textSecondary);
            row += size + 6;
        }
    }

    protected void pill(Graphics2D g, String text, float x, float y, int colour) {
        float width = ctx.width(text, 9.5f) + 18;
        dev.aether.render.Shapes.fillRound(g, x, y, width, 20, 10, Colors.withAlpha(colour, 28));
        dev.aether.render.Shapes.strokeRound(g, x + 0.5f, y + 0.5f, width - 1, 19, 10, 1,
                Colors.withAlpha(colour, 70));
        Text.draw(g, text, x + 9, y + 6, Fonts.ui(9.5f), colour);
    }

    protected void emptyState(Graphics2D g, Rect area, String icon, String titleKey, String bodyKey) {
        float centerX = area.centerX();
        float centerY = area.centerY() - 22;
        dev.aether.render.Shapes.fillRound(g, centerX - 30, centerY - 52, 60, 60, 20,
                Colors.withAlpha(ctx.theme.accent, 28));
        Icons.draw(g, icon, centerX - 15, centerY - 37, 30, ctx.theme.accent, 1.8f);
        String title = ctx.tr(titleKey);
        Text.drawCentered(g, title, centerX, centerY + 24, Fonts.semibold(14), ctx.theme.text);
        float y = centerY + 48;
        for (String line : dev.aether.ui.Modals.wrap(ctx, ctx.tr(bodyKey), area.w() - 80, 11)) {
            Text.drawCentered(g, line, centerX, y, Fonts.ui(11), ctx.theme.textMuted);
            y += 17;
        }
    }

    protected void spinnerAt(Graphics2D g, float x, float y, float size) {
        spinner.paintAt(g, ctx, x, y, size);
    }

    protected void notifyError(Throwable error) {
        String message = app.friendly(error);
        app.toast(ctx.tr("common.error"), message, ToastCenter.Tone.ERROR);
    }

    protected <T> CompletableFuture<T> async(Supplier<T> supplier, Consumer<T> success,
                                             Consumer<Throwable> failure) {
        loading = true;
        return app.background(supplier).whenComplete((value, error) -> app.onEdt(() -> {
            loading = false;
            if (error != null) {
                if (failure != null) failure.accept(error.getCause() == null ? error : error.getCause());
                else notifyError(error);
            } else if (success != null) {
                success.accept(value);
            }
            if (shell != null) shell.repaint();
        }));
    }

    protected String tr(String key, Object... args) {
        return ctx.tr(key, args);
    }

    @Override
    public String searchPlaceholderKey() {
        return null;
    }

    protected Rect inset(Rect rect, float amount) {
        return rect.inset(amount);
    }
}
