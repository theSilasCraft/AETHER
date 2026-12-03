package dev.aether.modules;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.aether.core.client.GameState;
import dev.aether.core.client.HudCanvas;
import dev.aether.core.client.HudModule;
import dev.aether.core.input.Key;
import dev.aether.core.module.Module;
import dev.aether.core.module.ModuleCategory;
import dev.aether.core.module.ModuleScope;
import dev.aether.core.setting.Setting;

/** Chat tooling, screenshots, coordinates, waypoints, world info and notifications. */
public final class UtilityModules {

    private UtilityModules() {
    }

    private abstract static class Utility extends Module {
        Utility(String id) {
            super(id, ModuleCategory.UTILITY, ModuleScope.UTILITY);
        }
    }

    /* ----------------------------------------------------------- Chat timestamps */

    public static final class ChatTimestamps extends Utility {
        public final Setting<Boolean> enabled = bool("enabled", true);
        public final Setting<String> format = text("time_format", "HH:mm:ss");
        public final Setting<Boolean> seconds = bool("seconds", true);
        public final Setting<Integer> color = color("timestamp_color", 0xFF94A3B8);
        public final Setting<String> separator = text("separator", " ");

        public ChatTimestamps() {
            super("chat_timestamps");
        }

        /** Real formatting used by the preview chat and available to the bridge. */
        public String format(GameState.ChatLine line) {
            if (!enabled.get()) return line.text();
            String pattern = seconds.get() ? format.get() : format.get().replace(":ss", "");
            String stamp;
            try {
                stamp = DateTimeFormatter.ofPattern(pattern, Locale.ROOT)
                        .format(LocalTime.ofInstant(java.time.Instant.ofEpochMilli(line.millis()),
                                java.time.ZoneId.systemDefault()));
            } catch (IllegalArgumentException e) {
                stamp = DateTimeFormatter.ofPattern("HH:mm:ss").format(
                        LocalTime.ofInstant(java.time.Instant.ofEpochMilli(line.millis()),
                                java.time.ZoneId.systemDefault()));
            }
            return "[" + stamp + "]" + separator.get() + line.text();
        }
    }

    /* ----------------------------------------------------------------- Chat search */

    public static final class ChatSearch extends Utility {
        @Override
        public boolean availableInLauncher() {
            return false;
        }

        public final Setting<Boolean> caseSensitive = bool("case_sensitivity", false);
        public final Setting<Boolean> wholeWord = bool("whole_word_matching", false);
        public final Setting<Boolean> highlight = bool("highlight_results", true);
        public final Setting<Integer> maxResults = integer("maximum_results", 40, 5, 200);
        public final Setting<Key> searchKey = keySetting("search_keybind", Key.LEFT_CONTROL);

        public ChatSearch() {
            super("chat_search");
        }

        public List<GameState.ChatLine> search(GameState state, String query) {
            return state.chat.search(query, caseSensitive.get(), wholeWord.get(), maxResults.get());
        }
    }

    /* ---------------------------------------------------------------- Chat filters */

    public static final class ChatFilters extends Utility {
        public final Setting<String> filterWords = text("filter_words", "");
        public final Setting<String> highlightWords = text("highlight_words", "");
        public final Setting<String> mutedKeywords = text("muted_keywords", "");
        public final Setting<Boolean> caseSensitive = bool("case_sensitivity", false);
        public final Setting<Integer> highlightColor = color("highlight_color", 0xFFFFD166);

        public ChatFilters() {
            super("chat_filters");
        }

        public record Result(String text, boolean muted, boolean highlighted) {
        }

        public Result apply(String message) {
            if (message == null) return new Result("", false, false);
            String haystack = caseSensitive.get() ? message : message.toLowerCase(Locale.ROOT);
            for (String raw : mutedKeywords.get().split("[,\\s]+")) {
                String keyword = caseSensitive.get() ? raw : raw.toLowerCase(Locale.ROOT);
                if (!keyword.isBlank() && haystack.contains(keyword)) return new Result(message, true, false);
            }
            boolean highlighted = false;
            for (String raw : highlightWords.get().split("[,\\s]+")) {
                String keyword = caseSensitive.get() ? raw : raw.toLowerCase(Locale.ROOT);
                if (!keyword.isBlank() && haystack.contains(keyword)) {
                    highlighted = true;
                    break;
                }
            }
            String filtered = message;
            for (String raw : filterWords.get().split("[,\\s]+")) {
                String keyword = caseSensitive.get() ? raw : raw.toLowerCase(Locale.ROOT);
                if (keyword.isBlank()) continue;
                filtered = caseSensitive.get() ? filtered.replace(raw, "***")
                        : filtered.replaceAll("(?i)" + java.util.regex.Pattern.quote(raw), "***");
            }
            return new Result(filtered, false, highlighted);
        }
    }

    /* ---------------------------------------------------------------- Screenshots */

    public static final class Screenshots extends Utility {
        @Override
        public boolean availableInLauncher() {
            return false;
        }

        public final Setting<String> directory = text("screenshot_directory", "");
        public final Setting<Integer> thumbnail = integer("thumbnail_size", 148, 64, 320);
        public final Setting<String> sort = choice("sort_order", "newest", "newest", "oldest", "name");

        public Screenshots() {
            super("screenshot_manager");
        }
    }

    /* --------------------------------------------------------------- Coordinate copy */

    public static final class CoordinateCopy extends Utility {
        @Override
        public boolean availableInLauncher() {
            return false;
        }

        public final Setting<String> format = choice("format", "labels", "labels", "plain", "tp");
        public final Setting<Boolean> dimension = bool("dimension", true);
        public final Setting<Boolean> direction = bool("direction", true);
        public final Setting<String> separator = text("separator", " ");
        public final Setting<Key> copyKey = keySetting("keybind", Key.F6);

        public CoordinateCopy() {
            super("coordinate_copy");
        }

        public String format(GameState state) {
            String sep = separator.get().isEmpty() ? " " : separator.get();
            String base = switch (format.get()) {
                case "plain" -> String.format(Locale.ROOT, "%.1f %.1f %.1f", state.x, state.y, state.z);
                case "tp" -> String.format(Locale.ROOT, "/tp @s %.1f %.1f %.1f", state.x, state.y, state.z);
                default -> "X: " + String.format(Locale.ROOT, "%.1f", state.x) + sep
                        + "Y: " + String.format(Locale.ROOT, "%.1f", state.y) + sep
                        + "Z: " + String.format(Locale.ROOT, "%.1f", state.z);
            };
            StringBuilder sb = new StringBuilder(base);
            if (dimension.get()) sb.append(sep).append(state.dimensionName());
            if (direction.get()) sb.append(sep).append(state.cardinal());
            return sb.toString();
        }
    }

    /* ---------------------------------------------------------------- Item information */

    public static final class ItemInfo extends Utility {
        @Override
        public boolean availableInLauncher() {
            return false;
        }

        public final Setting<Boolean> itemName = bool("item_name", true);
        public final Setting<Boolean> itemId = bool("item_id", true);
        public final Setting<Boolean> durability = bool("durability", true);
        public final Setting<Boolean> stackSize = bool("stack_size", true);
        public final Setting<Boolean> enchantments = bool("enchantments", true);
        public final Setting<Boolean> components = bool("components", false);

        public ItemInfo() {
            super("item_information");
        }
    }

    /* ------------------------------------------------------------------- Waypoints */

    public static final class Waypoints extends Utility {
        public final Setting<Boolean> labels = bool("label_visibility", true);
        public final Setting<Boolean> distance = bool("distance", true);
        public final Setting<Integer> iconSize = integer("icon_size", 8, 4, 18);
        public final Setting<String> dimensionFilter = choice("dimension_filter", "current", "current", "all");

        public Waypoints() {
            super("waypoints");
        }
    }

    /* ---------------------------------------------------------------- World info */

    public static final class WorldInfo extends HudModule {
        private final Setting<Boolean> worldName = bool("world_name", true);
        private final Setting<Boolean> dimension = bool("dimension", true);
        private final Setting<Boolean> biome = bool("biome", true);
        private final Setting<Boolean> time = bool("world_time", true);
        private final Setting<Boolean> weather = bool("weather", true);
        private final Setting<Boolean> difficulty = bool("local_difficulty", true);
        private final Setting<Boolean> compact = bool("compact_mode", false);

        public WorldInfo() {
            super("world_information", ModuleCategory.UTILITY, 0.008f, 0.60f, true);
        }

        private String label(GameState state) {
            List<String> parts = new ArrayList<>();
            if (worldName.get()) parts.add(state.worldName);
            if (dimension.get()) parts.add(state.tr("dimension." + state.dimensionName().replace(' ', '_')));
            if (biome.get()) parts.add(state.tr("biome." + state.biomeName().replace(' ', '_')));
            if (time.get()) parts.add(state.tr("hud.time." + timeOfDay(state)));
            if (weather.get()) parts.add(state.tr("weather." + state.weather));
            if (difficulty.get()) parts.add(state.tr("hud.difficulty") + " " + String.format(Locale.ROOT, "%.1f", state.localDifficulty));
            return String.join(compact.get() ? " " : "  ·  ", parts);
        }

        private String timeOfDay(GameState state) {
            long ticks = state.worldTimeTicks % 24000;
            if (ticks < 1000) return "dawn";
            if (ticks < 12000) return "day";
            if (ticks < 13800) return "dusk";
            return "night";
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            return canvas.textWidth(label(state), 9) + 8;
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            return canvas.lineHeight(9) + 4;
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            canvas.text(label(state), x, y, 9, 0xFFE7EBF5, true);
        }
    }

    /* --------------------------------------------------------------- Recipe book */

    public static final class RecipeBook extends Utility {
        @Override
        public boolean availableInLauncher() {
            return false;
        }

        public final Setting<String> searchAppearance = choice("search_appearance", "rounded", "rounded", "flat", "minimal");
        public final Setting<String> categoryLayout = choice("category_layout", "tabs", "tabs", "grid");
        public final Setting<Integer> buttonSize = integer("button_size", 20, 14, 32);
        public final Setting<Integer> background = color("background", 0xE0101420);
        public final Setting<Boolean> highlight = bool("highlight", true);
        public final Setting<Boolean> animation = bool("animation", true);

        public RecipeBook() {
            super("recipe_book");
        }
    }

    /* ------------------------------------------------------------- Notifications */

    public static final class Notifications extends Utility {
        @Override
        public boolean availableInLauncher() {
            return false;
        }

        public final Setting<String> position = choice("position", "top_right", "top_right", "top_left",
                "bottom_right", "bottom_left", "center");
        public final Setting<Integer> duration = integer("duration", 4, 1, 20);
        public final Setting<String> animation = choice("animation", "slide", "slide", "fade", "scale");
        public final Setting<Integer> background = color("background", 0xCC0B0F18);
        public final Setting<Integer> opacity = integer("opacity", 92, 20, 100);
        public final Setting<Integer> radius = integer("corner_radius", 12, 0, 26);
        public final Setting<Boolean> sound = bool("sound", false);
        public final Setting<String> categories = text("notification_categories", "downloads,mods,updates,friends,system");

        public Notifications() {
            super("notifications");
        }
    }
}
