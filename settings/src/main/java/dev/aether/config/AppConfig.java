package dev.aether.config;

import java.util.Locale;

import dev.aether.core.crypto.SecretBox;
import dev.aether.core.json.Json;
import dev.aether.glass.GlassQuality;
import dev.aether.glass.GlassStyle;
import dev.aether.glass.Theme;
import dev.aether.glass.ThemeCatalog;
import dev.aether.i18n.Localizer;
import dev.aether.render.Colors;

/**
 * Everything the launcher and client remember between sessions. Module state and HUD layouts
 * live in their own stores so a profile can snapshot each independently.
 */
public final class AppConfig {

    public static final int SCHEMA_VERSION = 1;

    /* General / language */
    public Localizer.Language language = Localizer.Language.EN_US;
    public boolean firstRun = true;
    public boolean showSnapshots;
    public boolean confirmOnExit = true;
    public boolean startMaximised;
    public int windowWidth = 1440;
    public int windowHeight = 900;
    public String lastSection = "home";

    /* Appearance */
    public String themeId = "aurora";
    public int accent = 0xFF8C9EFF;
    public float radius = 20f;
    public float density = 1f;
    public float uiScale = 1f;
    public boolean highContrast;
    public boolean reducedMotion;
    public boolean animations = true;
    public int uiFpsCap = 60;
    public int backgroundFps = 12;
    public GlassStyle glass = GlassStyle.defaults();

    /* Launcher behaviour */
    public int defaultMemoryMb = 4096;
    public String javaPath = "";
    public String jvmArgs = "";
    public String gameArgs = "";
    public boolean autoUpdateCheck = true;
    public String updateEndpoint = "";
    public boolean closeLauncherOnGameStart;

    /* Mods and downloads */
    public int downloadConcurrency = 6;
    public int downloadRetries = 3;
    public boolean resolveDependencies = true;
    public boolean allowBetaVersions;
    public boolean warnOnConflicts = true;
    public String curseForgeApiKey = "";
    public String modrinthUserAgent = "AETHER/1.0.0 (Minecraft launcher; contact: local)";

    /* Accounts */
    public String microsoftClientId = "";
    public String selectedAccount = "";
    public String offlineName = "Player";

    /* Social */
    public String friendBackendUrl = "";
    public String friendBackendToken = "";
    public boolean friendPrivacyStatus = true;
    public boolean friendAllowRequests = true;

    /* Notifications */
    public boolean notificationsEnabled = true;
    public String notificationPosition = "top_right";
    public int notificationDuration = 4;

    /* Performance */
    public GlassQuality glassQuality = GlassQuality.BALANCED;
    public boolean monitorMemory = true;

    /* Game instance defaults, applied to options.txt on launch */
    public int gameRenderDistance = 12;
    public int gameSimulationDistance = 8;
    public int gameMaxFramerate = 120;
    public boolean gameVsync = true;
    public String gameGraphics = "fancy";
    public int gameGuiScale = 3;
    public int gameFov = 80;
    public boolean gameFullscreen;

    public Theme theme() {
        Theme base = ThemeCatalog.byId(themeId, false)
                .withAccent(accent)
                .withRadius(radius)
                .withDensity(density);
        return highContrast ? base.highContrast() : base;
    }

    public Json write() {
        return Json.object()
                .put("schema", SCHEMA_VERSION)
                .put("language", language.code())
                .put("firstRun", firstRun)
                .put("showSnapshots", showSnapshots)
                .put("confirmOnExit", confirmOnExit)
                .put("startMaximised", startMaximised)
                .put("windowWidth", windowWidth)
                .put("windowHeight", windowHeight)
                .put("lastSection", lastSection)
                .put("appearance", Json.object()
                        .put("theme", themeId)
                        .put("accent", String.format(Locale.ROOT, "#%08X", accent))
                        .put("radius", radius)
                        .put("density", density)
                        .put("uiScale", uiScale)
                        .put("highContrast", highContrast)
                        .put("reducedMotion", reducedMotion)
                        .put("animations", animations)
                        .put("uiFpsCap", uiFpsCap)
                        .put("backgroundFps", backgroundFps))
                .put("glass", glass.write().put("quality", glassQuality.id()))
                .put("launcher", Json.object()
                        .put("memory", defaultMemoryMb)
                        .put("java", javaPath)
                        .put("jvmArgs", jvmArgs)
                        .put("gameArgs", gameArgs)
                        .put("autoUpdateCheck", autoUpdateCheck)
                        .put("updateEndpoint", updateEndpoint)
                        .put("closeOnStart", closeLauncherOnGameStart))
                .put("mods", Json.object()
                        .put("concurrency", downloadConcurrency)
                        .put("retries", downloadRetries)
                        .put("dependencies", resolveDependencies)
                        .put("beta", allowBetaVersions)
                        .put("warnConflicts", warnOnConflicts)
                        .put("curseforgeKey", SecretBox.encrypt(curseForgeApiKey))
                        .put("userAgent", modrinthUserAgent))
                .put("account", Json.object()
                        .put("clientId", microsoftClientId)
                        .put("selected", selectedAccount)
                        .put("offlineName", offlineName))
                .put("social", Json.object()
                        .put("backend", friendBackendUrl)
                        .put("token", SecretBox.encrypt(friendBackendToken))
                        .put("privacy", friendPrivacyStatus)
                        .put("requests", friendAllowRequests))
                .put("notifications", Json.object()
                        .put("enabled", notificationsEnabled)
                        .put("position", notificationPosition)
                        .put("duration", notificationDuration))
                .put("performance", Json.object()
                        .put("quality", glassQuality.id())
                        .put("monitorMemory", monitorMemory)
                        .put("renderDistance", gameRenderDistance)
                        .put("simulationDistance", gameSimulationDistance)
                        .put("maxFramerate", gameMaxFramerate)
                        .put("vsync", gameVsync)
                        .put("graphics", gameGraphics)
                        .put("guiScale", gameGuiScale)
                        .put("fov", gameFov)
                        .put("fullscreen", gameFullscreen));
    }

    public void read(Json json) {
        if (json == null || !json.isObject()) return;
        language = Localizer.Language.byCode(json.get("language").asString(language.code()));
        firstRun = json.get("firstRun").asBoolean(firstRun);
        showSnapshots = json.get("showSnapshots").asBoolean(showSnapshots);
        confirmOnExit = json.get("confirmOnExit").asBoolean(confirmOnExit);
        startMaximised = json.get("startMaximised").asBoolean(startMaximised);
        windowWidth = Math.max(1100, json.get("windowWidth").asInt(windowWidth));
        windowHeight = Math.max(720, json.get("windowHeight").asInt(windowHeight));
        lastSection = json.get("lastSection").asString(lastSection);

        Json appearance = json.get("appearance");
        themeId = appearance.get("theme").asString(themeId);
        accent = Colors.parse(appearance.get("accent").asString(""), accent);
        radius = Math.max(0, Math.min(40, appearance.get("radius").asFloat(radius)));
        density = Math.max(0.85f, Math.min(1.2f, appearance.get("density").asFloat(density)));
        uiScale = Math.max(0.8f, Math.min(1.3f, appearance.get("uiScale").asFloat(uiScale)));
        highContrast = appearance.get("highContrast").asBoolean(highContrast);
        reducedMotion = appearance.get("reducedMotion").asBoolean(reducedMotion);
        animations = appearance.get("animations").asBoolean(animations);
        uiFpsCap = Math.max(30, Math.min(144, appearance.get("uiFpsCap").asInt(uiFpsCap)));
        backgroundFps = Math.max(0, Math.min(30, appearance.get("backgroundFps").asInt(backgroundFps)));

        glass.read(json.get("glass"));
        glassQuality = GlassQuality.byId(json.get("glass").get("quality").asString(glassQuality.id()));

        Json launcher = json.get("launcher");
        defaultMemoryMb = Math.max(512, Math.min(32768, launcher.get("memory").asInt(defaultMemoryMb)));
        javaPath = launcher.get("java").asString(javaPath);
        jvmArgs = launcher.get("jvmArgs").asString(jvmArgs);
        gameArgs = launcher.get("gameArgs").asString(gameArgs);
        autoUpdateCheck = launcher.get("autoUpdateCheck").asBoolean(autoUpdateCheck);
        updateEndpoint = launcher.get("updateEndpoint").asString(updateEndpoint);
        closeLauncherOnGameStart = launcher.get("closeOnStart").asBoolean(closeLauncherOnGameStart);

        Json mods = json.get("mods");
        downloadConcurrency = Math.max(1, Math.min(12, mods.get("concurrency").asInt(downloadConcurrency)));
        downloadRetries = Math.max(0, Math.min(10, mods.get("retries").asInt(downloadRetries)));
        resolveDependencies = mods.get("dependencies").asBoolean(resolveDependencies);
        allowBetaVersions = mods.get("beta").asBoolean(allowBetaVersions);
        warnOnConflicts = mods.get("warnConflicts").asBoolean(warnOnConflicts);
        curseForgeApiKey = SecretBox.decrypt(mods.get("curseforgeKey").asString(curseForgeApiKey));
        modrinthUserAgent = mods.get("userAgent").asString(modrinthUserAgent);

        Json account = json.get("account");
        microsoftClientId = account.get("clientId").asString(microsoftClientId);
        selectedAccount = account.get("selected").asString(selectedAccount);
        offlineName = account.get("offlineName").asString(offlineName);

        Json social = json.get("social");
        friendBackendUrl = social.get("backend").asString(friendBackendUrl);
        friendBackendToken = SecretBox.decrypt(social.get("token").asString(friendBackendToken));
        friendPrivacyStatus = social.get("privacy").asBoolean(friendPrivacyStatus);
        friendAllowRequests = social.get("requests").asBoolean(friendAllowRequests);

        Json notifications = json.get("notifications");
        notificationsEnabled = notifications.get("enabled").asBoolean(notificationsEnabled);
        notificationPosition = notifications.get("position").asString(notificationPosition);
        notificationDuration = Math.max(1, Math.min(20, notifications.get("duration").asInt(notificationDuration)));

        Json performance = json.get("performance");
        glassQuality = GlassQuality.byId(performance.get("quality").asString(glassQuality.id()));
        monitorMemory = performance.get("monitorMemory").asBoolean(monitorMemory);
        gameRenderDistance = performance.get("renderDistance").asInt(gameRenderDistance);
        gameSimulationDistance = performance.get("simulationDistance").asInt(gameSimulationDistance);
        gameMaxFramerate = performance.get("maxFramerate").asInt(gameMaxFramerate);
        gameVsync = performance.get("vsync").asBoolean(gameVsync);
        gameGraphics = performance.get("graphics").asString(gameGraphics);
        gameGuiScale = performance.get("guiScale").asInt(gameGuiScale);
        gameFov = performance.get("fov").asInt(gameFov);
        gameFullscreen = performance.get("fullscreen").asBoolean(gameFullscreen);
        glass.quality = glassQuality;
    }

    public void clamp() {
        radius = Math.max(0, Math.min(40, radius));
        density = Math.max(0.85f, Math.min(1.2f, density));
        uiScale = Math.max(0.8f, Math.min(1.3f, uiScale));
        defaultMemoryMb = Math.max(512, Math.min(32768, defaultMemoryMb));
        downloadConcurrency = Math.max(1, Math.min(12, downloadConcurrency));
        downloadRetries = Math.max(0, Math.min(10, downloadRetries));
        gameRenderDistance = Math.max(2, Math.min(32, gameRenderDistance));
        gameSimulationDistance = Math.max(2, Math.min(32, gameSimulationDistance));
        gameMaxFramerate = Math.max(30, Math.min(260, gameMaxFramerate));
        gameGuiScale = Math.max(0, Math.min(4, gameGuiScale));
        gameFov = Math.max(30, Math.min(110, gameFov));
        if (!gameGraphics.matches("fast|fancy|fabulous")) gameGraphics = "fancy";
        glass.clamp();
        glass.quality = glassQuality;
    }
}
