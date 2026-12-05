package dev.aether.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.aether.auth.AccountStore;
import dev.aether.auth.MicrosoftAuth;
import dev.aether.core.json.Json;
import dev.aether.net.Http;

class MicrosoftAuthTest {

    private static final String GUID = "c36a9fb6-4f2a-41ff-90bd-ae7cc92031eb";
    private static final String LEGACY_DEVICE = "https://login.live.com/oauth20_connect.srf";
    private static final String LEGACY_TOKEN = "https://login.live.com/oauth20_token.srf";
    private static final String MODERN_DEVICE =
            "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode";
    private static final String XBL = "https://user.auth.xboxlive.com/user/authenticate";
    private static final String XSTS = "https://xsts.auth.xboxlive.com/xsts/authorize";
    private static final String MC_LOGIN =
            "https://api.minecraftservices.com/authentication/login_with_xbox";
    private static final String MC_PROFILE =
            "https://api.minecraftservices.com/minecraft/profile";

    @TempDir
    Path temp;

    @Test
    void builtInClientIdIsUsedWithoutConfiguration() {
        assertEquals("00000000402b5328", MicrosoftAuth.builtInClientId());
        assertEquals("00000000402b5328", MicrosoftAuth.effectiveClientId(""));
        assertEquals("00000000402b5328", MicrosoftAuth.effectiveClientId("   "));
        assertEquals("00000000402b5328", MicrosoftAuth.effectiveClientId(null));
        assertTrue(MicrosoftAuth.isValidClientId(MicrosoftAuth.builtInClientId()));
    }

    @Test
    void configuredEntraClientIdWins() {
        assertEquals(GUID, MicrosoftAuth.effectiveClientId("  " + GUID + "  "));
        assertFalse(MicrosoftAuth.effectiveClientId(GUID)
                .equals(MicrosoftAuth.builtInClientId()));
    }

    @Test
    void distinguishesLegacyAndEntraClientIds() {
        assertTrue(MicrosoftAuth.isLegacyClientId("00000000402b5328"));
        assertFalse(MicrosoftAuth.isLegacyClientId(GUID));
        assertTrue(MicrosoftAuth.isModernClientId(GUID));
        assertFalse(MicrosoftAuth.isModernClientId("00000000402b5328"));
        assertTrue(MicrosoftAuth.isValidClientId("00000000402b5328"));
        assertTrue(MicrosoftAuth.isValidClientId(GUID));
        assertFalse(MicrosoftAuth.isValidClientId("not-an-application-id"));
        assertFalse(MicrosoftAuth.isValidClientId(""));
    }

    @Test
    void verificationUrlPrefersDirectLinkAndFallsBackToThePage() {
        MicrosoftAuth.DeviceCode direct = new MicrosoftAuth.DeviceCode("device", "ABCD1234",
                "https://www.microsoft.com/link",
                "https://www.microsoft.com/link?otc=ABCD1234", 900, 5);
        assertEquals("https://www.microsoft.com/link?otc=ABCD1234", direct.verificationUrl());

        MicrosoftAuth.DeviceCode plain = new MicrosoftAuth.DeviceCode("device", "ABCD1234",
                "https://www.microsoft.com/link", "", 900, 5);
        assertEquals("https://www.microsoft.com/link", plain.verificationUrl());
    }

    @Test
    void invalidClientIdFailsBeforeAnyNetworkRequest() {
        FakeTransport transport = new FakeTransport();
        MicrosoftAuth auth = new MicrosoftAuth(transport);
        MicrosoftAuth.AuthException error = assertThrows(MicrosoftAuth.AuthException.class,
                () -> auth.requestDeviceCode("not-an-application-id"));
        assertEquals("invalid_client_id", error.code());
        assertTrue(transport.urls.isEmpty());
    }

    @Test
    void builtInClientIdUsesLiveConnectDeviceFlow() {
        FakeTransport transport = new FakeTransport();
        transport.responses.put(LEGACY_DEVICE, Json.object()
                .put("device_code", "dev").put("user_code", "ABCD1234")
                .put("verification_uri", "https://www.microsoft.com/link")
                .put("interval", 5).put("expires_in", 900));
        MicrosoftAuth auth = new MicrosoftAuth(transport);
        MicrosoftAuth.DeviceCode code = auth.requestDeviceCode(MicrosoftAuth.BUILT_IN_CLIENT_ID);
        assertEquals(LEGACY_DEVICE, transport.lastFormUrl);
        assertEquals("service::user.auth.xboxlive.com::MBI_SSL",
                transport.lastForm.get("scope"));
        assertEquals("device_code", transport.lastForm.get("response_type"));
        assertEquals("ABCD1234", code.userCode());
        assertEquals("https://www.microsoft.com/link", code.verificationUrl());
    }

    @Test
    void entraClientIdUsesConsumersDeviceFlow() {
        FakeTransport transport = new FakeTransport();
        transport.responses.put(MODERN_DEVICE, Json.object()
                .put("device_code", "dev").put("user_code", "WXYZ5678")
                .put("verification_uri", "https://microsoft.com/devicelogin"));
        MicrosoftAuth auth = new MicrosoftAuth(transport);
        auth.requestDeviceCode(GUID);
        assertEquals(MODERN_DEVICE, transport.lastFormUrl);
        assertEquals("XboxLive.signin offline_access", transport.lastForm.get("scope"));
        assertFalse(transport.lastForm.containsKey("response_type"));
    }

    @Test
    void pendingAndSlowDownAreDistinguished() {
        FakeTransport transport = new FakeTransport();
        MicrosoftAuth auth = new MicrosoftAuth(transport);
        transport.failures.put(LEGACY_TOKEN, new Http.HttpException("HTTP 400", 400,
                LEGACY_TOKEN, 0, "{\"error\":\"authorization_pending\"}"));
        assertNull(auth.pollToken(MicrosoftAuth.BUILT_IN_CLIENT_ID, "device"));

        transport.failures.put(LEGACY_TOKEN, new Http.HttpException("HTTP 400", 400,
                LEGACY_TOKEN, 0, "{\"error\":\"slow_down\"}"));
        MicrosoftAuth.AuthException slow = assertThrows(MicrosoftAuth.AuthException.class,
                () -> auth.pollToken(MicrosoftAuth.BUILT_IN_CLIENT_ID, "device"));
        assertEquals("slow_down", slow.code());

        transport.failures.put(LEGACY_TOKEN, new Http.HttpException("HTTP 400", 400,
                LEGACY_TOKEN, 0, "{\"error\":\"expired_token\"}"));
        MicrosoftAuth.AuthException expired = assertThrows(MicrosoftAuth.AuthException.class,
                () -> auth.pollToken(MicrosoftAuth.BUILT_IN_CLIENT_ID, "device"));
        assertEquals("expired_token", expired.code());
    }

    @Test
    void legacyAndEntraChainsUseTheCorrectTicketPrefix() {
        FakeTransport legacy = new FakeTransport();
        chain(legacy);
        MicrosoftAuth legacyAuth = new MicrosoftAuth(legacy);
        MicrosoftAuth.Session legacySession = legacyAuth.complete(
                MicrosoftAuth.BUILT_IN_CLIENT_ID, "msa-token", "refresh-token");
        assertEquals("t=msa-token", legacy.posted.get(XBL).get("Properties")
                .get("RpsTicket").asString(""));
        assertEquals("Alex", legacySession.name());
        assertEquals("uuid-1", legacySession.accountId());
        assertEquals("https://skin.example/alex.png", legacySession.skinUrl());
        assertEquals("uhs-1", legacySession.xuid());
        assertEquals(MicrosoftAuth.BUILT_IN_CLIENT_ID, legacySession.clientId());

        FakeTransport modern = new FakeTransport();
        chain(modern);
        MicrosoftAuth modernAuth = new MicrosoftAuth(modern);
        MicrosoftAuth.Session modernSession = modernAuth.complete(GUID, "msa-token", "refresh-token");
        assertEquals("d=msa-token", modern.posted.get(XBL).get("Properties")
                .get("RpsTicket").asString(""));
        assertEquals(GUID, modernSession.clientId());
    }

    @Test
    void refreshUsesTheTokenEndpointAndKeepsTheRotatedToken() {
        FakeTransport transport = new FakeTransport();
        chain(transport);
        transport.responses.put(LEGACY_TOKEN, Json.object()
                .put("access_token", "new-msa").put("refresh_token", "new-refresh"));
        MicrosoftAuth auth = new MicrosoftAuth(transport);
        MicrosoftAuth.Session session = auth.refresh(MicrosoftAuth.BUILT_IN_CLIENT_ID, "old-refresh");
        assertEquals(LEGACY_TOKEN, transport.lastFormUrl);
        assertEquals("refresh_token", transport.lastForm.get("grant_type"));
        assertEquals("old-refresh", transport.lastForm.get("refresh_token"));
        assertEquals(MicrosoftAuth.BUILT_IN_CLIENT_ID, transport.lastForm.get("client_id"));
        assertEquals("new-refresh", session.refreshToken());
        assertEquals(MicrosoftAuth.BUILT_IN_CLIENT_ID, session.clientId());
    }

    @Test
    void completeRejectsAnInvalidClientIdBeforeNetworkUse() {
        FakeTransport transport = new FakeTransport();
        MicrosoftAuth auth = new MicrosoftAuth(transport);
        MicrosoftAuth.AuthException error = assertThrows(MicrosoftAuth.AuthException.class,
                () -> auth.complete("not-an-application-id", "msa-token", "refresh-token"));
        assertEquals("invalid_client_id", error.code());
        assertTrue(transport.urls.isEmpty());
    }

    @Test
    void xboxLiveRejectionIsReportedAsItsOwnFailure() {
        FakeTransport transport = new FakeTransport();
        transport.failures.put(XBL, new Http.HttpException("HTTP 401", 401, XBL, 0,
                "{\"Identity\":\"0\",\"XErr\":\"2148916233\"}"));
        MicrosoftAuth auth = new MicrosoftAuth(transport);
        MicrosoftAuth.AuthException error = assertThrows(MicrosoftAuth.AuthException.class,
                () -> auth.complete(GUID, "msa-token", "refresh-token"));
        assertEquals("xbl_failed", error.code());
        assertTrue(error.getMessage().contains("Xbox Live"));
    }

    @Test
    void xstsChildAccountGetsItsOwnFailure() {
        FakeTransport transport = new FakeTransport();
        transport.responses.put(XBL, Json.object().put("Token", "xbl")
                .put("DisplayClaims", Json.object().put("xui",
                        Json.array().add(Json.object().put("uhs", "uhs-1")))));
        transport.failures.put(XSTS, new Http.HttpException("HTTP 401", 401, XSTS, 0,
                "{\"Identity\":\"0\",\"XErr\":\"2148916238\"}"));
        MicrosoftAuth auth = new MicrosoftAuth(transport);
        MicrosoftAuth.AuthException error = assertThrows(MicrosoftAuth.AuthException.class,
                () -> auth.complete(GUID, "msa-token", "refresh-token"));
        assertEquals("xsts_child", error.code());
    }

    @Test
    void minecraftAppRegistrationErrorIsRecognised() {
        FakeTransport transport = new FakeTransport();
        transport.responses.put(XBL, Json.object().put("Token", "xbl")
                .put("DisplayClaims", Json.object().put("xui",
                        Json.array().add(Json.object().put("uhs", "uhs-1")))));
        transport.responses.put(XSTS, Json.object().put("Token", "xsts"));
        transport.failures.put(MC_LOGIN, new Http.HttpException("HTTP 403", 403, MC_LOGIN, 0,
                "{\"path\":\"/authentication/login_with_xbox\","
                        + "\"errorMessage\":\"Invalid app registration, see aka.ms/AppRegInfo\"}"));
        MicrosoftAuth auth = new MicrosoftAuth(transport);
        MicrosoftAuth.AuthException error = assertThrows(MicrosoftAuth.AuthException.class,
                () -> auth.complete(GUID, "msa-token", "refresh-token"));
        assertEquals("mc_not_approved", error.code());
    }

    @Test
    void accountStoreRemembersTheIssuingClientId() {
        Path directory = temp.resolve("accounts-client-id");
        AccountStore store = new AccountStore(directory);
        store.add(new MicrosoftAuth.Session("uuid-1", "Alex", "", "a", "r",
                System.currentTimeMillis() + 3_600_000, "x1", GUID));
        AccountStore reloaded = new AccountStore(directory);
        assertEquals(GUID, reloaded.selected().clientId);
        assertEquals(GUID, reloaded.selected().effectiveClientId("fallback"));
        assertEquals("uuid-1", reloaded.selected().id);
    }

    private static void chain(FakeTransport transport) {
        transport.responses.put(XBL, Json.object().put("Token", "xbl")
                .put("DisplayClaims", Json.object().put("xui",
                        Json.array().add(Json.object().put("uhs", "uhs-1")))));
        transport.responses.put(XSTS, Json.object().put("Token", "xsts"));
        transport.responses.put(MC_LOGIN, Json.object()
                .put("access_token", "mc-token").put("expires_in", 3600));
        transport.responses.put(MC_PROFILE, Json.object()
                .put("id", "uuid-1").put("name", "Alex")
                .put("skins", Json.array().add(Json.object()
                        .put("state", "ACTIVE").put("url", "https://skin.example/alex.png"))));
    }

    private static final class FakeTransport implements MicrosoftAuth.Transport {
        private final Map<String, Json> responses = new HashMap<>();
        private final Map<String, Http.HttpException> failures = new HashMap<>();
        private final Map<String, Json> posted = new HashMap<>();
        private final List<String> urls = new ArrayList<>();
        private String lastFormUrl;
        private Map<String, String> lastForm;

        @Override
        public Json postForm(String url, Map<String, String> form, Map<String, String> headers) {
            urls.add(url);
            lastFormUrl = url;
            lastForm = form;
            if (failures.containsKey(url)) throw failures.get(url);
            return responses.getOrDefault(url, Json.object());
        }

        @Override
        public Json postJson(String url, Json body, Map<String, String> headers) {
            urls.add(url);
            posted.put(url, body);
            if (failures.containsKey(url)) throw failures.get(url);
            return responses.getOrDefault(url, Json.object());
        }

        @Override
        public Json get(String url, Map<String, String> headers) {
            urls.add(url);
            if (failures.containsKey(url)) throw failures.get(url);
            return responses.getOrDefault(url, Json.object());
        }
    }
}
