package dev.aether.hud;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;

import dev.aether.core.AetherPaths;
import dev.aether.core.client.GameState;
import dev.aether.core.json.Json;
import dev.aether.core.json.JsonFile;

/**
 * Owns the user's own waypoints for one installation: validation, persistence, import and
 * export.
 *
 * <p>Only locations the user created are stored. Names stay in the language the user typed
 * them, coordinates are clamped to sensible world bounds, unknown icons/dimensions fall back
 * to safe values instead of breaking the HUD, and an invalid entry never replaces a valid
 * one. The file is resolved per installation ({@code aether-waypoints.json} in the instance
 * directory, or {@code config/waypoints.json} before an installation exists). Writes report
 * failure and roll the in-memory change back, so the UI never claims a save that did not
 * happen.</p>
 */
public final class WaypointStore {

    /** One colour choice: a stable token for translations and the ARGB value. */
    public record ColorChoice(String token, int argb) {
    }

    public static final List<ColorChoice> COLORS = List.of(
            new ColorChoice("blue", 0xFF8C9EFF),
            new ColorChoice("teal", 0xFF5EEAD4),
            new ColorChoice("amber", 0xFFFBBF24),
            new ColorChoice("rose", 0xFFFB7185),
            new ColorChoice("violet", 0xFFB7A6FF),
            new ColorChoice("lime", 0xFFA3E635));
    public static final List<String> ICONS = List.of("home", "portal", "star", "flag", "pin");
    public static final List<String> DIMENSIONS = List.of("minecraft:overworld",
            "minecraft:the_nether", "minecraft:the_end");

    private static final double WORLD_LIMIT = 30_000_000;
    private static final int DEFAULT_COLOR = COLORS.get(0).argb();

    private final Supplier<Path> file;
    private final List<GameState.Waypoint> waypoints = new ArrayList<>();

    public WaypointStore() {
        this(() -> AetherPaths.config().resolve("waypoints.json"));
    }

    public WaypointStore(Path file) {
        this(() -> file);
    }

    public WaypointStore(Supplier<Path> file) {
        if (file == null) throw new IllegalArgumentException("A waypoint file is required");
        this.file = file;
        load();
    }

    /** Reloads from the currently selected installation, e.g. after an instance switch. */
    public synchronized void reload() {
        load();
    }

    public synchronized void load() {
        waypoints.clear();
        Json root = JsonFile.read(file.get());
        for (Json entry : root.get("waypoints").values()) addInternal(entry);
    }

    private void save() {
        Json array = Json.array();
        for (GameState.Waypoint waypoint : waypoints) array.add(write(waypoint));
        JsonFile.writeChecked(file.get(), Json.object().put("version", 1).put("waypoints", array));
    }

    private Json write(GameState.Waypoint waypoint) {
        return Json.object()
                .put("id", waypoint.id())
                .put("name", waypoint.name())
                .put("x", waypoint.x())
                .put("y", waypoint.y())
                .put("z", waypoint.z())
                .put("dimension", waypoint.dimension())
                .put("color", waypoint.color())
                .put("icon", waypoint.icon())
                .put("notes", waypoint.notes());
    }

    private void addInternal(Json entry) {
        String name = cleanName(entry.get("name").asString(""));
        if (name.isBlank()) return;
        double x = entry.get("x").asDouble(Double.NaN);
        double y = entry.get("y").asDouble(Double.NaN);
        double z = entry.get("z").asDouble(Double.NaN);
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return;
        String dimension = cleanDimension(entry.get("dimension").asString(""));
        String id = cleanId(entry.get("id").asString(""));
        if (id.isBlank() || find(id).isPresent()) id = uniqueId(name);
        waypoints.add(new GameState.Waypoint(id, name, clamp(x), clamp(y), clamp(z), dimension,
                cleanColor(entry.get("color").asInt(DEFAULT_COLOR)),
                cleanIcon(entry.get("icon").asString("pin")),
                cleanNotes(entry.get("notes").asString(""))));
    }

    public synchronized List<GameState.Waypoint> all() {
        List<GameState.Waypoint> sorted = new ArrayList<>(waypoints);
        sorted.sort(Comparator.comparing(GameState.Waypoint::dimension)
                .thenComparing(w -> w.name().toLowerCase(Locale.ROOT)));
        return sorted;
    }

    public synchronized List<GameState.Waypoint> inDimension(String dimension) {
        String clean = cleanDimension(dimension);
        return all().stream().filter(w -> w.dimension().equals(clean)).toList();
    }

    public synchronized Optional<GameState.Waypoint> find(String id) {
        return waypoints.stream().filter(w -> w.id().equals(id)).findFirst();
    }

    /** Creates a waypoint; invalid names or coordinates are rejected, not clamped silently. */
    public synchronized GameState.Waypoint add(String name, double x, double y, double z,
                                              String dimension, int color, String icon, String notes) {
        String clean = cleanName(name);
        if (clean.isBlank()) throw new IllegalArgumentException("A waypoint name is required");
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("Waypoint coordinates must be finite numbers");
        }
        String cleanDimension = cleanDimension(dimension);
        if (nameTaken(clean, cleanDimension, null)) {
            throw new IllegalArgumentException("A waypoint with this name already exists in that dimension");
        }
        GameState.Waypoint waypoint = new GameState.Waypoint(uniqueId(clean), clean, clamp(x), clamp(y),
                clamp(z), cleanDimension, cleanColor(color), cleanIcon(icon), cleanNotes(notes));
        waypoints.add(waypoint);
        try {
            save();
        } catch (RuntimeException e) {
            waypoints.remove(waypoint);
            throw e;
        }
        return waypoint;
    }

    /** Replaces a waypoint in place, keeping its id stable for the HUD and exports. */
    public synchronized GameState.Waypoint update(String id, String name, double x, double y, double z,
                                                 String dimension, int color, String icon, String notes) {
        int index = indexOf(id);
        if (index < 0) throw new IllegalArgumentException("Unknown waypoint " + id);
        String clean = cleanName(name);
        if (clean.isBlank()) throw new IllegalArgumentException("A waypoint name is required");
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("Waypoint coordinates must be finite numbers");
        }
        String cleanDimension = cleanDimension(dimension);
        if (nameTaken(clean, cleanDimension, id)) {
            throw new IllegalArgumentException("A waypoint with this name already exists in that dimension");
        }
        GameState.Waypoint previous = waypoints.get(index);
        GameState.Waypoint waypoint = new GameState.Waypoint(id, clean, clamp(x), clamp(y), clamp(z),
                cleanDimension, cleanColor(color), cleanIcon(icon), cleanNotes(notes));
        waypoints.set(index, waypoint);
        try {
            save();
        } catch (RuntimeException e) {
            waypoints.set(index, previous);
            throw e;
        }
        return waypoint;
    }

    public synchronized boolean remove(String id) {
        int index = indexOf(id);
        if (index < 0) return false;
        GameState.Waypoint removed = waypoints.remove(index);
        try {
            save();
        } catch (RuntimeException e) {
            waypoints.add(index, removed);
            throw e;
        }
        return true;
    }

    /** Writes the same JSON shape that {@link #importFrom(Path)} reads. */
    public synchronized Path exportTo(Path target) {
        if (target == null) throw new IllegalArgumentException("An export path is required");
        Json array = Json.array();
        for (GameState.Waypoint waypoint : waypoints) array.add(write(waypoint));
        JsonFile.writeChecked(target, Json.object().put("version", 1).put("waypoints", array));
        return target;
    }

    /**
     * Merges waypoints from an exported file. Existing ids and names in the same dimension
     * are kept, so importing never silently overwrites the user's own locations. A malformed
     * file is rejected without renaming or moving the user's source file.
     */
    public synchronized int importFrom(Path source) {
        if (source == null) throw new IllegalArgumentException("An import path is required");
        Json root = JsonFile.readStrict(source);
        if (!root.get("waypoints").isArray()) {
            throw new IllegalArgumentException("The selected file has no waypoint list");
        }
        List<GameState.Waypoint> before = new ArrayList<>(waypoints);
        int added = 0;
        try {
            for (Json entry : root.get("waypoints").values()) {
                String name = cleanName(entry.get("name").asString(""));
                double x = entry.get("x").asDouble(Double.NaN);
                double y = entry.get("y").asDouble(Double.NaN);
                double z = entry.get("z").asDouble(Double.NaN);
                if (name.isBlank() || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
                    continue;
                }
                String dimension = cleanDimension(entry.get("dimension").asString(""));
                String id = cleanId(entry.get("id").asString(""));
                if (!id.isBlank() && find(id).isPresent()) continue;
                if (nameTaken(name, dimension, null)) continue;
                if (id.isBlank()) id = uniqueId(name);
                waypoints.add(new GameState.Waypoint(id, name, clamp(x), clamp(y), clamp(z), dimension,
                        cleanColor(entry.get("color").asInt(DEFAULT_COLOR)),
                        cleanIcon(entry.get("icon").asString("pin")),
                        cleanNotes(entry.get("notes").asString(""))));
                added++;
            }
            if (added > 0) save();
        } catch (RuntimeException e) {
            waypoints.clear();
            waypoints.addAll(before);
            throw e;
        }
        return added;
    }

    public synchronized int count() {
        return waypoints.size();
    }

    /* ----------------------------------------------------------------- sanitation */

    private int indexOf(String id) {
        for (int i = 0; i < waypoints.size(); i++) {
            if (waypoints.get(i).id().equals(id)) return i;
        }
        return -1;
    }

    private boolean nameTaken(String name, String dimension, String exceptId) {
        for (GameState.Waypoint waypoint : waypoints) {
            if (exceptId != null && waypoint.id().equals(exceptId)) continue;
            if (waypoint.dimension().equals(dimension) && waypoint.name().equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    private String uniqueId(String name) {
        String base = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (base.isBlank()) base = "waypoint";
        if (base.length() > 48) base = base.substring(0, 48);
        String candidate = base;
        int counter = 2;
        while (find(candidate).isPresent()) candidate = base + "-" + counter++;
        return candidate;
    }

    private static String cleanId(String id) {
        if (id == null) return "";
        String clean = id.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9-]", "");
        return clean.length() > 64 ? clean.substring(0, 64) : clean;
    }

    private static String cleanName(String name) {
        String clean = name == null ? "" : name.replaceAll("[\\p{Cntrl}]", "").trim();
        return clean.length() > 48 ? clean.substring(0, 48) : clean;
    }

    private static String cleanNotes(String notes) {
        String clean = notes == null ? "" : notes.replaceAll("[\\p{Cntrl}]", " ").trim();
        return clean.length() > 200 ? clean.substring(0, 200) : clean;
    }

    private static String cleanDimension(String dimension) {
        for (String allowed : DIMENSIONS) {
            if (allowed.equalsIgnoreCase(dimension == null ? "" : dimension.trim())) return allowed;
        }
        return DIMENSIONS.get(0);
    }

    private static String cleanIcon(String icon) {
        String clean = icon == null ? "" : icon.trim().toLowerCase(Locale.ROOT);
        return ICONS.contains(clean) ? clean : "pin";
    }

    private static int cleanColor(int color) {
        return (color >>> 24) == 0 ? color | 0xFF000000 : color;
    }

    private static double clamp(double value) {
        return Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, value));
    }
}
