package dev.aether.launcher.screens;

import java.awt.Graphics2D;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import javax.swing.Timer;

import dev.aether.core.instance.Instance;
import dev.aether.core.mc.LoaderType;
import dev.aether.core.util.Fmt;
import dev.aether.launcher.AetherApp;
import dev.aether.mods.InstalledMod;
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
import dev.aether.ui.Dropdown;
import dev.aether.ui.Modals;
import dev.aether.ui.ScrollList;
import dev.aether.ui.TabBar;
import dev.aether.ui.TextButton;
import dev.aether.ui.ToastCenter;

/** Unified Modrinth + CurseForge browser and real installation manager. */
public final class ModsScreen extends LauncherScreen {

    private enum Mode { BROWSE, INSTALLED }

    private Mode mode = Mode.BROWSE;
    private String query = "";
    private int page;
    private ModSourceId sourceFilter;
    private String versionFilter = "";
    private LoaderType loaderFilter;
    private SearchQuery.Sort sort = SearchQuery.Sort.DOWNLOADS;
    private final Timer searchDebounce;
    private boolean searching;
    private boolean installing;

    private List<ModProject> projects = List.of();
    private List<InstalledMod> installed = List.of();
    private ModProject selected;
    private List<ModVersion> versions = List.of();
    private ModVersion selectedVersion;
    private String selectedInstalledId;
    private String targetInstanceId;
    private String detailError = "";

    private ScrollList<ModProject> projectList;
    private ScrollList<InstalledMod> installedList;
    private TabBar tabs;
    private Dropdown target;
    private Dropdown source;
    private Dropdown mcVersion;
    private Dropdown loader;
    private Dropdown sortDrop;
    private Dropdown versionDrop;
    private TextButton install;
    private TextButton pageBack;
    private TextButton pageNext;

    public ModsScreen(AetherApp app) {
        super(app);
        searchDebounce = new Timer(350, event -> {
            page = 0;
            search();
        });
        searchDebounce.setRepeats(false);
        Instance instance = app.instances.selected();
        targetInstanceId = instance == null ? "" : instance.id;
    }

    @Override
    public String id() {
        return "mods";
    }

    @Override
    public String titleKey() {
        return "mods.title";
    }

    @Override
    public String subtitleKey() {
        return "mods.subtitle";
    }

    @Override
    public String icon() {
        return "box";
    }

    @Override
    public String searchPlaceholderKey() {
        return "mods.search";
    }

    @Override
    public void onShow() {
        Instance instance = app.instances.selected();
        if (targetInstanceId == null || app.instances.find(targetInstanceId).isEmpty()) {
            targetInstanceId = instance == null ? "" : instance.id;
        }
        refreshInstalled();
        layout();
        if (mode == Mode.BROWSE && projects.isEmpty() && !searching) search();
    }

    @Override
    public void onSearch(String text) {
        query = text == null ? "" : text.trim();
        if (mode == Mode.INSTALLED) {
            refreshInstalled();
            layout();
            return;
        }
        searchDebounce.restart();
    }

    private Instance instance() {
        return app.instances.find(targetInstanceId).orElse(null);
    }

    private void refreshInstalled() {
        Instance instance = instance();
        installed = instance == null ? List.of() : app.modManager.installed(instance);
    }

    private void search() {
        searchDebounce.stop();
        searching = true;
        detailError = "";
        Set<ModSourceId> sources = sourceFilter == null ? EnumSet.allOf(ModSourceId.class)
                : EnumSet.of(sourceFilter);
        SearchQuery request = new SearchQuery(query, versionFilter,
                loaderFilter == null ? LoaderType.VANILLA : loaderFilter, "", "mod", sort, 20, page * 20);
        async(() -> app.modManager.search(request, sources), result -> {
            searching = false;
            projects = result.hits();
            if (projects.isEmpty()) {
                selected = null;
                versions = List.of();
            } else if (selected == null || projects.stream().noneMatch(p -> p.id().equals(selected.id()))) {
                select(projects.get(0));
            }
            layout();
        }, error -> {
            searching = false;
            detailError = app.friendly(error);
            layout();
        });
    }

    private void select(ModProject project) {
        selected = project;
        selectedVersion = null;
        versions = List.of();
        layout();
        if (project == null) return;
        Instance instance = instance();
        String mc = versionFilter.isBlank() ? instance == null ? "" : instance.mcVersion : versionFilter;
        LoaderType loader = loaderFilter != null ? loaderFilter : instance == null ? null : instance.loader;
        async(() -> {
            ModSource source = app.modManager.source(project.source()).orElse(null);
            if (source == null) return List.<ModVersion>of();
            return source.versions(project.id(), mc, loader);
        }, found -> {
            versions = found;
            if (instance != null) {
                selectedVersion = found.stream().filter(v -> app.modManager.compatibility(instance, v).compatible())
                        .findFirst().orElse(found.isEmpty() ? null : found.get(0));
            } else {
                selectedVersion = found.isEmpty() ? null : found.get(0);
            }
            layout();
        }, error -> {
            detailError = app.friendly(error);
            layout();
        });
    }

    @Override
    public void layout() {
        clearWidgets();
        Instance instance = instance();
        tabs = new TabBar(List.of(new TabBar.Tab("browse", "mods.browse"),
                new TabBar.Tab("installed", "mods.installed")),
                mode == Mode.BROWSE ? "browse" : "installed");
        tabs.bounds = new Rect(area.x(), area.y(), 250, 32);
        tabs.onSelect(id -> {
            mode = id.equals("installed") ? Mode.INSTALLED : Mode.BROWSE;
            page = 0;
            refreshInstalled();
            layout();
            if (mode == Mode.BROWSE && projects.isEmpty()) search();
        });
        add(tabs);

        List<Dropdown.Option> targets = new ArrayList<>();
        targets.add(new Dropdown.Option("", ctx.tr("mods.no_instance")));
        for (Instance entry : app.instances.sorted()) {
            targets.add(new Dropdown.Option(entry.id, entry.displayName()));
        }
        target = new Dropdown(host(), () -> targetInstanceId, value -> {
            targetInstanceId = value;
            refreshInstalled();
            layout();
        }, "mods.target").options(targets);
        target.bounds = new Rect(area.x() + 262, area.y(), 220, 32);
        add(target);

        float listW = Math.max(360, area.w() * 0.53f);
        float top = area.y() + 44;
        Rect listRect = new Rect(area.x(), top, listW, area.bottom() - top);
        if (mode == Mode.BROWSE) buildBrowseFilters(listRect);
        else buildInstalled(listRect);

        Rect detail = new Rect(listRect.right() + 16, top, area.w() - listW - 16, area.bottom() - top);
        this.detail = detail;
        if (mode == Mode.BROWSE) buildBrowseDetail(detail);
        else buildInstalledDetail(detail);
    }

    private Rect detail = Rect.EMPTY;

    private void buildBrowseFilters(Rect listRect) {
        float y = area.y() + 40;
        source = new Dropdown(host(), () -> sourceFilter == null ? "" : sourceFilter.id(), value -> {
            sourceFilter = value.isBlank() ? null : ModSourceId.byId(value);
            page = 0;
            search();
        }, "mods.source").options(List.of(
                new Dropdown.Option("", ctx.tr("mods.source.all")),
                new Dropdown.Option("modrinth", "Modrinth"),
                new Dropdown.Option("curseforge", "CurseForge")));
        source.bounds = new Rect(area.x(), y, 128, 30);
        add(source);
        List<Dropdown.Option> versions = new ArrayList<>();
        versions.add(new Dropdown.Option("", ctx.tr("mods.any_version")));
        for (var version : app.versions()) {
            if (version.release()) versions.add(new Dropdown.Option(version.id(), version.id()));
            if (versions.size() > 70) break;
        }
        if (versions.size() == 1) {
            for (String id : List.of("1.21.11", "1.21.8", "1.21.5", "1.21.1", "1.20.6", "1.20.1", "1.19.2",
                    "1.18.2", "1.16.5", "1.12.2", "1.8.9", "1.7.10")) {
                versions.add(new Dropdown.Option(id, id));
            }
        }
        mcVersion = new Dropdown(host(), () -> versionFilter, value -> {
            versionFilter = value;
            page = 0;
            search();
        }, "mods.version").options(versions);
        mcVersion.bounds = new Rect(area.x() + 136, y, 106, 30);
        add(mcVersion);
        loader = new Dropdown(host(), () -> loaderFilter == null ? "" : loaderFilter.id(), value -> {
            loaderFilter = value.isBlank() ? null : LoaderType.byId(value);
            page = 0;
            search();
        }, "mods.loader").options(List.of(
                new Dropdown.Option("", ctx.tr("mods.any_loader")),
                new Dropdown.Option("fabric", "Fabric"),
                new Dropdown.Option("quilt", "Quilt"),
                new Dropdown.Option("forge", "Forge"),
                new Dropdown.Option("neoforge", "NeoForge")));
        loader.bounds = new Rect(area.x() + 250, y, 100, 30);
        add(loader);
        sortDrop = new Dropdown(host(), () -> sort.name(), value -> {
            sort = SearchQuery.Sort.valueOf(value);
            page = 0;
            search();
        }, "mods.sort").options(List.of(
                new Dropdown.Option("DOWNLOADS", ctx.tr("mods.sort.downloads")),
                new Dropdown.Option("RELEVANCE", ctx.tr("mods.sort.relevance")),
                new Dropdown.Option("NEWEST", ctx.tr("mods.sort.newest")),
                new Dropdown.Option("UPDATED", ctx.tr("mods.sort.updated"))));
        sortDrop.bounds = new Rect(area.x() + 358, y, 118, 30);
        add(sortDrop);

        float listTop = area.y() + 80;
        projectList = new ScrollList<>(76, this::paintProject).items(projects).gap(6)
                .onClick(this::select);
        projectList.bounds = new Rect(area.x(), listTop, listRect.w(), area.bottom() - listTop - 38);
        add(projectList);
        pageBack = new TextButton("mods.previous", TextButton.Variant.GHOST, () -> {
            if (page > 0) {
                page--;
                search();
            }
        }).fontSize(10);
        pageBack.bounds = new Rect(area.x(), area.bottom() - 32, 96, 30);
        pageBack.enabled = page > 0;
        add(pageBack);
        pageNext = new TextButton("mods.next", TextButton.Variant.GHOST, () -> {
            page++;
            search();
        }).fontSize(10);
        pageNext.bounds = new Rect(area.x() + 104, area.bottom() - 32, 80, 30);
        pageNext.enabled = projects.size() >= 20;
        add(pageNext);
    }

    private void buildInstalled(Rect listRect) {
        float y = area.y() + 40;
        float listTop = y;
        installedList = new ScrollList<>(60, this::paintInstalled).items(installed).gap(5)
                .onClick(mod -> {
                    selectedInstalledId = mod.projectId;
                    layout();
                });
        installedList.bounds = new Rect(area.x(), listTop, listRect.w(), area.bottom() - listTop - 38);
        add(installedList);
        TextButton updates = new TextButton("mods.check_updates", TextButton.Variant.SECONDARY,
                this::checkUpdates).icon("refresh").fontSize(10.5f);
        updates.bounds = new Rect(area.x(), area.bottom() - 32, 150, 30);
        add(updates);
        TextButton folder = new TextButton("mods.open_folder", TextButton.Variant.GHOST, () -> {
            Instance instance = instance();
            if (instance != null) app.openFolder(instance.modsDir());
        }).icon("folder").fontSize(10.5f);
        folder.bounds = new Rect(area.x() + 160, area.bottom() - 32, 130, 30);
        add(folder);
        TextButton importFile = new TextButton("mods.import_file", TextButton.Variant.GHOST, this::importFile)
                .icon("upload").fontSize(10.5f);
        importFile.bounds = new Rect(area.x() + 300, area.bottom() - 32, 120, 30);
        add(importFile);
    }

    private void buildBrowseDetail(Rect detail) {
        if (selected == null) return;
        versionDrop = new Dropdown(host(), () -> selectedVersion == null ? "" : selectedVersion.id(),
                value -> {
                    selectedVersion = versions.stream().filter(v -> v.id().equals(value)).findFirst().orElse(null);
                    layout();
                }, "mods.select_version").options(versions.stream()
                .map(v -> new Dropdown.Option(v.id(), v.versionNumber() + " · " + v.channel()))
                .toList());
        versionDrop.bounds = new Rect(detail.x() + 20, detail.bottom() - 96, detail.w() - 40, 34);
        add(versionDrop);
        install = new TextButton("mods.install", TextButton.Variant.PRIMARY, this::installSelected)
                .icon("download").minWidth(130);
        install.bounds = new Rect(detail.x() + 20, detail.bottom() - 52, 160, 36);
        Instance instance = instance();
        ModManager.Check check = instance == null || selectedVersion == null ? null
                : app.modManager.compatibility(instance, selectedVersion);
        install.enabled = !installing && instance != null && selectedVersion != null
                && (check == null || check.compatible());
        add(install);
        TextButton pageButton = new TextButton("mods.project_page", TextButton.Variant.GHOST,
                () -> app.openUrl(selected.pageUrl())).icon("external");
        float pw = pageButton.preferredWidth(ctx);
        pageButton.bounds = new Rect(detail.right() - 20 - pw, detail.bottom() - 52, pw, 36);
        add(pageButton);
    }

    private void buildInstalledDetail(Rect detail) {
        InstalledMod mod = installed.stream().filter(m -> m.projectId.equals(selectedInstalledId))
                .findFirst().orElse(null);
        if (mod == null) return;
        TextButton toggle = new TextButton(mod.enabled ? "mods.disable" : "mods.enable",
                TextButton.Variant.SECONDARY, () -> {
                    Instance instance = instance();
                    if (instance == null) return;
                    try {
                        app.modManager.setEnabled(instance, mod, !mod.enabled);
                        refreshInstalled();
                        layout();
                        app.toastKey(mod.enabled ? "toast.mod_enabled" : "toast.mod_disabled", null,
                                ToastCenter.Tone.SUCCESS);
                    } catch (RuntimeException e) {
                        notifyError(e);
                    }
                }).icon("power");
        toggle.bounds = new Rect(detail.x() + 20, detail.bottom() - 52, 130, 36);
        add(toggle);
        TextButton remove = new TextButton("mods.remove", TextButton.Variant.DANGER, () -> {
            Instance instance = instance();
            if (instance == null) return;
            shell.showModal(Modals.confirm(ctx, "mods.remove", "mods.remove_confirm", "mods.remove", true, () -> {
                app.modManager.remove(instance, mod);
                selectedInstalledId = null;
                refreshInstalled();
                layout();
                app.toastKey("toast.mod_removed", null, ToastCenter.Tone.INFO);
            }));
        }).icon("trash");
        remove.bounds = new Rect(detail.x() + 158, detail.bottom() - 52, 120, 36);
        add(remove);
        TextButton page = new TextButton("mods.project_page", TextButton.Variant.GHOST,
                () -> app.openUrl(mod.pageUrl)).icon("external");
        float pw = page.preferredWidth(ctx);
        page.bounds = new Rect(detail.right() - 20 - pw, detail.bottom() - 52, pw, 36);
        add(page);
    }

    private void paintProject(Graphics2D g, dev.aether.ui.UiContext ctx, ModProject project, Rect row,
                              boolean hovered, boolean selected) {
        Shapes.fillRound(g, row.x(), row.y(), row.w(), row.h(), 12,
                Colors.withAlpha(0xFFFFFFFF, selected ? 26 : hovered ? 15 : 7));
        if (selected) {
            Shapes.strokeRound(g, row.x() + 0.5f, row.y() + 0.5f, row.w() - 1, row.h() - 1, 12, 1,
                    Colors.withAlpha(ctx.theme.accent, 120));
        }
        java.awt.image.BufferedImage icon = project.iconUrl() == null || project.iconUrl().isBlank()
                ? null : app.icons.get(project.iconUrl());
        if (icon != null) {
            g.drawImage(icon, (int) row.x() + 12, (int) row.y() + 12, 48, 48, null);
        } else {
            Shapes.fillRound(g, row.x() + 12, row.y() + 12, 48, 48, 12,
                    Colors.withAlpha(ctx.theme.accent, 38));
            Icons.draw(g, "box", row.x() + 24, row.y() + 24, 24, ctx.theme.accent, 1.6f);
        }
        Text.draw(g, Fmt.truncate(project.title(), 34), row.x() + 72, row.y() + 12, Fonts.semibold(11.5f),
                ctx.theme.text);
        Text.draw(g, project.shortDescription(70), row.x() + 72, row.y() + 30, Fonts.ui(9),
                ctx.theme.textMuted);
        String meta = (project.author().isBlank() ? "" : project.author() + " · ")
                + Fmt.count(project.downloads()) + " · " + project.source().id();
        Text.draw(g, meta, row.x() + 72, row.y() + 48, Fonts.ui(8.5f), ctx.theme.textSecondary);
        Instance instance = instance();
        if (instance != null && !project.loaders().isEmpty()) {
            boolean loaderOk = project.loaders().contains(instance.loader.id());
            boolean versionOk = project.gameVersions().isEmpty()
                    || project.gameVersions().contains(instance.mcVersion);
            String status = !loaderOk ? ctx.tr("mods.incompatible_loader")
                    : !versionOk ? ctx.tr("mods.incompatible_version") : "";
            if (!status.isBlank()) {
                Text.draw(g, status, row.right() - ctx.width(status, 8.5f) - 14, row.y() + 14,
                        Fonts.ui(8.5f), ctx.theme.warning);
            }
        }
        if (project.iconUrl() == null) {
            // no-op
        }
    }

    private void paintInstalled(Graphics2D g, dev.aether.ui.UiContext ctx, InstalledMod mod, Rect row,
                                boolean hovered, boolean selected) {
        Shapes.fillRound(g, row.x(), row.y(), row.w(), row.h(), 12,
                Colors.withAlpha(0xFFFFFFFF, selected ? 26 : hovered ? 15 : 7));
        if (selected) {
            Shapes.strokeRound(g, row.x() + 0.5f, row.y() + 0.5f, row.w() - 1, row.h() - 1, 12, 1,
                    Colors.withAlpha(ctx.theme.accent, 120));
        }
        Shapes.fill(g, Shapes.circle(row.x() + 17, row.y() + 17, 3),
                mod.enabled ? ctx.theme.success : ctx.theme.textMuted);
        Text.draw(g, Fmt.truncate(mod.title, 38), row.x() + 30, row.y() + 12, Fonts.semibold(11),
                ctx.theme.text);
        Text.draw(g, mod.versionNumber + " · " + mod.fileName, row.x() + 30, row.y() + 30, Fonts.ui(8.5f),
                ctx.theme.textMuted);
        Text.draw(g, mod.source.id(), row.right() - ctx.width(mod.source.id(), 8.5f) - 14, row.y() + 14,
                Fonts.ui(8.5f), ctx.theme.textSecondary);
    }

    @Override
    public void paintContent(Graphics2D g) {
        ctx.card(g, detail);
        ctx.glow(g, new Rect(detail.x(), detail.y(), detail.w(), 150), 0.2f);
        if (mode == Mode.BROWSE) paintBrowseDetail(g);
        else paintInstalledDetail(g);
        if (searching || loading) spinnerAt(g, area.right() - 26, area.y() + 6, 18);
        super.paintContent(g);
    }

    private void paintBrowseDetail(Graphics2D g) {
        Instance instance = instance();
        Text.draw(g, ctx.tr("mods.target_instance", instance == null ? "—" : instance.displayName()),
                detail.x() + 20, detail.y() + 18, Fonts.ui(9), ctx.theme.textMuted);
        if (selected == null) {
            emptyState(g, detail, "box", searching ? "mods.searching" : "mods.empty_title",
                    "mods.empty_body");
            if (!detailError.isBlank()) {
                Text.draw(g, Fmt.truncate(detailError, 90), detail.x() + 20, detail.bottom() - 72,
                        Fonts.ui(9), ctx.theme.danger);
            }
            return;
        }
        java.awt.image.BufferedImage icon = selected.iconUrl() == null || selected.iconUrl().isBlank()
                ? null : app.icons.get(selected.iconUrl());
        if (icon != null) {
            g.drawImage(icon, (int) detail.x() + 20, (int) detail.y() + 40, 54, 54, null);
        } else {
            Shapes.fillRound(g, detail.x() + 20, detail.y() + 40, 54, 54, 14,
                    Colors.withAlpha(ctx.theme.accent, 36));
            Icons.draw(g, "box", detail.x() + 35, detail.y() + 55, 24, ctx.theme.accent, 1.7f);
        }
        float textX = detail.x() + 86;
        Text.draw(g, Fmt.truncate(selected.title(), 40), textX, detail.y() + 46, Fonts.semibold(17),
                ctx.theme.text);
        Text.draw(g, (selected.author().isBlank() ? ctx.tr("mods.unknown_author") : selected.author())
                + " · " + selected.source().id() + " · " + Fmt.count(selected.downloads()),
                textX, detail.y() + 68, Fonts.ui(9.5f), ctx.theme.textSecondary);
        String description = Fmt.stripMarkdown(selected.description());
        float y = detail.y() + 112;
        for (String line : Modals.wrap(ctx, description, detail.w() - 40, 10.5f)) {
            if (y > detail.y() + 210) break;
            Text.draw(g, line, detail.x() + 20, y, Fonts.ui(10.5f), ctx.theme.textSecondary);
            y += 17;
        }
        float chipY = Math.min(detail.y() + 216, y + 6);
        float chipX = detail.x() + 20;
        for (String category : selected.categories()) {
            if (chipX > detail.right() - 90) break;
            float width = ctx.width(category, 8.5f) + 14;
            Shapes.fillRound(g, chipX, chipY, width, 18, 9, Colors.withAlpha(ctx.theme.info, 28));
            Text.draw(g, category, chipX + 7, chipY + 5, Fonts.ui(8.5f), ctx.theme.info);
            chipX += width + 5;
        }
        String support = ctx.tr("mods.support_line", selected.gameVersions().isEmpty()
                ? ctx.tr("mods.any_version") : String.join(", ",
                selected.gameVersions().subList(0, Math.min(5, selected.gameVersions().size()))),
                selected.loaders().isEmpty() ? ctx.tr("mods.any_loader")
                        : String.join(", ", selected.loaders()));
        Text.draw(g, support, detail.x() + 20, detail.bottom() - 178, Fonts.ui(9), ctx.theme.textMuted);
        String selectedLabel = versions.isEmpty() ? ctx.tr("mods.no_versions")
                : ctx.tr("mods.file_count", versions.size());
        Text.draw(g, selectedLabel, detail.x() + 20, detail.bottom() - 118, Fonts.ui(9.5f),
                ctx.theme.textSecondary);
        ModManager.Check check = instance == null || selectedVersion == null ? null
                : app.modManager.compatibility(instance, selectedVersion);
        if (check != null && !check.compatible()) {
            Text.draw(g, ctx.tr(check.reason()), detail.x() + 20, detail.bottom() - 74, Fonts.ui(9.5f),
                    ctx.theme.warning);
        } else if (instance != null && instance.loader == LoaderType.VANILLA) {
            Text.draw(g, ctx.tr("mods.requires_loader"), detail.x() + 20, detail.bottom() - 74,
                    Fonts.ui(9.5f), ctx.theme.warning);
        } else if (installing) {
            spinnerAt(g, detail.x() + 20, detail.bottom() - 78, 16);
            Text.draw(g, ctx.tr("mods.installing"), detail.x() + 44, detail.bottom() - 74, Fonts.ui(9.5f),
                    ctx.theme.accent);
        }
    }

    private void paintInstalledDetail(Graphics2D g) {
        InstalledMod mod = installed.stream().filter(m -> m.projectId.equals(selectedInstalledId))
                .findFirst().orElse(null);
        Text.draw(g, ctx.tr("mods.installed_count", installed.size()), detail.x() + 20, detail.y() + 18,
                Fonts.ui(9), ctx.theme.textMuted);
        if (mod == null) {
            emptyState(g, detail, "box", "mods.installed_empty_title", "mods.installed_empty_body");
            return;
        }
        Text.draw(g, Fmt.truncate(mod.title, 44), detail.x() + 20, detail.y() + 46, Fonts.semibold(18),
                ctx.theme.text);
        Text.draw(g, mod.versionNumber + " · " + mod.source.id(), detail.x() + 20, detail.y() + 70,
                Fonts.ui(10), ctx.theme.textSecondary);
        pill(g, ctx.tr(mod.enabled ? "mods.enabled" : "mods.disabled"), detail.x() + 20, detail.y() + 84,
                mod.enabled ? ctx.theme.success : ctx.theme.textMuted);
        Text.draw(g, mod.fileName, detail.x() + 20, detail.y() + 120, Fonts.mono(9), ctx.theme.textMuted);
        Text.draw(g, ctx.tr("mods.installed_at", java.time.Instant.ofEpochMilli(mod.installedAt)
                        .atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()),
                detail.x() + 20, detail.y() + 142, Fonts.ui(9.5f), ctx.theme.textSecondary);
        if (!mod.dependencies.isEmpty()) {
            Text.draw(g, ctx.tr("mods.dependencies", String.join(", ", mod.dependencies)),
                    detail.x() + 20, detail.y() + 166, Fonts.ui(9), ctx.theme.textMuted);
        }
        try {
            java.nio.file.Path file = instance() == null ? null
                    : instance().modsDir().resolve(mod.activeFileName());
            if (file != null && Files.isRegularFile(file)) {
                Text.draw(g, Fmt.bytes(Files.size(file)), detail.x() + 20, detail.y() + 188,
                        Fonts.ui(9), ctx.theme.textMuted);
            }
        } catch (IOException ignored) {
            // metadata remains useful without the size
        }
    }

    private void installSelected() {
        Instance instance = instance();
        if (instance == null || selected == null || selectedVersion == null) return;
        if (instance.loader == LoaderType.VANILLA) {
            app.toast(ctx.tr("mods.requires_loader"), null, ToastCenter.Tone.WARNING);
            return;
        }
        installing = true;
        layout();
        app.background(() -> app.modManager.install(instance, selected, selectedVersion,
                app.config.resolveDependencies)).whenComplete((report, error) -> app.onEdt(() -> {
                    installing = false;
                    if (error != null) {
                        app.toast(ctx.tr("toast.install_failed"), app.friendly(error),
                                ToastCenter.Tone.ERROR);
                    } else {
                        refreshInstalled();
                        String warnings = report.warnings().isEmpty() ? ""
                                : " · " + report.warnings().size() + " " + ctx.tr("mods.warnings");
                        app.toast(ctx.tr("toast.mod_installed"), report.message() + warnings,
                                ToastCenter.Tone.SUCCESS);
                    }
                    layout();
                }));
    }

    private void checkUpdates() {
        Instance instance = instance();
        if (instance == null) return;
        async(() -> app.modManager.updates(instance, app.config.allowBetaVersions), updates -> {
            if (updates.isEmpty()) {
                app.toastKey("mods.up_to_date", null, ToastCenter.Tone.INFO);
            } else {
                shell.showModal(new UpdatesModal(updates));
            }
        }, this::notifyError);
    }

    private void importFile() {
        Instance instance = instance();
        if (instance == null) return;
        javax.swing.JFileChooser chooser = new javax.swing.JFileChooser();
        chooser.setDialogTitle(ctx.tr("mods.import_file"));
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Mod (.jar)", "jar"));
        if (chooser.showOpenDialog(shell) != javax.swing.JFileChooser.APPROVE_OPTION) return;
        java.nio.file.Path source = chooser.getSelectedFile().toPath();
        async(() -> {
            try {
                java.nio.file.Path target = instance.modsDir().resolve(source.getFileName().toString());
                Files.createDirectories(instance.modsDir());
                Files.copy(source, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                return target;
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }, path -> {
            refreshInstalled();
            layout();
            app.toastKey("toast.mod_imported", null, ToastCenter.Tone.SUCCESS);
        }, this::notifyError);
    }

    /** Lists available updates and installs them through the same verified pipeline. */
    private final class UpdatesModal extends dev.aether.ui.Modal {
        private final List<ModManager.UpdateInfo> updates;
        private final ScrollList<ModManager.UpdateInfo> list;
        private final TextButton updateAll;
        private final TextButton close;
        private boolean working;

        UpdatesModal(List<ModManager.UpdateInfo> updates) {
            super("mods.updates_title");
            this.updates = new ArrayList<>(updates);
            list = new ScrollList<>(56, (java.awt.Graphics2D g, dev.aether.ui.UiContext ctx,
                                           ModManager.UpdateInfo info, Rect row, boolean hovered,
                                           boolean selected) -> {
                Shapes.fillRound(g, row.x(), row.y(), row.w(), row.h(), 10,
                        Colors.withAlpha(0xFFFFFFFF, hovered ? 16 : 8));
                Text.draw(g, Fmt.truncate(info.installed().title, 34), row.x() + 12, row.y() + 10,
                        Fonts.semibold(10.5f), ctx.theme.text);
                Text.draw(g, info.installed().versionNumber + " → " + info.latest().versionNumber(),
                        row.x() + 12, row.y() + 28, Fonts.ui(9), ctx.theme.success);
            }).items(this.updates).gap(4);
            list.bounds = new Rect(0, 0, 100, 280);
            add(list);
            updateAll = new TextButton("mods.update_all", TextButton.Variant.PRIMARY, this::updateAll)
                    .icon("download").minWidth(130);
            close = new TextButton("common.close", this::requestClose);
            add(updateAll, close);
        }

        private void updateAll() {
            if (working) return;
            Instance instance = instance();
            if (instance == null) return;
            working = true;
            List<ModManager.UpdateInfo> todo = new ArrayList<>(updates);
            app.background(() -> {
                int ok = 0;
                List<String> problems = new ArrayList<>();
                for (ModManager.UpdateInfo info : todo) {
                    try {
                        ModSource source = app.modManager.source(info.installed().source).orElse(null);
                        if (source == null) continue;
                        ModProject project = source.project(info.installed().projectId);
                        app.modManager.install(instance, project, info.latest(), true);
                        ok++;
                    } catch (RuntimeException e) {
                        problems.add(info.installed().title + ": " + e.getMessage());
                    }
                }
                return new Object[]{ok, problems};
            }).whenComplete((result, error) -> app.onEdt(() -> {
                working = false;
                if (error != null) {
                    app.toast(ctx.tr("common.error"), app.friendly(error), ToastCenter.Tone.ERROR);
                } else {
                    @SuppressWarnings("unchecked")
                    List<String> problems = (List<String>) ((Object[]) result)[1];
                    app.toast(ctx.tr("mods.updates_installed", (Integer) ((Object[]) result)[0]),
                            problems.isEmpty() ? "" : problems.size() + " " + ctx.tr("mods.warnings"),
                            problems.isEmpty() ? ToastCenter.Tone.SUCCESS : ToastCenter.Tone.WARNING);
                }
                refreshInstalled();
                layout();
                requestClose();
            }));
        }

        @Override
        protected float preferredWidth() {
            return 540;
        }

        @Override
        protected float preferredHeight() {
            return 420;
        }

        @Override
        protected void layoutContent(Rect content) {
            list.bounds = new Rect(content.x(), content.y(), content.w(), content.h() - 50);
            close.bounds = new Rect(content.right() - 96, content.bottom() - 34, 96, 34);
            updateAll.bounds = new Rect(content.x(), content.bottom() - 34, 150, 34);
        }

        @Override
        protected void paintContent(Graphics2D g, dev.aether.ui.UiContext ctx, Rect content) {
            // title is painted by the modal
        }
    }
}
