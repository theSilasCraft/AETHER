package dev.aether.launcher.screens;

import java.awt.Graphics2D;
import java.util.List;
import java.util.Locale;

import dev.aether.core.module.Module;
import dev.aether.core.setting.Setting;
import dev.aether.cosmetics.Cosmetics;
import dev.aether.glass.ThemeCatalog;
import dev.aether.launcher.AetherApp;
import dev.aether.render.Colors;
import dev.aether.render.Fonts;
import dev.aether.render.Icons;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;
import dev.aether.render.Text;
import dev.aether.ui.Modals;
import dev.aether.ui.ScrollList;
import dev.aether.ui.TabBar;
import dev.aether.ui.TextButton;
import dev.aether.ui.ToastCenter;

/** Cosmetic collection whose equips feed real theme, HUD, crosshair, notification and badge renderers. */
public final class CosmeticsScreen extends LauncherScreen {

    private Cosmetics.Type type = Cosmetics.Type.THEME;
    private List<Cosmetics.Item> items = List.of();
    private ScrollList<Cosmetics.Item> list;
    private Rect detail = Rect.EMPTY;

    public CosmeticsScreen(AetherApp app) {
        super(app);
    }

    @Override
    public String id() {
        return "cosmetics";
    }

    @Override
    public String titleKey() {
        return "cosmetics.title";
    }

    @Override
    public String subtitleKey() {
        return "cosmetics.subtitle";
    }

    @Override
    public String icon() {
        return "sparkles";
    }

    @Override
    public void onShow() {
        layout();
    }

    @Override
    public void layout() {
        clearWidgets();
        items = Cosmetics.catalogue(type);
        TabBar tabs = new TabBar(List.of(
                new TabBar.Tab("theme", "cosmetics.type.theme"),
                new TabBar.Tab("accent", "cosmetics.type.accent"),
                new TabBar.Tab("hud", "cosmetics.type.hud_theme"),
                new TabBar.Tab("crosshair", "cosmetics.type.crosshair"),
                new TabBar.Tab("notification", "cosmetics.type.notification"),
                new TabBar.Tab("badge", "cosmetics.type.badge"),
                new TabBar.Tab("background", "cosmetics.type.background")),
                type.name().toLowerCase(Locale.ROOT));
        tabs.bounds = new Rect(area.x(), area.y(), 700, 32);
        tabs.onSelect(id -> {
            type = switch (id) {
                case "accent" -> Cosmetics.Type.ACCENT;
                case "hud" -> Cosmetics.Type.HUD_THEME;
                case "crosshair" -> Cosmetics.Type.CROSSHAIR;
                case "notification" -> Cosmetics.Type.NOTIFICATION;
                case "badge" -> Cosmetics.Type.BADGE;
                case "background" -> Cosmetics.Type.BACKGROUND;
                default -> Cosmetics.Type.THEME;
            };
            layout();
        });
        add(tabs);
        float listW = Math.max(320, area.w() * 0.46f);
        list = new ScrollList<>(66, this::paintItem).items(items).gap(6).onClick(this::equip);
        list.bounds = new Rect(area.x(), area.y() + 46, listW, area.bottom() - area.y() - 46);
        add(list);
        detail = new Rect(list.bounds.right() + 16, area.y() + 46, area.w() - listW - 16,
                area.bottom() - area.y() - 46);
        TextButton reset = new TextButton("cosmetics.reset", TextButton.Variant.GHOST, () -> {
            app.cosmetics.reset();
            applyAll();
            app.toastKey("toast.cosmetics_reset", null, ToastCenter.Tone.INFO);
            layout();
        }).icon("refresh").fontSize(10);
        float rw = reset.preferredWidth(ctx);
        reset.bounds = new Rect(detail.right() - 20 - rw, detail.bottom() - 46, rw, 32);
        add(reset);
    }

    private void paintItem(Graphics2D g, dev.aether.ui.UiContext ctx, Cosmetics.Item item, Rect row,
                           boolean hovered, boolean selected) {
        boolean equipped = app.cosmetics.isEquipped(item);
        Shapes.fillRound(g, row.x(), row.y(), row.w(), row.h(), 13,
                Colors.withAlpha(0xFFFFFFFF, equipped ? 22 : hovered ? 14 : 6));
        if (equipped) {
            Shapes.strokeRound(g, row.x() + 0.5f, row.y() + 0.5f, row.w() - 1, row.h() - 1, 13, 1,
                    Colors.withAlpha(ctx.theme.success, 140));
        }
        int colour = item.colour();
        Shapes.fillRound(g, row.x() + 14, row.y() + 14, 38, 38, 12, Colors.withAlpha(colour, 60));
        Shapes.fill(g, Shapes.circle(row.x() + 33, row.y() + 33, 8), colour);
        Text.draw(g, ctx.tr(item.nameKey()), row.x() + 64, row.y() + 14, Fonts.semibold(11),
                ctx.theme.text);
        Text.draw(g, ctx.tr("cosmetics.type." + item.type().name().toLowerCase(Locale.ROOT)),
                row.x() + 64, row.y() + 32, Fonts.ui(8.5f), ctx.theme.textMuted);
        if (equipped) {
            Icons.draw(g, "check", row.right() - 28, row.centerY() - 8, 16, ctx.theme.success, 1.8f);
        }
    }

    @Override
    public void paintContent(Graphics2D g) {
        ctx.card(g, detail);
        ctx.glow(g, new Rect(detail.x(), detail.y(), detail.w(), 160), 0.25f);
        Text.draw(g, ctx.tr("cosmetics.type." + type.name().toLowerCase(Locale.ROOT)), detail.x() + 20,
                detail.y() + 20, Fonts.ui(9), ctx.theme.textMuted);
        Text.draw(g, ctx.tr("cosmetics.preview"), detail.x() + 20, detail.y() + 42, Fonts.semibold(18),
                ctx.theme.text);
        // Preview card with the current selection applied.
        Rect card = new Rect(detail.x() + 20, detail.y() + 72, detail.w() - 40,
                Math.min(220, detail.h() * 0.46f));
        ctx.panel(g, card, 16, 2);
        ctx.glow(g, card, 0.35f);
        drawPreview(g, card);

        Text.draw(g, ctx.tr("cosmetics.equipped"), detail.x() + 20, card.bottom() + 30, Fonts.semibold(11),
                ctx.theme.textSecondary);
        float y = card.bottom() + 52;
        for (Cosmetics.Type value : Cosmetics.Type.values()) {
            String equipped = app.cosmetics.equipped(value);
            if (equipped == null || equipped.isBlank()) continue;
            Cosmetics.Item item = Cosmetics.catalogue(value).stream()
                    .filter(i -> i.id().equals(equipped)).findFirst().orElse(null);
            Text.draw(g, ctx.tr("cosmetics.type." + value.name().toLowerCase(Locale.ROOT)),
                    detail.x() + 20, y, Fonts.ui(9.5f), ctx.theme.textMuted);
            Text.draw(g, item == null ? equipped : ctx.tr(item.nameKey()), detail.x() + 180, y,
                    Fonts.ui(9.5f), ctx.theme.text);
            y += 20;
        }
        Text.draw(g, ctx.tr("cosmetics.cosmetic_only"), detail.x() + 20, detail.bottom() - 82,
                Fonts.ui(8.5f), ctx.theme.textMuted);
        super.paintContent(g);
    }

    private void drawPreview(Graphics2D g, Rect card) {
        switch (type) {
            case THEME -> {
                var theme = app.config.theme();
                g.setPaint(new java.awt.GradientPaint(card.x(), card.y(), Colors.awt(theme.palette().top()),
                        card.x(), card.bottom(), Colors.awt(theme.palette().bottom())));
                g.fill(new java.awt.geom.RoundRectangle2D.Float(card.x(), card.y(), card.w(), card.h(), 16, 16));
                Shapes.fillRound(g, card.x() + 20, card.y() + 20, card.w() * 0.5f, 12, 6,
                        theme.accent);
                Shapes.fillRound(g, card.x() + 20, card.y() + 44, card.w() * 0.7f, 8, 4,
                        theme.textMuted);
                Shapes.fillRound(g, card.x() + 20, card.y() + 68, card.w() * 0.3f, 30, 10, theme.accent);
            }
            case ACCENT -> {
                Shapes.fillRound(g, card.x(), card.y(), card.w(), card.h(), 16,
                        Colors.withAlpha(app.config.accent, 50));
                Icons.draw(g, "sparkles", card.centerX() - 22, card.centerY() - 22, 44,
                        app.config.accent, 1.6f);
            }
            case CROSSHAIR -> {
                Shapes.fillRound(g, card.x(), card.y(), card.w(), card.h(), 16,
                        Colors.withAlpha(0xFF05070D, 120));
                g.setColor(Colors.awt(0xFFFFFFFF));
                int cx = (int) card.centerX();
                int cy = (int) card.centerY();
                String value = app.cosmetics.equipped(Cosmetics.Type.CROSSHAIR);
                if (value == null) value = "crosshair_cross";
                if (value.endsWith("dot")) g.fillOval(cx - 3, cy - 3, 6, 6);
                else if (value.endsWith("circle")) g.drawOval(cx - 9, cy - 9, 18, 18);
                else if (value.endsWith("minimal")) g.fillRect(cx - 8, cy, 5, 1);
                else {
                    g.fillRect(cx - 10, cy, 7, 1);
                    g.fillRect(cx + 3, cy, 7, 1);
                    g.fillRect(cx, cy - 10, 1, 7);
                    g.fillRect(cx, cy + 3, 1, 7);
                }
            }
            case NOTIFICATION -> {
                app.toasts.paint(g, ctx, new Rect(card.x() + 20, card.y() + 20, card.w() - 40,
                        card.h() - 40));
            }
            case BADGE -> {
                String badge = app.cosmetics.equipped(Cosmetics.Type.BADGE);
                int colour = "badge_founder".equals(badge) ? 0xFFFBBF24 : "badge_beta".equals(badge)
                        ? 0xFF22D3EE : app.config.accent;
                Shapes.fillRound(g, card.x() + 20, card.y() + 20, 54, 54, 18,
                        Colors.withAlpha(colour, 50));
                Text.drawCentered(g, "A", card.x() + 47, card.y() + 35, Fonts.semibold(24), colour);
                Text.draw(g, ctx.tr("cosmetics.badge_preview"), card.x() + 88, card.y() + 44,
                        Fonts.ui(10), ctx.theme.textSecondary);
            }
            case BACKGROUND -> {
                var palette = dev.aether.glass.ThemeCatalog.byId(app.config.themeId, false).palette();
                g.setPaint(new java.awt.GradientPaint(card.x(), card.y(), Colors.awt(palette.top()),
                        card.x(), card.bottom(), Colors.awt(palette.bottom())));
                g.fill(new java.awt.geom.RoundRectangle2D.Float(card.x(), card.y(), card.w(), card.h(), 16, 16));
                g.setPaint(new java.awt.RadialGradientPaint(
                        new java.awt.geom.Point2D.Float(card.centerX(), card.centerY()),
                        Math.max(card.w(), card.h()) * 0.6f,
                        new float[]{0f, 1f},
                        new java.awt.Color[]{Colors.awt(Colors.withAlpha(palette.blobA(), 150)),
                                Colors.awt(Colors.withAlpha(palette.blobB(), 0))}));
                g.fillRoundRect((int) card.x(), (int) card.y(), (int) card.w(), (int) card.h(), 16, 16);
            }
            case HUD_THEME -> {
                Shapes.fillRound(g, card.x(), card.y(), card.w(), card.h(), 16,
                        Colors.withAlpha(0xFF05070D, 140));
                int colour = ThemeCatalog.accent(app.config.themeId).color();
                Text.draw(g, "AETHER", card.x() + 24, card.y() + 30, Fonts.semibold(18), colour);
                Text.draw(g, "60 FPS   23 ms   100 CPS", card.x() + 24, card.y() + 58, Fonts.mono(11),
                        ctx.theme.text);
                Shapes.fillRound(g, card.x() + card.w() - 120, card.y() + card.h() - 50, 100, 30, 8,
                        Colors.withAlpha(colour, 40));
            }
            default -> {
            }
        }
    }

    private void equip(Cosmetics.Item item) {
        app.cosmetics.equip(item);
        switch (item.type()) {
            case THEME -> app.applyTheme(item.value());
            case ACCENT -> {
                var accent = ThemeCatalog.accent(item.value());
                app.setAccent(accent.color());
            }
            case NOTIFICATION -> app.toasts.style = item.value();
            case CROSSHAIR -> {
                Module crosshair = app.modules.find("crosshair").orElse(null);
                if (crosshair != null) {
                    @SuppressWarnings("unchecked")
                    Setting<String> setting = (Setting<String>) crosshair.setting("crosshair_type");
                    if (setting != null) setting.set(item.value().toLowerCase(Locale.ROOT));
                    app.saveModules();
                }
            }
            case BACKGROUND -> app.applyTheme(switch (item.value()) {
                case "gradient" -> "sunset";
                case "solid" -> "graphite";
                default -> "aurora";
            });
            case HUD_THEME -> applyHudTheme(item.colour());
            default -> {
            }
        }
        app.toast(ctx.tr("cosmetics.equipped_toast"), ctx.tr(item.nameKey()), ToastCenter.Tone.SUCCESS);
        layout();
    }

    /** Applies a HUD theme to every HUD colour setting; this is a cosmetic-only change. */
    private void applyHudTheme(int accent) {
        for (Module module : app.modules.all()) {
            if (!(module instanceof dev.aether.core.client.HudModule)) continue;
            for (Setting<?> setting : module.settings()) {
                if (setting.type() != Setting.Type.COLOR) continue;
                int colour;
                if (setting.id().contains("background")) {
                    colour = Colors.withAlpha(0xFF05070D, 150);
                } else if (setting.id().contains("active") || setting.id().contains("accent")) {
                    colour = accent;
                } else if (setting.id().contains("inactive") || setting.id().contains("muted")) {
                    colour = Colors.withAlpha(0xFFFFFFFF, 120);
                } else {
                    colour = 0xFFFFFFFF;
                }
                @SuppressWarnings("unchecked")
                Setting<Integer> target = (Setting<Integer>) setting;
                target.set(colour);
            }
        }
        app.saveModules();
    }

    private void applyAll() {
        for (Cosmetics.Type value : Cosmetics.Type.values()) {
            String id = app.cosmetics.equipped(value);
            if (id == null) continue;
            Cosmetics.Item item = Cosmetics.catalogue(value).stream().filter(i -> i.id().equals(id))
                    .findFirst().orElse(null);
            if (item != null) equip(item);
        }
    }
}
