package dev.aether.launcher.screens;

import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;

import dev.aether.core.input.Keybind;
import dev.aether.core.module.Module;
import dev.aether.glass.GlassPreset;
import dev.aether.glass.GlassQuality;
import dev.aether.glass.ThemeCatalog;
import dev.aether.i18n.Localizer;
import dev.aether.launcher.AetherApp;
import dev.aether.render.Fonts;
import dev.aether.render.Rect;
import dev.aether.render.Text;
import dev.aether.ui.Dropdown;
import dev.aether.ui.KeyCapture;
import dev.aether.ui.TextButton;
import dev.aether.ui.TextInput;
import dev.aether.ui.ToastCenter;
import dev.aether.ui.Toggle;
import dev.aether.ui.Slider;

/** All launcher, appearance, gameplay, privacy and mod settings in one validated surface. */
public final class SettingsScreen extends LauncherScreen {

    private enum Section {
        GENERAL, APPEARANCE, GLASS, GAMEPLAY, PERFORMANCE, ACCESSIBILITY, PRIVACY, CONTROLS,
        LAUNCHER, MODS, DOWNLOADS, ACCOUNTS, LANGUAGE
    }

    private record Row(String labelKey, String descriptionKey) {
    }

    private Section section = Section.GENERAL;
    private int page;
    private final List<Row> rows = new ArrayList<>();
    private Rect content = Rect.EMPTY;
    private Rect sidebar = Rect.EMPTY;
    private TextButton prev;
    private TextButton next;
    private int pages = 1;

    public SettingsScreen(AetherApp app) {
        super(app);
    }

    @Override
    public String id() {
        return "settings";
    }

    @Override
    public String titleKey() {
        return "settings.title";
    }

    @Override
    public String subtitleKey() {
        return "settings.subtitle";
    }

    @Override
    public String icon() {
        return "settings";
    }

    @Override
    public void onShow() {
        layout();
    }

    @Override
    public void layout() {
        clearWidgets();
        rows.clear();
        float sideW = Math.max(190, Math.min(220, area.w() * 0.2f));
        sidebar = new Rect(area.x(), area.y() + 38, sideW, area.bottom() - area.y() - 38);
        content = new Rect(sidebar.right() + 18, area.y() + 38, area.w() - sideW - 18,
                area.bottom() - area.y() - 38);
        Section[] sections = Section.values();
        float y = sidebar.y();
        for (Section value : sections) {
            TextButton button = new TextButton("settings.section." + value.name().toLowerCase(Locale.ROOT),
                    value == section ? TextButton.Variant.SECONDARY : TextButton.Variant.GHOST, () -> {
                        section = value;
                        page = 0;
                        layout();
                    }).fontSize(10.5f);
            button.bounds = new Rect(sidebar.x(), y, sidebar.w(), 30);
            add(button);
            y += 32;
        }
        buildRows();
        int perPage = Math.max(4, (int) ((content.h() - 92) / 62));
        pages = Math.max(1, (int) Math.ceil(rows.size() / (double) perPage));
        page = Math.min(page, pages - 1);
        int start = page * perPage;
        int end = Math.min(rows.size(), start + perPage);
        float rowY = content.y() + 16;
        for (int i = start; i < end; i++) {
            // Controls are created by the section builder with their actual bounds below.
            rowY += 62;
        }
        if (pages > 1) {
            prev = new TextButton("common.previous", TextButton.Variant.GHOST, () -> {
                if (page > 0) {
                    page--;
                    layout();
                }
            }).fontSize(10);
            prev.bounds = new Rect(content.x(), content.bottom() - 38, 96, 30);
            prev.enabled = page > 0;
            add(prev);
            next = new TextButton("common.next", TextButton.Variant.GHOST, () -> {
                if (page < pages - 1) {
                    page++;
                    layout();
                }
            }).fontSize(10);
            next.bounds = new Rect(content.x() + 104, content.bottom() - 38, 80, 30);
            next.enabled = page < pages - 1;
            add(next);
        }
    }

    private float rowCursor;

    private void beginRows() {
        rows.clear();
        rowCursor = content.y() + 16;
    }

    private void addRow(String labelKey, String descriptionKey, dev.aether.ui.Widget control,
                        boolean wide) {
        int perPage = Math.max(4, (int) ((content.h() - 92) / 62));
        int index = rows.size();
        rows.add(new Row(labelKey, descriptionKey));
        if (index < page * perPage || index >= (page + 1) * perPage) {
            rowCursor += 62;
            return;
        }
        float controlW = wide ? 280 : 230;
        float x = content.right() - controlW - 20;
        control.bounds = new Rect(x, rowCursor + 14, controlW, 34);
        add(control);
        rowCursor += 62;
    }

    private void toggle(String label, String description, BooleanSupplier getter, Consumer<Boolean> setter) {
        Toggle toggle = new Toggle(getter, value -> {
            setter.accept(value);
            app.configStore.saveSoon();
            app.applyAppearance();
        });
        toggle.bounds = new Rect(0, 0, 44, 24);
        addRow(label, description, toggle, false);
    }

    private void slider(String label, String description, double min, double max, double step,
                        DoubleSupplier getter, DoubleConsumer setter, boolean integer) {
        Slider slider = new Slider(getter, value -> {
            if (integer) {
                setter.accept(Math.round(value));
            } else {
                setter.accept(Math.round(value * 100) / 100.0);
            }
            app.configStore.saveSoon();
            app.applyAppearance();
        }, min, max);
        if (step > 0) slider.step(step);
        // Sliders are taller than the generic control; use the full control slot.
        slider.bounds = new Rect(0, 0, 230, 24);
        addRow(label, description, slider, false);
    }

    private void dropdown(String label, String description, List<Dropdown.Option> options,
                          java.util.function.Supplier<String> getter, Consumer<String> setter) {
        Dropdown drop = new Dropdown(host(), getter, value -> {
            setter.accept(value);
            app.configStore.saveSoon();
            app.applyAppearance();
        }, "—").options(options);
        addRow(label, description, drop, false);
    }

    private void text(String label, String description, String initial, Consumer<String> setter) {
        TextInput input = new TextInput(initial, "—", value -> {
            setter.accept(value);
            app.configStore.saveSoon();
        }).maxLength(2000);
        addRow(label, description, input, true);
    }

    private void secret(String label, String description, String initial, Consumer<String> setter) {
        TextInput input = new TextInput(initial, "—", value -> {
            setter.accept(value);
            app.configStore.saveSoon();
        }).maxLength(2000).masked();
        addRow(label, description, input, true);
    }

    private void action(String label, String description, String buttonKey, Runnable runnable) {
        TextButton button = new TextButton(buttonKey, TextButton.Variant.SECONDARY, runnable).fontSize(10);
        addRow(label, description, button, false);
    }

    private void buildRows() {
        beginRows();
        switch (section) {
            case GENERAL -> {
                dropdown("settings.language.name", "settings.language.description",
                        List.of(new Dropdown.Option("en_us", "English"),
                                new Dropdown.Option("de_de", "Deutsch")),
                        () -> app.config.language.code(), value -> {
                            app.setLanguage(Localizer.Language.byCode(value));
                            layout();
                        });
                toggle("settings.notifications.name", "settings.notifications.description",
                        () -> app.config.notificationsEnabled, value -> app.config.notificationsEnabled = value);
                slider("settings.notification_duration.name", "settings.notification_duration.description",
                        1, 12, 1, () -> app.config.notificationDuration,
                        value -> app.config.notificationDuration = (int) value, true);
                toggle("settings.snapshots.name", "settings.snapshots.description",
                        () -> app.config.showSnapshots, value -> app.config.showSnapshots = value);
                toggle("settings.confirm_exit.name", "settings.confirm_exit.description",
                        () -> app.config.confirmOnExit, value -> app.config.confirmOnExit = value);
                toggle("settings.start_maximised.name", "settings.start_maximised.description",
                        () -> app.config.startMaximised, value -> app.config.startMaximised = value);
                toggle("settings.auto_update.name", "settings.auto_update.description",
                        () -> app.config.autoUpdateCheck, value -> app.config.autoUpdateCheck = value);
            }
            case APPEARANCE -> {
                dropdown("settings.theme.name", "settings.theme.description",
                        ThemeCatalog.all().stream().map(theme -> new Dropdown.Option(theme.id,
                                ctx.tr(theme.nameKey))).toList(),
                        () -> app.config.themeId, value -> app.applyTheme(value));
                dropdown("settings.accent.name", "settings.accent.description",
                        ThemeCatalog.accents().stream().map(accent -> new Dropdown.Option(accent.id(),
                                ctx.tr(accent.nameKey()))).toList(),
                        () -> ThemeCatalog.accentByColor(app.config.accent).id(), value ->
                                app.setAccent(ThemeCatalog.accent(value).color()));
                slider("settings.radius.name", "settings.radius.description", 0, 40, 1,
                        () -> app.config.radius, value -> app.config.radius = (float) value, true);
                slider("settings.density.name", "settings.density.description", 0.85, 1.2, 0.01,
                        () -> app.config.density, value -> app.config.density = (float) value, false);
                slider("settings.ui_scale.name", "settings.ui_scale.description", 0.8, 1.3, 0.01,
                        () -> app.config.uiScale, value -> app.config.uiScale = (float) value, false);
                toggle("settings.high_contrast.name", "settings.high_contrast.description",
                        () -> app.config.highContrast, value -> app.config.highContrast = value);
                toggle("settings.reduced_motion.name", "settings.reduced_motion.description",
                        () -> app.config.reducedMotion, value -> app.config.reducedMotion = value);
                toggle("settings.animations.name", "settings.animations.description",
                        () -> app.config.animations, value -> app.config.animations = value);
                slider("settings.ui_fps.name", "settings.ui_fps.description", 30, 144, 1,
                        () -> app.config.uiFpsCap, value -> app.config.uiFpsCap = (int) value, true);
                slider("settings.background_fps.name", "settings.background_fps.description", 0, 30, 1,
                        () -> app.config.backgroundFps, value -> app.config.backgroundFps = (int) value, true);
            }
            case GLASS -> {
                dropdown("settings.glass_preset.name", "settings.glass_preset.description",
                        List.of(GlassPreset.values()).stream().map(preset -> new Dropdown.Option(preset.id(),
                                ctx.tr(preset.i18nKey()))).toList(),
                        () -> app.config.glass.preset.id(), value -> {
                            app.config.glass.applyPreset(GlassPreset.byId(value));
                            app.applyAppearance();
                        });
                glassSlider("settings.transparency", "settings.transparency.description",
                        () -> app.config.glass.transparency, value -> app.config.glass.transparency = (float) value);
                glassSlider("settings.blur", "settings.blur.description",
                        () -> app.config.glass.blur, value -> app.config.glass.blur = (float) value);
                glassSlider("settings.reflection", "settings.reflection.description",
                        () -> app.config.glass.reflection, value -> app.config.glass.reflection = (float) value);
                glassSlider("settings.edge", "settings.edge.description",
                        () -> app.config.glass.edge, value -> app.config.glass.edge = (float) value);
                glassSlider("settings.shadow", "settings.shadow.description",
                        () -> app.config.glass.shadow, value -> app.config.glass.shadow = (float) value);
                slider("settings.glass_radius.name", "settings.glass_radius.description", 0, 40, 1,
                        () -> app.config.glass.radius, value -> app.config.glass.radius = (float) value, true);
                glassSlider("settings.glass_speed", "settings.glass_speed.description",
                        () -> app.config.glass.animationSpeed,
                        value -> app.config.glass.animationSpeed = (float) value);
                toggle("settings.reduced_transparency.name", "settings.reduced_transparency.description",
                        () -> app.config.glass.reducedTransparency,
                        value -> app.config.glass.reducedTransparency = value);
                dropdown("settings.quality.name", "settings.quality.description",
                        List.of(GlassQuality.values()).stream().map(quality -> new Dropdown.Option(quality.id(),
                                ctx.tr(quality.i18nKey()))).toList(),
                        () -> app.config.glassQuality.id(), value -> app.setGlassQuality(GlassQuality.byId(value)));
            }
            case GAMEPLAY -> {
                slider("settings.render_distance.name", "settings.render_distance.description", 2, 32, 1,
                        () -> app.config.gameRenderDistance, value -> app.config.gameRenderDistance = (int) value,
                        true);
                slider("settings.simulation_distance.name", "settings.simulation_distance.description", 2, 32,
                        1, () -> app.config.gameSimulationDistance,
                        value -> app.config.gameSimulationDistance = (int) value, true);
                slider("settings.max_framerate.name", "settings.max_framerate.description", 30, 260, 10,
                        () -> app.config.gameMaxFramerate, value -> app.config.gameMaxFramerate = (int) value,
                        true);
                toggle("settings.vsync.name", "settings.vsync.description",
                        () -> app.config.gameVsync, value -> app.config.gameVsync = value);
                dropdown("settings.graphics.name", "settings.graphics.description",
                        List.of(new Dropdown.Option("fast", ctx.tr("settings.graphics.fast")),
                                new Dropdown.Option("fancy", ctx.tr("settings.graphics.fancy")),
                                new Dropdown.Option("fabulous", ctx.tr("settings.graphics.fabulous"))),
                        () -> app.config.gameGraphics, value -> app.config.gameGraphics = value);
                slider("settings.gui_scale.name", "settings.gui_scale.description", 0, 4, 1,
                        () -> app.config.gameGuiScale, value -> app.config.gameGuiScale = (int) value, true);
                slider("settings.fov.name", "settings.fov.description", 30, 110, 1,
                        () -> app.config.gameFov, value -> app.config.gameFov = (int) value, true);
                toggle("settings.fullscreen.name", "settings.fullscreen.description",
                        () -> app.config.gameFullscreen, value -> app.config.gameFullscreen = value);
            }
            case PERFORMANCE -> {
                dropdown("settings.quality.name", "settings.quality.description",
                        List.of(GlassQuality.values()).stream().map(quality -> new Dropdown.Option(quality.id(),
                                ctx.tr(quality.i18nKey()))).toList(),
                        () -> app.config.glassQuality.id(), value -> app.setGlassQuality(GlassQuality.byId(value)));
                toggle("settings.monitor_memory.name", "settings.monitor_memory.description",
                        () -> app.config.monitorMemory, value -> app.config.monitorMemory = value);
                slider("settings.background_fps.name", "settings.background_fps.description", 0, 30, 1,
                        () -> app.config.backgroundFps, value -> app.config.backgroundFps = (int) value, true);
                slider("settings.render_distance.name", "settings.render_distance.description", 2, 32, 1,
                        () -> app.config.gameRenderDistance, value -> app.config.gameRenderDistance = (int) value,
                        true);
            }
            case ACCESSIBILITY -> {
                slider("settings.ui_scale.name", "settings.ui_scale.description", 0.8, 1.3, 0.01,
                        () -> app.config.uiScale, value -> app.config.uiScale = (float) value, false);
                toggle("settings.reduced_motion.name", "settings.reduced_motion.description",
                        () -> app.config.reducedMotion, value -> app.config.reducedMotion = value);
                toggle("settings.high_contrast.name", "settings.high_contrast.description",
                        () -> app.config.highContrast, value -> app.config.highContrast = value);
                toggle("settings.animations.name", "settings.animations.description",
                        () -> app.config.animations, value -> app.config.animations = value);
                toggle("settings.reduced_transparency.name", "settings.reduced_transparency.description",
                        () -> app.config.glass.reducedTransparency,
                        value -> app.config.glass.reducedTransparency = value);
            }
            case PRIVACY -> {
                toggle("settings.notifications.name", "settings.notifications.description",
                        () -> app.config.notificationsEnabled, value -> app.config.notificationsEnabled = value);
                toggle("friends.share_status", "settings.share_status.description",
                        () -> app.friends.shareStatus, value -> {
                            app.friends.shareStatus = value;
                            app.friends.save();
                            app.config.friendPrivacyStatus = value;
                        });
                toggle("friends.allow_requests", "settings.allow_requests.description",
                        () -> app.friends.allowRequests, value -> {
                            app.friends.allowRequests = value;
                            app.friends.save();
                            app.config.friendAllowRequests = value;
                        });
                action("settings.backend.name", "settings.backend.description", "settings.open_friends",
                        () -> navigate("friends"));
            }
            case CONTROLS -> {
                action("settings.module_editor.name", "settings.module_editor.description", "client.open",
                        () -> navigate("client"));
                List<Module> bound = app.modules.all().stream()
                        .filter(module -> module.keybind().isBound()).limit(24).toList();
                if (bound.isEmpty()) {
                    rows.add(new Row("settings.no_keybinds", "settings.no_keybinds.description"));
                } else {
                    for (Module module : bound) {
                        KeyCapture capture = new KeyCapture(module.keybind(), bind -> {
                            module.setKeybind(bind);
                            app.saveModules();
                        });
                        addRow(module.nameKey(), "client.keybind_hint", capture, false);
                    }
                }
            }
            case LAUNCHER -> {
                slider("settings.default_memory.name", "settings.default_memory.description", 1024, 16384,
                        256, () -> app.config.defaultMemoryMb,
                        value -> app.config.defaultMemoryMb = (int) value, true);
                text("settings.java_path.name", "settings.java_path.description", app.config.javaPath,
                        value -> app.config.javaPath = value.trim());
                text("settings.jvm_args.name", "settings.jvm_args.description", app.config.jvmArgs,
                        value -> app.config.jvmArgs = value.trim());
                text("settings.game_args.name", "settings.game_args.description", app.config.gameArgs,
                        value -> app.config.gameArgs = value.trim());
                toggle("settings.close_on_start.name", "settings.close_on_start.description",
                        () -> app.config.closeLauncherOnGameStart,
                        value -> app.config.closeLauncherOnGameStart = value);
                toggle("settings.confirm_exit.name", "settings.confirm_exit.description",
                        () -> app.config.confirmOnExit, value -> app.config.confirmOnExit = value);
                text("settings.update_endpoint.name", "settings.update_endpoint.description",
                        app.config.updateEndpoint, value -> app.config.updateEndpoint = value.trim());
                action("settings.update_check.name", "settings.update_check.description",
                        "settings.update_check.button", () -> app.checkForUpdates(true));
            }
            case MODS -> {
                secret("settings.curseforge_key.name", "settings.curseforge_key.description",
                        app.config.curseForgeApiKey, value -> app.config.curseForgeApiKey = value.trim());
                toggle("settings.resolve_dependencies.name", "settings.resolve_dependencies.description",
                        () -> app.config.resolveDependencies, value -> app.config.resolveDependencies = value);
                toggle("settings.allow_beta.name", "settings.allow_beta.description",
                        () -> app.config.allowBetaVersions, value -> app.config.allowBetaVersions = value);
                toggle("settings.warn_conflicts.name", "settings.warn_conflicts.description",
                        () -> app.config.warnOnConflicts, value -> app.config.warnOnConflicts = value);
                slider("settings.download_concurrency.name", "settings.download_concurrency.description", 1, 12,
                        1, () -> app.config.downloadConcurrency,
                        value -> app.config.downloadConcurrency = (int) value, true);
                slider("settings.download_retries.name", "settings.download_retries.description", 0, 10, 1,
                        () -> app.config.downloadRetries, value -> app.config.downloadRetries = (int) value, true);
            }
            case DOWNLOADS -> {
                slider("settings.download_concurrency.name", "settings.download_concurrency.description", 1, 12,
                        1, () -> app.config.downloadConcurrency,
                        value -> app.config.downloadConcurrency = (int) value, true);
                slider("settings.download_retries.name", "settings.download_retries.description", 0, 10, 1,
                        () -> app.config.downloadRetries, value -> app.config.downloadRetries = (int) value, true);
                action("settings.download_folder.name", "settings.download_folder.description", "downloads.open_folder",
                        () -> app.openFolder(dev.aether.core.AetherPaths.downloads()));
                action("settings.clear_downloads.name", "settings.clear_downloads.description",
                        "downloads.clear_finished", () -> {
                            app.downloads.clearFinished();
                            app.toastKey("toast.downloads_cleared", null, ToastCenter.Tone.INFO);
                        });
            }
            case ACCOUNTS -> {
                action("settings.account_manager.name", "settings.account_manager.description", "account.open",
                        () -> navigate("account"));
                text("settings.client_id.name", "settings.client_id.description",
                        app.config.microsoftClientId, value -> app.config.microsoftClientId = value.trim());
                text("settings.offline_name.name", "settings.offline_name.description", app.config.offlineName,
                        value -> app.config.offlineName = value.trim());
            }
            case LANGUAGE -> {
                dropdown("settings.language.name", "settings.language.description",
                        List.of(new Dropdown.Option("en_us", "English"),
                                new Dropdown.Option("de_de", "Deutsch")),
                        () -> app.config.language.code(), value -> {
                            app.setLanguage(Localizer.Language.byCode(value));
                            layout();
                        });
            }
        }
    }

    private void glassSlider(String label, String description, DoubleSupplier getter,
                             DoubleConsumer setter) {
        slider(label, description, 0, 1, 0.01, getter, setter, false);
    }

    @Override
    public void paintContent(Graphics2D g) {
        ctx.card(g, sidebar);
        ctx.card(g, content);
        Text.draw(g, ctx.tr("settings.section." + section.name().toLowerCase(Locale.ROOT)),
                content.x() + 20, content.y() - 18, Fonts.semibold(13), ctx.theme.textSecondary);
        int perPage = Math.max(4, (int) ((content.h() - 92) / 62));
        int start = page * perPage;
        int end = Math.min(rows.size(), start + perPage);
        float y = content.y() + 16;
        for (int i = start; i < end; i++) {
            Row row = rows.get(i);
            Text.draw(g, ctx.tr(row.labelKey()), content.x() + 20, y + 12, Fonts.ui(10.5f),
                    ctx.theme.text);
            String description = ctx.tr(row.descriptionKey());
            Text.draw(g, dev.aether.core.util.Fmt.truncate(description, 88), content.x() + 20, y + 30,
                    Fonts.ui(8.5f), ctx.theme.textMuted);
            y += 62;
        }
        if (rows.isEmpty()) {
            Text.draw(g, ctx.tr("settings.no_settings"), content.x() + 20, content.y() + 30,
                    Fonts.ui(10), ctx.theme.textMuted);
        }
        if (pages > 1) {
            Text.draw(g, ctx.tr("settings.page", page + 1, pages), content.x() + 196,
                    content.bottom() - 29, Fonts.ui(8.5f), ctx.theme.textMuted);
        }
        Text.draw(g, ctx.tr("settings.saved"), content.right() - 160, content.bottom() - 29,
                Fonts.ui(8.5f), ctx.theme.textMuted);
        super.paintContent(g);
    }
}
