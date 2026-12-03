package dev.aether.launcher.screens;

import java.awt.Graphics2D;
import java.util.List;

import dev.aether.core.AetherPaths;
import dev.aether.core.util.Fmt;
import dev.aether.download.DownloadManager;
import dev.aether.launcher.AetherApp;
import dev.aether.render.Colors;
import dev.aether.render.Fonts;
import dev.aether.render.Icons;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;
import dev.aether.render.Text;
import dev.aether.ui.ProgressBar;
import dev.aether.ui.ScrollList;
import dev.aether.ui.TextButton;
import dev.aether.ui.ToastCenter;

/** Live download queue with per-task progress, cancel, retry and cleanup. */
public final class DownloadsScreen extends LauncherScreen {

    private List<DownloadManager.Task> tasks = List.of();
    private String selectedId;
    private ScrollList<DownloadManager.Task> list;
    private Rect detail = Rect.EMPTY;
    private TextButton cancel;
    private TextButton retry;

    public DownloadsScreen(AetherApp app) {
        super(app);
    }

    @Override
    public String id() {
        return "downloads";
    }

    @Override
    public String titleKey() {
        return "downloads.title";
    }

    @Override
    public String subtitleKey() {
        return "downloads.subtitle";
    }

    @Override
    public String icon() {
        return "download";
    }

    @Override
    public void onShow() {
        refresh();
        layout();
    }

    private void refresh() {
        tasks = app.downloads.tasks();
        if (selectedId == null && !tasks.isEmpty()) selectedId = tasks.get(0).id();
    }

    private DownloadManager.Task selected() {
        return tasks.stream().filter(t -> t.id().equals(selectedId)).findFirst().orElse(null);
    }

    @Override
    public void layout() {
        clearWidgets();
        refresh();
        float listW = Math.max(430, area.w() * 0.55f);
        TextButton clear = new TextButton("downloads.clear_finished", TextButton.Variant.GHOST,
                () -> {
                    app.downloads.clearFinished();
                    refresh();
                    layout();
                }).icon("trash").fontSize(10.5f);
        clear.bounds = new Rect(area.right() - 160, area.y(), 160, 32);
        add(clear);
        TextButton folder = new TextButton("downloads.open_folder", TextButton.Variant.GHOST,
                () -> app.openFolder(AetherPaths.downloads())).icon("folder").fontSize(10.5f);
        folder.bounds = new Rect(area.right() - 320, area.y(), 150, 32);
        add(folder);
        list = new ScrollList<>(72, this::paintTask).items(tasks).gap(6).onClick(task -> {
            selectedId = task.id();
            layout();
        });
        list.bounds = new Rect(area.x(), area.y() + 44, listW, area.bottom() - area.y() - 44);
        add(list);
        for (int i = 0; i < tasks.size(); i++) if (tasks.get(i).id().equals(selectedId)) list.select(i);
        detail = new Rect(list.bounds.right() + 16, area.y() + 44, area.w() - listW - 16,
                area.bottom() - area.y() - 44);
        DownloadManager.Task task = selected();
        cancel = new TextButton("downloads.cancel", TextButton.Variant.DANGER,
                () -> {
                    if (task != null) app.downloads.cancel(task.id());
                    refresh();
                    layout();
                }).icon("stop");
        cancel.bounds = new Rect(detail.x() + 20, detail.bottom() - 52, 120, 36);
        cancel.enabled = task != null && task.active();
        add(cancel);
        retry = new TextButton("downloads.retry", TextButton.Variant.SECONDARY,
                () -> {
                    if (task != null) app.downloads.retry(task);
                    refresh();
                    layout();
                }).icon("refresh");
        retry.bounds = new Rect(detail.x() + 148, detail.bottom() - 52, 120, 36);
        retry.enabled = task != null && !task.active();
        add(retry);
        TextButton openPage = new TextButton("downloads.copy_url", TextButton.Variant.GHOST,
                () -> {
                    if (task != null) {
                        java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(
                                new java.awt.datatransfer.StringSelection(task.request().url()), null);
                        app.toastKey("downloads.url_copied", null, ToastCenter.Tone.SUCCESS);
                    }
                }).icon("copy").fontSize(10);
        float ow = openPage.preferredWidth(ctx);
        openPage.bounds = new Rect(detail.right() - 20 - ow, detail.bottom() - 52, ow, 36);
        add(openPage);
    }

    private void paintTask(Graphics2D g, dev.aether.ui.UiContext ctx, DownloadManager.Task task, Rect row,
                           boolean hovered, boolean selected) {
        Shapes.fillRound(g, row.x(), row.y(), row.w(), row.h(), 12,
                Colors.withAlpha(0xFFFFFFFF, selected ? 24 : hovered ? 14 : 6));
        if (selected) {
            Shapes.strokeRound(g, row.x() + 0.5f, row.y() + 0.5f, row.w() - 1, row.h() - 1, 12, 1,
                    Colors.withAlpha(ctx.theme.accent, 120));
        }
        int colour = switch (task.state()) {
            case COMPLETED -> ctx.theme.success;
            case FAILED -> ctx.theme.danger;
            case CANCELLED -> ctx.theme.textMuted;
            case VERIFYING -> ctx.theme.info;
            default -> ctx.theme.accent;
        };
        Icons.draw(g, task.state() == DownloadManager.State.COMPLETED ? "check" : "download",
                row.x() + 14, row.y() + 14, 18, colour, 1.6f);
        Text.draw(g, Fmt.truncate(task.request().label(), 42), row.x() + 42, row.y() + 10,
                Fonts.semibold(10.5f), ctx.theme.text);
        Text.draw(g, task.request().source() + " · " + ctx.tr("downloads.state."
                        + task.state().name().toLowerCase()), row.x() + 42, row.y() + 28, Fonts.ui(8.5f),
                colour);
        Shapes.fillRound(g, row.x() + 42, row.y() + 48, row.w() - 96, 4, 2,
                Colors.withAlpha(0xFFFFFFFF, 22));
        if (task.progress() > 0) {
            Shapes.fillRound(g, row.x() + 42, row.y() + 48, Math.max(3, (row.w() - 96) * task.progress()), 4,
                    2, colour);
        }
        String meta = task.total() > 0 ? Fmt.bytes(task.downloaded()) + " / " + task.displaySize()
                : Fmt.bytes(task.downloaded());
        Text.draw(g, meta, row.right() - ctx.width(meta, 8.5f) - 14, row.y() + 48, Fonts.ui(8),
                ctx.theme.textMuted);
        Text.draw(g, task.displaySpeed(), row.x() + 42, row.y() + 58, Fonts.ui(8), ctx.theme.textMuted);
    }

    @Override
    public void paintContent(Graphics2D g) {
        ctx.card(g, detail);
        ctx.glow(g, new Rect(detail.x(), detail.y(), detail.w(), 150), 0.18f);
        DownloadManager.Task task = selected();
        if (task == null) {
            emptyState(g, detail, "download", "downloads.empty_title", "downloads.empty_body");
            super.paintContent(g);
            return;
        }
        Text.draw(g, Fmt.truncate(task.request().label(), 48), detail.x() + 20, detail.y() + 26,
                Fonts.semibold(17), ctx.theme.text);
        Text.draw(g, task.request().url(), detail.x() + 20, detail.y() + 50, Fonts.mono(8.5f),
                ctx.theme.textMuted);
        pill(g, task.request().source().isBlank() ? "AETHER" : task.request().source(),
                detail.x() + 20, detail.y() + 64, ctx.theme.info);
        pill(g, ctx.tr("downloads.category." + task.request().category().name().toLowerCase()),
                detail.x() + 20 + 100, detail.y() + 64, ctx.theme.accent);
        float y = detail.y() + 112;
        drawMetric(g, ctx.tr("downloads.progress"), Fmt.percent(task.progress()), y);
        drawMetric(g, ctx.tr("downloads.size"), task.total() > 0 ? task.displaySize()
                : Fmt.bytes(task.downloaded()), y + 24);
        drawMetric(g, ctx.tr("downloads.speed"), task.displaySpeed(), y + 48);
        drawMetric(g, ctx.tr("downloads.eta"), task.etaSeconds() >= 0
                ? Fmt.duration(task.etaSeconds()) : "—", y + 72);
        drawMetric(g, ctx.tr("downloads.attempts"), Integer.toString(task.attempts()), y + 96);
        drawMetric(g, ctx.tr("downloads.state." + task.state().name().toLowerCase()),
                ctx.tr("downloads.state." + task.state().name().toLowerCase()), y + 120);
        if (!task.error().isBlank()) {
            float ey = y + 152;
            for (String line : dev.aether.ui.Modals.wrap(ctx, task.error(), detail.w() - 40, 9.5f)) {
                Text.draw(g, line, detail.x() + 20, ey, Fonts.ui(9.5f), ctx.theme.danger);
                ey += 15;
            }
        }
        Text.draw(g, ctx.tr("downloads.concurrent", app.config.downloadConcurrency,
                        app.downloads.activeCount()), detail.x() + 20, detail.bottom() - 86,
                Fonts.ui(8.5f), ctx.theme.textMuted);
        super.paintContent(g);
    }

    private void drawMetric(Graphics2D g, String label, String value, float y) {
        Text.draw(g, label, detail.x() + 20, y, Fonts.ui(9.5f), ctx.theme.textMuted);
        Text.draw(g, value, detail.x() + 180, y, Fonts.ui(10), ctx.theme.text);
    }
}
