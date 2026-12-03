package dev.aether.net;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import dev.aether.core.AetherPaths;
import dev.aether.core.Log;
import dev.aether.core.json.Json;

/**
 * Shared HTTP client. Adds a required User-Agent, bounded retries with exponential
 * backoff, a disk cache for read-only metadata and sanitised errors for the UI.
 */
public final class Http {

    public static final class HttpException extends RuntimeException {
        private final int status;
        private final String url;
        private final long retryAfterSeconds;
        private final String body;

        public HttpException(String message, int status, String url, long retryAfterSeconds) {
            this(message, status, url, retryAfterSeconds, "");
        }

        public HttpException(String message, int status, String url, long retryAfterSeconds,
                             String body) {
            super(message);
            this.status = status;
            this.url = url;
            this.retryAfterSeconds = retryAfterSeconds;
            this.body = body == null ? "" : body;
        }

        /** Raw provider response, used for OAuth error codes; never log tokens from it. */
        public String body() {
            return body;
        }

        public int status() {
            return status;
        }

        public String url() {
            return url;
        }

        public long retryAfterSeconds() {
            return retryAfterSeconds;
        }

        public boolean notFound() {
            return status == 404;
        }

        public boolean rateLimited() {
            return status == 429;
        }

        public boolean unauthorized() {
            return status == 401 || status == 403;
        }
    }

    public record Response(int status, String body, Map<String, String> headers) {
        public Json json() {
            return Json.parse(body == null || body.isBlank() ? "{}" : body);
        }
    }

    private final HttpClient client;
    private final String userAgent;
    private final Path cacheRoot;
    private final int retries;

    public Http(String userAgent, int retries) {
        this.userAgent = userAgent == null || userAgent.isBlank() ? "AETHER/1.0.0" : userAgent;
        this.retries = Math.max(0, retries);
        this.cacheRoot = AetherPaths.cache("http");
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .version(HttpClient.Version.HTTP_2)
                .build();
    }

    public static Http defaults() {
        return new Http("AETHER/1.0.0 (Minecraft Java launcher)", 2);
    }

    public String userAgent() {
        return userAgent;
    }

    public Response get(String url) {
        return get(url, Map.of());
    }

    public Response get(String url, Map<String, String> headers) {
        return request("GET", url, null, headers, 0);
    }

    public Response postJson(String url, Json body, Map<String, String> headers) {
        Map<String, String> all = new HashMap<>(headers);
        all.putIfAbsent("Content-Type", "application/json");
        return request("POST", url, body == null ? "{}" : body.write(), all, 0);
    }

    public Response putJson(String url, Json body, Map<String, String> headers) {
        Map<String, String> all = new HashMap<>(headers);
        all.putIfAbsent("Content-Type", "application/json");
        return request("PUT", url, body == null ? "{}" : body.write(), all, 0);
    }

    public Response delete(String url, Map<String, String> headers) {
        return request("DELETE", url, null, headers, 0);
    }

    public Response postForm(String url, Map<String, String> form, Map<String, String> headers) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : form.entrySet()) {
            if (!sb.isEmpty()) sb.append('&');
            sb.append(urlEncode(entry.getKey())).append('=').append(urlEncode(entry.getValue()));
        }
        Map<String, String> all = new HashMap<>(headers);
        all.put("Content-Type", "application/x-www-form-urlencoded");
        return request("POST", url, sb.toString(), all, 0);
    }

    private Response request(String method, String url, String body, Map<String, String> headers, int attempt) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(45))
                    .header("User-Agent", userAgent)
                    .header("Accept", "application/json, */*");
            for (Map.Entry<String, String> header : headers.entrySet()) {
                builder.header(header.getKey(), header.getValue());
            }
            if (body != null) {
                builder.method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
            } else {
                builder.method(method, HttpRequest.BodyPublishers.noBody());
            }
            HttpResponse<String> response = client.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            Map<String, String> responseHeaders = new HashMap<>();
            response.headers().map().forEach((k, v) -> responseHeaders.put(k.toLowerCase(Locale.ROOT), v.get(0)));
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return new Response(response.statusCode(), response.body(), responseHeaders);
            }
            long retryAfter = parseLong(responseHeaders.getOrDefault("retry-after", ""), 0);
            boolean retryable = response.statusCode() == 429 || response.statusCode() >= 500;
            if (retryable && attempt < retries) {
                sleep(backoff(attempt, retryAfter));
                return request(method, url, body, headers, attempt + 1);
            }
            throw new HttpException("HTTP " + response.statusCode() + " for " + safeUrl(url),
                    response.statusCode(), url, retryAfter, response.body());
        } catch (HttpException e) {
            throw e;
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            if (attempt < retries) {
                sleep(backoff(attempt, 0));
                return request(method, url, body, headers, attempt + 1);
            }
            throw new HttpException("Network error for " + safeUrl(url) + ": " + e.getMessage(), 0, url, 0);
        } catch (IllegalArgumentException e) {
            throw new HttpException("Invalid URL: " + safeUrl(url), 0, url, 0);
        }
    }

    /** Cached GET for slow-moving metadata (version manifests, tag lists). */
    public Json cachedJson(String url, Duration ttl, Map<String, String> headers) {
        Path key = cacheRoot.resolve(Integer.toUnsignedString(url.hashCode()) + ".json");
        Path meta = cacheRoot.resolve(Integer.toUnsignedString(url.hashCode()) + ".meta.json");
        try {
            if (Files.isRegularFile(key) && Files.isRegularFile(meta)) {
                Json cached = dev.aether.core.json.JsonFile.read(meta);
                long fetched = cached.get("fetchedAt").asLong(0);
                if (System.currentTimeMillis() - fetched < ttl.toMillis()) {
                    Json body = Json.parse(Files.readString(key, StandardCharsets.UTF_8));
                    if (body != null) return body;
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // fall through to network
        }
        Response response = get(url, headers);
        Json json = response.json();
        try {
            Files.createDirectories(cacheRoot);
            Files.writeString(key, json.write(), StandardCharsets.UTF_8);
            Files.writeString(meta, Json.object().put("fetchedAt", System.currentTimeMillis())
                    .put("url", url).write(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            Log.debug("Could not cache HTTP response: " + e.getMessage());
        }
        return json;
    }

    public byte[] bytes(String url, Map<String, String> headers) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofMinutes(5))
                    .header("User-Agent", userAgent);
            for (Map.Entry<String, String> header : headers.entrySet()) builder.header(header.getKey(), header.getValue());
            HttpResponse<byte[]> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new HttpException("HTTP " + response.statusCode() + " for " + safeUrl(url),
                        response.statusCode(), url, 0);
            }
            return response.body();
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new HttpException("Download failed: " + e.getMessage(), 0, url, 0);
        }
    }

    /** Opens a streaming download; caller must close the stream. */
    public HttpResponse<java.io.InputStream> stream(String url, Map<String, String> headers) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofMinutes(10))
                    .header("User-Agent", userAgent);
            for (Map.Entry<String, String> header : headers.entrySet()) builder.header(header.getKey(), header.getValue());
            HttpResponse<java.io.InputStream> response = client.send(builder.build(),
                    HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                response.body().close();
                throw new HttpException("HTTP " + response.statusCode() + " for " + safeUrl(url),
                        response.statusCode(), url, parseLong(response.headers().firstValue("Retry-After").orElse("0"), 0));
            }
            return response;
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new HttpException("Download failed: " + e.getMessage(), 0, url, 0);
        }
    }

    public Optional<Json> tryGetJson(String url) {
        try {
            return Optional.of(get(url).json());
        } catch (HttpException e) {
            if (!e.notFound()) Log.debug("Optional request failed: " + e.getMessage());
            return Optional.empty();
        }
    }

    private static long backoff(int attempt, long retryAfter) {
        if (retryAfter > 0) return Math.min(30_000, retryAfter * 1000);
        return Math.min(8_000, 500L * (1L << Math.min(4, attempt)));
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static long parseLong(String value, long fallback) {
        try {
            return Long.parseLong(value.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    public static String safeUrl(String url) {
        if (url == null) return "?";
        int query = url.indexOf('?');
        return query > 0 ? url.substring(0, query) : url;
    }

    public static String urlEncode(String value) {
        return java.net.URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    public static String encodeQuery(String value) {
        return urlEncode(value).replace("+", "%20");
    }

    public static List<String> headerValues(Map<String, String> headers, String name) {
        String value = headers.get(name.toLowerCase(Locale.ROOT));
        if (value == null) return new ArrayList<>();
        return List.of(value.split(","));
    }
}
