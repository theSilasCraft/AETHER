package dev.aether.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.aether.auth.AccountStore;
import dev.aether.auth.MicrosoftAuth;
import dev.aether.config.AppConfig;
import dev.aether.config.ConfigStore;
import dev.aether.core.AetherPaths;
import dev.aether.core.json.Json;
import dev.aether.cosmetics.Cosmetics;
import dev.aether.friends.FriendsStore;

class PersistenceSecurityTest {

    @TempDir
    Path temp;

    @Test
    void tokenVaultEncryptsAndRoundTripsWithoutPlaintext() throws Exception {
        Path dir = temp.resolve("accounts");
        MicrosoftAuth.TokenVault vault = new MicrosoftAuth.TokenVault(dir);
        Json accounts = Json.object().put("selected", "id").put("accounts",
                Json.array().add(Json.object().put("name", "Player").put("accessToken", "secret-token")));
        vault.write(accounts);
        byte[] raw = Files.readAllBytes(vault.dataFile());
        assertFalse(new String(raw, StandardCharsets.ISO_8859_1).contains("secret-token"));
        assertEquals("Player", vault.read().path("accounts").at(0).get("name").asString());
        assertEquals("secret-token", vault.read().path("accounts").at(0).get("accessToken").asString());
        if (System.getProperty("os.name", "").toLowerCase().contains("win")) return;
        Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(vault.dataFile());
        assertTrue(permissions.contains(PosixFilePermission.OWNER_READ));
        assertTrue(permissions.contains(PosixFilePermission.OWNER_WRITE));
        assertTrue(permissions.stream().noneMatch(p -> p.name().startsWith("OTHERS")));
    }

    @Test
    void tamperedVaultFailsClosed() throws Exception {
        Path dir = temp.resolve("tampered");
        MicrosoftAuth.TokenVault vault = new MicrosoftAuth.TokenVault(dir);
        vault.write(Json.object().put("accounts", Json.array()));
        byte[] raw = Files.readAllBytes(vault.dataFile());
        raw[raw.length - 1] ^= 0x01;
        Files.write(vault.dataFile(), raw);
        assertEquals(0, vault.read().size());
    }

    @Test
    void accountStorePersistsMultipleAccountsAndSelection() {
        Path dir = temp.resolve("store");
        AccountStore store = new AccountStore(dir);
        MicrosoftAuth.Session first = new MicrosoftAuth.Session("uuid-1", "Alex", "", "a", "r",
                System.currentTimeMillis() + 3600_000, "x1");
        MicrosoftAuth.Session second = new MicrosoftAuth.Session("uuid-2", "Steve", "", "b", "r",
                System.currentTimeMillis() + 3600_000, "x2");
        store.add(first);
        store.add(second);
        assertEquals(2, store.size());
        assertEquals("uuid-2", store.selected().id);
        store.select("uuid-1");
        AccountStore reloaded = new AccountStore(dir);
        assertEquals(2, reloaded.size());
        assertEquals("uuid-1", reloaded.selected().id);
        reloaded.remove("uuid-1");
        assertEquals("uuid-2", reloaded.selected().id);
    }

    @Test
    void friendsStoreKeepsPrivacyAndPreventsDuplicates() {
        FriendsStore store = new FriendsStore(temp.resolve("friends.json"));
        var friend = store.add("Alex", "", "close", "note");
        assertEquals(1, store.count());
        assertEquals("close", friend.group);
        assertTrue(store.groups().contains("close"));
        assertThrows(IllegalArgumentException.class, () -> store.add("alex", "", "", ""));
        store.toggleFavourite(friend);
        assertTrue(friend.favourite);
        store.setBlocked(friend, true);
        assertTrue(friend.blocked);
        store.addIncoming("Steve", "hi");
        assertEquals(1, store.incoming().size());
        assertEquals(1, store.pending().size());
        FriendsStore reloaded = new FriendsStore(temp.resolve("friends.json"));
        assertEquals(1, reloaded.count());
        assertTrue(reloaded.find("Alex").orElseThrow().blocked);
        assertEquals(1, reloaded.incoming().size());
    }

    @Test
    void apiKeysAreEncryptedAtRestAndReloadCorrectly() throws Exception {
        AetherPaths.overrideHome(temp.resolve("home"));
        try {
            Path file = temp.resolve("home/config/aether.json");
            ConfigStore store = new ConfigStore(file);
            AppConfig config = store.config();
            config.curseForgeApiKey = "curse-secret";
            config.friendBackendToken = "friend-secret";
            store.saveNow();
            String text = Files.readString(file);
            assertFalse(text.contains("curse-secret"));
            assertFalse(text.contains("friend-secret"));
            ConfigStore reloaded = new ConfigStore(file);
            assertEquals("curse-secret", reloaded.config().curseForgeApiKey);
            assertEquals("friend-secret", reloaded.config().friendBackendToken);
        } finally {
            AetherPaths.clearOverride();
        }
    }

    @Test
    void cosmeticsOnlyPersistAppearance() {
        Cosmetics cosmetics = new Cosmetics(temp.resolve("cosmetics.json"));
        var badge = Cosmetics.catalogue(Cosmetics.Type.BADGE).stream()
                .filter(item -> item.id().equals("badge_beta")).findFirst().orElseThrow();
        cosmetics.equip(badge);
        assertEquals("badge_beta", cosmetics.equipped(Cosmetics.Type.BADGE));
        Cosmetics reloaded = new Cosmetics(temp.resolve("cosmetics.json"));
        assertEquals("badge_beta", reloaded.equipped(Cosmetics.Type.BADGE));
        reloaded.reset();
        assertEquals("badge_aether", reloaded.equipped(Cosmetics.Type.BADGE));
        assertNotNull(Cosmetics.catalogue(Cosmetics.Type.THEME));
        assertEquals(4, Cosmetics.catalogue(Cosmetics.Type.BADGE).size());
    }
}
