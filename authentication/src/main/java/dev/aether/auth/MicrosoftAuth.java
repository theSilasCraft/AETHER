package dev.aether.auth;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;

import dev.aether.core.Log;
import dev.aether.core.json.Json;
import dev.aether.net.Http;

/**
 * Official Microsoft → Xbox Live → XSTS → Minecraft authentication.
 *
 * <p>Uses the OAuth 2.0 device-code flow so the user never types a Microsoft password into
 * AETHER. Sign-in works without setup: {@link #BUILT_IN_CLIENT_ID} is the public client ID of
 * the official Minecraft Launcher, which is already approved for Minecraft services. It is a
 * public identifier, not a secret. Microsoft shows the consent page as “Minecraft Launcher”.</p>
 *
 * <p>A dedicated Microsoft Entra application can be supplied instead (public client, no
 * secret). Such an app must be approved for the Minecraft API before Microsoft accepts it.
 * The application ID that issued a session is stored with that account, so changing the
 * global default never invalidates previously signed-in accounts.</p>
 */
public final class MicrosoftAuth {

    /**
     * Public client ID used by the official Minecraft Launcher for the legacy Live Connect
     * device flow. It identifies the requesting application to Microsoft; it grants nothing
     * on its own and is not a password or secret.
     */
    public static final String BUILT_IN_CLIENT_ID = "00000000402b5328";

    /** Optional environment override, useful for portable builds and development. */
    public static final String CLIENT_ID_ENV = "AETHER_MICROSOFT_CLIENT_ID";

    private static final String DEVICE_CODE = "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode";
    private static final String TOKEN = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token";
    private static final String SCOPE = "XboxLive.signin offline_access";

    /* Legacy Live Connect endpoints used by the built-in public launcher client ID. */
    private static final String LEGACY_DEVICE_CODE = "https://login.live.com/oauth20_connect.srf";
    private static final String LEGACY_TOKEN = "https://login.live.com/oauth20_token.srf";
    private static final String LEGACY_SCOPE = "service::user.auth.xboxlive.com::MBI_SSL";

    private static final String DEVICE_GRANT = "urn:ietf:params:oauth:grant-type:device_code";

    private static final String XBL = "https://user.auth.xboxlive.com/user/authenticate";
    private static final String XSTS = "https://xsts.auth.xboxlive.com/xsts/authorize";
    private static final String MC_LOGIN = "https://api.minecraftservices.com/authentication/login_with_xbox";
    private static final String MC_PROFILE = "https://api.minecraftservices.com/minecraft/profile";

    /** Small transport seam so the full OAuth/Xbox/Minecraft chain can be tested offline. */
    public interface Transport {
        Json postForm(String url, Map<String, String> form, Map<String, String> headers);

        Json postJson(String url, Json body, Map<String, String> headers);

        Json get(String url, Map<String, String> headers);
    }

    public record DeviceCode(String deviceCode, String userCode, String verificationUri,
                             String verificationUriComplete, int expiresIn, int interval) {
        /** Direct link including the code when Microsoft provides one, otherwise the plain page. */
        public String verificationUrl() {
            return verificationUriComplete == null || verificationUriComplete.isBlank()
                    ? verificationUri : verificationUriComplete;
        }
    }

    public record Session(String accountId, String name, String skinUrl, String accessToken,
                          String refreshToken, long expiresAt, String xuid, String clientId) {

        /** Compatibility constructor for callers that only have legacy stored sessions. */
        public Session(String accountId, String name, String skinUrl, String accessToken,
                       String refreshToken, long expiresAt, String xuid) {
            this(accountId, name, skinUrl, accessToken, refreshToken, expiresAt, xuid, "");
        }

        public boolean expired() {
            return System.currentTimeMillis() > expiresAt - 60_000;
        }
    }

    public static final class AuthException extends RuntimeException {
        private final String code;

        public AuthException(String message, String code) {
            super(message);
            this.code = code;
        }

        public String code() {
            return code;
        }
    }

    /** Endpoint set, scope and ticket prefix for one client-ID family. */
    private record Flow(boolean legacy, String deviceUrl, String tokenUrl, String scope,
                        String ticketPrefix) {

        static Flow forClientId(String clientId) {
            return isLegacyClientId(clientId)
                    ? new Flow(true, LEGACY_DEVICE_CODE, LEGACY_TOKEN, LEGACY_SCOPE, "t=")
                    : new Flow(false, DEVICE_CODE, TOKEN, SCOPE, "d=");
        }

        Map<String, String> deviceForm(String clientId) {
            return legacy
                    ? Map.of("client_id", clientId, "scope", scope,
                            "response_type", "device_code")
                    : Map.of("client_id", clientId, "scope", scope);
        }

        Map<String, String> pollForm(String clientId, String deviceCode) {
            return legacy
                    ? Map.of("grant_type", DEVICE_GRANT, "client_id", clientId,
                            "device_code", deviceCode, "scope", scope)
                    : Map.of("grant_type", DEVICE_GRANT, "client_id", clientId,
                            "device_code", deviceCode);
        }

        Map<String, String> refreshForm(String clientId, String refreshToken) {
            return Map.of("grant_type", "refresh_token", "client_id", clientId,
                    "refresh_token", refreshToken, "scope", scope);
        }
    }

    private final Transport transport;

    public MicrosoftAuth(Http http) {
        this(new HttpTransport(http));
    }

    public MicrosoftAuth(Transport transport) {
        this.transport = transport;
    }

    /* ------------------------------------------------------------------ client ID */

    /**
     * Resolves the client ID without asking the user: a configured value wins, then the
     * optional environment override, then the built-in public launcher ID.
     */
    public static String effectiveClientId(String configured) {
        String value = configured == null ? "" : configured.trim();
        if (!value.isEmpty()) return value;
        String environment = System.getenv(CLIENT_ID_ENV);
        if (environment != null && isValidClientId(environment.trim())) return environment.trim();
        return BUILT_IN_CLIENT_ID;
    }

    public static String builtInClientId() {
        return BUILT_IN_CLIENT_ID;
    }

    /** Entra application IDs are GUIDs; the public launcher ID uses the 16-character form. */
    public static boolean isLegacyClientId(String clientId) {
        return clientId != null && clientId.trim().matches("[0-9a-fA-F]{16}");
    }

    public static boolean isModernClientId(String clientId) {
        return clientId != null && clientId.trim().matches(
                "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    }

    public static boolean isValidClientId(String clientId) {
        return isLegacyClientId(clientId) || isModernClientId(clientId);
    }

    /* ----------------------------------------------------------------- device flow */

    public DeviceCode requestDeviceCode(String clientId) {
        requireClientId(clientId);
        Flow flow = Flow.forClientId(clientId);
        Json json;
        try {
            json = transport.postForm(flow.deviceUrl(), flow.deviceForm(clientId), Map.of());
        } catch (Http.HttpException e) {
            throw deviceRequestFailure(e);
        }
        String deviceCode = json.get("device_code").asString("");
        if (deviceCode.isBlank()) {
            throw new AuthException("Microsoft did not return a device code", "invalid_response");
        }
        return new DeviceCode(deviceCode, json.get("user_code").asString(""),
                json.get("verification_uri").asString("https://www.microsoft.com/link"),
                json.get("verification_uri_complete").asString(""),
                json.get("expires_in").asInt(900), Math.max(2, json.get("interval").asInt(5)));
    }

    /** Polls the token endpoint once. Returns null while the user has not finished signing in. */
    public Json pollToken(String clientId, String deviceCode) {
        requireClientId(clientId);
        Flow flow = Flow.forClientId(clientId);
        try {
            return transport.postForm(flow.tokenUrl(), flow.pollForm(clientId, deviceCode), Map.of());
        } catch (Http.HttpException e) {
            String body = e.body();
            if (body.contains("authorization_pending")) return null;
            if (body.contains("slow_down")) {
                throw new AuthException("Microsoft asked to slow down", "slow_down");
            }
            if (body.contains("expired_token")) {
                throw new AuthException("The sign-in code expired", "expired_token");
            }
            if (body.contains("access_denied")) {
                throw new AuthException("Sign-in was cancelled", "access_denied");
            }
            if (body.contains("invalid_grant")) {
                throw new AuthException("The sign-in code is no longer valid", "expired_token");
            }
            throw new AuthException(providerDetail(e, "Microsoft sign-in failed"), "token_error");
        }
    }

    /** Completes the full chain from a Microsoft access/refresh token pair. */
    public Session complete(String clientId, String microsoftAccessToken, String refreshToken) {
        requireClientId(clientId);
        Flow flow = Flow.forClientId(clientId);
        Json xbl;
        try {
            xbl = transport.postJson(XBL, Json.object()
                    .put("Properties", Json.object()
                            .put("AuthMethod", "RPS")
                            .put("SiteName", "user.auth.xboxlive.com")
                            .put("RpsTicket", flow.ticketPrefix() + microsoftAccessToken))
                    .put("RelyingParty", "http://auth.xboxlive.com")
                    .put("TokenType", "JWT"), Map.of());
        } catch (Http.HttpException e) {
            throw new AuthException(providerDetail(e, "Xbox Live rejected the sign-in"),
                    "xbl_failed");
        }
        String xblToken = xbl.get("Token").asString("");
        String uhs = xbl.get("DisplayClaims").get("xui").at(0).get("uhs").asString("");
        if (xblToken.isBlank()) throw new AuthException("Xbox Live rejected the sign-in", "xbl_failed");

        Json xsts;
        try {
            xsts = transport.postJson(XSTS, Json.object()
                    .put("Properties", Json.object()
                            .put("SandboxId", "RETAIL")
                            .put("UserTokens", Json.array().add(xblToken)))
                    .put("RelyingParty", "rp://api.minecraftservices.com/")
                    .put("TokenType", "JWT"), Map.of());
        } catch (Http.HttpException e) {
            if (e.status() == 401) {
                String body = e.body() == null ? "" : e.body();
                if (body.contains("2148916238")) {
                    throw new AuthException("This is a child account. A family organizer must allow Minecraft in the Microsoft family settings.",
                            "xsts_child");
                }
                if (body.contains("2148916235")) {
                    throw new AuthException("Xbox Live is not available in this region.",
                            "xsts_region");
                }
                if (body.contains("2148916236") || body.contains("2148916237")) {
                    throw new AuthException("This account needs adult verification before it can sign in.",
                            "xsts_adult");
                }
                throw new AuthException("This Microsoft account has no Xbox profile. Create one at xbox.com, then try again.",
                        "no_xbox_account");
            }
            throw new AuthException(providerDetail(e,
                    "Xbox Live could not authorize the sign-in"), "xsts_failed");
        }
        String xstsToken = xsts.get("Token").asString("");
        if (xstsToken.isBlank()) {
            throw new AuthException("This account cannot sign in to Minecraft (child account or no game ownership)",
                    "xsts_denied");
        }

        Json mc;
        try {
            mc = transport.postJson(MC_LOGIN, Json.object()
                    .put("identityToken", "XBL3.0 x=" + uhs + ";" + xstsToken), Map.of());
        } catch (Http.HttpException e) {
            String detail = providerDetail(e, "");
            if (e.status() == 403 && detail.toLowerCase(java.util.Locale.ROOT)
                    .contains("app registration")) {
                throw new AuthException("This Microsoft application is not approved for Minecraft",
                        "mc_not_approved");
            }
            throw new AuthException(detail.isBlank() ? "Minecraft rejected the sign-in" : detail,
                    "mc_login_failed");
        }
        String accessToken = mc.get("access_token").asString("");
        long expiresIn = mc.get("expires_in").asLong(86400);
        if (accessToken.isBlank()) throw new AuthException("Minecraft rejected the token", "mc_login_failed");

        Json profile;
        try {
            profile = transport.get(MC_PROFILE, Map.of("Authorization", "Bearer " + accessToken));
        } catch (Http.HttpException e) {
            if (e.status() == 404) {
                throw new AuthException("This account does not own Minecraft Java Edition", "no_game");
            }
            throw new AuthException(providerDetail(e,
                    "Could not read the Minecraft profile"), "profile_failed");
        }
        String id = profile.get("id").asString("");
        String name = profile.get("name").asString("");
        String skin = "";
        for (Json skinEntry : profile.get("skins").values()) {
            if (skinEntry.get("state").asString("").equals("ACTIVE")) {
                skin = skinEntry.get("url").asString("");
                break;
            }
        }
        Session session = new Session(id, name, skin, accessToken, refreshToken,
                System.currentTimeMillis() + expiresIn * 1000, uhs, clientId);
        Log.info("Signed in as " + name);
        return session;
    }

    public Session refresh(String clientId, String refreshToken) {
        requireClientId(clientId);
        Flow flow = Flow.forClientId(clientId);
        Json json;
        try {
            json = transport.postForm(flow.tokenUrl(),
                    flow.refreshForm(clientId, refreshToken), Map.of());
        } catch (Http.HttpException e) {
            throw new AuthException(providerDetail(e, "Token refresh failed"), "refresh_failed");
        }
        String access = json.get("access_token").asString("");
        String newRefresh = json.get("refresh_token").asString(refreshToken);
        if (access.isBlank()) throw new AuthException("Token refresh failed", "refresh_failed");
        return complete(clientId, access, newRefresh);
    }

    private void requireClientId(String clientId) {
        if (clientId == null || clientId.isBlank()) {
            throw new AuthException("No Microsoft client ID is configured", "missing_client_id");
        }
        if (!isValidClientId(clientId)) {
            throw new AuthException("The Microsoft client ID is not a valid application ID",
                    "invalid_client_id");
        }
    }

    private AuthException deviceRequestFailure(Http.HttpException e) {
        String detail = providerDetail(e, "");
        String code = detail.contains("AADSTS700016") || detail.contains("unauthorized_client")
                || detail.contains("invalid_client") ? "invalid_client" : "request_failed";
        return new AuthException(detail.isBlank()
                ? "Microsoft rejected the sign-in request" : detail, code);
    }

    /** Extracts Microsoft's safe error description from a failed response. */
    private String providerDetail(Http.HttpException e, String fallback) {
        String body = e.body();
        if (body != null && !body.isBlank()) {
            try {
                Json json = Json.parse(body);
                String detail = json.get("error_description").asString("");
                if (detail.isBlank()) detail = json.get("errorMessage").asString("");
                if (detail.isBlank()) detail = json.get("error").asString("");
                if (!detail.isBlank()) {
                    return detail.length() > 300 ? detail.substring(0, 300) : detail;
                }
            } catch (RuntimeException ignored) {
                // Not JSON; fall through to the sanitized HTTP message.
            }
        }
        return fallback.isBlank() ? e.getMessage() : fallback;
    }

    private static final class HttpTransport implements Transport {
        private final Http http;

        HttpTransport(Http http) {
            this.http = http;
        }

        @Override
        public Json postForm(String url, Map<String, String> form, Map<String, String> headers) {
            return http.postForm(url, form, headers).json();
        }

        @Override
        public Json postJson(String url, Json body, Map<String, String> headers) {
            return http.postJson(url, body, headers).json();
        }

        @Override
        public Json get(String url, Map<String, String> headers) {
            return http.get(url, headers).json();
        }
    }

    /** Encrypts a token at rest with a locally generated AES key (owner-only permissions). */
    public static final class TokenVault {
        private final Path keyFile;
        private final Path dataFile;

        public TokenVault(Path directory) {
            this.keyFile = directory.resolve(".aether-key");
            this.dataFile = directory.resolve("accounts.enc");
        }

        public Path dataFile() {
            return dataFile;
        }

        public void write(Json accounts) {
            try {
                Files.createDirectories(dataFile.getParent());
                byte[] key = key();
                byte[] iv = new byte[12];
                new java.security.SecureRandom().nextBytes(iv);
                javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(javax.crypto.Cipher.ENCRYPT_MODE,
                        new javax.crypto.spec.SecretKeySpec(key, "AES"),
                        new javax.crypto.spec.GCMParameterSpec(128, iv));
                byte[] encrypted = cipher.doFinal(accounts.write().getBytes(StandardCharsets.UTF_8));
                byte[] out = new byte[iv.length + encrypted.length];
                System.arraycopy(iv, 0, out, 0, iv.length);
                System.arraycopy(encrypted, 0, out, iv.length, encrypted.length);
                Files.write(dataFile, out);
                restrict(dataFile);
            } catch (Exception e) {
                Log.error("Could not persist the account vault", e);
            }
        }

        public Json read() {
            if (!Files.isRegularFile(dataFile)) return Json.object();
            try {
                byte[] raw = Files.readAllBytes(dataFile);
                if (raw.length < 13) return Json.object();
                byte[] iv = java.util.Arrays.copyOfRange(raw, 0, 12);
                byte[] payload = java.util.Arrays.copyOfRange(raw, 12, raw.length);
                javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(javax.crypto.Cipher.DECRYPT_MODE,
                        new javax.crypto.spec.SecretKeySpec(key(), "AES"),
                        new javax.crypto.spec.GCMParameterSpec(128, iv));
                return Json.parse(new String(cipher.doFinal(payload), StandardCharsets.UTF_8));
            } catch (Exception e) {
                Log.warn("Stored accounts could not be decrypted: " + e.getMessage());
                return Json.object();
            }
        }

        private byte[] key() throws Exception {
            if (Files.isRegularFile(keyFile)) {
                byte[] existing = Base64.getDecoder().decode(Files.readString(keyFile).trim());
                if (existing.length == 32) return existing;
            }
            byte[] key = new byte[32];
            new java.security.SecureRandom().nextBytes(key);
            Files.createDirectories(keyFile.getParent());
            Files.writeString(keyFile, Base64.getEncoder().encodeToString(key));
            restrict(keyFile);
            return key;
        }

        private void restrict(Path path) {
            try {
                Files.setPosixFilePermissions(path, java.util.Set.of(
                        java.nio.file.attribute.PosixFilePermission.OWNER_READ,
                        java.nio.file.attribute.PosixFilePermission.OWNER_WRITE));
            } catch (IOException | UnsupportedOperationException ignored) {
                // Windows: file inherits the user profile ACL
            }
        }
    }

    public static String fingerprint(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest).substring(0, 12);
        } catch (Exception e) {
            return "unknown";
        }
    }
}
