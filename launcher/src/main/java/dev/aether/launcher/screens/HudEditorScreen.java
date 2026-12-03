package dev.aether.launcher.screens;

import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;

import dev.aether.core.client.HudModule;
import dev.aether.core.module.Module;
import dev.aether.launcher.AetherApp;
import dev.aether.render.Colors;
import dev.aether.render.Fonts;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;
import dev.aether.render.Text;
import dev.aether.ui.Dropdown;
import dev.aether.ui.ScrollList;
import dev.aether.ui.Slider;
import dev.aether.ui.TextButton;
import dev.aether.ui.Toggle;

/** Direct-manipulation HUD editor with snapping, guides, scale and opacity. */
public final class HudEditorScreen extends LauncherScreen {

    private String selectedId;
    private boolean grid = true;
    private boolean guides = true;
    private boolean dragging;
    private float dragOffsetX;
    private float dragOffsetY;
    private Rect canvas = Rect.EMPTY;
    private ScrollList<HudModule> elements;
    private Slider scale;
    private Slider opacity;
    private TextButton resetElement;
    private Rect side = Rect.EMPTY;

    public HudEditorScreen(AetherApp app) {
        super(app);
    }

    @Override
    public String id() {
        return "hud_editor";
    }

    @Override
    public String titleKey() {
        return "hud.title";
    }

    @Override
    public String subtitleKey() {
        return "hud.subtitle";
    }

    @Override
    public String icon() {
        return "monitor";
    }

    @Override
    public void onShow() {
        List<HudModule> all = hudModules();
        if (selectedId == null || app.modules.find(selectedId).isEmpty()) {
            selectedId = all.isEmpty() ? null : all.get(0).id();
        }
        layout();
    }

    private List<HudModule> hudModules() {
        List<HudModule> list = new ArrayList<>();
        for (Module module : app.modules.all()) {
            if (module instanceof HudModule hud) list.add(hud);
        }
        return list;
    }

    @Override
    public void layout() {
        clearWidgets();
        float sideW = Math.max(236, Math.min(290, area.w() * 0.25f));
        side = new Rect(area.x(), area.y() + 42, sideW, area.h() - 42);
        canvas = new Rect(side.right() + 14, area.y() + 42, area.w() - sideW - 14,
                area.h() - 42 - 34);
        List<HudModule> modules = hudModules();
        elements = new ScrollList<>(46, this::paintElement).items(modules).gap(4).onClick(module -> {
            selectedId = module.id();
            dragging = false;
            layout();
        });
        elements.bounds = new Rect(side.x(), side.y() + 34, side.w(), Math.min(side.h() * 0.52f,
                side.h() - 220));
        add(elements);
        for (int i = 0; i < modules.size(); i++) if (modules.get(i).id().equals(selectedId)) elements.select(i);

        TextButton undo = new TextButton("hud.undo", TextButton.Variant.GHOST, () -> {
            if (app.hud.undo()) {
                app.saveHud();
                layout();
            }
        }).icon("chevron-left").fontSize(9.5f);
        undo.bounds = new Rect(side.x(), side.bottom() - 196, 82, 28);
        undo.enabled = app.hud.canUndo();
        add(undo);
        TextButton redo = new TextButton("hud.redo", TextButton.Variant.GHOST, () -> {
            if (app.hud.redo()) {
                app.saveHud();
                layout();
            }
        }).icon("chevron-right").fontSize(9.5f);
        redo.bounds = new Rect(side.x() + 88, side.bottom() - 196, 82, 28);
        redo.enabled = app.hud.canRedo();
        add(redo);

        Toggle gridToggle = new Toggle(() -> grid, value -> {
            grid = value;
            layout();
        }).label("hud.grid");
        gridToggle.bounds = new Rect(side.x(), side.bottom() - 162, 130, 24);
        add(gridToggle);
        Toggle guideToggle = new Toggle(() -> guides, value -> guides = value).label("hud.guides");
        guideToggle.bounds = new Rect(side.x() + 140, side.bottom() - 162, 130, 24);
        add(guideToggle);
        Toggle lockToggle = new Toggle(() -> selectedId != null && app.hud.get(selectedId).locked,
                value -> {
                    if (selectedId != null) {
                        app.hud.get(selectedId).locked = value;
                        app.saveHud();
                        layout();
                    }
                }).label("hud.lock_selected");
        lockToggle.bounds = new Rect(side.x(), side.bottom() - 278, 190, 24);
        lockToggle.enabled = selectedId != null;
        add(lockToggle);

        HudModule selected = app.preview.hud(selectedId);
        if (selected != null) {
            scale = new Slider(() -> app.hud.get(selectedId).scale,
                    value -> {
                        app.hud.setScale(selectedId, (float) value);
                        app.saveHud();
                    }, 0.6, 2.2).step(0.05);
            scale.bounds = new Rect(side.x(), side.bottom() - 116, side.w(), 22);
            add(scale);
            opacity = new Slider(() -> app.hud.get(selectedId).opacity,
                    value -> {
                        app.hud.setOpacity(selectedId, (float) value);
                        app.saveHud();
                    }, 0.1, 1).step(0.05);
            opacity.bounds = new Rect(side.x(), side.bottom() - 68, side.w(), 22);
            add(opacity);
        }
        TextButton reset = new TextButton("hud.reset_element", TextButton.Variant.GHOST, () -> {
            HudModule hud = app.preview.hud(selectedId);
            if (hud != null) {
                app.hud.snapshots();
                app.hud.resetElement(hud);
                app.saveHud();
                layout();
            }
        }).fontSize(9.5f);
        reset.bounds = new Rect(side.x(), side.bottom() - 32, 120, 28);
        add(reset);
        TextButton resetAll = new TextButton("hud.reset_all", TextButton.Variant.DANGER, () -> {
            app.hud.snapshots();
            app.hud.resetAll(app.modules);
            app.saveHud();
            layout();
        }).fontSize(9.5f);
        resetAll.bounds = new Rect(side.x() + 126, side.bottom() - 32, 120, 28);
        add(resetAll);

        List<Dropdown.Option> presets = List.of(
                new Dropdown.Option("default", ctx.tr("hud.preset.default")),
                new Dropdown.Option("minimal", ctx.tr("hud.preset.minimal")),
                new Dropdown.Option("pvp", ctx.tr("hud.preset.pvp")),
                new Dropdown.Option("streamer", ctx.tr("hud.preset.streamer")));
        Dropdown preset = new Dropdown(host(), () -> "", value -> {
            app.hud.applyPreset(app.modules, value);
            app.saveHud();
            layout();
        }, "hud.presets").options(presets);
        preset.bounds = new Rect(side.x(), side.bottom() - 232, 170, 30);
        add(preset);
        TextButton save = new TextButton("hud.save", TextButton.Variant.PRIMARY, () -> {
            app.preview.save();
            app.toastKey("toast.saved", null, dev.aether.ui.ToastCenter.Tone.SUCCESS);
        }).icon("check").fontSize(10);
        save.bounds = new Rect(side.right() - 90, side.bottom() - 232, 90, 30);
        add(save);
    }

    private void paintElement(Graphics2D g, dev.aether.ui.UiContext ctx, HudModule module, Rect row,
                              boolean hovered, boolean selected) {
        Shapes.fillRound(g, row.x(), row.y(), row.w(), row.h(), 9,
                Colors.withAlpha(0xFFFFFFFF, selected ? 26 : hovered ? 15 : 6));
        Shapes.fill(g, Shapes.circle(row.x() + 14, row.y() + 16, 3),
                module.isEnabled() ? ctx.theme.success : ctx.theme.textMuted);
        Text.draw(g, ctx.tr(module.nameKey()), row.x() + 26, row.y() + 8, Fonts.ui(10), ctx.theme.text);
        Text.draw(g, module.isEnabled() ? ctx.tr("common.enabled") : ctx.tr("common.disabled"),
                row.x() + 26, row.y() + 24, Fonts.ui(8), module.isEnabled() ? ctx.theme.success
                        : ctx.theme.textMuted);
    }

    @Override
    public void paintContent(Graphics2D g) {
        ctx.card(g, side);
        Text.draw(g, ctx.tr("hud.elements"), side.x() + 12, side.y() + 14, Fonts.semibold(11),
                ctx.theme.text);
        // Canvas frame.
        ctx.panel(g, canvas, 18, 2);
        Shape clip = new RoundRectangle2D.Float(canvas.x(), canvas.y(), canvas.w(), canvas.h(), 18, 18);
        Graphics2D c = (Graphics2D) g.create();
        c.clip(clip);
        app.preview.paint(c, canvas, true, selectedId);
        if (grid) drawGrid(c);
        c.dispose();
        Shapes.strokeRound(g, canvas.x() + 0.5f, canvas.y() + 0.5f, canvas.w() - 1, canvas.h() - 1, 18, 1,
                Colors.withAlpha(0xFFFFFFFF, 36));
        Text.draw(g, ctx.tr("hud.canvas_hint"), canvas.x() + 12, canvas.y() + 16, Fonts.ui(8.5f),
                Colors.withAlpha(0xFFFFFFFF, 170));
        HudModule selected = app.preview.hud(selectedId);
        if (selected != null) {
            Text.draw(g, ctx.tr("hud.selected", ctx.tr(selected.nameKey())), canvas.x() + 12,
                    canvas.bottom() - 20, Fonts.ui(9), Colors.withAlpha(0xFFFFFFFF, 200));
            Text.draw(g, app.preview.selectedHint(selectedId), canvas.right() - 90,
                    canvas.bottom() - 20, Fonts.mono(8.5f), Colors.withAlpha(0xFFFFFFFF, 150));
            Text.draw(g, ctx.tr("hud.scale"), side.x(), side.bottom() - 134, Fonts.ui(9),
                    ctx.theme.textMuted);
            Text.draw(g, ctx.tr("hud.opacity"), side.x(), side.bottom() - 86, Fonts.ui(9),
                    ctx.theme.textMuted);
        }
        Text.draw(g, ctx.tr("hud.simulated_note"), area.x(), area.bottom() - 18, Fonts.ui(8.5f),
                ctx.theme.textMuted);
        super.paintContent(g);
    }

    private void drawGrid(Graphics2D g) {
        g.setColor(Colors.awt(Colors.withAlpha(0xFFFFFFFF, 12)));
        for (int i = 1; i < 12; i++) {
            float x = canvas.x() + canvas.w() * i / 12f;
            g.drawLine(Math.round(x), (int) canvas.y(), Math.round(x), (int) canvas.bottom());
        }
        for (int i = 1; i < 8; i++) {
            float y = canvas.y() + canvas.h() * i / 8f;
            g.drawLine((int) canvas.x(), Math.round(y), (int) canvas.right(), Math.round(y));
        }
        g.setColor(Colors.awt(Colors.withAlpha(app.config.accent, 70)));
        g.drawLine(Math.round(canvas.centerX()), (int) canvas.y(), Math.round(canvas.centerX()),
                (int) canvas.bottom());
        g.drawLine((int) canvas.x(), Math.round(canvas.centerY()), (int) canvas.right(),
                Math.round(canvas.centerY()));
    }

    @Override
    public boolean mousePressed(float x, float y, int button) {
        if (button == 1 && canvas.contains(x, y) && !dragging) {
            String hit = app.preview.hitTest(canvas, x, y);
            if (hit != null) {
                selectedId = hit;
                if (app.hud.get(hit).locked) {
                    layout();
                    return true;
                }
                app.hud.snapshots();
                dragging = true;
                HudModule hud = app.preview.hud(hit);
                Rect element = app.preview.elementRect(canvas, hit);
                dragOffsetX = x - element.x();
                dragOffsetY = y - element.y();
                layout();
                return true;
            }
        }
        return super.mousePressed(x, y, button);
    }

    @Override
    public boolean mouseDragged(float x, float y, int button) {
        if (!dragging || selectedId == null) return super.mouseDragged(x, y, button);
        HudModule hud = app.preview.hud(selectedId);
        if (hud == null) return false;
        Rect element = app.preview.elementRect(canvas, selectedId);
        float width = Math.max(1, element.w());
        float height = Math.max(1, element.h());
        float localX = x - canvas.x() - dragOffsetX;
        float localY = y - canvas.y() - dragOffsetY;
        float nx = localX / Math.max(1, canvas.w() - width);
        float ny = localY / Math.max(1, canvas.h() - height);
        if (guides) {
            List<Float> vertical = List.of(0f, 0.5f, 1f);
            List<Float> horizontal = List.of(0f, 0.5f, 1f);
            float threshold = 0.035f;
            nx = app.hud.snap(nx, vertical, threshold);
            ny = app.hud.snap(ny, horizontal, threshold);
        }
        app.hud.move(selectedId, nx, ny);
        return true;
    }

    @Override
    public boolean mouseReleased(float x, float y, int button) {
        if (dragging) {
            dragging = false;
            app.preview.save();
            return true;
        }
        return super.mouseReleased(x, y, button);
    }
}
