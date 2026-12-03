package dev.aether.friends;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import dev.aether.core.AetherPaths;
import dev.aether.core.json.Json;
import dev.aether.core.json.JsonFile;

/** Local-first friends data. Network synchronisation is a separate, optional service. */
public final class FriendsStore {

    private final Path file;
    private final List<Friend> friends = new ArrayList<>();
    private final List<FriendRequest> requests = new ArrayList<>();
    private final Set<String> groups = new LinkedHashSet<>(List.of("friends", "close", "other"));
    public boolean shareStatus = true;
    public boolean allowRequests = true;
    public boolean notifyRequests = true;

    public FriendsStore() {
        this(AetherPaths.config().resolve("friends.json"));
    }

    public FriendsStore(Path file) {
        this.file = file;
        groups.add("friends");
        load();
    }

    public void load() {
        friends.clear();
        requests.clear();
        Json json = JsonFile.read(file);
        for (Json entry : json.get("friends").values()) friends.add(Friend.from(entry));
        for (Json entry : json.get("requests").values()) requests.add(FriendRequest.from(entry));
        for (Json entry : json.get("groups").values()) {
            String group = entry.asString("");
            if (!group.isBlank()) groups.add(group);
        }
        shareStatus = json.get("shareStatus").asBoolean(true);
        allowRequests = json.get("allowRequests").asBoolean(true);
        notifyRequests = json.get("notifyRequests").asBoolean(true);
    }

    public void save() {
        Json friendArray = Json.array();
        for (Friend friend : friends) friendArray.add(friend.write());
        Json requestArray = Json.array();
        for (FriendRequest request : requests) requestArray.add(request.write());
        Json groupArray = Json.array();
        for (String group : groups) groupArray.add(group);
        JsonFile.write(file, Json.object()
                .put("friends", friendArray)
                .put("requests", requestArray)
                .put("groups", groupArray)
                .put("shareStatus", shareStatus)
                .put("allowRequests", allowRequests)
                .put("notifyRequests", notifyRequests));
    }

    public List<Friend> all() {
        List<Friend> sorted = new ArrayList<>(friends);
        sorted.sort(Comparator.comparing((Friend f) -> !f.favourite)
                .thenComparing(f -> f.name == null ? "" : f.name.toLowerCase(Locale.ROOT)));
        return sorted;
    }

    public Optional<Friend> find(String idOrName) {
        return friends.stream().filter(f -> f.id.equals(idOrName) || f.name.equalsIgnoreCase(idOrName))
                .findFirst();
    }

    public Friend add(String name, String uuid, String group, String note) {
        String clean = name == null ? "" : name.trim();
        if (clean.isBlank()) throw new IllegalArgumentException("A friend name is required");
        if (find(clean).isPresent()) throw new IllegalArgumentException(clean + " is already in your friends list");
        Friend friend = new Friend();
        friend.id = uuid == null || uuid.isBlank() ? "local-" + UUID.randomUUID() : uuid;
        friend.name = clean.length() > 32 ? clean.substring(0, 32) : clean;
        friend.uuid = uuid == null ? "" : uuid.trim();
        friend.group = group == null || group.isBlank() ? "friends" : group;
        friend.note = note == null ? "" : note;
        friends.add(friend);
        groups.add(friend.group);
        save();
        return friend;
    }

    public void remove(String id) {
        friends.removeIf(f -> f.id.equals(id));
        requests.removeIf(r -> r.id.equals(id));
        save();
    }

    public void update(Friend friend) {
        friend.group = friend.group == null || friend.group.isBlank() ? "friends" : friend.group;
        groups.add(friend.group);
        save();
    }

    public void setBlocked(Friend friend, boolean blocked) {
        friend.blocked = blocked;
        save();
    }

    public void toggleFavourite(Friend friend) {
        friend.favourite = !friend.favourite;
        save();
    }

    public FriendRequest request(String name, String message) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("A player name is required");
        FriendRequest request = new FriendRequest();
        request.id = "req-" + UUID.randomUUID();
        request.name = name.trim();
        request.message = message == null ? "" : message.trim();
        request.direction = FriendRequest.Direction.OUTGOING;
        requests.add(request);
        save();
        return request;
    }

    public void accept(FriendRequest request) {
        request.status = "accepted";
        // The backend may already have added this friend during a sync; accepting must be
        // idempotent instead of throwing after a successful request.
        if (find(request.name).isEmpty()) add(request.name, "", "friends", "");
        save();
    }

    public void reject(FriendRequest request) {
        request.status = "rejected";
        save();
    }

    public void addIncoming(String name, String message) {
        FriendRequest request = new FriendRequest();
        request.id = "req-" + UUID.randomUUID();
        request.name = name;
        request.message = message;
        request.direction = FriendRequest.Direction.INCOMING;
        requests.add(request);
        save();
    }

    public List<FriendRequest> requests() {
        return List.copyOf(requests);
    }

    public List<FriendRequest> pending() {
        return requests.stream().filter(FriendRequest::pending).toList();
    }

    public List<FriendRequest> incoming() {
        return requests.stream().filter(r -> r.pending() && r.incoming()).toList();
    }

    public List<FriendRequest> outgoing() {
        return requests.stream().filter(r -> r.pending() && !r.incoming()).toList();
    }

    public Set<String> groups() {
        return Set.copyOf(groups);
    }

    public String addGroup(String name) {
        String clean = name == null ? "" : name.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
        if (!clean.isBlank()) {
            groups.add(clean);
            save();
        }
        return clean;
    }

    /** Moves a friend to a group, creating the group when necessary. */
    public void setGroup(Friend friend, String name) {
        if (friend == null) return;
        String clean = addGroup(name);
        if (clean.isBlank()) return;
        friend.group = clean;
        save();
    }

    public List<Friend> search(String query) {
        String q = query == null ? "" : query.toLowerCase(Locale.ROOT);
        return all().stream().filter(f -> q.isBlank()
                || f.name.toLowerCase(Locale.ROOT).contains(q)
                || f.group.toLowerCase(Locale.ROOT).contains(q)).toList();
    }

    public int count() {
        return friends.size();
    }

    public int onlineCount() {
        return (int) friends.stream().filter(f -> "online".equals(f.status)).count();
    }
}
