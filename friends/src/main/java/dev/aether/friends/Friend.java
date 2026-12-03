package dev.aether.friends;

import dev.aether.core.json.Json;

/** One friend, either local-only or synced from the configured backend. */
public final class Friend {
    public String id = "";
    public String name = "";
    public String uuid = "";
    public String group = "friends";
    public boolean favourite;
    public boolean blocked;
    public String note = "";
    public long addedAt = System.currentTimeMillis();
    public long lastSeen;
    public String status = "unknown";
    public boolean synced;

    public Json write() {
        return Json.object()
                .put("id", id).put("name", name).put("uuid", uuid).put("group", group)
                .put("favourite", favourite).put("blocked", blocked).put("note", note)
                .put("addedAt", addedAt).put("lastSeen", lastSeen).put("status", status)
                .put("synced", synced);
    }

    public static Friend from(Json json) {
        Friend friend = new Friend();
        friend.id = json.get("id").asString("");
        friend.name = json.get("name").asString("");
        friend.uuid = json.get("uuid").asString("");
        friend.group = json.get("group").asString("friends");
        friend.favourite = json.get("favourite").asBoolean(false);
        friend.blocked = json.get("blocked").asBoolean(false);
        friend.note = json.get("note").asString("");
        friend.addedAt = json.get("addedAt").asLong(System.currentTimeMillis());
        friend.lastSeen = json.get("lastSeen").asLong(0);
        friend.status = json.get("status").asString("unknown");
        friend.synced = json.get("synced").asBoolean(false);
        return friend;
    }

    public String initial() {
        return name == null || name.isBlank() ? "?" : name.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
    }
}
