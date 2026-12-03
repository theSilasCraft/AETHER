package dev.aether.social;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import dev.aether.core.json.Json;
import dev.aether.net.Http;

/**
 * Optional private messages and group chats.
 *
 * <p>Messages require the authenticated AETHER social backend, because delivering messages
 * between accounts cannot be done locally. Without a backend the API reports availability
 * as false and the UI explains the requirement rather than queueing undeliverable text.</p>
 */
public final class SocialService {

    public record Message(String id, String conversationId, String sender, String body, long sentAt,
                          boolean own) {
    }

    private final Http http;
    private final Supplier<String> baseUrl;
    private final Supplier<String> token;

    public SocialService(Http http, Supplier<String> baseUrl, Supplier<String> token) {
        this.http = http;
        this.baseUrl = baseUrl;
        this.token = token;
    }

    public boolean available() {
        return baseUrl.get() != null && !baseUrl.get().isBlank()
                && token.get() != null && !token.get().isBlank();
    }

    private String endpoint(String path) {
        String base = baseUrl.get();
        if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        return base + path;
    }

    public List<Message> conversation(String friendId) {
        if (!available()) return List.of();
        Json json = http.get(endpoint("/v1/conversations/" + Http.encodeQuery(friendId) + "/messages"),
                Map.of("Authorization", "Bearer " + token.get())).json();
        List<Message> messages = new ArrayList<>();
        for (Json entry : json.get("messages").values()) {
            messages.add(new Message(entry.get("id").asString(""), friendId,
                    entry.get("sender").asString(""), entry.get("body").asString(""),
                    entry.get("sentAt").asLong(0), entry.get("own").asBoolean(false)));
        }
        return messages;
    }

    public Optional<Message> send(String friendId, String body) {
        if (!available()) return Optional.empty();
        Json json = http.postJson(endpoint("/v1/conversations/" + Http.encodeQuery(friendId) + "/messages"),
                Json.object().put("body", body), Map.of("Authorization", "Bearer " + token.get())).json();
        if (json.get("id").asString("").isBlank()) return Optional.empty();
        return Optional.of(new Message(json.get("id").asString(""), friendId,
                json.get("sender").asString(""), body, json.get("sentAt").asLong(System.currentTimeMillis()),
                true));
    }

    public void report(String target, String reason) {
        if (!available()) throw new IllegalStateException("Reporting requires the social backend");
        http.postJson(endpoint("/v1/reports"), Json.object()
                .put("target", target).put("reason", reason), Map.of("Authorization", "Bearer " + token.get()));
    }
}
