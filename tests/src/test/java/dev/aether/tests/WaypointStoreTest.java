package dev.aether.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.aether.core.client.GameState;
import dev.aether.hud.WaypointStore;

class WaypointStoreTest {

    @Test
    void startsEmptyAndPersistsCreateEditAndDelete(@TempDir Path home) {
        Path file = home.resolve("waypoints.json");
        WaypointStore store = new WaypointStore(file);
        assertEquals(0, store.count(), "only user-created locations are stored");

        GameState.Waypoint created = store.add("Base", 10, 64, -20, "minecraft:overworld",
                0xFF5EEAD4, "star", "Farm chests");
        assertEquals(1, new WaypointStore(file).count(), "a change must be written immediately");

        WaypointStore reloaded = new WaypointStore(file);
        GameState.Waypoint stored = reloaded.find(created.id()).orElseThrow();
        assertEquals("Base", stored.name());
        assertEquals("star", stored.icon());
        assertEquals("Farm chests", stored.notes());
        assertEquals(0xFF5EEAD4, stored.color());

        reloaded.update(created.id(), "Storage", 11.5, 65, -21.5, "minecraft:the_nether",
                0xFFFBBF24, "flag", "Edited");
        WaypointStore second = new WaypointStore(file);
        GameState.Waypoint edited = second.find(created.id()).orElseThrow();
        assertEquals("Storage", edited.name());
        assertEquals("minecraft:the_nether", edited.dimension());
        assertEquals(11.5, edited.x());

        assertTrue(second.remove(created.id()));
        assertEquals(0, new WaypointStore(file).count(), "deleting must persist too");
    }

    @Test
    void rejectsInvalidInputAndSanitisesUnknownValues(@TempDir Path home) {
        WaypointStore store = new WaypointStore(home.resolve("waypoints.json"));
        assertThrows(IllegalArgumentException.class,
                () -> store.add("  ", 1, 2, 3, "minecraft:overworld", 0xFF8C9EFF, "home", ""));
        assertThrows(IllegalArgumentException.class,
                () -> store.add("Broken", Double.NaN, 2, 3, "minecraft:overworld", 0xFF8C9EFF, "home", ""));
        store.add("Duplicate", 1, 2, 3, "minecraft:overworld", 0xFF8C9EFF, "home", "");
        assertThrows(IllegalArgumentException.class,
                () -> store.add("Duplicate", 4, 5, 6, "minecraft:overworld", 0xFF8C9EFF, "home", ""));

        GameState.Waypoint clamped = store.add("Far", 99_000_000, -99_000_000, 4,
                "custom:dimension", 0x112233, "not-an-icon", "note");
        assertEquals(30_000_000, clamped.x());
        assertEquals(-30_000_000, clamped.y());
        assertEquals("minecraft:overworld", clamped.dimension());
        assertEquals("pin", clamped.icon());
        assertEquals(0xFF112233, clamped.color());
    }

    @Test
    void malformedImportLeavesTheSourceFileUntouched(@TempDir Path home) throws Exception {
        Path source = home.resolve("broken.json");
        Files.writeString(source, "{ this is not json");
        WaypointStore store = new WaypointStore(home.resolve("target.json"));
        assertThrows(IllegalArgumentException.class, () -> store.importFrom(source));
        assertTrue(Files.exists(source), "the user's source file must not be moved");
        assertEquals("{ this is not json", Files.readString(source));
    }

    @Test
    void failedWritesRollBackAndAreReported(@TempDir Path home) throws Exception {
        Path directory = home.resolve("not-a-file");
        Files.createDirectories(directory);
        WaypointStore store = new WaypointStore(directory);
        assertThrows(RuntimeException.class, () -> store.add("Base", 0, 64, 0,
                "minecraft:overworld", 0xFF8C9EFF, "home", ""));
        assertEquals(0, store.count(), "a failed write must not leave the waypoint in memory");
        assertThrows(RuntimeException.class, () -> store.exportTo(directory));
    }

    @Test
    void exportImportRoundTripsAndMergesWithoutDuplicates(@TempDir Path home) {
        WaypointStore source = new WaypointStore(home.resolve("source.json"));
        source.add("Spawn", 0, 70, 0, "minecraft:overworld", 0xFFFB7185, "flag", "Start");
        Path export = source.exportTo(home.resolve("export.json"));

        WaypointStore target = new WaypointStore(home.resolve("target.json"));
        assertEquals(1, target.importFrom(export), "only the new waypoint is merged");
        assertEquals(1, target.count());
        assertEquals(0, target.importFrom(export), "importing the same file again must add nothing");
        assertTrue(target.find("spawn").isPresent());
    }
}
