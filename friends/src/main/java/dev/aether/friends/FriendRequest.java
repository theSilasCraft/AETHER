package dev.aether.friends;

import dev.aether.core.json.Json;

/** A friend request, local or delivered through the backend. */
public final class FriendRequest {
    public enum Direction { INCOMING, OUTGOING }

    public String id = "";
    public String name = "";
    public String message = "";
    public Direction direction = Direction.OUTGOING;
    public long createdAt = System.currentTimeMillis();
    public String status = "pending";

    public Json write() {
        return Json.object().put("id", id).put("name", name).put("message", message)
                .put("direction", direction.name()).put("createdAt", createdAt).put("status", status);
    }

    public static FriendRequest from(Json json) {
        FriendRequest request = new FriendRequest();
        request.id = json.get("id").asString("");
        request.name = json.get("name").asString("");
        request.message = json.get("message").asString("");
        request.direction = "INCOMING".equalsIgnoreCase(json.get("direction").asString("OUTGOING"))
                ? Direction.INCOMING : Direction.OUTGOING;
        request.createdAt = json.get("createdAt").asLong(System.currentTimeMillis());
        request.status = json.get("status").asString("pending");
        return request;
    }

    public boolean incoming() {
        return direction == Direction.INCOMING;
    }

    public boolean pending() {
        return "pending".equals(status);
    }
}
