package dev.aether.launcher.screens;

import java.awt.Graphics2D;
import java.util.List;

import dev.aether.core.instance.Instance;
import dev.aether.launcher.AetherApp;
import dev.aether.render.Colors;
import dev.aether.render.Fonts;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;
import dev.aether.render.Text;
import dev.aether.ui.Chip;
import dev.aether.ui.ScrollList;
import dev.aether.ui.TextButton;

/** Launcher home: the product at a glance, with working shortcuts. */
public final class HomeScreen extends LauncherScreen {

    private ScrollList<Instance> recent;
    private List<Instance> instances = List.of();

    public HomeScreen(AetherApp app) {
        super(app);
    }

    @Override
    public String id() {
        return "home";
    }

    @Override
    public String titleKey() {
        return "home.title";
    }

    @Override
    public String subtitleKey() {
        return "home.subtitle";
    }

    @Override
    public String icon() {
        return "home";
    }

    @Override
    public void onShow() {
        refresh();
    }

    private void refresh() {
        instances = app.instances.sorted();
        layout();
    }

    @Override
    public void layout() {
        clearWidgets();
        float w = area.w();
        float heroH = Math.max(210, Math.min(250, area.h() * 0.33f));
        Rect hero = new Rect(area.x(), area.y(), w, heroH);
        Rect preview = new Rect(hero.right() - Math.min(420, w * 0.42f) - 18, hero.y() + 18,
                Math.min(420, w * 0.42f), hero.h() - 36);
        Rect actions = new Rect(area.x(), hero.bottom() + 16, w, 36);
        TextButton play = new TextButton("home.play", TextButton.Variant.PRIMARY, () -> {
            Instance selected = app.instances.selected();
            navigate("play");
            if (selected != null && shell.screen() instanceof PlayScreen playScreen) {
                playScreen.select(selected.id);
            }
        }).icon("play").minWidth(150);
        TextButton browse = new TextButton("home.browse_versions", this::openVersions).icon("layers");
        TextButton mods = new TextButton("home.browse_mods", () -> navigate("mods")).icon("box");
        TextButton create = new TextButton("home.create", () -> navigate("play")).icon("plus");
        float x = actions.x();
        for (TextButton button : List.of(play, browse, mods, create)) {
            float width = button.preferredWidth(ctx);
            button.bounds = new Rect(x, actions.y(), width, 36);
            add(button);
            x += width + 8;
        }
        float statsY = actions.bottom() + 18;
        float listY = statsY + 108;
        float listH = Math.max(120, area.bottom() - listY);
        recent = new ScrollList<>(62, this::paintInstance).onClick(instance -> {
            navigate("play");
            if (shell.screen() instanceof PlayScreen playScreen) playScreen.select(instance.id);
        }).items(instances).gap(8);
        recent.bounds = new Rect(area.x(), listY, w, listH);
        add(recent);
        this.hero = hero;
        this.preview = preview;
        this.statsY = statsY;
    }

    private Rect hero = Rect.EMPTY;
    private Rect preview = Rect.EMPTY;
    private float statsY;

    private void openVersions() {
        navigate("versions");
    }

    private void paintInstance(Graphics2D g, dev.aether.ui.UiContext ctx, Instance instance,
                               Rect row, boolean hovered, boolean selected) {
        Shapes.fillRound(g, row.x(), row.y(), row.w(), row.h(), 14,
                Colors.withAlpha(0xFFFFFFFF, hovered ? 18 : 10));
        Shapes.strokeRound(g, row.x() + 0.5f, row.y() + 0.5f, row.w() - 1, row.h() - 1, 14, 1,
                Colors.withAlpha(0xFFFFFFFF, 18));
        Shapes.fillRound(g, row.x() + 14, row.y() + 13, 36, 36, 11,
                Colors.withAlpha(instance.loader == dev.aether.core.mc.LoaderType.VANILLA
                        ? ctx.theme.info : ctx.theme.accent, 50));
        dev.aether.render.Icons.draw(g, instance.loader.supportsMods() ? "box" : "play",
                row.x() + 23, row.y() + 22, 18,
                instance.loader.supportsMods() ? ctx.theme.accent : ctx.theme.info, 1.7f);
        Text.draw(g, instance.displayName(), row.x() + 62, row.y() + 14, Fonts.semibold(12), ctx.theme.text);
        Text.draw(g, instance.versionLabel(), row.x() + 62, row.y() + 33, Fonts.ui(9.5f), ctx.theme.textMuted);
        String installed = app.launchService.installed(instance) ? ctx.tr("home.ready")
                : ctx.tr("home.not_installed");
        int colour = app.launchService.installed(instance) ? ctx.theme.success : ctx.theme.warning;
        Text.draw(g, installed, row.right() - ctx.width(installed, 9.5f) - 18, row.centerY() - 6,
                Fonts.ui(9.5f), colour);
    }

    @Override
    public void paintContent(Graphics2D g) {
        if (hero.w() <= 0) return;
        ctx.panel(g, hero, 22, 2);
        ctx.glow(g, new Rect(hero.x(), hero.y(), hero.w() * 0.7f, hero.h()), 0.55f);
        Text.draw(g, ctx.tr("home.eyebrow"), hero.x() + 28, hero.y() + 26, Fonts.tracked(Fonts.semibold(9), 0.18f),
                ctx.theme.accent);
        Text.draw(g, ctx.tr("home.headline"), hero.x() + 28, hero.y() + 48, Fonts.semibold(28), ctx.theme.text);
        String sub = ctx.tr("home.lead");
        float lineY = hero.y() + 88;
        for (String line : dev.aether.ui.Modals.wrap(ctx, sub, preview.x() - hero.x() - 54, 11.5f)) {
            Text.draw(g, line, hero.x() + 28, lineY, Fonts.ui(11.5f), ctx.theme.textSecondary);
            lineY += 18;
        }
        float chipX = hero.x() + 28;
        chipX += drawChip(g, ctx.tr("home.chip_versions"), chipX, lineY + 6, ctx.theme.info) + 6;
        chipX += drawChip(g, ctx.tr("home.chip_modules"), chipX, lineY + 6, ctx.theme.accent) + 6;
        chipX += drawChip(g, ctx.tr("home.chip_languages"), chipX, lineY + 6, ctx.theme.success);

        // Preview card.
        ctx.panel(g, preview, 16, 1);
        Graphics2D clip = (Graphics2D) g.create();
        clip.clip(new java.awt.geom.RoundRectangle2D.Float(preview.x(), preview.y(), preview.w(), preview.h(),
                16, 16));
        app.preview.paint(clip, preview.inset(2), false, null);
        clip.dispose();
        Shapes.strokeRound(g, preview.x() + 0.5f, preview.y() + 0.5f, preview.w() - 1, preview.h() - 1, 16, 1,
                Colors.withAlpha(0xFFFFFFFF, 34));
        String previewLabel = ctx.tr("client.simulated");
        float labelWidth = ctx.width(previewLabel, 8.5f) + 14;
        Shapes.fillRound(g, preview.right() - labelWidth - 8, preview.bottom() - 22, labelWidth, 16, 8,
                Colors.withAlpha(0xFF05070D, 170));
        Text.draw(g, previewLabel, preview.right() - labelWidth - 1, preview.bottom() - 18, Fonts.ui(8.5f),
                Colors.withAlpha(0xFFFFFFFF, 200));
        String accountLabel = app.accounts.selected() == null ? ctx.tr("home.offline")
                : app.accounts.selected().name;
        Text.draw(g, accountLabel, preview.x() + 10, preview.y() + 16, Fonts.semibold(9), 0xFFFFFFFF);

        // Stat cards.
        float cardW = (area.w() - 24) / 3f;
        drawStat(g, new Rect(area.x(), statsY, cardW, 92), "layers", Integer.toString(app.instances.size()),
                "home.stat_instances", ctx.tr("home.stat_instances_hint"));
        drawStat(g, new Rect(area.x() + cardW + 12, statsY, cardW, 92), "sliders",
                Integer.toString(app.modules.enabled().size()) + "/" + app.modules.size(),
                "home.stat_modules", ctx.tr("home.stat_modules_hint"));
        drawStat(g, new Rect(area.x() + (cardW + 12) * 2, statsY, cardW, 92), "users",
                app.friends.onlineCount() + "/" + app.friends.count(), "home.stat_friends",
                ctx.tr("home.stat_friends_hint"));

        Text.draw(g, ctx.tr("home.recent"), area.x(), statsY + 112, Fonts.semibold(12), ctx.theme.text);
        if (instances.isEmpty()) {
            emptyState(g, new Rect(area.x(), statsY + 126, area.w(), Math.max(100, area.bottom() - statsY - 126)),
                    "play", "home.empty_title", "home.empty_body");
            recent.visible = false;
        } else if (recent != null) {
            recent.visible = true;
        }
        super.paintContent(g);
    }

    private float drawChip(Graphics2D g, String text, float x, float y, int colour) {
        float width = ctx.width(text, 9) + 18;
        Shapes.fillRound(g, x, y, width, 20, 10, Colors.withAlpha(colour, 26));
        Text.draw(g, text, x + 9, y + 6, Fonts.ui(9), colour);
        return width;
    }

    private void drawStat(Graphics2D g, Rect rect, String icon, String value, String labelKey, String hint) {
        ctx.card(g, rect);
        Shapes.fillRound(g, rect.x() + 14, rect.y() + 14, 30, 30, 9, Colors.withAlpha(ctx.theme.accent, 40));
        dev.aether.render.Icons.draw(g, icon, rect.x() + 22, rect.y() + 22, 15, ctx.theme.accent, 1.6f);
        Text.draw(g, value, rect.x() + 54, rect.y() + 12, Fonts.semibold(17), ctx.theme.text);
        Text.draw(g, ctx.tr(labelKey), rect.x() + 54, rect.y() + 34, Fonts.ui(9.5f), ctx.theme.textSecondary);
        Text.draw(g, hint, rect.x() + 14, rect.y() + 62, Fonts.ui(9), ctx.theme.textMuted);
    }
}
