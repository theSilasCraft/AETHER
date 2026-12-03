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
 * AETHER. A public client id from the user's own Azure app registration is required; no
 * client secret exists or is stored.</p>
 */
public final class MicrosoftAuth {

    private static final String DEVICE_CODE = "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode";
    private static final String TOKEN = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token";
    private static final String XBL = "https://user.auth.xboxlive.com/user/authenticate";
    private static final String XSTS = "https://xsts.auth.xboxlive.com/xsts/authorize";
    private static final String MC_LOGIN = "https://api.minecraftservices.com/authentication/login_with_xbox";
    private static final String MC_PROFILE = "https://api.minecraftservices.com/minecraft/profile";
    private static final String SCOPE = "XboxLive.signin offline_access";

    public record DeviceCode(String deviceCode, String userCode, String verificationUri, int expiresIn,
                             int interval, String message) {
    }

    public record Session(String accountId, String name, String skinUrl, String accessToken,
                          String refreshToken, long expiresAt, String xuid) {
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

    private final Http http;

    public MicrosoftAuth(Http http) {
        this.http = http;
    }

    public DeviceCode requestDeviceCode(String clientId) {
        requireClientId(clientId);
        Json json = http.postForm(DEVICE_CODE, Map.of("client_id", clientId, "scope", SCOPE), Map.of()).json();
        String deviceCode = json.get("device_code").asString("");
        if (deviceCode.isBlank()) throw new AuthException("Microsoft did not return a device code", "invalid_response");
        return new DeviceCode(deviceCode, json.get("user_code").asString(""),
                json.get("verification_uri").asString("https://microsoft.com/link"),
                json.get("expires_in").asInt(900), Math.max(2, json.get("interval").asInt(5)),
                json.get("message").asString(""));
    }

    /** Polls the token endpoint once. Returns null while the user has not finished signing in. */
    public Json pollToken(String clientId, String deviceCode) {
        requireClientId(clientId);
        try {
            return http.postForm(TOKEN, Map.of(
                    "grant_type", "urn:ietf:params:oauth:grant-type:device_code",
                    "client_id", clientId,
                    "device_code", deviceCode), Map.of()).json();
        } catch (Http.HttpException e) {
            String body = e.body();
            if (body.contains("authorization_pending")) return null;
            if (body.contains("slow_down")) throw new AuthException("Polling too quickly", "slow_down");
            if (body.contains("expired_token")) throw new AuthException("The sign-in code expired", "expired_token");
            if (body.contains("access_denied")) throw new AuthException("Sign-in was cancelled", "access_denied");
            throw new AuthException("Microsoft sign-in failed: " + e.getMessage(), "token_error");
        }
    }

    /** Completes the full chain from a Microsoft access/refresh token pair. */
    public Session complete(String clientId, String microsoftAccessToken, String refreshToken) {
        Json xbl = http.postJson(XBL, Json.object()
                .put("Properties", Json.object()
                        .put("AuthMethod", "RPS")
                        .put("SiteName", "user.auth.xboxlive.com")
                        .put("RpsTicket", "d=" + microsoftAccessToken))
                .put("RelyingParty", "http://auth.xboxlive.com")
                .put("TokenType", "JWT"), Map.of()).json();
        String xblToken = xbl.get("Token").asString("");
        String uhs = xbl.get("DisplayClaims").get("xui").at(0).get("uhs").asString("");
        if (xblToken.isBlank()) throw new AuthException("Xbox Live rejected the sign-in", "xbl_failed");

        Json xsts;
        try {
            xsts = http.postJson(XSTS, Json.object()
                    .put("Properties", Json.object()
                            .put("SandboxId", "RETAIL")
                            .put("UserTokens", Json.array().add(xblToken)))
                    .put("RelyingParty", "rp://api.minecraftservices.com/")
                    .put("TokenType", "JWT"), Map.of()).json();
        } catch (Http.HttpException e) {
            if (e.status() == 401) {
                throw new AuthException("This Microsoft account has no Xbox profile. Create one at xbox.com, then try again.",
                        "no_xbox_account");
            }
            throw new AuthException("XSTS authorization failed: " + e.getMessage(), "xsts_failed");
        }
        String xstsToken = xsts.get("Token").asString("");
        if (xstsToken.isBlank()) {
            throw new AuthException("This account cannot sign in to Minecraft (child account or no game ownership)",
                    "xsts_denied");
        }

        Json mc = http.postJson(MC_LOGIN, Json.object()
                .put("identityToken", "XBL3.0 x=" + uhs + ";" + xstsToken), Map.of()).json();
        String accessToken = mc.get("access_token").asString("");
        long expiresIn = mc.get("expires_in").asLong(86400);
        if (accessToken.isBlank()) throw new AuthException("Minecraft rejected the token", "mc_login_failed");

        Json profile;
        try {
            profile = http.get(MC_PROFILE, Map.of("Authorization", "Bearer " + accessToken)).json();
        } catch (Http.HttpException e) {
            if (e.status() == 404) {
                throw new AuthException("This account does not own Minecraft Java Edition", "no_game");
            }
            throw new AuthException("Could not read the Minecraft profile", "profile_failed");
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
                System.currentTimeMillis() + expiresIn * 1000, uhs);
        Log.info("Signed in as " + name);
        return session;
    }

    public Session refresh(String clientId, String refreshToken) {
        requireClientId(clientId);
        Json json = http.postForm(TOKEN, Map.of(
                "grant_type", "refresh_token",
                "client_id", clientId,
                "refresh_token", refreshToken,
                "scope", SCOPE), Map.of()).json();
        String access = json.get("access_token").asString("");
        String newRefresh = json.get("refresh_token").asString(refreshToken);
        if (access.isBlank()) throw new AuthException("Token refresh failed", "refresh_failed");
        return complete(clientId, access, newRefresh);
    }

    private void requireClientId(String clientId) {
        if (clientId == null || clientId.isBlank()) {
            throw new AuthException("Add your Microsoft Azure client ID in Settings → Accounts first",
                    "missing_client_id");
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
