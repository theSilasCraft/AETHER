package dev.aether.launcher.screens;

import java.awt.Graphics2D;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

import javax.swing.Timer;

import dev.aether.core.AetherPaths;
import dev.aether.core.instance.Instance;
import dev.aether.core.util.Fmt;
import dev.aether.download.DownloadManager;
import dev.aether.launcher.AetherApp;
import dev.aether.modpacks.ModpackManager;
import dev.aether.mods.ModManager;
import dev.aether.mods.ModProject;
import dev.aether.mods.ModSource;
import dev.aether.mods.ModSourceId;
import dev.aether.mods.ModVersion;
import dev.aether.mods.SearchQuery;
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

/** Browse, install and manage isolated modpack instances. */
public final class ModpacksScreen extends LauncherScreen {

    private enum Mode { BROWSE, INSTALLED }

    private Mode mode = Mode.BROWSE;
    private String query = "";
    private boolean searching;
    private boolean installing;
    private List<ModProject> packs = List.of();
    private List<ModpackManager.InstalledPack> owned = List.of();
    private ModProject selected;
    private List<ModVersion> versions = List.of();
    private ModVersion selectedVersion;
    private String selectedPackId;
    private String error = "";
    private final Timer debounce;

    public ModpacksScreen(AetherApp app) {
        super(app);
        debounce = new Timer(350, e -> search());
        debounce.setRepeats(false);
    }

    @Override
    public String id() {
        return "modpacks";
    }

    @Override
    public String titleKey() {
        return "modpacks.title";
    }

    @Override
    public String subtitleKey() {
        return "modpacks.subtitle";
    }

    @Override
    public String icon() {
        return "grid";
    }

    @Override
    public String searchPlaceholderKey() {
        return "modpacks.search";
    }

    @Override
    public void onShow() {
        owned = app.modpacks.installed();
        layout();
        if (mode == Mode.BROWSE && packs.isEmpty() && !searching) search();
    }

    @Override
    public void onSearch(String text) {
        query = text == null ? "" : text.trim();
        if (mode == Mode.BROWSE) debounce.restart();
    }

    private void refreshOwned() {
        owned = app.modpacks.installed();
    }

    private void search() {
        debounce.stop();
        searching = true;
        error = "";
        SearchQuery request = new SearchQuery(query, "", null, "", "modpack",
                SearchQuery.Sort.DOWNLOADS, 20, 0);
        async(() -> app.modManager.search(request, EnumSet.allOf(ModSourceId.class)), result -> {
            searching = false;
            packs = result.hits();
            if (packs.isEmpty()) {
                selected = null;
                versions = List.of();
                selectedVersion = null;
            } else if (selected == null || packs.stream().noneMatch(p -> p.id().equals(selected.id()))) {
                select(packs.get(0));
            }
            layout();
        }, failure -> {
            searching = false;
            error = app.friendly(failure);
            layout();
        });
    }

    private void select(ModProject project) {
        selected = project;
        versions = List.of();
        selectedVersion = null;
        layout();
        if (project == null) return;
        async(() -> {
            ModSource source = app.modManager.source(project.source()).orElse(null);
            return source == null ? List.<ModVersion>of() : source.versions(project.id(), "", null);
        }, found -> {
            versions = found;
            selectedVersion = found.stream().filter(v -> v.stable()).findFirst()
                    .orElse(found.isEmpty() ? null : found.get(0));
            layout();
        }, failure -> {
            error = app.friendly(failure);
            layout();
        });
    }

    @Override
    public void layout() {
        clearWidgets();
        TabBar tabs = new TabBar(List.of(new TabBar.Tab("browse", "modpacks.browse"),
                new TabBar.Tab("installed", "modpacks.installed")),
                mode == Mode.BROWSE ? "browse" : "installed");
        tabs.bounds = new Rect(area.x(), area.y(), 250, 32);
        tabs.onSelect(id -> {
            mode = id.equals("installed") ? Mode.INSTALLED : Mode.BROWSE;
            refreshOwned();
            layout();
            if (mode == Mode.BROWSE && packs.isEmpty()) search();
        });
        add(tabs);

        TextButton importButton = new TextButton("modpacks.import", TextButton.Variant.SECONDARY,
                this::importPack).icon("upload").fontSize(10.5f);
        float iw = importButton.preferredWidth(ctx);
        importButton.bounds = new Rect(area.right() - iw, area.y() + 1, iw, 32);
        add(importButton);

        float listW = Math.max(360, area.w() * 0.53f);
        float top = area.y() + 46;
        Rect listRect = new Rect(area.x(), top, listW, area.bottom() - top);
        if (mode == Mode.BROWSE) {
            projectList = new ScrollList<>(76, this::paintPack).items(packs).gap(6).onClick(this::select);
            projectList.bounds = listRect;
            add(projectList);
            detail = new Rect(listRect.right() + 16, top, area.w() - listW - 16, area.bottom() - top);
            if (selected != null) {
                install = new TextButton("modpacks.install", TextButton.Variant.PRIMARY, this::installSelected)
                        .icon("download").minWidth(150);
                install.bounds = new Rect(detail.x() + 20, detail.bottom() - 52, 180, 36);
                install.enabled = selectedVersion != null && !installing;
                add(install);
                TextButton page = new TextButton("mods.project_page", TextButton.Variant.GHOST,
                        () -> app.openUrl(selected.pageUrl())).icon("external");
                float pw = page.preferredWidth(ctx);
                page.bounds = new Rect(detail.right() - 20 - pw, detail.bottom() - 52, pw, 36);
                add(page);
            }
        } else {
            ownedList = new ScrollList<>(64, this::paintOwned).items(owned).gap(6).onClick(pack -> {
                selectedPackId = pack.instanceId();
                layout();
            });
            ownedList.bounds = listRect;
            add(ownedList);
            detail = new Rect(listRect.right() + 16, top, area.w() - listW - 16, area.bottom() - top);
            buildOwnedActions();
        }
    }

    private ScrollList<ModProject> projectList;
    private ScrollList<ModpackManager.InstalledPack> ownedList;
    private TextButton install;
    private Rect detail = Rect.EMPTY;

    private void buildOwnedActions() {
        ModpackManager.InstalledPack pack = selectedOwned();
        if (pack == null) return;
        Instance instance = instance(pack.instanceId());
        if (instance == null) return;
        TextButton play = new TextButton("modpacks.play", TextButton.Variant.PRIMARY, () -> {
            navigate("play");
            if (shell.screen() instanceof PlayScreen playScreen) playScreen.select(instance.id);
        }).icon("play");
        play.bounds = new Rect(detail.x() + 20, detail.bottom() - 52, 120, 36);
        add(play);
        TextButton update = new TextButton("modpacks.update", TextButton.Variant.SECONDARY, () -> update(pack))
                .icon("refresh");
        update.bounds = new Rect(detail.x() + 148, detail.bottom() - 52, 130, 36);
        add(update);
        TextButton export = new TextButton("modpacks.export", TextButton.Variant.GHOST, () -> export(instance))
                .icon("download");
        export.bounds = new Rect(detail.x() + 286, detail.bottom() - 52, 130, 36);
        add(export);
        TextButton duplicate = new TextButton("modpacks.duplicate", TextButton.Variant.GHOST, () -> {
            shell.showModal(Modals.prompt(ctx, "modpacks.duplicate", "modpacks.name", "modpacks.name_hint",
                    instance.displayName() + " Copy", "modpacks.duplicate", name -> {
                        app.duplicateInstance(instance, name);
                        refreshOwned();
                        layout();
                    }));
        });
        float dw = duplicate.preferredWidth(ctx);
        duplicate.bounds = new Rect(detail.right() - 20 - dw - 110, detail.bottom() - 52, dw, 36);
        add(duplicate);
        TextButton delete = new TextButton("common.delete", TextButton.Variant.DANGER, () -> {
            shell.showModal(Modals.confirm(ctx, "modpacks.delete", "modpacks.delete_confirm", "common.delete",
                    true, () -> {
                        app.deleteInstance(instance.id, true);
                        selectedPackId = null;
                        refreshOwned();
                        layout();
                    }));
        });
        float delW = delete.preferredWidth(ctx);
        delete.bounds = new Rect(detail.right() - 20 - delW, detail.bottom() - 52, delW, 36);
        add(delete);
    }

    private ModpackManager.InstalledPack selectedOwned() {
        return owned.stream().filter(p -> p.instanceId().equals(selectedPackId)).findFirst()
                .orElse(owned.isEmpty() ? null : owned.get(0));
    }

    private Instance instance(String id) {
        return app.instances.find(id).orElse(null);
    }

    private void paintPack(Graphics2D g, dev.aether.ui.UiContext ctx, ModProject pack, Rect row,
                           boolean hovered, boolean selected) {
        Shapes.fillRound(g, row.x(), row.y(), row.w(), row.h(), 13,
                Colors.withAlpha(0xFFFFFFFF, selected ? 26 : hovered ? 16 : 7));
        if (selected) {
            Shapes.strokeRound(g, row.x() + 0.5f, row.y() + 0.5f, row.w() - 1, row.h() - 1, 13, 1,
                    Colors.withAlpha(ctx.theme.accent, 120));
        }
        java.awt.image.BufferedImage icon = pack.iconUrl() == null || pack.iconUrl().isBlank() ? null
                : app.icons.get(pack.iconUrl());
        if (icon != null) {
            g.drawImage(icon, (int) row.x() + 12, (int) row.y() + 12, 48, 48, null);
        } else {
            Shapes.fillRound(g, row.x() + 12, row.y() + 12, 48, 48, 13,
                    Colors.withAlpha(ctx.theme.accentAlt, 42));
            Icons.draw(g, "grid", row.x() + 24, row.y() + 24, 24, ctx.theme.accentAlt, 1.6f);
        }
        Text.draw(g, Fmt.truncate(pack.title(), 34), row.x() + 72, row.y() + 12, Fonts.semibold(11.5f),
                ctx.theme.text);
        Text.draw(g, Fmt.stripMarkdown(pack.shortDescription(82)), row.x() + 72, row.y() + 30, Fonts.ui(9),
                ctx.theme.textMuted);
        Text.draw(g, pack.author() + " · " + Fmt.count(pack.downloads()) + " · " + pack.source().id(),
                row.x() + 72, row.y() + 48, Fonts.ui(8.5f), ctx.theme.textSecondary);
    }

    private void paintOwned(Graphics2D g, dev.aether.ui.UiContext ctx, ModpackManager.InstalledPack pack,
                            Rect row, boolean hovered, boolean selected) {
        Shapes.fillRound(g, row.x(), row.y(), row.w(), row.h(), 13,
                Colors.withAlpha(0xFFFFFFFF, selected ? 26 : hovered ? 16 : 7));
        if (selected) {
            Shapes.strokeRound(g, row.x() + 0.5f, row.y() + 0.5f, row.w() - 1, row.h() - 1, 13, 1,
                    Colors.withAlpha(ctx.theme.accent, 120));
        }
        Shapes.fillRound(g, row.x() + 12, row.y() + 12, 38, 38, 11,
                Colors.withAlpha(ctx.theme.accentAlt, 42));
        Icons.draw(g, "grid", row.x() + 22, row.y() + 22, 18, ctx.theme.accentAlt, 1.6f);
        Text.draw(g, Fmt.truncate(pack.name(), 34), row.x() + 62, row.y() + 12, Fonts.semibold(11),
                ctx.theme.text);
        Text.draw(g, pack.minecraftVersion() + " · " + pack.loader().displayName() + " · " + pack.files()
                + " " + ctx.tr("modpacks.files"), row.x() + 62, row.y() + 31, Fonts.ui(8.5f),
                ctx.theme.textMuted);
        Text.draw(g, pack.version(), row.right() - ctx.width(pack.version(), 8.5f) - 14, row.y() + 14,
                Fonts.ui(8.5f), ctx.theme.textSecondary);
    }

    @Override
    public void paintContent(Graphics2D g) {
        if (detail.w() <= 0) return;
        ctx.card(g, detail);
        ctx.glow(g, new Rect(detail.x(), detail.y(), detail.w(), 150), 0.22f);
        if (mode == Mode.BROWSE) paintPackDetail(g);
        else paintOwnedDetail(g);
        if (searching || loading) spinnerAt(g, area.right() - 32, area.y() + 8, 18);
        super.paintContent(g);
    }

    private void paintPackDetail(Graphics2D g) {
        Text.draw(g, ctx.tr("modpacks.isolated_note"), detail.x() + 20, detail.y() + 16, Fonts.ui(9),
                ctx.theme.textMuted);
        if (selected == null) {
            emptyState(g, detail, "grid", searching ? "modpacks.searching" : "modpacks.empty_title",
                    error.isBlank() ? "modpacks.empty_body" : error);
            return;
        }
        java.awt.image.BufferedImage icon = selected.iconUrl() == null || selected.iconUrl().isBlank() ? null
                : app.icons.get(selected.iconUrl());
        if (icon != null) g.drawImage(icon, (int) detail.x() + 20, (int) detail.y() + 40, 58, 58, null);
        Text.draw(g, Fmt.truncate(selected.title(), 42), detail.x() + 90, detail.y() + 46,
                Fonts.semibold(18), ctx.theme.text);
        Text.draw(g, (selected.author().isBlank() ? ctx.tr("mods.unknown_author") : selected.author())
                + " · " + selected.source().id() + " · " + Fmt.count(selected.downloads()),
                detail.x() + 90, detail.y() + 70, Fonts.ui(9.5f), ctx.theme.textSecondary);
        float y = detail.y() + 118;
        for (String line : Modals.wrap(ctx, Fmt.stripMarkdown(selected.description()),
                detail.w() - 40, 10.5f)) {
            if (y > detail.y() + 226) break;
            Text.draw(g, line, detail.x() + 20, y, Fonts.ui(10.5f), ctx.theme.textSecondary);
            y += 17;
        }
        ModVersion version = selectedVersion;
        if (version != null) {
            Text.draw(g, ctx.tr("modpacks.version", version.versionNumber()), detail.x() + 20,
                    detail.y() + 248, Fonts.ui(10), ctx.theme.text);
            Text.draw(g, ctx.tr("modpacks.mc_loader",
                            version.gameVersions().isEmpty() ? "—" : String.join(", ",
                                    version.gameVersions().subList(0, Math.min(3, version.gameVersions().size()))),
                            version.loaders().isEmpty() ? "—" : String.join(", ", version.loaders())),
                    detail.x() + 20, detail.y() + 268, Fonts.ui(9.5f), ctx.theme.textSecondary);
            Text.draw(g, ctx.tr("modpacks.dependencies", version.requiredDependencies().size()),
                    detail.x() + 20, detail.y() + 288, Fonts.ui(9.5f), ctx.theme.textMuted);
            Text.draw(g, ctx.tr("modpacks.download_size_note"), detail.x() + 20, detail.y() + 308,
                    Fonts.ui(9), ctx.theme.textMuted);
        } else {
            Text.draw(g, ctx.tr("modpacks.no_versions"), detail.x() + 20, detail.y() + 248,
                    Fonts.ui(9.5f), ctx.theme.warning);
        }
        if (installing) {
            spinnerAt(g, detail.x() + 20, detail.bottom() - 48, 16);
            Text.draw(g, ctx.tr("modpacks.installing"), detail.x() + 44, detail.bottom() - 44,
                    Fonts.ui(9.5f), ctx.theme.accent);
        }
    }

    private void paintOwnedDetail(Graphics2D g) {
        ModpackManager.InstalledPack pack = selectedOwned();
        if (pack == null) {
            emptyState(g, detail, "grid", "modpacks.none_title", "modpacks.none_body");
            return;
        }
        Instance instance = instance(pack.instanceId());
        Text.draw(g, pack.name(), detail.x() + 20, detail.y() + 46, Fonts.semibold(18), ctx.theme.text);
        Text.draw(g, ctx.tr("modpacks.pack_version", pack.version()), detail.x() + 20, detail.y() + 70,
                Fonts.ui(10), ctx.theme.textSecondary);
        pill(g, pack.source().id(), detail.x() + 20, detail.y() + 84, ctx.theme.info);
        pill(g, ctx.tr("modpacks.files_count", pack.files()), detail.x() + 118, detail.y() + 84,
                ctx.theme.accent);
        int y = (int) detail.y() + 126;
        if (instance != null) {
            Text.draw(g, instance.mcVersion + " · " + instance.loader.displayName(), detail.x() + 20, y,
                    Fonts.ui(10.5f), ctx.theme.text);
            String size = Fmt.bytes(app.launchService.installationBytes(instance));
            Text.draw(g, ctx.tr("modpacks.instance_size", size), detail.x() + 20, y + 22,
                    Fonts.ui(9.5f), ctx.theme.textMuted);
            Text.draw(g, ctx.tr("modpacks.path", instance.directory().toString()), detail.x() + 20, y + 44,
                    Fonts.ui(9), ctx.theme.textMuted);
            Text.draw(g, ctx.tr("modpacks.isolated_note"), detail.x() + 20, y + 66, Fonts.ui(9),
                    ctx.theme.textMuted);
        }
    }

    private void importPack() {
        javax.swing.JFileChooser chooser = new javax.swing.JFileChooser();
        chooser.setDialogTitle(ctx.tr("modpacks.import"));
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
                "Modpacks (.mrpack, .zip)", "mrpack", "zip"));
        if (chooser.showOpenDialog(shell) != javax.swing.JFileChooser.APPROVE_OPTION) return;
        Path file = chooser.getSelectedFile().toPath();
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        async(() -> {
            if (name.endsWith(".mrpack")) {
                return app.modpacks.installMrpack(file, null, this::stage);
            }
            return app.modpacks.importCursePack(file, app.curseForge, null, this::stage);
        }, instance -> {
            refreshOwned();
            mode = Mode.INSTALLED;
            selectedPackId = instance.id;
            layout();
            app.toastKey("toast.modpack_installed", null, ToastCenter.Tone.SUCCESS);
        }, failure -> app.toast(ctx.tr("toast.install_failed"), app.friendly(failure),
                ToastCenter.Tone.ERROR));
    }

    private void stage(String stage, int done, int total) {
        // Installation already reports through the global progress when it is a task;
        // pack imports run in this screen, so surface the stage in the header instead.
        app.onEdt(() -> {
            app.taskStageKey = stage;
            app.taskDone = done;
            app.taskTotal = total;
            shell.repaint();
        });
    }

    private void installSelected() {
        if (selected == null || selectedVersion == null) return;
        ModVersion.File file = selectedVersion.primaryFile();
        if (file == null || !file.downloadable()) {
            app.toast(ctx.tr("mods.download_restricted"), selected.pageUrl(), ToastCenter.Tone.WARNING);
            app.openUrl(selected.pageUrl());
            return;
        }
        installing = true;
        layout();
        ModProject project = selected;
        ModVersion version = selectedVersion;
        app.background(() -> {
            Path target = AetherPaths.cache("packs").resolve(project.id() + "-" + version.id() + ".pack");
            DownloadManager.Task task;
            try {
                task = app.downloads.submit(new DownloadManager.Request(file.url(), target,
                        file.hashes(), file.size(), file.filename(), project.title(),
                        DownloadManager.Category.MODPACK)).get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Modpack download interrupted", e);
            } catch (java.util.concurrent.ExecutionException e) {
                throw new IllegalStateException("Modpack download failed: " + e.getCause(), e);
            }
            if (task.state() != DownloadManager.State.COMPLETED) {
                throw new IllegalStateException(task.error());
            }
            if (project.source() == ModSourceId.MODRINTH) {
                Instance instance = app.modpacks.installMrpack(target, project.title(), this::stage,
                        project.id(), version.id());
                return instance;
            }
            return app.modpacks.importCursePack(target, app.curseForge, project.title(), this::stage);
        }).whenComplete((instance, failure) -> app.onEdt(() -> {
            installing = false;
            if (failure != null) {
                app.toast(ctx.tr("toast.install_failed"), app.friendly(failure), ToastCenter.Tone.ERROR);
            } else {
                refreshOwned();
                mode = Mode.INSTALLED;
                selectedPackId = instance.id;
                app.toastKey("toast.modpack_installed", null, ToastCenter.Tone.SUCCESS);
            }
            layout();
        }));
    }

    private void update(ModpackManager.InstalledPack pack) {
        Instance instance = instance(pack.instanceId());
        ModSource source = app.modManager.source(pack.source()).orElse(null);
        if (instance == null || source == null) return;
        async(() -> {
            app.modpacks.update(instance, source, this::stage);
            return true;
        }, ok -> {
            refreshOwned();
            layout();
            app.toastKey("toast.modpack_updated", null, ToastCenter.Tone.SUCCESS);
        }, this::notifyError);
    }

    private void export(Instance instance) {
        async(() -> app.modpacks.exportMrpack(instance), path -> {
            app.toast(ctx.tr("toast.modpack_exported"), path.toString(), ToastCenter.Tone.SUCCESS);
            app.openFolder(path.getParent());
        }, this::notifyError);
    }
}
