package dev.aether.mc.vanilla;

import java.util.LinkedHashMap;
import java.util.Map;

import dev.aether.core.json.Json;

/**
 * Resolves {@code inheritsFrom} chains (Fabric/Quilt profiles inherit the vanilla version)
 * into one launchable JSON object: libraries are merged with child precedence, arguments are
 * concatenated and missing top-level fields come from the parent.
 */
public final class VersionResolver {

    private final MojangService mojang;

    public VersionResolver(MojangService mojang) {
        this.mojang = mojang;
    }

    public Json resolve(String versionId) {
        return resolve(versionId, 0);
    }

    private Json resolve(String versionId, int depth) {
        if (depth > 5) throw new InstallException("Version inheritance is nested too deeply: " + versionId);
        Json child = mojang.installedOrRemote(versionId);
        String parentId = child.get("inheritsFrom").asString("");
        if (parentId.isBlank()) return child;
        Json parent = resolve(parentId, depth + 1);
        return merge(child, parent);
    }

    static Json merge(Json child, Json parent) {
        Json out = parent.copy();
        out.put("id", child.get("id").asString(parent.get("id").asString("")));
        out.put("type", child.get("type").asString(parent.get("type").asString("release")));
        if (child.has("mainClass")) out.put("mainClass", child.get("mainClass").asString(""));
        if (child.has("minecraftArguments")) {
            out.put("minecraftArguments", child.get("minecraftArguments").asString(""));
        }
        if (child.has("releaseTime")) out.put("releaseTime", child.get("releaseTime").asString(""));
        if (child.has("time")) out.put("time", child.get("time").asString(""));
        if (child.has("javaVersion")) out.put("javaVersion", child.get("javaVersion"));

        Json arguments = mergeArguments(parent.get("arguments"), child.get("arguments"));
        if (arguments.size() > 0) out.put("arguments", arguments);

        // Child libraries come last so they win in the classpath dedupe.
        Map<String, Json> libraries = new LinkedHashMap<>();
        for (Json library : parent.get("libraries").values()) {
            libraries.put(library.get("name").asString(library.write()), library);
        }
        for (Json library : child.get("libraries").values()) {
            libraries.put(library.get("name").asString(library.write()), library);
        }
        Json merged = Json.array();
        libraries.values().forEach(merged::add);
        out.put("libraries", merged);
        return out;
    }

    private static Json mergeArguments(Json parent, Json child) {
        if (!parent.isObject() && !child.isObject()) return Json.object();
        Json out = Json.object();
        out.put("jvm", concat(parent.get("jvm"), child.get("jvm")));
        out.put("game", concat(parent.get("game"), child.get("game")));
        return out;
    }

    private static Json concat(Json a, Json b) {
        Json out = Json.array();
        if (a.isArray()) a.values().forEach(out::add);
        if (b.isArray()) b.values().forEach(out::add);
        return out;
    }
}
