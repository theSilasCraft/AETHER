package dev.aether.launcher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javax.swing.SwingUtilities;

import dev.aether.auth.AccountStore;
import dev.aether.auth.MicrosoftAuth;
import dev.aether.compat.CompatibilityMatrix;
import dev.aether.config.AppConfig;
import dev.aether.config.ConfigStore;
import dev.aether.core.AetherPaths;
import dev.aether.core.Log;
import dev.aether.core.EventBus;
import dev.aether.core.instance.Instance;
import dev.aether.core.instance.InstanceStore;
import dev.aether.core.json.Json;
import dev.aether.core.json.JsonFile;
import dev.aether.core.mc.LoaderType;
import dev.aether.core.module.ModuleRegistry;
import dev.aether.cosmetics.Cosmetics;
import dev.aether.download.DownloadManager;
import dev.aether.friends.FriendsApi;
import dev.aether.friends.FriendsStore;
import dev.aether.glass.GlassQuality;
import dev.aether.glass.GlassRenderer;
import dev.aether.hud.HudLayout;
import dev.aether.hud.WaypointStore;
import dev.aether.i18n.Localizer;
import dev.aether.mc.version.JavaRuntime;
import dev.aether.mc.vanilla.GameLauncher;
import dev.aether.mc.vanilla.InstallException;
import dev.aether.mc.vanilla.MojangService;
import dev.aether.mc.vanilla.VanillaInstaller;
import dev.aether.modpacks.ModpackManager;
import dev.aether.mods.ModManager;
import dev.aether.mods.curseforge.CurseForgeSource;
import dev.aether.mods.modrinth.ModrinthSource;
import dev.aether.modules.Modules;
import dev.aether.net.Http;
import dev.aether.net.UpdateChecker;
import dev.aether.profiles.Profile;
import dev.aether.profiles.ProfileManager;
import dev.aether.render.Background;
import dev.aether.render.Colors;
import dev.aether.social.SocialService;
import dev.aether.ui.ImageCache;
import dev.aether.ui.ToastCenter;
import dev.aether.ui.UiContext;

/**
 * The running launcher: every store and service is created once and shared by the screens.
 * Long operations always run on a worker thread; Swing mutations are marshalled to the EDT.
 */
public final class AetherApp {

    public final ConfigStore configStore;
    public final AppConfig config;
    public final Localizer loc;
    public final Http http;
    public final ModuleRegistry modules;
    public final ModuleStatePersistence moduleState;
    public final HudLayout hud;
    public final DownloadManager downloads;
    public final MojangService mojang;
    public final VanillaInstaller installer;
    public final GameLauncher gameLauncher = new GameLauncher();
    public final InstanceStore instances;
    public final ModManager modManager;
    public final ModrinthSource modrinth;
    public final CurseForgeSource curseForge;
    public final ModpackManager modpacks;
    public final ProfileManager profiles;
    public final AccountStore accounts;
    public final MicrosoftAuth auth;
    public final FriendsStore friends;
    public final FriendsApi friendsApi;
    public final SocialService social;
    public final Cosmetics cosmetics;
    public final CompatibilityMatrix compatibility;
    public final GlassRenderer glass = new GlassRenderer();
    public final Background background = new Background();
    public final UiContext ui;
    public final ImageCache icons;
    public final ToastCenter toasts = new ToastCenter();
    public final EventBus events = new EventBus();
    public final PreviewSimulation simulation;
    public final WaypointStore waypoints;
    public final PreviewScene preview;
    public final LaunchService launchService;
    public final List<String> console = new CopyOnWriteArrayList<>();
    public final AtomicReference<GameLauncher.GameProcess> runningGame = new AtomicReference<>();

    public volatile boolean taskRunning;
    public volatile String taskStageKey = "";
    public volatile int taskDone;
    public volatile int taskTotal;
    public volatile String taskError = "";
    public volatile String taskTitle = "";

    private final ExecutorService worker = Executors.newFixedThreadPool(5, runnable -> {
        Thread thread = new Thread(runnable, "aether-worker");
        thread.setDaemon(true);
        return thread;
    });
    private volatile List<JavaRuntime.Runtime> javaRuntimes = List.of();
    private volatile List<MojangService.GameVersion> versionCache = List.of();

    public AppWindow window;
    private boolean shuttingDown;

    public AetherApp() {
        AetherPaths.config();
        configStore = new ConfigStore();
        config = configStore.config();
        loc = new Localizer();
        loc.setLanguage(config.language);
        http = new Http(config.modrinthUserAgent, config.downloadRetries);
        instances = new InstanceStore();
        modules = Modules.createRegistry();
        hud = HudLayout.defaults(modules);
        moduleState = new ModuleStatePersistence(modules, hud, this::modulesFile, this::hudFile,
                error -> onEdt(() -> toast(loc.tr("common.error"), friendly(error),
                        ToastCenter.Tone.ERROR)));
        loadModuleState();
        downloads = new DownloadManager(http, config.downloadConcurrency, config.downloadRetries);
        mojang = new MojangService(http);
        installer = new VanillaInstaller(mojang, downloads);
        modManager = new ModManager(downloads);
        modrinth = new ModrinthSource(http);
        curseForge = new CurseForgeSource(http, () -> config.curseForgeApiKey);
        modManager.register(modrinth);
        modManager.register(curseForge);
        modpacks = new ModpackManager(instances, downloads);
        profiles = new ProfileManager();
        accounts = new AccountStore();
        if (config.selectedAccount != null && !config.selectedAccount.isBlank()) {
            accounts.select(config.selectedAccount);
        }
        auth = new MicrosoftAuth(http);
        friends = new FriendsStore();
        friendsApi = new FriendsApi(http, () -> config.friendBackendUrl, () -> config.friendBackendToken);
        social = new SocialService(http, () -> config.friendBackendUrl, () -> config.friendBackendToken);
        cosmetics = new Cosmetics();
        toasts.style = cosmetics.equipped(Cosmetics.Type.NOTIFICATION);
        if (toasts.style != null && toasts.style.startsWith("notification_")) {
            toasts.style = toasts.style.substring("notification_".length());
        }
        if (toasts.style == null || toasts.style.isBlank()) toasts.style = "slide";
        compatibility = new CompatibilityMatrix();
        ui = new UiContext(config.theme(), config.glass, glass, loc, config);
        icons = new ImageCache(http);
        simulation = new PreviewSimulation(loc);
        simulation.state().translator = loc::tr;
        simulation.state().accountName = accounts.selected() == null ? config.offlineName
                : accounts.selected().name;
        waypoints = new WaypointStore(this::waypointsFile);
        refreshWaypoints();
        preview = new PreviewScene(this);
        launchService = new LaunchService(this);
        wirePersistence();
        refreshJava();
        loadVersions();
        installShutdownHook();
    }

    public void start() {
        window = new AppWindow(this);
        window.setVisible(true);
        window.afterShow();
        if (config.autoUpdateCheck && config.updateEndpoint != null && !config.updateEndpoint.isBlank()) {
            checkForUpdates(false);
        }
    }

    /** Checks the optional update feed; manual checks always report their result. */
    public void checkForUpdates(boolean manual) {
        String endpoint = config.updateEndpoint == null ? "" : config.updateEndpoint.trim();
        if (endpoint.isBlank()) {
            if (manual) toastKey("update.not_configured", "update.not_configured_body",
                    ToastCenter.Tone.WARNING);
            return;
        }
        background(() -> UpdateChecker.check(http, endpoint, UpdateChecker.CURRENT_VERSION))
                .whenComplete((release, error) -> {
                    if (error != null) {
                        Throwable cause = error.getCause() == null ? error : error.getCause();
                        Log.warn("Update check failed: " + cause.getMessage());
                        onEdt(() -> toast(loc.tr("update.failed"), friendly(cause), ToastCenter.Tone.ERROR));
                        return;
                    }
                    if (release.isEmpty()) {
                        if (manual) onEdt(() -> toastKey("update.current",
                                "update.current_body", ToastCenter.Tone.SUCCESS));
                        return;
                    }
                    UpdateChecker.Release available = release.get();
                    onEdt(() -> {
                        String body = available.notes().isBlank()
                                ? loc.tr("update.available_body", available.version(),
                                        UpdateChecker.CURRENT_VERSION)
                                : available.notes();
                        ToastCenter.Toast toast = toasts.add(loc.tr("update.available"), body,
                                ToastCenter.Tone.INFO,
                                Math.max(1, config.notificationDuration) * 1000L);
                        if (!available.url().isBlank()) {
                            toast.action(loc.tr("update.open"), () -> openUri(available.url()));
                        }
                    });
                });
    }

    /** Reloads the preview's waypoint list after the user edits their own waypoints. */
    public void refreshWaypoints() {
        var state = simulation.state();
        state.waypoints.clear();
        state.waypoints.addAll(waypoints.all());
        if (window != null) window.repaint();
    }

    private void openUri(String uri) {
        try {
            if (!uri.startsWith("https://")) return;
            if (java.awt.Desktop.isDesktopSupported()) {
                java.awt.Desktop.getDesktop().browse(java.net.URI.create(uri));
            }
        } catch (Exception e) {
            Log.warn("Could not open update page: " + e.getMessage());
        }
    }

    /* ------------------------------------------------------------------ persistence */

    private void wirePersistence() {
        loc.onChange(language -> {
            config.language = language;
            configStore.saveSoon();
            simulation.setTranslator(loc);
            if (window != null) window.localeChanged();
        });
        // ModuleStatePersistence owns the module listener and suppresses saves while loading.
        downloads.addListener(task -> {
            if (window != null) window.repaint();
        });
    }

    private Path modulesFile() {
        Instance selected = instances == null ? null : instances.selected();
        return selected == null ? AetherPaths.config().resolve("modules.json")
                : selected.directory().resolve("aether-modules.json");
    }

    private Path hudFile() {
        Instance selected = instances == null ? null : instances.selected();
        return selected == null ? AetherPaths.config().resolve("hud.json")
                : selected.directory().resolve("aether-hud.json");
    }

    private Path waypointsFile() {
        Instance selected = instances == null ? null : instances.selected();
        return selected == null ? AetherPaths.config().resolve("waypoints.json")
                : selected.directory().resolve("aether-waypoints.json");
    }

    private void loadModuleState() {
        moduleState.load();
    }

    /** Saves the current installation, then loads the selected installation's state. */
    private void loadSelectedInstanceState() {
        loadModuleState();
        waypoints.reload();
        refreshWaypoints();
        if (window != null) window.localeChanged();
    }

    /** Selects an installation and loads its independent module/HUD state. */
    public void selectInstance(String id) {
        if (instances.find(id).isEmpty()) return;
        moduleState.save();
        instances.select(id);
        loadSelectedInstanceState();
    }

    public void saveModules() {
        moduleState.save();
    }

    public void saveHud() {
        moduleState.save();
    }

    public void saveAll() {
        configStore.saveNow();
        moduleState.save();
    }

    private void installShutdownHook() {
        Runtime.getRuntime().addShutdownHook(new Thread(this::shutdown, "aether-shutdown"));
    }

    public void shutdown() {
        if (shuttingDown) return;
        shuttingDown = true;
        try {
            downloads.cancelAll();
            downloads.close();
        } catch (RuntimeException ignored) {
            // best effort
        }
        config.selectedAccount = accounts.selected() == null ? "" : accounts.selected().id;
        config.lastSection = window == null ? config.lastSection : window.currentScreenId();
        configStore.saveNow();
        moduleState.save();
        icons.shutdown();
        worker.shutdownNow();
    }

    /* --------------------------------------------------------------------- actions */

    public <T> CompletableFuture<T> background(Supplier<T> supplier) {
        return CompletableFuture.supplyAsync(supplier, worker);
    }

    public void onEdt(Runnable runnable) {
        if (SwingUtilities.isEventDispatchThread()) runnable.run();
        else SwingUtilities.invokeLater(runnable);
    }

    public void toast(String title, String body, ToastCenter.Tone tone) {
        if (!config.notificationsEnabled) return;
        onEdt(() -> toasts.add(title, body, tone));
    }

    public void toastKey(String titleKey, String bodyKey, ToastCenter.Tone tone) {
        int seconds = Math.max(1, config.notificationDuration);
        String title = loc.tr(titleKey);
        String body = bodyKey == null ? "" : loc.tr(bodyKey);
        if (config.notificationsEnabled) {
            onEdt(() -> toasts.add(title, body, tone, seconds * 1000L));
        }
    }

    public Instance createInstance(String name, String mcVersion, LoaderType loader, String loaderVersion) {
        if (mcVersion == null || mcVersion.isBlank()) {
            throw new IllegalArgumentException(loc.tr("instance.version_required"));
        }
        moduleState.save();
        Instance instance = instances.create(name, mcVersion.trim(), loader, loaderVersion);
        instance.memoryMb = config.defaultMemoryMb;
        instances.update(instance);
        loadSelectedInstanceState();
        toastKey("toast.instance_created", null, ToastCenter.Tone.SUCCESS);
        return instance;
    }

    /** Duplicates an installation and loads the copy's own (copied) state. */
    public Instance duplicateInstance(Instance source, String name) {
        Instance copy = instances.duplicate(source, name);
        loadSelectedInstanceState();
        return copy;
    }

    /**
     * Deletes or archives an installation. If it was selected, the next installation's
     * state is loaded without ever writing the removed installation's state into it.
     */
    public boolean deleteInstance(String id, boolean archiveFiles) {
        boolean selected = id.equals(instances.selectedId());
        boolean removed = instances.delete(id, archiveFiles);
        if (removed && selected) loadSelectedInstanceState();
        return removed;
    }

    public void installInstance(Instance instance, boolean repair, Runnable onDone) {
        if (taskRunning) {
            toastKey("toast.busy", null, ToastCenter.Tone.WARNING);
            return;
        }
        taskRunning = true;
        taskError = "";
        taskTitle = loc.tr("launch.installing") + " · " + instance.displayName();
        taskStageKey = "launch.preparing";
        taskDone = 0;
        taskTotal = 0;
        background(() -> {
            try {
                launchService.install(instance, repair, this::stage);
                onEdt(() -> {
                    toastKey(repair ? "toast.repaired" : "toast.installed", null, ToastCenter.Tone.SUCCESS);
                    if (onDone != null) onDone.run();
                });
                return true;
            } catch (Throwable e) {
                taskError = friendly(e);
                Log.error("Installation failed for " + instance.id, e);
                onEdt(() -> toastKey("toast.install_failed", null, ToastCenter.Tone.ERROR));
                return false;
            } finally {
                taskRunning = false;
            }
        });
    }

    public void launch(Instance instance) {
        if (taskRunning) {
            toastKey("toast.busy", null, ToastCenter.Tone.WARNING);
            return;
        }
        GameLauncher.GameProcess current = runningGame.get();
        if (current != null && current.isRunning()) {
            toastKey("toast.game_running", null, ToastCenter.Tone.WARNING);
            return;
        }
        taskRunning = true;
        taskError = "";
        taskTitle = loc.tr("launch.launching") + " · " + instance.displayName();
        taskStageKey = "launch.preparing";
        taskDone = 0;
        taskTotal = 0;
        console.clear();
        console.add("[" + java.time.LocalTime.now().withNano(0) + "] " + loc.tr("launch.preparing"));
        boolean online = accounts.selected() != null;
        background(() -> {
            try {
                launchService.install(instance, false, this::stage);
                stage("launch.starting", 0, 1);
                GameLauncher.GameProcess process = launchService.start(instance,
                        line -> {
                            console.add(line);
                            while (console.size() > 1200) console.remove(0);
                        },
                        code -> {
                            runningGame.set(null);
                            onEdt(() -> {
                                console.add("[" + java.time.LocalTime.now().withNano(0) + "] "
                                        + loc.tr("launch.exited", code));
                                toastKey(code == 0 ? "toast.game_closed" : "toast.game_crashed", null,
                                        code == 0 ? ToastCenter.Tone.INFO : ToastCenter.Tone.ERROR);
                                if (window != null) window.repaint();
                            });
                        });
                runningGame.set(process);
                onEdt(() -> {
                    toastKey(online ? "toast.launched" : "toast.launched_offline", null,
                            online ? ToastCenter.Tone.SUCCESS : ToastCenter.Tone.WARNING);
                    if (config.closeLauncherOnGameStart && window != null) window.setVisible(false);
                    if (window != null) window.repaint();
                });
                return true;
            } catch (Throwable e) {
                taskError = friendly(e);
                console.add("[" + java.time.LocalTime.now().withNano(0) + "] ERROR: " + friendly(e));
                Log.error("Launch failed for " + instance.id, e);
                onEdt(() -> {
                    toastKey("toast.launch_failed", null, ToastCenter.Tone.ERROR);
                    if (window != null) window.showError(loc.tr("launch.failed_title"), friendly(e));
                });
                return false;
            } finally {
                taskRunning = false;
                taskStageKey = "";
            }
        });
    }

    private void stage(String key, int done, int total) {
        taskStageKey = key;
        taskDone = done;
        taskTotal = total;
        if (window != null) window.repaint();
    }

    public void stopGame() {
        GameLauncher.GameProcess process = runningGame.get();
        if (process != null && process.isRunning()) process.stop();
    }

    public String friendly(Throwable e) {
        String message = e == null ? "" : e.getMessage();
        if (message == null) message = "";
        Log.warn("Operation failed: " + (message.isBlank() ? e.getClass().getSimpleName() : message));
        if (e instanceof MicrosoftAuth.AuthException auth) {
            String mapped = authError(auth.code());
            if (mapped != null) return mapped;
        }
        if (message.contains("requires Java") || message.contains("No Java")) {
            return loc.tr("error.java_required");
        }
        if (message.contains("Microsoft session")) return loc.tr("error.session_expired");
        if (message.contains("restricts direct downloads")) return loc.tr("error.download_restricted");
        if (message.contains("Checksum")) return loc.tr("error.checksum");
        if (message.contains("Network") || message.contains("HTTP ") || message.contains("timed out")) {
            return loc.tr("error.network");
        }
        if (message.contains("not managed by a pack")) return loc.tr("error.pack_not_managed");
        if (message.contains("already up to date")) return loc.tr("error.pack_up_to_date");
        if (message.contains("Incompatible with this instance")) return loc.tr("error.incompatible");
        if (message.contains("no mod loader")) return loc.tr("error.loader_required");
        if (message.contains("build exists") || message.contains("published build")) {
            return loc.tr("error.loader_unavailable");
        }
        if (message.contains("Download failed") || message.contains("Could not download")
                || message.contains("download failed")) {
            return loc.tr("error.download_failed");
        }
        if (message.contains("missing") || message.contains("not found")) return loc.tr("error.files_missing");
        if (message.isBlank()) return loc.tr("error.unexpected");
        return loc.tr("error.unexpected");
    }

    private String authError(String code) {
        return switch (code == null ? "" : code) {
            case "no_game" -> loc.tr("error.auth_no_game");
            case "no_xbox_account" -> loc.tr("error.auth_no_xbox");
            case "xsts_child" -> loc.tr("error.auth_child");
            case "xsts_region" -> loc.tr("error.auth_region");
            case "xsts_adult" -> loc.tr("error.auth_adult");
            case "xsts_denied" -> loc.tr("error.auth_xsts");
            case "xsts_failed" -> loc.tr("error.auth_xsts_unavailable");
            case "xbl_failed" -> loc.tr("error.auth_xbl");
            case "expired_token" -> loc.tr("error.auth_expired");
            case "access_denied" -> loc.tr("error.auth_denied");
            case "invalid_client", "invalid_client_id", "missing_client_id" -> loc.tr("error.auth_client");
            case "mc_not_approved" -> loc.tr("error.auth_app_unapproved");
            case "mc_login_failed" -> loc.tr("error.auth_mc");
            case "profile_failed" -> loc.tr("error.auth_profile");
            case "refresh_failed" -> loc.tr("error.auth_refresh");
            case "token_error", "request_failed", "invalid_response" -> loc.tr("error.auth_service");
            default -> null;
        };
    }

    /* ------------------------------------------------------------------- appearance */

    public void applyAppearance() {
        ui.theme = config.theme();
        ui.glassStyle = config.glass;
        config.glass.quality = config.glassQuality;
        configStore.saveSoon();
        if (window != null) {
            window.appearanceChanged();
            window.repaint();
        }
    }

    public void setLanguage(Localizer.Language language) {
        config.language = language;
        loc.setLanguage(language);
        configStore.saveSoon();
    }

    public void applyTheme(String themeId) {
        config.themeId = themeId;
        applyAppearance();
    }

    public void setAccent(int argb) {
        config.accent = argb;
        applyAppearance();
    }

    public void setGlassQuality(GlassQuality quality) {
        config.glassQuality = quality;
        config.glass.quality = quality;
        applyAppearance();
    }

    /* --------------------------------------------------------------------- profiles */

    public Profile captureProfile(Profile profile) {
        profile.language = config.language.code();
        profile.theme = config.theme().write();
        profile.glass = config.glass.write();
        profile.modules = modules.save();
        profile.hud = hud.write();
        profile.interfacePrefs = Json.object()
                .put("uiScale", config.uiScale)
                .put("reducedMotion", config.reducedMotion)
                .put("highContrast", config.highContrast)
                .put("animations", config.animations)
                .put("uiFpsCap", config.uiFpsCap)
                .put("notificationPosition", config.notificationPosition);
        profile.performance = Json.object()
                .put("renderDistance", config.gameRenderDistance)
                .put("simulationDistance", config.gameSimulationDistance)
                .put("maxFramerate", config.gameMaxFramerate)
                .put("vsync", config.gameVsync)
                .put("graphics", config.gameGraphics)
                .put("guiScale", config.gameGuiScale)
                .put("fov", config.gameFov)
                .put("glassQuality", config.glassQuality.id());
        Json files = Json.array();
        Instance selected = instances.selected();
        if (selected != null) {
            for (dev.aether.mods.InstalledMod mod : new dev.aether.mods.ModMetadataStore(selected).all()) {
                files.add(mod.write());
            }
        }
        profile.mods = Json.object().put("instance", instances.selectedId()).put("files", files);
        profiles.save(profile);
        return profile;
    }

    public void applyProfile(Profile profile) {
        if (profile == null) return;
        config.language = Localizer.Language.byCode(profile.language);
        loc.setLanguage(config.language);
        Json theme = profile.theme;
        if (theme.isObject() && theme.size() > 0) {
            config.themeId = theme.get("theme").asString(config.themeId);
            config.accent = Colors.parse(theme.get("accent").asString(""), config.accent);
            config.radius = theme.get("radius").asFloat(config.radius);
            config.density = theme.get("density").asFloat(config.density);
        }
        Json glassJson = profile.glass;
        if (glassJson.isObject() && glassJson.size() > 0) {
            config.glass.read(glassJson);
            config.glassQuality = dev.aether.glass.GlassQuality.byId(
                    glassJson.get("quality").asString(config.glassQuality.id()));
            config.glass.quality = config.glassQuality;
        }
        Json ui = profile.interfacePrefs;
        if (ui.isObject() && ui.size() > 0) {
            config.uiScale = Math.max(0.8f, Math.min(1.3f, ui.get("uiScale").asFloat(config.uiScale)));
            config.reducedMotion = ui.get("reducedMotion").asBoolean(config.reducedMotion);
            config.highContrast = ui.get("highContrast").asBoolean(config.highContrast);
            config.animations = ui.get("animations").asBoolean(config.animations);
            config.uiFpsCap = Math.max(30, Math.min(144, ui.get("uiFpsCap").asInt(config.uiFpsCap)));
        }
        Json performance = profile.performance;
        if (performance.isObject() && performance.size() > 0) {
            config.gameRenderDistance = performance.get("renderDistance").asInt(config.gameRenderDistance);
            config.gameSimulationDistance = performance.get("simulationDistance")
                    .asInt(config.gameSimulationDistance);
            config.gameMaxFramerate = performance.get("maxFramerate").asInt(config.gameMaxFramerate);
            config.gameVsync = performance.get("vsync").asBoolean(config.gameVsync);
            config.gameGraphics = performance.get("graphics").asString(config.gameGraphics);
            config.gameGuiScale = performance.get("guiScale").asInt(config.gameGuiScale);
            config.gameFov = performance.get("fov").asInt(config.gameFov);
            config.glassQuality = GlassQuality.byId(performance.get("glassQuality").asString(
                    config.glassQuality.id()));
            config.glass.quality = config.glassQuality;
        }
        if (profile.modules.isObject() && profile.modules.size() > 0) modules.load(profile.modules);
        if (profile.hud.isObject() && profile.hud.size() > 0) hud.read(profile.hud);
        applyProfileModState(profile);
        applyAppearance();
        saveModules();
        saveHud();
        configStore.saveSoon();
        if (window != null) window.localeChanged();
        toastKey("toast.profile_applied", null, ToastCenter.Tone.SUCCESS);
    }

    /** Re-applies the captured enabled/disabled state only to the matching instance. */
    private void applyProfileModState(Profile profile) {
        Json mods = profile.mods;
        if (!mods.isObject() || mods.size() == 0) return;
        String capturedInstance = mods.get("instance").asString("");
        Instance selected = instances.selected();
        if (selected == null || !selected.id.equals(capturedInstance)) return;
        Json files = mods.get("files");
        if (!files.isArray()) return;
        for (Json entry : files.values()) {
            String projectId = entry.get("projectId").asString("");
            if (projectId.isBlank()) continue;
            dev.aether.mods.ModMetadataStore store = new dev.aether.mods.ModMetadataStore(selected);
            store.byProject(projectId).ifPresent(mod -> {
                boolean enabled = entry.get("enabled").asBoolean(mod.enabled);
                if (mod.enabled != enabled) modManager.setEnabled(selected, mod, enabled);
            });
        }
    }

    /* ------------------------------------------------------------------- data loads */

    public void loadVersions() {
        background(() -> {
            try {
                List<MojangService.GameVersion> versions = mojang.versions(false);
                versionCache = versions;
                return versions;
            } catch (RuntimeException e) {
                Log.warn("Version manifest unavailable: " + e.getMessage());
                return List.<MojangService.GameVersion>of();
            }
        });
    }

    public List<MojangService.GameVersion> versions() {
        return versionCache;
    }

    public CompletableFuture<List<MojangService.GameVersion>> refreshVersions() {
        return background(() -> {
            List<MojangService.GameVersion> versions = mojang.versions(true);
            versionCache = versions;
            return versions;
        });
    }

    public void refreshJava() {
        background(() -> {
            try {
                javaRuntimes = JavaRuntime.discover();
            } catch (RuntimeException e) {
                Log.warn("Java discovery failed: " + e.getMessage());
            }
            return javaRuntimes;
        });
    }

    public List<JavaRuntime.Runtime> javaRuntimes() {
        return javaRuntimes;
    }

    public List<JavaRuntime.Runtime> ensureJavaRuntimes() {
        List<JavaRuntime.Runtime> current = javaRuntimes;
        if (!current.isEmpty()) return current;
        synchronized (this) {
            if (javaRuntimes.isEmpty()) {
                try {
                    javaRuntimes = JavaRuntime.discover();
                } catch (RuntimeException e) {
                    Log.warn("Java discovery failed: " + e.getMessage());
                }
            }
            return javaRuntimes;
        }
    }

    public String selectedAccountName() {
        AccountStore.Account account = accounts.selected();
        if (account == null) return config.offlineName;
        if (account.expired()) return account.name + " · " + loc.tr("account.expired_short");
        return account.name;
    }

    public List<String> consoleLines() {
        return List.copyOf(console);
    }

    /** The client ID used for sign-in: configured override, environment override or built-in. */
    public String microsoftClientId() {
        return MicrosoftAuth.effectiveClientId(config.microsoftClientId);
    }

    public boolean usesBuiltInMicrosoftClientId() {
        return MicrosoftAuth.builtInClientId().equals(microsoftClientId());
    }

    /** Opens an http(s) URL in the desktop browser and reports whether it was handed off. */
    public boolean openUrl(String url) {
        if (url == null || url.isBlank()) return false;
        String lower = url.toLowerCase(Locale.ROOT);
        if (!(lower.startsWith("https://") || lower.startsWith("http://"))) return false;
        try {
            if (java.awt.Desktop.isDesktopSupported()) {
                java.awt.Desktop.getDesktop().browse(java.net.URI.create(url));
                return true;
            }
        } catch (IOException | RuntimeException e) {
            toast(loc.tr("common.error"), e.getMessage(), ToastCenter.Tone.ERROR);
        }
        return false;
    }

    public void openFolder(Path path) {
        try {
            Files.createDirectories(path);
            java.awt.Desktop.getDesktop().open(path.toFile());
        } catch (IOException | RuntimeException e) {
            toast(loc.tr("common.error"), e.getMessage(), ToastCenter.Tone.ERROR);
        }
    }

    public CompletableFuture<Void> signOut() {
        return CompletableFuture.runAsync(() -> {
            AccountStore.Account account = accounts.selected();
            if (account != null) accounts.remove(account.id);
            config.selectedAccount = "";
            configStore.saveSoon();
        }, worker);
    }
}
