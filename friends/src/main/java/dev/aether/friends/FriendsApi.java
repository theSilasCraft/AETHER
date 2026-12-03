package dev.aether.friends;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import dev.aether.core.Log;
import dev.aether.core.json.Json;
import dev.aether.net.Http;

/**
 * Client for the optional AETHER friends backend. The contract is documented in
 * {@code documentation/backend.md}; without a configured base URL and token the
 * launcher keeps using the local roster and says so, instead of pretending to be online.
 *
 * <p>All requests are authenticated with the user's session token and never send UUIDs
 * supplied by other users for authorisation decisions.</p>
 */
public final class FriendsApi {

    public record RemoteFriend(String id, String name, String status, String group, boolean favourite,
                               boolean blocked) {
    }

    public record RemoteRequest(String id, String name, String message, String direction) {
    }

    public record Snapshot(List<RemoteFriend> friends, List<RemoteRequest> requests) {
    }

    private final Http http;
    private final Supplier<String> baseUrl;
    private final Supplier<String> token;

    public FriendsApi(Http http, Supplier<String> baseUrl, Supplier<String> token) {
        this.http = http;
        this.baseUrl = baseUrl;
        this.token = token;
    }

    public boolean configured() {
        String url = baseUrl.get();
        String auth = token.get();
        return validBaseUrl(url) && auth != null && !auth.isBlank();
    }

    /** Bearer tokens are only sent over HTTPS (loopback HTTP is allowed for local development). */
    private static boolean validBaseUrl(String url) {
        if (url == null || url.isBlank()) return false;
        try {
            java.net.URI uri = java.net.URI.create(url.trim());
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(java.util.Locale.ROOT);
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(java.util.Locale.ROOT);
            if (host.isBlank()) return false;
            boolean loopback = host.equals("localhost") || host.equals("127.0.0.1") || host.equals("::1");
            return scheme.equals("https") || (scheme.equals("http") && loopback);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private Map<String, String> headers() {
        return Map.of("Authorization", "Bearer " + token.get());
    }

    private String endpoint(String path) {
        String base = baseUrl.get();
        if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        return base + path;
    }

    public Optional<Snapshot> fetch() {
        if (!configured()) return Optional.empty();
        try {
            Json json = http.get(endpoint("/v1/friends"), headers()).json();
            List<RemoteFriend> friends = new ArrayList<>();
            for (Json entry : json.get("friends").values()) {
                friends.add(new RemoteFriend(entry.get("id").asString(""),
                        entry.get("name").asString(""), entry.get("status").asString("offline"),
                        entry.get("group").asString("friends"), entry.get("favourite").asBoolean(false),
                        entry.get("blocked").asBoolean(false)));
            }
            List<RemoteRequest> requests = new ArrayList<>();
            for (Json entry : json.get("requests").values()) {
                requests.add(new RemoteRequest(entry.get("id").asString(""),
                        entry.get("name").asString(""), entry.get("message").asString(""),
                        entry.get("direction").asString("incoming")));
            }
            return Optional.of(new Snapshot(friends, requests));
        } catch (RuntimeException e) {
            Log.warn("Friends backend unreachable: " + e.getMessage());
            return Optional.empty();
        }
    }

    public void sendRequest(String name) {
        requireConfigured();
        http.postJson(endpoint("/v1/friends/requests"), Json.object().put("name", name), headers());
    }

    public void accept(String requestId) {
        requireConfigured();
        http.postJson(endpoint("/v1/friends/requests/" + Http.encodeQuery(requestId) + "/accept"),
                Json.object(), headers());
    }

    public void reject(String requestId) {
        requireConfigured();
        http.postJson(endpoint("/v1/friends/requests/" + Http.encodeQuery(requestId) + "/reject"),
                Json.object(), headers());
    }

    public void remove(String friendId) {
        requireConfigured();
        http.delete(endpoint("/v1/friends/" + Http.encodeQuery(friendId)), headers());
    }

    public void block(String friendId, boolean blocked) {
        requireConfigured();
        http.postJson(endpoint("/v1/friends/" + Http.encodeQuery(friendId) + "/block"),
                Json.object().put("blocked", blocked), headers());
    }

    public void updatePrivacy(boolean shareStatus, boolean allowRequests) {
        if (!configured()) return;
        http.putJson(endpoint("/v1/presence"), Json.object()
                .put("shareStatus", shareStatus).put("allowRequests", allowRequests), headers());
    }

    private void requireConfigured() {
        if (!configured()) {
            throw new IllegalStateException("The friends backend is not configured");
        }
    }
}
