package dev.aether.mc.vanilla;

import java.util.ArrayList;
import java.util.List;

import dev.aether.core.json.Json;

/** Parsed {@code assets/indexes/<id>.json}. */
public record AssetIndex(String id, boolean virtual, boolean mapToResources, List<Asset> objects) {

    public record Asset(String name, String hash, long size) {
        public String objectPath() {
            return hash.substring(0, 2) + "/" + hash;
        }
    }

    public static AssetIndex parse(String id, Json json) {
        List<Asset> assets = new ArrayList<>();
        Json objects = json.get("objects");
        for (String name : objects.keys()) {
            Json entry = objects.get(name);
            String hash = entry.get("hash").asString("");
            if (hash.length() < 3) continue;
            assets.add(new Asset(name, hash, entry.get("size").asLong(0)));
        }
        return new AssetIndex(id, json.get("virtual").asBoolean(false),
                json.get("map_to_resources").asBoolean(false), List.copyOf(assets));
    }

    public long totalBytes() {
        return objects.stream().mapToLong(Asset::size).sum();
    }
}
