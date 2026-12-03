package dev.aether.launcher.screens;

import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;

import dev.aether.core.instance.Instance;
import dev.aether.core.mc.LoaderType;
import dev.aether.launcher.AetherApp;
import dev.aether.launcher.AppWindow;
import dev.aether.mc.version.JavaRuntime;
import dev.aether.mc.vanilla.LoaderAdapter;
import dev.aether.mc.vanilla.MojangService;
import dev.aether.render.Colors;
import dev.aether.render.Fonts;
import dev.aether.render.Icons;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;
import dev.aether.render.Text;
import dev.aether.ui.Dropdown;
import dev.aether.ui.Modal;
import dev.aether.ui.Modals;
import dev.aether.ui.ProgressBar;
import dev.aether.ui.ScrollList;
import dev.aether.ui.Slider;
import dev.aether.ui.TextButton;
import dev.aether.ui.TextInput;
import dev.aether.ui.Toggle;

/** Manage isolated installations, memory, repair, duplication and launching. */
public final class PlayScreen extends LauncherScreen {

    private String selectedId = "";
    private ScrollList<Instance> list;
    private ProgressBar progress;
    private Slider memory;
    private TextButton launch;
    private TextButton install;
    private TextButton folder;
    private TextButton duplicate;
    private TextButton delete;
    private TextButton openLog;
    private final javax.swing.Timer memorySave;

    public PlayScreen(AetherApp app) {
        super(app);
        selectedId = app.instances.selectedId();
        memorySave = new javax.swing.Timer(450, event -> {
            Instance instance = selected();
            if (instance != null) {
                app.instances.update(instance);
            }
        });
        memorySave.setRepeats(false);
    }

    @Override
    public String id() {
        return "play";
    }

    @Override
    public String titleKey() {
        return "play.title";
    }

    @Override
    public String subtitleKey() {
        return "play.subtitle";
    }

    @Override
    public String icon() {
        return "play";
    }

    public Instance selected() {
        return app.instances.find(selectedId).orElse(null);
    }

    public void select(String id) {
        if (app.instances.find(id).isPresent()) {
            selectedId = id;
            app.selectInstance(id);
            layout();
        }
    }

    @Override
    public void onShow() {
        if (!app.instances.find(selectedId).isPresent()) {
            Instance first = app.instances.selected();
            selectedId = first == null ? "" : first.id;
        }
        layout();
    }

    @Override
    public void layout() {
        clearWidgets();
        List<Instance> instances = app.instances.sorted();
        if (!instances.isEmpty() && app.instances.find(selectedId).isEmpty()) {
            selectedId = instances.get(0).id;
        }
        float listW = Math.max(268, Math.min(330, area.w() * 0.32f));
        float consoleH = Math.max(116, Math.min(190, area.h() * 0.24f));
        float topH = area.h() - consoleH - 12;
        Rect listRect = new Rect(area.x(), area.y() + 42, listW, topH - 42);
        Rect detail = new Rect(listRect.right() + 16, area.y(), area.w() - listW - 16, topH);
        Rect console = new Rect(area.x(), area.y() + topH + 12, area.w(), consoleH);

        TextButton create = new TextButton("play.new_instance", TextButton.Variant.PRIMARY, this::createInstance)
                .icon("plus");
        float cw = create.preferredWidth(ctx);
        create.bounds = new Rect(area.x(), area.y(), cw, 32);
        create.visible = true;
        add(create);
        TextButton importBtn = new TextButton("play.import_pack", () -> navigate("modpacks")).icon("upload");
        float iw = importBtn.preferredWidth(ctx);
        importBtn.bounds = new Rect(area.x() + cw + 8, area.y(), iw, 32);
        add(importBtn);

        list = new ScrollList<>(66, this::paintRow).items(instances).gap(8).onClick(instance -> select(instance.id));
        list.bounds = listRect;
        add(list);
        for (int i = 0; i < instances.size(); i++) {
            if (instances.get(i).id.equals(selectedId)) list.select(i);
        }

        Instance instance = selected();
        if (instance == null) {
            launch = null;
            install = null;
            return;
        }
        float detailPad = 20;
        float y = detail.y() + 64;
        launch = new TextButton("play.launch", TextButton.Variant.PRIMARY, () -> app.launch(instance)).icon("play")
                .minWidth(150);
        install = new TextButton(app.launchService.installed(instance) ? "play.repair" : "play.install",
                TextButton.Variant.SECONDARY, () -> app.installInstance(instance,
                app.launchService.installed(instance), this::layout)).icon("download");
        folder = new TextButton("play.folder", TextButton.Variant.GHOST,
                () -> app.launchService.openInstanceFolder(instance)).icon("folder");
        duplicate = new TextButton("play.duplicate", TextButton.Variant.GHOST, () -> duplicate(instance));
        delete = new TextButton("play.delete", TextButton.Variant.DANGER, () -> remove(instance));
        openLog = new TextButton("play.open_logs", TextButton.Variant.GHOST,
                () -> app.openFolder(instance.logsDir())).icon("folder");

        float bx = detail.x() + detailPad;
        float by = detail.bottom() - 46;
        for (TextButton button : List.of(launch, install, folder, duplicate, delete, openLog)) {
            button.fontSize(11);
        }
        float width = launch.preferredWidth(ctx);
        launch.bounds = new Rect(bx, by, width, 34);
        add(launch);
        bx += width + 8;
        width = install.preferredWidth(ctx);
        install.bounds = new Rect(bx, by, width, 34);
        add(install);
        float right = detail.right() - detailPad;
        float dw = delete.preferredWidth(ctx);
        delete.bounds = new Rect(right - dw, by, dw, 34);
        add(delete);
        right -= dw + 6;
        float dupW = duplicate.preferredWidth(ctx);
        duplicate.bounds = new Rect(right - dupW, by, dupW, 34);
        add(duplicate);
        right -= dupW + 6;
        float fw = folder.preferredWidth(ctx);
        folder.bounds = new Rect(right - fw, by, fw, 34);
        add(folder);
        right -= fw + 6;
        float lw = openLog.preferredWidth(ctx);
        openLog.bounds = new Rect(right - lw, by, lw, 34);
        add(openLog);

        memory = new Slider(() -> instance.memoryMb, value -> {
            instance.memoryMb = (int) Math.round(value);
            memorySave.restart();
        }, 1024, 16384).step(256).suffix(" MB");
        memory.bounds = new Rect(detail.x() + detailPad, detail.y() + 178, detail.w() - detailPad * 2, 24);
        add(memory);

        progress = new ProgressBar();
        progress.bounds = new Rect(detail.x() + detailPad, detail.y() + 236, detail.w() - detailPad * 2, 4);
        add(progress);

        if (app.runningGame.get() != null && app.runningGame.get().isRunning()) {
            TextButton stop = new TextButton("play.stop", TextButton.Variant.DANGER, app::stopGame).icon("stop");
            float sw = stop.preferredWidth(ctx);
            stop.bounds = new Rect(detail.right() - detailPad - sw, detail.y() + 22, sw, 32);
            add(stop);
        }
    }

    @Override
    public void tick(float deltaSeconds) {
        super.tick(deltaSeconds);
        if (progress != null) {
            if (app.taskRunning) {
                progress.setIndeterminate(app.taskTotal <= 0);
                progress.setValue(app.taskTotal > 0 ? app.taskDone / (float) app.taskTotal : 0);
            } else {
                Instance instance = selected();
                progress.setIndeterminate(false);
                progress.setValue(instance != null && app.launchService.installed(instance) ? 1f : 0f);
            }
        }
    }

    private void paintRow(Graphics2D g, dev.aether.ui.UiContext ctx, Instance instance, Rect row,
                          boolean hovered, boolean selected) {
        Shapes.fillRound(g, row.x(), row.y(), row.w(), row.h(), 13,
                Colors.withAlpha(0xFFFFFFFF, selected ? 28 : hovered ? 18 : 10));
        if (selected) {
            Shapes.strokeRound(g, row.x() + 0.5f, row.y() + 0.5f, row.w() - 1, row.h() - 1, 13, 1,
                    Colors.withAlpha(ctx.theme.accent, 140));
            Shapes.fillRound(g, row.x() + 2, row.y() + 10, 3, row.h() - 20, 1.5f, ctx.theme.accent);
        }
        Shapes.fillRound(g, row.x() + 14, row.y() + 13, 38, 38, 11,
                Colors.withAlpha(instance.loader.supportsMods() ? ctx.theme.accent : ctx.theme.info, 44));
        Icons.draw(g, instance.loader.supportsMods() ? "box" : "play", row.x() + 23, row.y() + 22, 18,
                instance.loader.supportsMods() ? ctx.theme.accent : ctx.theme.info, 1.7f);
        Text.draw(g, instance.displayName(), row.x() + 62, row.y() + 14, Fonts.semibold(11.5f), ctx.theme.text);
        Text.draw(g, instance.versionLabel(), row.x() + 62, row.y() + 32, Fonts.ui(9), ctx.theme.textMuted);
        boolean installed = app.launchService.installed(instance);
        Shapes.fill(g, Shapes.circle(row.right() - 17, row.y() + 16, 3), installed ? ctx.theme.success
                : ctx.theme.warning);
        if (instance.packId != null && !instance.packId.isBlank()) {
            Text.draw(g, ctx.tr("play.badge_modpack"), row.right() - 58, row.y() + 20, Fonts.ui(7.5f),
                    ctx.theme.accent);
        }
    }

    @Override
    public void paintContent(Graphics2D g) {
        Instance instance = selected();
        if (instance == null) {
            emptyState(g, new Rect(area.x(), area.y() + 60, area.w(), area.h() - 80), "play",
                    "play.empty_title", "play.empty_body");
            super.paintContent(g);
            return;
        }
        Rect listRect = new Rect(area.x(), area.y() + 42, Math.max(268, Math.min(330, area.w() * 0.32f)),
                area.h() - Math.max(116, Math.min(190, area.h() * 0.24f)) - 54);
        float detailX = listRect.right() + 16;
        Rect detail = new Rect(detailX, area.y(), area.right() - detailX, area.h()
                - Math.max(116, Math.min(190, area.h() * 0.24f)) - 12);
        ctx.card(g, detail);
        ctx.glow(g, new Rect(detail.x(), detail.y(), detail.w(), 130), 0.18f);
        Text.draw(g, instance.displayName(), detail.x() + 20, detail.y() + 20, Fonts.semibold(18), ctx.theme.text);
        Text.draw(g, instance.versionLabel(), detail.x() + 20, detail.y() + 44, Fonts.ui(10.5f),
                ctx.theme.textMuted);
        boolean installed = app.launchService.installed(instance);
        pill(g, ctx.tr(installed ? "play.status_ready" : "play.status_incomplete"),
                detail.x() + 20, detail.y() + 58, installed ? ctx.theme.success : ctx.theme.warning);
        pill(g, instance.loader.displayName(), detail.x() + 20 + ctx.width(ctx.tr(installed
                ? "play.status_ready" : "play.status_incomplete"), 9.5f) + 28, detail.y() + 58,
                ctx.theme.info);
        Text.draw(g, ctx.tr("play.memory"), detail.x() + 20, detail.y() + 160, Fonts.ui(9.5f),
                ctx.theme.textMuted);
        if (memory != null) {
            Text.draw(g, instance.memoryMb + " MB", detail.right() - 20 - ctx.width(instance.memoryMb + " MB", 10),
                    detail.y() + 160, Fonts.ui(10), ctx.theme.textSecondary);
        }
        // Runtime and metadata.
        int required = JavaRuntime.requiredMajor(instance.mcVersion);
        List<JavaRuntime.Runtime> runtimes = app.javaRuntimes();
        String javaLabel = ctx.tr("play.java_missing", required);
        for (JavaRuntime.Runtime runtime : runtimes) {
            if (runtime.major() >= required) {
                javaLabel = runtime.display();
                break;
            }
        }
        Text.draw(g, ctx.tr("play.java", javaLabel), detail.x() + 20, detail.y() + 214, Fonts.ui(9.5f),
                ctx.theme.textMuted);
        String size = dev.aether.core.util.Fmt.bytes(app.launchService.installationBytes(instance));
        Text.draw(g, ctx.tr("play.size", size), detail.x() + 20, detail.y() + 258, Fonts.ui(9.5f),
                ctx.theme.textMuted);
        if (app.taskRunning) {
            Text.draw(g, ctx.tr(app.taskStageKey) + (app.taskTotal > 0
                    ? "  ·  " + Math.round(100f * app.taskDone / Math.max(1, app.taskTotal)) + "%" : ""),
                    detail.x() + 20, detail.y() + 248, Fonts.ui(9), ctx.theme.accent);
            if (progress != null) progress.visible = true;
        } else if (progress != null) {
            progress.visible = false;
        }
        if (app.accounts.selected() == null) {
            Text.draw(g, ctx.tr("play.offline_notice"), detail.x() + 20, detail.y() + 292, Fonts.ui(9),
                    ctx.theme.warning);
        }

        // Console.
        float consoleH = Math.max(116, Math.min(190, area.h() * 0.24f));
        Rect console = new Rect(area.x(), area.bottom() - consoleH, area.w(), consoleH);
        ctx.card(g, console);
        Text.draw(g, ctx.tr("play.console"), console.x() + 14, console.y() + 12, Fonts.semibold(10),
                ctx.theme.textSecondary);
        boolean running = app.runningGame.get() != null && app.runningGame.get().isRunning();
        if (running) {
            Shapes.fill(g, Shapes.circle(console.right() - 76, console.y() + 17, 3), ctx.theme.success);
            Text.draw(g, ctx.tr("play.running"), console.right() - 68, console.y() + 12, Fonts.ui(9),
                    ctx.theme.success);
        }
        List<String> lines = app.consoleLines();
        if (lines.isEmpty()) {
            String hint = ctx.tr("play.console_idle");
            Text.draw(g, hint, console.x() + 14, console.y() + 38, Fonts.mono(9), ctx.theme.textMuted);
        } else {
            int max = (int) ((console.h() - 34) / 14);
            int from = Math.max(0, lines.size() - max);
            float cy = console.y() + 34;
            for (int i = from; i < lines.size(); i++) {
                String line = lines.get(i);
                if (line.length() > 150) line = line.substring(0, 150) + "…";
                Text.draw(g, line, console.x() + 14, cy, Fonts.mono(8.5f),
                        line.contains("ERROR") || line.contains("Exception") ? ctx.theme.danger
                                : ctx.theme.textSecondary);
                cy += 14;
            }
        }
        super.paintContent(g);
    }

    private void createInstance() {
        shell.showModal(new CreateInstanceModal());
    }

    private void duplicate(Instance instance) {
        shell.showModal(Modals.prompt(ctx, "play.duplicate", "play.new_name", "play.name_placeholder",
                instance.displayName() + " Copy", "play.duplicate", name -> {
                    app.duplicateInstance(instance, name);
                    layout();
                    app.toastKey("toast.instance_duplicated", null, dev.aether.ui.ToastCenter.Tone.SUCCESS);
                }));
    }

    private void remove(Instance instance) {
        shell.showModal(Modals.confirm(ctx, "play.delete", "play.delete_confirm", "play.delete", true, () -> {
            app.deleteInstance(instance.id, true);
            selectedId = app.instances.selectedId();
            layout();
            app.toastKey("toast.instance_archived", null, dev.aether.ui.ToastCenter.Tone.INFO);
        }));
    }

    /** Modal that creates a real instance and optionally installs it immediately. */
    private final class CreateInstanceModal extends Modal {
        private final TextInput name;
        private final Dropdown mc;
        private final Dropdown loader;
        private final Dropdown loaderVersion;
        private final Toggle installNow;
        private final TextButton create;
        private final TextButton cancel;
        private String mcValue;
        private LoaderType loaderValue = LoaderType.FABRIC;
        private String loaderVersionValue = "";
        private boolean loadingVersions;

        CreateInstanceModal() {
            super("play.new_instance");
            List<MojangService.GameVersion> releases = new ArrayList<>();
            for (MojangService.GameVersion version : app.versions()) {
                if (version.release()) releases.add(version);
            }
            List<String> ids = new ArrayList<>();
            if (releases.isEmpty()) {
                ids.addAll(List.of("1.21.11", "1.21.8", "1.21.5", "1.21.1", "1.20.6", "1.20.4",
                        "1.20.1", "1.19.2", "1.18.2", "1.16.5", "1.12.2", "1.8.9", "1.7.10"));
            } else {
                for (int i = 0; i < releases.size() && i < 120; i++) ids.add(releases.get(i).id());
            }
            mcValue = ids.contains("1.21.11") ? "1.21.11" : ids.get(0);
            name = new TextInput("Minecraft " + mcValue, "play.name_placeholder", value -> {
            }).maxLength(48);
            List<Dropdown.Option> mcOptions = ids.stream().map(id -> new Dropdown.Option(id, id)).toList();
            mc = new Dropdown(host(), () -> mcValue, value -> {
                mcValue = value;
                if (name.value().startsWith("Minecraft ")) name.setValue("Minecraft " + value);
                refreshLoaderOptions();
                loadLoaderVersions();
            }, "play.version").options(mcOptions);
            loader = new Dropdown(host(), () -> loaderValue.id(), value -> {
                loaderValue = LoaderType.byId(value);
                loaderVersionValue = "";
                loadLoaderVersions();
            }, "play.loader");
            loaderVersion = new Dropdown(host(), () -> loaderVersionValue, value -> loaderVersionValue = value,
                    "play.latest").options(List.of(new Dropdown.Option("", ctx.tr("play.latest"))));
            installNow = new Toggle(() -> installOnCreate, value -> installOnCreate = value)
                    .label("play.install_now");
            installNow.bounds = new Rect(0, 0, 140, 24);
            create = new TextButton("play.create", TextButton.Variant.PRIMARY, this::create).minWidth(120);
            cancel = new TextButton("common.cancel", this::requestClose);
            add(name, mc, loader, loaderVersion, installNow, create, cancel);
            refreshLoaderOptions();
            loadLoaderVersions();
        }

        private boolean installOnCreate = true;

        private void refreshLoaderOptions() {
            List<Dropdown.Option> options = new ArrayList<>();
            for (LoaderType type : LoaderType.values()) {
                if (app.compatibility.launchable(mcValue, type)) {
                    options.add(new Dropdown.Option(type.id(), type.displayName()));
                }
            }
            if (options.stream().noneMatch(option -> option.id().equals(loaderValue.id()))) {
                loaderValue = LoaderType.VANILLA;
                loaderVersionValue = "";
            }
            loader.options(options);
        }

        private void loadLoaderVersions() {
            if (loaderValue == LoaderType.VANILLA) {
                loaderVersion.options(List.of(new Dropdown.Option("", "—")));
                return;
            }
            loadingVersions = true;
            String mcVersion = mcValue;
            LoaderType type = loaderValue;
            app.background(() -> app.launchService.adapter(type).versions(mcVersion)).whenComplete((versions, error) ->
                    app.onEdt(() -> {
                        loadingVersions = false;
                        List<Dropdown.Option> options = new ArrayList<>();
                        options.add(new Dropdown.Option("", ctx.tr("play.latest")));
                        if (error == null && versions != null) {
                            for (int i = 0; i < versions.size() && i < 40; i++) {
                                LoaderAdapter.LoaderVersion version = versions.get(i);
                                options.add(new Dropdown.Option(version.version(), version.label()));
                            }
                        }
                        loaderVersion.options(options);
                        loaderVersionValue = "";
                    }));
        }

        private void create() {
            String instanceName = name.value().isBlank() ? "Minecraft " + mcValue : name.value().trim();
            try {
                Instance instance = app.createInstance(instanceName, mcValue, loaderValue, loaderVersionValue);
                requestClose();
                navigate("play");
                if (shell.screen() instanceof PlayScreen playScreen) playScreen.select(instance.id);
                if (installOnCreate) app.installInstance(instance, false, () -> {
                    if (shell.screen() instanceof PlayScreen playScreen) playScreen.layout();
                });
            } catch (RuntimeException e) {
                app.toast(ctx.tr("common.error"), app.friendly(e), dev.aether.ui.ToastCenter.Tone.ERROR);
            }
        }

        @Override
        protected float preferredWidth() {
            return 560;
        }

        @Override
        protected float preferredHeight() {
            return 470;
        }

        @Override
        protected void layoutContent(Rect content) {
            name.bounds = new Rect(content.x(), content.y() + 30, content.w(), 38);
            mc.bounds = new Rect(content.x(), content.y() + 96, content.w() / 2f - 122, 38);
            loader.bounds = new Rect(content.x() + content.w() / 2f - 112, content.y() + 96, 160, 38);
            loaderVersion.bounds = new Rect(content.right() - 120, content.y() + 96, 120, 38);
            installNow.bounds = new Rect(content.x(), content.y() + 156, 180, 26);
            cancel.bounds = new Rect(content.right() - 210, content.bottom() - 38, 90, 38);
            create.bounds = new Rect(content.right() - 110, content.bottom() - 38, 110, 38);
        }

        @Override
        protected void paintContent(Graphics2D g, dev.aether.ui.UiContext ctx, Rect content) {
            ctx.textKey(g, "play.name", content.x(), content.y(), 10, ctx.theme.textMuted);
            ctx.textKey(g, "play.version", content.x(), content.y() + 70, 10, ctx.theme.textMuted);
            ctx.textKey(g, "play.loader", content.x() + content.w() / 2f - 112, content.y() + 70, 10,
                    ctx.theme.textMuted);
            ctx.textKey(g, "play.loader_build", content.right() - 120, content.y() + 70, 10,
                    ctx.theme.textMuted);
            String note = loadingVersions ? ctx.tr("play.loading_loader")
                    : ctx.tr(loaderValue == LoaderType.VANILLA ? "play.vanilla_note" : "play.loader_note");
            ctx.text(g, note, content.x(), content.y() + 200, 9.5f, ctx.theme.textMuted);
            ctx.text(g, ctx.tr("play.isolated_note"), content.x(), content.y() + 222, 9.5f,
                    ctx.theme.textMuted);
            String javaNeeded = ctx.tr("play.java_required", JavaRuntime.requiredMajor(mcValue));
            ctx.text(g, javaNeeded, content.x(), content.y() + 244, 9.5f, ctx.theme.textMuted);
        }
    }
}
