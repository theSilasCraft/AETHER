package dev.aether.mc.vanilla;

import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import dev.aether.core.AetherPaths;
import dev.aether.core.json.Json;

/**
 * Evaluates Mojang's {@code rules} arrays. With no rules the element is allowed; otherwise
 * the element starts disallowed and each matching rule flips the decision.
 */
public final class RuleEvaluator {

    public record Features(boolean demoUser, boolean customResolution, boolean quickPlaySupport,
                           boolean quickPlaySingleplayer, Map<String, Boolean> extra) {
        public static Features defaults() {
            return new Features(false, false, false, false, Map.of());
        }

        public boolean has(String name) {
            return switch (name) {
                case "is_demo_user" -> demoUser;
                case "has_custom_resolution" -> customResolution;
                case "has_quick_plays_support" -> quickPlaySupport;
                case "is_quick_play_singleplayer" -> quickPlaySingleplayer;
                default -> extra.getOrDefault(name, false);
            };
        }
    }

    private RuleEvaluator() {
    }

    public static boolean allowed(Json rules, Features features) {
        if (rules == null || !rules.isArray() || rules.size() == 0) return true;
        boolean allowed = false;
        for (Json rule : rules.values()) {
            if (matches(rule, features)) {
                allowed = "allow".equals(rule.get("action").asString("allow"));
            }
        }
        return allowed;
    }

    private static boolean matches(Json rule, Features features) {
        Json os = rule.get("os");
        if (os.isObject()) {
            String name = os.get("name").asString("");
            if (!name.isBlank() && !name.equals(AetherPaths.platform())) return false;
            String arch = os.get("arch").asString("");
            if (!arch.isBlank()) {
                String current = AetherPaths.archToken();
                boolean matchesArch = arch.equals(current)
                        || (arch.equals("x86") && current.equals("x86"))
                        || (arch.equals("arm64") && current.equals("arm64"));
                if (!matchesArch) return false;
            }
            String version = os.get("version").asString("");
            if (!version.isBlank()) {
                try {
                    if (!Pattern.compile(version).matcher(System.getProperty("os.version", "")).find()) {
                        return false;
                    }
                } catch (PatternSyntaxException ignored) {
                    return false;
                }
            }
        }
        Json featureNode = rule.get("features");
        if (featureNode.isObject()) {
            for (String key : featureNode.keys()) {
                if (!featureNode.get(key).asBoolean(false)) continue;
                if (!features.has(key)) return false;
            }
        }
        return true;
    }
}
