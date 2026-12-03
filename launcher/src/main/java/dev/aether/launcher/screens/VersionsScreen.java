package dev.aether.launcher.screens;

import java.awt.Graphics2D;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import dev.aether.compat.CompatibilityMatrix;
import dev.aether.core.instance.Instance;
import dev.aether.core.mc.LoaderType;
import dev.aether.core.util.MinecraftVersion;
import dev.aether.launcher.AetherApp;
import dev.aether.mc.version.JavaRuntime;
import dev.aether.mc.vanilla.MojangService;
import dev.aether.render.Colors;
import dev.aether.render.Fonts;
import dev.aether.render.Icons;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;
import dev.aether.render.Text;
import dev.aether.ui.Dropdown;
import dev.aether.ui.ScrollList;
import dev.aether.ui.TabBar;
import dev.aether.ui.TextButton;

/** Every Mojang release and snapshot, with the loader choice and honest compatibility. */
public final class VersionsScreen extends LauncherScreen {

    private enum Filter { RELEASES, SNAPSHOTS, ALL }

    private Filter filter = Filter.RELEASES;
    private String query = "";
    private String selectedVersion;
    private LoaderType selectedLoader = LoaderType.FABRIC;
    private ScrollList<MojangService.GameVersion> list;
    private TabBar tabs;
    private Dropdown loader;
    private TextButton install;
    private TextButton refresh;
    private boolean loadingManifest;
    private String loadError = "";

    public VersionsScreen(AetherApp app) {
        super(app);
    }

    @Override
    public String id() {
        return "versions";
    }

    @Override
    public String titleKey() {
        return "versions.title";
    }

    @Override
    public String subtitleKey() {
        return "versions.subtitle";
    }

    @Override
    public String icon() {
        return "layers";
    }

    @Override
    public String searchPlaceholderKey() {
        return "versions.search";
    }

    @Override
    public void onShow() {
        if (app.versions().isEmpty() && !loadingManifest) loadManifest();
        layout();
    }

    @Override
    public void onSearch(String text) {
        query = text == null ? "" : text.trim();
        layout();
    }

    private void loadManifest() {
        loadingManifest = true;
        loadError = "";
        async(() -> {
            try {
                return app.refreshVersions().get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Version refresh interrupted", e);
            } catch (java.util.concurrent.ExecutionException e) {
                throw new IllegalStateException(e.getCause() == null ? e.getMessage() : e.getCause().getMessage(),
                        e.getCause());
            }
        }, versions -> {
            loadingManifest = false;
            if (selectedVersion == null && !versions.isEmpty()) selectedVersion = versions.get(0).id();
            layout();
        }, error -> {
            loadingManifest = false;
            loadError = app.friendly(error);
            layout();
        });
    }

    private List<MojangService.GameVersion> filtered() {
        List<MojangService.GameVersion> out = new ArrayList<>();
        for (MojangService.GameVersion version : app.versions()) {
            if (version.old()) continue;
            boolean keep = switch (filter) {
                case RELEASES -> version.release();
                case SNAPSHOTS -> version.snapshot();
                case ALL -> true;
            };
            if (!keep) continue;
            if (!query.isBlank() && !version.id().toLowerCase(java.util.Locale.ROOT)
                    .contains(query.toLowerCase(java.util.Locale.ROOT))) continue;
            out.add(version);
        }
        out.sort((a, b) -> MinecraftVersion.compare(b.id(), a.id()));
        return out;
    }

    @Override
    public void layout() {
        clearWidgets();
        List<MojangService.GameVersion> versions = filtered();
        if (selectedVersion == null || versions.stream().noneMatch(v -> v.id().equals(selectedVersion))) {
            if (!versions.isEmpty()) selectedVersion = versions.get(0).id();
        }
        tabs = new TabBar(List.of(new TabBar.Tab("releases", "versions.releases"),
                new TabBar.Tab("snapshots", "versions.snapshots"),
                new TabBar.Tab("all", "versions.all")),
                filter == Filter.RELEASES ? "releases" : filter == Filter.SNAPSHOTS ? "snapshots" : "all");
        tabs.bounds = new Rect(area.x(), area.y(), 300, 34);
        tabs.onSelect(id -> {
            filter = switch (id) {
                case "snapshots" -> Filter.SNAPSHOTS;
                case "all" -> Filter.ALL;
                default -> Filter.RELEASES;
            };
            layout();
        });
        add(tabs);
        refresh = new TextButton("versions.refresh", TextButton.Variant.GHOST, this::loadManifest).icon("refresh")
                .fontSize(10.5f);
        float rw = refresh.preferredWidth(ctx);
        refresh.bounds = new Rect(area.x() + 312, area.y() + 1, rw, 32);
        add(refresh);
        if (loadingManifest) {
            spinner.visible = true;
        }

        float listW = Math.max(320, area.w() * 0.46f);
        float top = area.y() + 48;
        list = new ScrollList<>(52, this::paintRow).items(versions).gap(5).onClick(version -> {
            selectedVersion = version.id();
            layout();
        });
        list.bounds = new Rect(area.x(), top, listW, area.bottom() - top);
        for (int i = 0; i < versions.size(); i++) if (versions.get(i).id().equals(selectedVersion)) list.select(i);
        add(list);

        Rect detail = new Rect(list.bounds.right() + 16, area.y(), area.w() - listW - 16,
                area.bottom() - area.y());
        loader = new Dropdown(host(), () -> selectedLoader.id(), value -> {
            selectedLoader = LoaderType.byId(value);
            layout();
        }, "versions.loader").options(List.of(
                new Dropdown.Option("vanilla", "Vanilla"),
                new Dropdown.Option("fabric", "Fabric"),
                new Dropdown.Option("quilt", "Quilt"),
                new Dropdown.Option("forge", "Forge"),
                new Dropdown.Option("neoforge", "NeoForge")));
        loader.bounds = new Rect(detail.x() + 22, detail.y() + 168, detail.w() - 44, 38);
        add(loader);
        install = new TextButton("versions.install", TextButton.Variant.PRIMARY, this::install)
                .icon("download").minWidth(150);
        install.bounds = new Rect(detail.x() + 22, detail.bottom() - 54, 170, 38);
        add(install);
    }

    private void paintRow(Graphics2D g, dev.aether.ui.UiContext ctx, MojangService.GameVersion version,
                          Rect row, boolean hovered, boolean selected) {
        Shapes.fillRound(g, row.x(), row.y(), row.w(), row.h(), 11,
                Colors.withAlpha(0xFFFFFFFF, selected ? 26 : hovered ? 16 : 8));
        if (selected) {
            Shapes.strokeRound(g, row.x() + 0.5f, row.y() + 0.5f, row.w() - 1, row.h() - 1, 11, 1,
                    Colors.withAlpha(ctx.theme.accent, 120));
        }
        Shapes.fillRound(g, row.x() + 12, row.y() + 11, 30, 30, 9,
                Colors.withAlpha(version.release() ? ctx.theme.success : ctx.theme.warning, 36));
        Icons.draw(g, version.release() ? "check" : "star", row.x() + 19, row.y() + 18, 16,
                version.release() ? ctx.theme.success : ctx.theme.warning, 1.6f);
        Text.draw(g, version.id(), row.x() + 52, row.y() + 12, Fonts.semibold(11.5f), ctx.theme.text);
        Text.draw(g, version.typeLabel(), row.x() + 52, row.y() + 29, Fonts.ui(8.5f), ctx.theme.textMuted);
        boolean installed = installed(version.id());
        if (installed) {
            Text.draw(g, ctx.tr("versions.installed"), row.right() - 66, row.centerY() - 5, Fonts.ui(9),
                    ctx.theme.success);
        } else if (dev.aether.core.util.MinecraftVersion.isRelease(version.id())) {
            Text.draw(g, ctx.tr("compat.priority"), row.right() - 58, row.centerY() - 5, Fonts.ui(8.5f),
                    ctx.theme.accent);
        }
        String date = date(version.releaseTime());
        if (!date.isBlank()) {
            Text.draw(g, date, row.right() - 58, row.centerY() + 10, Fonts.ui(8), ctx.theme.textMuted);
        }
    }

    private String date(String iso) {
        try {
            return DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault())
                    .format(Instant.parse(iso));
        } catch (RuntimeException e) {
            return "";
        }
    }

    private boolean installed(String version) {
        for (Instance instance : app.instances.all()) if (instance.mcVersion.equals(version)) return true;
        return false;
    }

    private MojangService.GameVersion selectedVersion() {
        for (MojangService.GameVersion version : app.versions()) {
            if (version.id().equals(selectedVersion)) return version;
        }
        return null;
    }

    private void install() {
        MojangService.GameVersion version = selectedVersion();
        if (version == null) return;
        CompatibilityMatrix.Status status = app.compatibility.launcher(version.id(), selectedLoader);
        if (status == CompatibilityMatrix.Status.UNSUPPORTED) {
            app.toastKey("toast.unsupported", null, dev.aether.ui.ToastCenter.Tone.WARNING);
            return;
        }
        try {
            String name = "Minecraft " + version.id()
                    + (selectedLoader == LoaderType.VANILLA ? "" : " " + selectedLoader.displayName());
            Instance instance = app.createInstance(name, version.id(), selectedLoader, "");
            app.installInstance(instance, false, () -> {
                if (shell.screen() instanceof PlayScreen playScreen) playScreen.select(instance.id);
            });
            navigate("play");
            if (shell.screen() instanceof PlayScreen playScreen) playScreen.select(instance.id);
        } catch (RuntimeException e) {
            notifyError(e);
        }
    }

    @Override
    public void paintContent(Graphics2D g) {
        float listW = Math.max(320, area.w() * 0.46f);
        Rect detail = new Rect(area.x() + listW + 16, area.y(), area.w() - listW - 16,
                area.bottom() - area.y());
        ctx.card(g, detail);
        ctx.glow(g, new Rect(detail.x(), detail.y(), detail.w(), 140), 0.22f);
        MojangService.GameVersion version = selectedVersion();
        if (version == null) {
            emptyState(g, detail, "layers", loadingManifest ? "versions.loading_title" : "versions.empty_title",
                    loadError.isBlank() ? "versions.empty_body" : loadError);
            if (loadingManifest) spinnerAt(g, detail.centerX() - 14, detail.centerY() + 40, 28);
            super.paintContent(g);
            return;
        }
        Text.draw(g, version.id(), detail.x() + 22, detail.y() + 22, Fonts.semibold(28), ctx.theme.text);
        pill(g, version.typeLabel(), detail.x() + 22, detail.y() + 58,
                version.release() ? ctx.theme.success : ctx.theme.warning);
        pill(g, ctx.tr("versions.java", JavaRuntime.requiredMajor(version.id())),
                detail.x() + 22 + ctx.width(version.typeLabel(), 9.5f) + 30, detail.y() + 58,
                ctx.theme.info);
        int y = (int) (detail.y() + 100);
        Text.draw(g, ctx.tr("versions.released", date(version.releaseTime())), detail.x() + 22, y, Fonts.ui(10),
                ctx.theme.textSecondary);
        Text.draw(g, ctx.tr("versions.build", version.sha1().isBlank() ? "—"
                        : version.sha1().substring(0, Math.min(12, version.sha1().length()))),
                detail.x() + 22, y + 20, Fonts.ui(10), ctx.theme.textSecondary);
        Text.draw(g, ctx.tr("versions.loader"), detail.x() + 22, y + 52, Fonts.ui(10), ctx.theme.textMuted);
        if (loader != null) loader.visible = true;
        CompatibilityMatrix.Status launcherStatus = app.compatibility.launcher(version.id(), selectedLoader);
        CompatibilityMatrix.Status inGame = app.compatibility.inGame(version.id());
        int sy = y + 226;
        Text.draw(g, ctx.tr("versions.launcher_status", ctx.tr(launcherStatus.i18nKey())),
                detail.x() + 22, sy, Fonts.ui(10), statusColour(launcherStatus));
        Text.draw(g, ctx.tr("versions.ingame_status", ctx.tr(inGame.i18nKey())),
                detail.x() + 22, sy + 20, Fonts.ui(10), statusColour(inGame));
        String note = ctx.tr(launcherStatus == CompatibilityMatrix.Status.INSTALLER
                ? "compat.note.installer" : app.compatibility.get(version.id()).noteKey());
        float ny = sy + 48;
        for (String line : dev.aether.ui.Modals.wrap(ctx, note, detail.w() - 44, 9.5f)) {
            Text.draw(g, line, detail.x() + 22, ny, Fonts.ui(9.5f), ctx.theme.textMuted);
            ny += 15;
        }
        boolean unsupported = launcherStatus == CompatibilityMatrix.Status.UNSUPPORTED;
        if (install != null) {
            install.enabled = !unsupported;
            install.visible = true;
        }
        if (unsupported) {
            Text.draw(g, ctx.tr("versions.unsupported_hint"), detail.x() + 22, detail.bottom() - 74,
                    Fonts.ui(9.5f), ctx.theme.danger);
        }
        if (loadingManifest) spinnerAt(g, detail.right() - 46, detail.y() + 22, 22);
        super.paintContent(g);
    }

    private int statusColour(CompatibilityMatrix.Status status) {
        return switch (status) {
            case VERIFIED -> ctx.theme.success;
            case SUPPORTED -> ctx.theme.info;
            case INSTALLER -> ctx.theme.info;
            case UNVERIFIED -> ctx.theme.warning;
            case UNSUPPORTED -> ctx.theme.danger;
        };
    }
}
