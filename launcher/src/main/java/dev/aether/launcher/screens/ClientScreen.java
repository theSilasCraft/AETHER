package dev.aether.launcher.screens;

import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.aether.core.input.Key;
import dev.aether.core.input.Keybind;
import dev.aether.core.module.Module;
import dev.aether.core.module.ModuleCategory;
import dev.aether.core.setting.Setting;
import dev.aether.launcher.AetherApp;
import dev.aether.modules.VisualModules;
import dev.aether.render.Colors;
import dev.aether.render.Fonts;
import dev.aether.render.Icons;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;
import dev.aether.render.Text;
import dev.aether.ui.Dropdown;
import dev.aether.ui.KeyCapture;
import dev.aether.ui.ScrollList;
import dev.aether.ui.Slider;
import dev.aether.ui.TabBar;
import dev.aether.ui.TextButton;
import dev.aether.ui.TextInput;
import dev.aether.ui.Toggle;

/** The complete module browser and settings editor for all 47 modules. */
public final class ClientScreen extends LauncherScreen {

    private ModuleCategory category = ModuleCategory.HUD;
    private String query = "";
    private String selectedId;
    private int settingsPage;
    private int perPage = 6;
    private ScrollList<Module> list;
    private TabBar tabs;
    private Rect detail = Rect.EMPTY;

    public ClientScreen(AetherApp app) {
        super(app);
    }

    @Override
    public String id() {
        return "client";
    }

    @Override
    public String titleKey() {
        return "client.title";
    }

    @Override
    public String subtitleKey() {
        return "client.subtitle";
    }

    @Override
    public String icon() {
        return "sliders";
    }

    @Override
    public String searchPlaceholderKey() {
        return "client.search";
    }

    @Override
    public void onShow() {
        if (selectedId == null) {
            List<Module> modules = filtered();
            if (!modules.isEmpty()) selectedId = modules.get(0).id();
        }
        layout();
    }

    @Override
    public void onSearch(String text) {
        query = text == null ? "" : text.trim();
        settingsPage = 0;
        layout();
    }

    private List<Module> filtered() {
        List<Module> out = new ArrayList<>();
        String q = query.toLowerCase(Locale.ROOT);
        for (Module module : app.modules.byCategory(category)) {
            String name = ctx.tr(module.nameKey()).toLowerCase(Locale.ROOT);
            String description = ctx.tr(module.descriptionKey()).toLowerCase(Locale.ROOT);
            if (!q.isBlank() && !name.contains(q) && !description.contains(q)
                    && !module.id().contains(q)) continue;
            out.add(module);
        }
        return out;
    }

    private Module selected() {
        return app.modules.find(selectedId).orElse(null);
    }

    @Override
    public void layout() {
        clearWidgets();
        List<Module> modules = filtered();
        if (selectedId == null || app.modules.find(selectedId).isEmpty()
                || modules.stream().noneMatch(m -> m.id().equals(selectedId))) {
            selectedId = modules.isEmpty() ? null : modules.get(0).id();
            settingsPage = 0;
        }
        tabs = new TabBar(List.of(
                new TabBar.Tab("hud", ModuleCategory.HUD.nameKey()),
                new TabBar.Tab("visual", ModuleCategory.VISUAL.nameKey()),
                new TabBar.Tab("utility", ModuleCategory.UTILITY.nameKey()),
                new TabBar.Tab("performance", ModuleCategory.PERFORMANCE.nameKey()),
                new TabBar.Tab("interface", ModuleCategory.INTERFACE.nameKey())),
                category.token());
        tabs.bounds = new Rect(area.x(), area.y(), 480, 34);
        tabs.onSelect(id -> {
            category = ModuleCategory.byToken(id);
            settingsPage = 0;
            layout();
        });
        add(tabs);
        float listW = Math.max(300, Math.min(360, area.w() * 0.32f));
        list = new ScrollList<>(58, this::paintModuleRow).items(modules).gap(5).onClick(module -> {
            selectedId = module.id();
            settingsPage = 0;
            layout();
        });
        list.bounds = new Rect(area.x(), area.y() + 46, listW, area.bottom() - area.y() - 46);
        add(list);
        for (int i = 0; i < modules.size(); i++) {
            if (modules.get(i).id().equals(selectedId)) list.select(i);
        }
        detail = new Rect(list.bounds.right() + 16, area.y() + 46, area.w() - listW - 16,
                area.bottom() - area.y() - 46);
        buildDetail();
    }

    private void buildDetail() {
        Module module = selected();
        if (module == null) return;
        Rect d = detail;
        List<Setting<?>> settings = module.settings();
        boolean available = module.availableInLauncher();
        int pages = available ? Math.max(1, (int) Math.ceil(settings.size() / (double) perPage)) : 1;
        settingsPage = Math.min(settingsPage, pages - 1);
        float top = d.y() + 150;
        int start = settingsPage * perPage;
        int end = available ? Math.min(settings.size(), start + perPage) : 0;
        float rowY = top;
        for (int i = start; i < end; i++) {
            Setting<?> setting = settings.get(i);
            buildSettingControl(module, setting, new Rect(d.x() + 20, rowY, d.w() - 40, 46));
            rowY += 54;
        }
        if (available && pages > 1) {
            TextButton prev = new TextButton("common.previous", TextButton.Variant.GHOST, () -> {
                if (settingsPage > 0) {
                    settingsPage--;
                    layout();
                }
            }).fontSize(10);
            prev.bounds = new Rect(d.x() + 20, d.bottom() - 84, 90, 30);
            prev.enabled = settingsPage > 0;
            add(prev);
            TextButton next = new TextButton("common.next", TextButton.Variant.GHOST, () -> {
                if (settingsPage < pages - 1) {
                    settingsPage++;
                    layout();
                }
            }).fontSize(10);
            next.bounds = new Rect(d.x() + 118, d.bottom() - 84, 70, 30);
            next.enabled = settingsPage < pages - 1;
            add(next);
        }
        TextButton reset = new TextButton("client.reset_module", TextButton.Variant.GHOST, () -> {
            module.reset();
            app.saveModules();
            layout();
        }).icon("refresh").fontSize(10);
        float rw = reset.preferredWidth(ctx);
        reset.bounds = new Rect(d.right() - 20 - rw, d.bottom() - 84, rw, 30);
        add(reset);
        if (module.category() == ModuleCategory.HUD) {
            TextButton editor = new TextButton("client.open_hud", TextButton.Variant.SECONDARY,
                    () -> navigate("hud_editor")).icon("monitor").fontSize(10.5f);
            float ew = editor.preferredWidth(ctx);
            editor.bounds = new Rect(d.right() - 20 - ew, d.y() + 104, ew, 30);
            add(editor);
        }
        if (module.id().equals("waypoints")) {
            TextButton manage = new TextButton("waypoints.manage", TextButton.Variant.SECONDARY,
                    () -> shell.showModal(new WaypointsModal(app))).icon("pin").fontSize(10.5f);
            float mw = manage.preferredWidth(ctx);
            manage.bounds = new Rect(d.right() - 20 - mw, d.y() + 104, mw, 30);
            add(manage);
        }
    }

    @SuppressWarnings("unchecked")
    private void buildSettingControl(Module module, Setting<?> setting, Rect area) {
        float controlX = area.x() + area.w() - 230;
        float controlW = 230;
        switch (setting.type()) {
            case BOOLEAN -> {
                Toggle toggle = new Toggle(() -> (Boolean) setting.get(),
                        value -> ((Setting<Boolean>) setting).set(value));
                toggle.bounds = new Rect(area.right() - 40, area.y() + 6, 40, 24);
                add(toggle);
            }
            case INTEGER -> {
                Slider slider = new Slider(() -> ((Integer) setting.get()).doubleValue(),
                        value -> ((Setting<Integer>) setting).set((int) Math.round(value)),
                        setting.min(), setting.max()).step(1).suffix("");
                slider.bounds = new Rect(controlX, area.y() + 10, controlW, 22);
                add(slider);
            }
            case DECIMAL -> {
                Slider slider = new Slider(() -> (Double) setting.get(),
                        value -> ((Setting<Double>) setting).set(Math.round(value * 100) / 100.0),
                        setting.min(), setting.max());
                slider.bounds = new Rect(controlX, area.y() + 10, controlW, 22);
                add(slider);
            }
            case ENUM -> {
                Dropdown dropdown = new Dropdown(host(), () -> (String) setting.get(),
                        value -> ((Setting<String>) setting).set(value), "—")
                        .options(setting.options().stream()
                                .map(option -> new Dropdown.Option(option,
                                        ctx.tr(module.optionKey(setting, option))))
                                .toList());
                dropdown.bounds = new Rect(controlX, area.y() + 6, controlW, 32);
                add(dropdown);
            }
            case TEXT -> {
                TextInput input = new TextInput((String) setting.get(), "—",
                        value -> ((Setting<String>) setting).set(value)).maxLength(200);
                input.bounds = new Rect(controlX, area.y() + 6, controlW, 32);
                add(input);
            }
            case COLOR -> {
                TextInput input = new TextInput(String.format(Locale.ROOT, "#%08X", (Integer) setting.get()),
                        "#AARRGGBB", value -> {
                            if (value.matches("#?[0-9a-fA-F]{6,8}")) {
                                ((Setting<Integer>) setting).set(Colors.parse(value, (Integer) setting.get()));
                            }
                        }).maxLength(9);
                input.bounds = new Rect(controlX, area.y() + 6, controlW, 32);
                add(input);
            }
            case KEY -> {
                KeyCapture capture = new KeyCapture(new Keybind((Key) setting.get()),
                        bind -> ((Setting<Key>) setting).set(bind.key()));
                capture.bounds = new Rect(controlX, area.y() + 6, controlW, 32);
                add(capture);
            }
        }
    }

    private void paintModuleRow(Graphics2D g, dev.aether.ui.UiContext ctx, Module module, Rect row,
                                boolean hovered, boolean selected) {
        Shapes.fillRound(g, row.x(), row.y(), row.w(), row.h(), 12,
                Colors.withAlpha(0xFFFFFFFF, selected ? 26 : hovered ? 15 : 7));
        if (selected) {
            Shapes.strokeRound(g, row.x() + 0.5f, row.y() + 0.5f, row.w() - 1, row.h() - 1, 12, 1,
                    Colors.withAlpha(ctx.theme.accent, 120));
        }
        boolean available = module.availableInLauncher();
        int dot = !available ? ctx.theme.warning
                : module.isEnabled() ? ctx.theme.success : ctx.theme.textMuted;
        Shapes.fill(g, Shapes.circle(row.x() + 16, row.y() + 18, 3.2f), dot);
        Text.draw(g, ctx.tr(module.nameKey()), row.x() + 28, row.y() + 12, Fonts.semibold(11),
                ctx.theme.text);
        Text.draw(g, Fmt(ctx.tr(module.descriptionKey()), 52), row.x() + 28, row.y() + 30, Fonts.ui(8.5f),
                ctx.theme.textMuted);
        if (!available) {
            String note = ctx.tr("client.unavailable_short");
            Text.draw(g, note, row.right() - ctx.width(note, 7.5f) - 10, row.y() + 32,
                    Fonts.ui(7.5f), ctx.theme.warning);
        } else if (module.keybind().isBound()) {
            Text.draw(g, module.keybind().fallbackLabel(), row.right() - ctx.width(module.keybind()
                            .fallbackLabel(), 8) - 12, row.y() + 12, Fonts.ui(8), ctx.theme.textSecondary);
        }
    }

    private String Fmt(String text, int max) {
        return dev.aether.core.util.Fmt.truncate(text, max);
    }

    @Override
    public void paintContent(Graphics2D g) {
        ctx.card(g, detail);
        ctx.glow(g, new Rect(detail.x(), detail.y(), detail.w(), 130), 0.18f);
        Module module = selected();
        if (module == null) {
            emptyState(g, detail, "sliders", "client.empty_title", "client.empty_body");
            super.paintContent(g);
            return;
        }
        Text.draw(g, ctx.tr(module.nameKey()), detail.x() + 20, detail.y() + 20, Fonts.semibold(19),
                ctx.theme.text);
        Text.draw(g, module.id() + " · " + ctx.tr(module.category().nameKey()), detail.x() + 20,
                detail.y() + 44, Fonts.ui(9), ctx.theme.textMuted);
        float y = detail.y() + 66;
        for (String line : dev.aether.ui.Modals.wrap(ctx, ctx.tr(module.descriptionKey()),
                detail.w() - 260, 10.5f)) {
            if (y > detail.y() + 112) break;
            Text.draw(g, line, detail.x() + 20, y, Fonts.ui(10.5f), ctx.theme.textSecondary);
            y += 16;
        }
        boolean available = module.availableInLauncher();
        // Enable switch (custom, so the header can host other controls). Only real, wired
        // modules get an interactive switch; unavailable modules show a status pill instead.
        Rect toggle = new Rect(detail.right() - 92, detail.y() + 20, 44, 24);
        if (available) {
            Shapes.fillRound(g, toggle.x(), toggle.y(), toggle.w(), toggle.h(), 12,
                    module.isEnabled() ? ctx.theme.accent : Colors.withAlpha(0xFFFFFFFF, 30));
            Shapes.fill(g, Shapes.circle(toggle.x() + (module.isEnabled() ? 32 : 12), toggle.centerY(), 9),
                    0xFFFFFFFF);
            Text.draw(g, ctx.tr(module.isEnabled() ? "common.enabled" : "common.disabled"),
                    toggle.x() - 86, toggle.y() + 5, Fonts.ui(9), module.isEnabled() ? ctx.theme.success
                            : ctx.theme.textMuted);
        } else {
            Shapes.fillRound(g, toggle.x() - 88, toggle.y(), 132, 24, 12,
                    Colors.withAlpha(ctx.theme.warning, 24));
            Text.draw(g, ctx.tr("client.unavailable_short"), toggle.x() - 80, toggle.y() + 5,
                    Fonts.ui(9), ctx.theme.warning);
        }
        if (module.keybind().isBound()) {
            Text.draw(g, ctx.tr("client.keybind", module.keybind().fallbackLabel()), detail.x() + 20,
                    detail.y() + 124, Fonts.ui(9), ctx.theme.textSecondary);
        } else {
            Text.draw(g, ctx.tr("client.no_keybind"), detail.x() + 20, detail.y() + 124, Fonts.ui(9),
                    ctx.theme.textMuted);
        }
        if (!available) {
            Text.draw(g, ctx.tr("client.unavailable_title"), detail.x() + 20, detail.y() + 154,
                    Fonts.semibold(10), ctx.theme.warning);
            float noteY = detail.y() + 174;
            for (String line : dev.aether.ui.Modals.wrap(ctx, ctx.tr(module.launcherRequirementKey()),
                    detail.w() - 40, 10)) {
                Text.draw(g, line, detail.x() + 20, noteY, Fonts.ui(10), ctx.theme.textSecondary);
                noteY += 16;
            }
            Text.draw(g, ctx.tr("client.ingame_unverified"), detail.x() + 20, detail.bottom() - 108,
                    Fonts.ui(8.5f), ctx.theme.warning);
            super.paintContent(g);
            return;
        }
        if (module.settings().isEmpty()) {
            Text.draw(g, ctx.tr("client.no_settings"), detail.x() + 20, detail.y() + 166, Fonts.ui(10),
                    ctx.theme.textMuted);
        }
        Text.draw(g, ctx.tr("client.settings"), detail.x() + 20, detail.y() + 146, Fonts.semibold(10),
                ctx.theme.textSecondary);
        // Setting labels and descriptions.
        int start = settingsPage * perPage;
        int end = Math.min(module.settings().size(), start + perPage);
        float rowY = detail.y() + 150;
        for (int i = start; i < end; i++) {
            Setting<?> setting = module.settings().get(i);
            Text.draw(g, ctx.tr(module.settingNameKey(setting)), detail.x() + 20, rowY + 8, Fonts.ui(10),
                    ctx.theme.text);
            Text.draw(g, Fmt(ctx.tr(module.settingDescriptionKey(setting)), 72), detail.x() + 20,
                    rowY + 24, Fonts.ui(8.5f), ctx.theme.textMuted);
            if (setting.type() == Setting.Type.COLOR) {
                Shapes.fillRound(g, detail.x() + 20, rowY + 34, 18, 4, 2, (Integer) setting.get());
            }
            rowY += 54;
        }
        Text.draw(g, ctx.tr("client.ingame_unverified"), detail.x() + 20, detail.bottom() - 108,
                Fonts.ui(8.5f), ctx.theme.warning);
        super.paintContent(g);
    }

    @Override
    public boolean mouseReleased(float x, float y, int button) {
        Module module = selected();
        if (button == 1 && module != null && module.availableInLauncher()) {
            Rect toggle = new Rect(detail.right() - 92, detail.y() + 20, 44, 24);
            if (toggle.contains(x, y)) {
                app.modules.toggle(module);
                app.saveModules();
                layout();
                return true;
            }
        }
        return super.mouseReleased(x, y, button);
    }
}
