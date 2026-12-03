package dev.aether.net;

import java.net.URI;
import java.util.Optional;

import dev.aether.core.Log;
import dev.aether.core.json.Json;
import dev.aether.net.Http;

/**
 * Checks an optional JSON update feed. The launcher never invents an official endpoint:
 * the user configures a feed URL in Settings → Launcher. A feed is
 * {@code {"version":"1.1.0","url":"https://…","notes":"…"}} and must be HTTPS.
 */
public final class UpdateChecker {

    public static final String CURRENT_VERSION = "1.0.0";

    public record Release(String version, String url, String notes) {
    }

    private UpdateChecker() {
    }

    public static Optional<Release> check(Http http, String endpoint, String currentVersion) {
        String cleaned = endpoint == null ? "" : endpoint.trim();
        if (cleaned.isEmpty()) throw new IllegalArgumentException("No update feed configured");
        validateEndpoint(cleaned);
        Json json = http.get(cleaned, java.util.Map.of()).json();
        String version = json.get("version").asString("").trim();
        if (!version.matches("\\d+(\\.\\d+)*")) {
            throw new IllegalArgumentException("The update feed has no valid version");
        }
        if (compare(version, currentVersion) <= 0) return Optional.empty();
        String url = json.get("url").asString("").trim();
        if (!url.isEmpty() && !url.startsWith("https://")) {
            throw new IllegalArgumentException("The update feed's download URL is not HTTPS");
        }
        String notes = json.get("notes").asString("").trim();
        if (notes.length() > 600) notes = notes.substring(0, 600);
        Log.info("Update available: " + version + " (running " + currentVersion + ")");
        return Optional.of(new Release(version, url, notes));
    }

    private static void validateEndpoint(String endpoint) {
        URI uri;
        try {
            uri = URI.create(endpoint);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("The update feed URL is invalid");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(java.util.Locale.ROOT);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(java.util.Locale.ROOT);
        if (scheme.isBlank() || host.isBlank()) {
            throw new IllegalArgumentException("The update feed URL is invalid");
        }
        boolean loopback = host.equals("localhost") || host.equals("127.0.0.1") || host.equals("::1");
        if (!(scheme.equals("https") || (scheme.equals("http") && loopback))) {
            throw new IllegalArgumentException("The update feed must use HTTPS (or loopback HTTP)");
        }
    }

    /** Numeric component comparison; missing components count as zero. */
    public static int compare(String left, String right) {
        String[] a = left.split("\\.");
        String[] b = right.split("\\.");
        int length = Math.max(a.length, b.length);
        for (int i = 0; i < length; i++) {
            long x = i < a.length ? parse(a[i]) : 0;
            long y = i < b.length ? parse(b[i]) : 0;
            if (x != y) return Long.compare(x, y);
        }
        return 0;
    }

    private static long parse(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
