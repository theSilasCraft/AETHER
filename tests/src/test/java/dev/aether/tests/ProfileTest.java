package dev.aether.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.aether.core.json.Json;
import dev.aether.profiles.Profile;
import dev.aether.profiles.ProfileManager;

class ProfileTest {

    @TempDir
    Path temp;

    @Test
    void createsDuplicatesRenamesAndPersistsProfiles() {
        ProfileManager manager = new ProfileManager(temp);
        Profile first = manager.create("Crystal PvP");
        first.language = "de_de";
        first.modules = Json.object().put("fps", Json.object().put("enabled", true));
        manager.save(first);

        Profile copy = manager.duplicate(first, "Crystal PvP");
        assertNotEquals(first.id, copy.id);
        assertEquals("Crystal PvP", copy.name);
        assertEquals(2, manager.size());

        manager.rename(copy, "  Ranked  ");
        assertEquals("Ranked", copy.name);

        ProfileManager reloaded = new ProfileManager(temp);
        assertEquals(2, reloaded.size());
        assertEquals("de_de", reloaded.find(first.id).orElseThrow().language);
        assertTrue(Files.isRegularFile(temp.resolve(first.id + ".json")));
    }

    @Test
    void defaultProfileIsUnique() {
        ProfileManager manager = new ProfileManager(temp);
        Profile a = manager.create("A");
        Profile b = manager.create("B");
        manager.setDefault(a);
        assertTrue(a.isDefault);
        manager.setDefault(b);
        assertFalse(a.isDefault);
        assertTrue(b.isDefault);
        assertEquals(b.id, manager.defaultProfile().id);
        manager.delete(b);
        assertEquals(a.id, manager.defaultProfile().id);
        assertTrue(manager.defaultProfile().isDefault);
    }

    @Test
    void resetClearsConfigurationButKeepsIdentity() {
        ProfileManager manager = new ProfileManager(temp);
        Profile profile = manager.create("Loadout");
        profile.language = "de_de";
        profile.hud = Json.object().put("fps", Json.object());
        manager.save(profile);
        manager.reset(profile);
        assertEquals("Loadout", profile.name);
        assertEquals("en_us", profile.language);
        assertEquals(0, profile.hud.size());
    }

    @Test
    void importsAsANewCopyAndRejectsForeignFiles() throws Exception {
        ProfileManager source = new ProfileManager(temp.resolve("source"));
        Profile original = source.create("Shared");
        original.modules = Json.object().put("fps", Json.object().put("enabled", true));
        source.save(original);
        Path exported = source.exportProfile(original, temp.resolve("shared.aetherprofile.json"));

        ProfileManager target = new ProfileManager(temp.resolve("target"));
        Profile imported = target.importProfile(exported);
        assertNotEquals(original.id, imported.id);
        assertFalse(imported.isDefault);
        assertTrue(imported.name.contains("imported"));

        Path invalid = temp.resolve("invalid.json");
        Files.writeString(invalid, "{\"type\":\"something-else\"}");
        assertThrows(IllegalArgumentException.class, () -> target.importProfile(invalid));
    }

    @Test
    void sanitisesUnsafeNamesAndIds() {
        String pathLike = Profile.sanitiseId("../../etc/passwd");
        assertFalse(pathLike.contains(".."));
        assertFalse(pathLike.contains("/"));
        assertEquals("my-profile", Profile.sanitiseId("My Profile!"));
        assertEquals(48, Profile.sanitiseName("x".repeat(120)).length());
        assertEquals("Profile", Profile.sanitiseName("   "));
        assertEquals("A B", Profile.sanitiseName("A\u0000 B"));
    }
}
