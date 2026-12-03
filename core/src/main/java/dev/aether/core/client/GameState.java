package dev.aether.core.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import dev.aether.core.input.Key;
import dev.aether.core.mc.LoaderType;

/**
 * The state every client module renders from.
 *
 * <p>The launcher fills this from {@code PreviewSimulation}; an in-game adapter fills the
 * same fields from Minecraft. Modules therefore never reference Minecraft classes and the
 * exact rendering code used in the preview can be reused by a loader bridge.</p>
 */
public final class GameState {

    public enum ChatKind { PLAYER, SYSTEM, ACTION }

    public record ChatLine(String sender, String text, long millis, ChatKind kind) {
    }

    public record ArmorPiece(String itemId, String nameKey, int damage, int maxDamage) {
        public boolean empty() {
            return itemId == null || itemId.isBlank();
        }

        public int percent() {
            if (maxDamage <= 0) return 100;
            return (int) Math.max(0, Math.min(100, 100.0 * (maxDamage - damage) / maxDamage));
        }
    }

    public record Effect(String id, int amplifier, int seconds, boolean debuff) {
        public int level() {
            return amplifier + 1;
        }
    }

    public record TabEntry(String name, int ping, boolean operator) {
    }

    public record PlayerTag(String name, String team, double distance, double bearingDeg, boolean friend) {
    }

    public record Enchant(String id, int level) {
    }

    public record HeldItem(String itemId, String nameKey, int count, int maxCount, int damage, int maxDamage,
                           List<Enchant> enchants) {
        public boolean hasDurability() {
            return maxDamage > 0;
        }

        public int durabilityPercent() {
            if (maxDamage <= 0) return 100;
            return (int) Math.max(0, Math.min(100, 100.0 * (maxDamage - damage) / maxDamage));
        }
    }

    public record ScoreLine(String label, String value) {
    }

    public record Waypoint(String id, String name, double x, double y, double z, String dimension,
                           int color, String icon, String notes) {
    }

    /* ------------------------------------------------------------ frame metrics */

    public float fps = 120;
    public float averageFps = 118;
    public float minFps = 96;
    public float frameTimeMs = 8.3f;
    public int ping = 23;
    public boolean serverConnected;
    public String serverName = "";
    public String serverAddress = "";
    public String serverVersion = "";
    public int serverPlayerCount = 1;

    /* -------------------------------------------------------------- world state */

    public boolean inWorld = true;
    public String dimension = "minecraft:overworld";
    public String biome = "minecraft:plains";
    public String worldName = "AETHER";
    public String weather = "clear";
    public double localDifficulty = 2.5;
    public long worldTimeTicks = 6000;
    public double x = 142.5;
    public double y = 71.0;
    public double z = -318.25;
    public float yaw = 47f;
    public float pitch = 12f;

    /* ------------------------------------------------------------- player state */

    public double health = 20;
    public double maxHealth = 20;
    public int food = 20;
    public int armorPoints = 15;
    public int air = 300;
    public int experienceLevel = 27;
    public float experienceProgress = 0.42f;
    public int selectedSlot = 0;
    public final List<HeldItem> hotbar = new ArrayList<>();
    public final List<ArmorPiece> armor = new ArrayList<>();
    public final List<Effect> effects = new ArrayList<>();
    public HeldItem offhand;

    /* --------------------------------------------------------------- session */

    public long sessionStartMillis = System.currentTimeMillis();
    public double distanceWalked;
    public int blocksMined;
    public int jumps;
    public int deaths;
    public int itemsCollected;
    public int mobsKilled;
    public int chatMessagesSent;

    /* ------------------------------------------------------------------ social */

    public final ChatFeed chat = new ChatFeed();
    public final List<TabEntry> tabList = new ArrayList<>();
    public final List<ScoreLine> scoreboard = new ArrayList<>();
    public String scoreboardTitle = "";
    public final List<PlayerTag> players = new ArrayList<>();
    public final List<Waypoint> waypoints = new ArrayList<>();

    /* ------------------------------------------------------------------- input */

    public final Set<Key> pressedKeys = EnumSet.noneOf(Key.class);
    private final Deque<Long> leftClicks = new ArrayDeque<>();
    private final Deque<Long> rightClicks = new ArrayDeque<>();
    public double mouseX;
    public double mouseY;
    public boolean mouseDownLeft;
    public boolean mouseDownRight;

    /* ------------------------------------------------------------- build info */

    public String clientVersion = "1.0.0";
    public String minecraftVersion = "1.21.11";
    public LoaderType loader = LoaderType.VANILLA;
    public String accountName = "Player";
    public String serverBrand = "AETHER Preview";

    /** Injected by the host so modules can localise game-provided names without knowing i18n. */
    public java.util.function.Function<String, String> translator = key -> key;
    /** Locale for dates and numbers, kept in sync with the selected language. */
    public Locale locale = Locale.ENGLISH;

    public GameState() {
        for (int i = 0; i < 9; i++) hotbar.add(null);
    }

    /* ------------------------------------------------------------------ helpers */

    public long sessionSeconds() {
        return Math.max(0, (System.currentTimeMillis() - sessionStartMillis) / 1000);
    }

    public void clickLeft() {
        leftClicks.addLast(System.currentTimeMillis());
        prune(leftClicks);
    }

    public void clickRight() {
        rightClicks.addLast(System.currentTimeMillis());
        prune(rightClicks);
    }

    public int cpsLeft(int windowMs) {
        return countWithin(leftClicks, windowMs);
    }

    public int cpsRight(int windowMs) {
        return countWithin(rightClicks, windowMs);
    }

    private void prune(Deque<Long> deque) {
        long cutoff = System.currentTimeMillis() - 10_000;
        while (!deque.isEmpty() && deque.peekFirst() < cutoff) deque.pollFirst();
    }

    private int countWithin(Deque<Long> deque, int windowMs) {
        long cutoff = System.currentTimeMillis() - Math.max(100, windowMs);
        int count = 0;
        for (Long time : deque) {
            if (time >= cutoff) count++;
        }
        return count;
    }

    public boolean keyDown(Key key) {
        return pressedKeys.contains(key);
    }

    public void setKey(Key key, boolean down) {
        if (down) pressedKeys.add(key);
        else pressedKeys.remove(key);
    }

    public String cardinal() {
        String[] directions = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        double normalised = ((yaw % 360) + 360) % 360;
        int index = (int) Math.round(normalised / 45.0) % 8;
        return directions[index];
    }

    public String cardinalLong() {
        String[] directions = {"south", "south-west", "west", "north-west", "north", "north-east",
                "east", "south-east"};
        double normalised = ((yaw % 360) + 360) % 360;
        int index = (int) Math.round(normalised / 45.0) % 8;
        return directions[index];
    }

    public String dimensionName() {
        int colon = dimension.indexOf(':');
        String raw = colon >= 0 ? dimension.substring(colon + 1) : dimension;
        return raw.replace('_', ' ');
    }

    public String biomeName() {
        int colon = biome.indexOf(':');
        String raw = colon >= 0 ? biome.substring(colon + 1) : biome;
        return raw.replace('_', ' ');
    }

    public double distanceTo(Waypoint waypoint) {
        return Math.sqrt(Math.pow(waypoint.x() - x, 2) + Math.pow(waypoint.y() - y, 2)
                + Math.pow(waypoint.z() - z, 2));
    }

    public String serverDisplay() {
        return serverName.isBlank() ? serverAddress : serverName;
    }

    public String tr(String key) {
        return translator == null ? key : translator.apply(key);
    }

    public String lowerDimension() {
        return dimensionName().toLowerCase(Locale.ROOT);
    }
}
