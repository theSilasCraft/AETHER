package dev.aether.bridge.fabric;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import dev.aether.core.Log;
import dev.aether.core.client.GameState;
import dev.aether.core.client.HudModule;
import dev.aether.core.json.Json;
import dev.aether.core.json.JsonFile;
import dev.aether.core.mc.LoaderType;
import dev.aether.core.module.Module;
import dev.aether.core.module.ModuleRegistry;
import dev.aether.core.setting.Setting;
import dev.aether.hud.HudLayout;
import dev.aether.i18n.Localizer;
import dev.aether.modules.Modules;
import net.minecraft.SharedConstants;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.Identifier;

/**
 * The real Fabric bridge: fills the shared {@link GameState} from Minecraft and renders the
 * same {@link HudModule} catalogue the launcher preview uses through a
 * {@link dev.aether.core.client.HudCanvas} implementation.
 *
 * <p>It is deliberately client-only. No movement, combat, rendering or networking behaviour
 * is changed; the bridge observes and draws. Verification mode writes a screenshot and a
 * JSON report after the player has been in a world for long enough to render real frames.</p>
 */
public final class AetherBridge {

    public static final String BRIDGE_VERSION = "1.0.0";
    public static final String REPORT_FILE = "aether-bridge-verification.json";
    public static final String SCREENSHOT_FILE = "aether-bridge-proof.png";

    private static volatile AetherBridge instance;

    public static AetherBridge get(MinecraftClient client) {
        AetherBridge local = instance;
        if (local == null) {
            synchronized (AetherBridge.class) {
                local = instance;
                if (local == null) {
                    local = new AetherBridge(client);
                    instance = local;
                }
            }
        }
        return local;
    }

    public static AetherBridge peek() {
        return instance;
    }

    private final MinecraftClient client;
    private final ModuleRegistry modules;
    private final HudLayout layout;
    private final GameState state;
    private final Localizer localizer;
    private final Path gameDirectory;
    private final String minecraftVersion;
    private final boolean verification;
    private final Set<String> rendered = new LinkedHashSet<>();
    private final Set<String> visible = new LinkedHashSet<>();
    private final Deque<Integer> fpsHistory = new ArrayDeque<>();

    private long lastTickNanos = System.nanoTime();
    private int frames;
    private int canvasOperations;
    private int inWorldTicks;
    private int stopTicks = -1;
    private boolean reported;
    private boolean stopRequested;
    private boolean wasAttack;
    private boolean wasUse;
    private boolean hasLastPosition;
    private double lastX;
    private double lastZ;

    private AetherBridge(MinecraftClient client) {
        this.client = client;
        this.gameDirectory = client.runDirectory.toPath();
        // client.getGameVersion() is the Fabric profile id, not the game version.
        this.minecraftVersion = SharedConstants.getGameVersion().getName();
        this.verification = Boolean.getBoolean("aether.bridge.verify");
        this.localizer = new Localizer();
        this.modules = Modules.createRegistry();
        Modules.applyDefaultLayout(modules);
        this.layout = HudLayout.defaults(modules);
        this.state = new GameState();
        this.state.translator = localizer::tr;
        this.state.locale = Localizer.Language.EN_US.locale();
        this.state.clientVersion = BRIDGE_VERSION;
        this.state.minecraftVersion = minecraftVersion;
        this.state.loader = LoaderType.FABRIC;
        this.state.serverBrand = "AETHER Fabric Bridge";
        this.state.sessionStartMillis = System.currentTimeMillis();
        loadConfiguration();
        Log.info("[AETHER] bridge ready: " + modules.size() + " modules, " + layout.size()
                + " HUD placements, verification=" + verification);
    }

    private void loadConfiguration() {
        Path modulesFile = gameDirectory.resolve("aether-modules.json");
        if (Files.isRegularFile(modulesFile)) {
            Json stored = JsonFile.read(modulesFile);
            if (stored.size() > 0) modules.load(stored);
        }
        Path hudFile = gameDirectory.resolve("aether-hud.json");
        if (Files.isRegularFile(hudFile)) {
            Json stored = JsonFile.read(hudFile);
            if (stored.size() > 0) layout.read(stored);
        } else {
            arrangeDefaultLayout();
            // Four key rows at the default size do not fit above the hotbar at GUI scale 4.
            // Mouse labels do not fit in 14-pixel keys, so the default HUD uses the key rows.
            configure("keystrokes", "key_size", 14);
            configure("keystrokes", "mouse_buttons", false);
            // "Plains · Overworld" is wider than the space left of the clock at GUI scale 4.
            configure("biome_display", "dimension", false);
            // Seconds push the clock past the right edge at GUI scale 4.
            configure("clock", "seconds", false);
        }
    }

    /**
     * The catalogue's default placements intentionally overlap (the launcher editor is used to
     * arrange them). A fresh in-game profile gets a readable column layout instead.
     */
    private void arrangeDefaultLayout() {
        place("fps", 0.008f, 0.008f);
        place("cps", 0.008f, 0.052f);
        place("ping", 0.008f, 0.096f);
        place("coordinates", 0.008f, 0.140f);
        place("session_statistics", 0.008f, 0.300f);
        place("keystrokes", 0.008f, 0.620f);
        place("direction_indicator", 0.405f, 0.012f);
        place("biome_display", 0.770f, 0.012f);
        place("clock", 0.900f, 0.008f);
        place("potion_effects", 0.940f, 0.100f);
        place("armor_status", 0.940f, 0.520f);
        // The bottom edge belongs to the hotbar; keep the watermark above it and to the
        // right of the keystroke column, which ends at about 0.41 of the width.
        place("watermark", 0.30f, 0.720f);
        place("crosshair", 0.490f, 0.490f);
    }

    private void place(String id, float x, float y) {
        if (modules.find(id).filter(m -> m instanceof HudModule).isPresent()) {
            layout.move(id, x, y);
        }
    }

    private void configure(String id, String settingId, Object value) {
        modules.find(id).ifPresent(module -> {
            Setting<?> setting = module.setting(settingId);
            if (setting == null) return;
            @SuppressWarnings("unchecked")
            Setting<Object> typed = (Setting<Object>) setting;
            typed.set(value);
        });
    }

    public void tick() {
        long now = System.nanoTime();
        float delta = Math.max(0.001f, Math.min(0.25f, (now - lastTickNanos) / 1_000_000_000f));
        lastTickNanos = now;
        try {
            updateFrameMetrics();
            updateWorldState();
            modules.tick(state, delta);
            if (verification) verificationTick();
        } catch (Throwable t) {
            Log.error("[AETHER] bridge tick failed", t);
        }
    }

    private void updateFrameMetrics() {
        int fps = Math.max(1, client.getCurrentFps());
        state.fps = fps;
        state.frameTimeMs = 1000f / fps;
        fpsHistory.addLast(fps);
        while (fpsHistory.size() > 120) fpsHistory.removeFirst();
        int total = 0;
        int minimum = Integer.MAX_VALUE;
        for (int sample : fpsHistory) {
            total += sample;
            minimum = Math.min(minimum, sample);
        }
        state.averageFps = fpsHistory.isEmpty() ? fps : total / (float) fpsHistory.size();
        state.minFps = minimum == Integer.MAX_VALUE ? fps : minimum;
    }

    private void updateWorldState() {
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (player == null || world == null) {
            state.inWorld = false;
            hasLastPosition = false;
            return;
        }

        state.inWorld = true;
        state.minecraftVersion = minecraftVersion;
        state.loader = LoaderType.FABRIC;
        state.accountName = client.getSession().getUsername();
        state.dimension = world.getRegistryKey().getValue().toString();
        state.biome = world.getBiome(player.getBlockPos()).getKey()
                .map(key -> key.getValue().toString()).orElse("minecraft:plains");
        ServerInfo server = client.getCurrentServerEntry();
        state.serverConnected = !client.isInSingleplayer() && server != null;
        state.serverName = server == null ? "" : server.name;
        state.serverAddress = server == null ? "" : server.address;
        state.serverVersion = server == null || server.version == null ? "" : server.version.getString();
        state.worldName = client.isInSingleplayer()
                ? (client.getServer() == null ? "Singleplayer"
                        : client.getServer().getSaveProperties().getLevelName())
                : (server == null ? "Multiplayer" : server.name);
        state.weather = world.isThundering() ? "thunder" : world.isRaining() ? "rain" : "clear";
        state.localDifficulty = world.getLocalDifficulty(player.getBlockPos()).getLocalDifficulty();
        state.worldTimeTicks = world.getTimeOfDay();
        state.x = player.getX();
        state.y = player.getY();
        state.z = player.getZ();
        state.yaw = player.getYaw();
        state.pitch = player.getPitch();
        state.health = player.getHealth();
        state.maxHealth = player.getMaxHealth();
        state.food = player.getHungerManager().getFoodLevel();
        state.air = player.getAir();
        state.experienceLevel = player.experienceLevel;
        state.experienceProgress = player.experienceProgress;
        state.selectedSlot = player.getInventory().selectedSlot;

        if (hasLastPosition) {
            double dx = player.getX() - lastX;
            double dz = player.getZ() - lastZ;
            double step = Math.sqrt(dx * dx + dz * dz);
            if (step < 64) state.distanceWalked += step;
        }
        lastX = player.getX();
        lastZ = player.getZ();
        hasLastPosition = true;

        for (int slot = 0; slot < 9; slot++) {
            state.hotbar.set(slot, heldItem(player.getInventory().getStack(slot)));
        }
        state.offhand = heldItem(player.getOffHandStack());

        state.armor.clear();
        for (ItemStack stack : player.getArmorItems()) {
            if (stack == null || stack.isEmpty()) {
                state.armor.add(new GameState.ArmorPiece("", "", 0, 0));
                continue;
            }
            Identifier id = Registries.ITEM.getId(stack.getItem());
            state.armor.add(new GameState.ArmorPiece(id.toString(), stack.getItem().getTranslationKey(),
                    stack.getDamage(), stack.getMaxDamage()));
        }

        state.effects.clear();
        for (StatusEffectInstance effect : player.getStatusEffects()) {
            RegistryEntry<net.minecraft.entity.effect.StatusEffect> type = effect.getEffectType();
            Identifier id = Registries.STATUS_EFFECT.getId(type.value());
            if (id == null) continue;
            state.effects.add(new GameState.Effect(id.getPath(), effect.getAmplifier(),
                    Math.max(0, effect.getDuration() / 20), false));
        }

        state.tabList.clear();
        if (client.getNetworkHandler() != null) {
            for (PlayerListEntry entry : client.getNetworkHandler().getPlayerList()) {
                if (entry.getProfile() == null) continue;
                state.tabList.add(new GameState.TabEntry(entry.getProfile().getName(),
                        entry.getLatency(), false));
            }
            PlayerListEntry self = client.getNetworkHandler().getPlayerListEntry(player.getUuid());
            if (self != null) state.ping = self.getLatency();
        }

        Scoreboard scoreboard = world.getScoreboard();
        state.scoreboard.clear();
        state.scoreboardTitle = "";
        ScoreboardObjective sidebar = scoreboard.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
        if (sidebar != null) {
            state.scoreboardTitle = sidebar.getDisplayName().getString();
            List<ScoreboardEntry> entries = new ArrayList<>(scoreboard.getScoreboardEntries(sidebar));
            entries.sort(Comparator.comparingInt(ScoreboardEntry::value).reversed());
            for (ScoreboardEntry entry : entries) {
                if (entry.hidden()) continue;
                state.scoreboard.add(new GameState.ScoreLine(entry.display().getString(),
                        Integer.toString(entry.value())));
            }
        }

        state.players.clear();
        for (AbstractClientPlayerEntity other : world.getPlayers()) {
            if (other == player) continue;
            Team team = scoreboard.getScoreHolderTeam(other.getName().getString());
            double dx = other.getX() - player.getX();
            double dy = other.getY() - player.getY();
            double dz = other.getZ() - player.getZ();
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double bearing = (Math.toDegrees(Math.atan2(dx, -dz)) + 360.0) % 360.0;
            state.players.add(new GameState.PlayerTag(other.getName().getString(),
                    team == null ? "" : team.getName(), distance, bearing, false));
        }

        state.setKey(dev.aether.core.input.Key.W, client.options.forwardKey.isPressed());
        state.setKey(dev.aether.core.input.Key.A, client.options.leftKey.isPressed());
        state.setKey(dev.aether.core.input.Key.S, client.options.backKey.isPressed());
        state.setKey(dev.aether.core.input.Key.D, client.options.rightKey.isPressed());
        state.setKey(dev.aether.core.input.Key.SPACE, client.options.jumpKey.isPressed());
        state.setKey(dev.aether.core.input.Key.LEFT_SHIFT, client.options.sneakKey.isPressed());
        state.setKey(dev.aether.core.input.Key.LEFT_CONTROL, client.options.sprintKey.isPressed());
        state.mouseDownLeft = client.options.attackKey.isPressed();
        state.mouseDownRight = client.options.useKey.isPressed();

        boolean attack = client.options.attackKey.isPressed();
        if (attack && !wasAttack) state.clickLeft();
        wasAttack = attack;
        boolean use = client.options.useKey.isPressed();
        if (use && !wasUse) state.clickRight();
        wasUse = use;
    }

    private GameState.HeldItem heldItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        Identifier id = Registries.ITEM.getId(stack.getItem());
        return new GameState.HeldItem(id.toString(), stack.getItem().getTranslationKey(),
                stack.getCount(), stack.getMaxCount(), stack.getDamage(), stack.getMaxDamage(), List.of());
    }

    public void render(DrawContext context) {
        if (!state.inWorld || client.player == null || client.world == null) return;
        if (client.options.hudHidden || client.currentScreen != null) return;

        MinecraftHudCanvas canvas = new MinecraftHudCanvas(client, context);
        int screenWidth = context.getScaledWindowWidth();
        int screenHeight = context.getScaledWindowHeight();

        for (Module module : modules.all()) {
            if (!(module instanceof HudModule hud) || !module.isEnabled()) continue;
            HudLayout.Placement placement = layout.get(module.id());
            if (placement.opacity <= 0.01f) continue;
            float x = placement.x * screenWidth;
            float y = placement.y * screenHeight;
            context.getMatrices().push();
            context.getMatrices().translate(x, y, 0);
            context.getMatrices().scale(placement.scale, placement.scale, 1);
            canvas.setOrigin(x, y, placement.scale);
            try {
                int before = canvas.operations();
                hud.render(canvas, state, 0, 0);
                rendered.add(module.id());
                if (canvas.operations() > before) visible.add(module.id());
            } catch (Throwable t) {
                Log.error("[AETHER] HUD module " + module.id() + " failed", t);
            } finally {
                context.getMatrices().pop();
            }
        }
        frames++;
        canvasOperations += canvas.operations();
    }

    public void onChat(String message) {
        if (message == null || message.isBlank()) return;
        state.chat.addSystem(message);
    }

    private void verificationTick() {
        if (!state.inWorld) return;
        inWorldTicks++;
        if (inWorldTicks == 120) captureScreenshot();
        if (inWorldTicks < 140 || frames < 40) return;
        if (!reported) {
            boolean screenshotExists = Files.isRegularFile(screenshotPath());
            // The game writes screenshots on its IO worker, so give it a few seconds.
            if (!screenshotExists && inWorldTicks < 220) return;
            writeVerification(screenshotExists);
            reported = true;
            stopTicks = inWorldTicks + 80;
        }
        if (stopTicks > 0 && inWorldTicks >= stopTicks && !stopRequested) {
            stopRequested = true;
            Log.info("[AETHER] verification complete; stopping Minecraft");
            client.scheduleStop();
        }
    }

    private Path screenshotPath() {
        return gameDirectory.resolve("screenshots").resolve(SCREENSHOT_FILE);
    }

    private void captureScreenshot() {
        ScreenshotRecorder.saveScreenshot(client.runDirectory, SCREENSHOT_FILE,
                client.getFramebuffer(), text -> { });
    }

    private void writeVerification(boolean screenshotExists) {
        String screenshot = "screenshots/" + SCREENSHOT_FILE;

        Json json = Json.object()
                .put("bridgeVersion", BRIDGE_VERSION)
                .put("minecraft", state.minecraftVersion)
                .put("loader", "fabric")
                .put("verifiedAt", System.currentTimeMillis())
                .put("world", state.worldName)
                .put("dimension", state.dimension)
                .put("biome", state.biome)
                .put("inWorldTicks", inWorldTicks)
                .put("renderedFrames", frames)
                .put("canvasOperations", canvasOperations)
                .put("moduleCount", modules.size())
                .put("hudElementCount", layout.size())
                .put("enabledModules", enabledModules())
                .put("renderedModules", renderedModules())
                .put("visibleModules", visibleModules())
                .put("visibleModuleCount", visible.size())
                .put("screenshotTick", 120)
                .put("reportTick", inWorldTicks)
                .put("screenshot", screenshot)
                .put("screenshotExists", screenshotExists)
                .put("gameState", gameStateJson());
        JsonFile.writeChecked(gameDirectory.resolve(REPORT_FILE), json);
        Log.info("[AETHER] verification wrote " + REPORT_FILE + " (" + rendered.size()
                + " renderers invoked, " + visible.size() + " visibly drawn, " + frames
                + " frames, screenshot=" + screenshotExists + ")");
    }

    private Json enabledModules() {
        Json array = Json.array();
        for (Module module : modules.all()) {
            if (module.isEnabled()) array.add(module.id());
        }
        return array;
    }

    private Json renderedModules() {
        Json array = Json.array();
        for (String id : rendered) array.add(id);
        return array;
    }

    private Json visibleModules() {
        Json array = Json.array();
        for (String id : visible) array.add(id);
        return array;
    }

    private Json gameStateJson() {
        return Json.object()
                .put("inWorld", state.inWorld)
                .put("x", state.x)
                .put("y", state.y)
                .put("z", state.z)
                .put("yaw", state.yaw)
                .put("pitch", state.pitch)
                .put("dimension", state.dimension)
                .put("biome", state.biome)
                .put("health", state.health)
                .put("food", state.food)
                .put("selectedSlot", state.selectedSlot)
                .put("fps", state.fps)
                .put("averageFps", state.averageFps)
                .put("minimumFps", state.minFps)
                .put("ping", state.ping)
                .put("serverConnected", state.serverConnected)
                .put("account", state.accountName)
                .put("chatLines", state.chat.lines().size());
    }
}
