package dev.aether.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpServer;

import dev.aether.core.AetherPaths;
import dev.aether.core.util.Checksums;
import dev.aether.download.DownloadManager;
import dev.aether.net.Http;

class DownloadManagerTest {

    @TempDir
    Path temp;

    private HttpServer server;
    private String base;

    @BeforeEach
    void startServer() throws IOException {
        AetherPaths.overrideHome(temp);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/artifact", exchange -> {
            byte[] body = "aether-download".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/json", exchange -> {
            String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
            byte[] body = ("{\"contentType\":\"" + contentType + "\"}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/fail", exchange -> {
            byte[] body = "{\"error\":\"authorization_pending\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(400, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/slow", exchange -> {
            exchange.sendResponseHeaders(200, 1024 * 1024);
            byte[] chunk = new byte[8192];
            try {
                for (int i = 0; i < 128; i++) {
                    exchange.getResponseBody().write(chunk);
                    exchange.getResponseBody().flush();
                    Thread.sleep(8);
                }
            } catch (IOException | InterruptedException ignored) {
                // client cancelled
            } finally {
                exchange.close();
            }
        });
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        if (server != null) server.stop(0);
        AetherPaths.clearOverride();
    }

    @Test
    void downloadsAndVerifiesAFile() throws Exception {
        try (DownloadManager manager = new DownloadManager(new Http("AETHER/test", 0), 2, 0)) {
            Path target = temp.resolve("artifact.jar");
            byte[] expected = "aether-download".getBytes(StandardCharsets.UTF_8);
            Path hashFile = temp.resolve("hash-source");
            Files.write(hashFile, expected);
            Map<String, String> hashes = Map.of("sha256", Checksums.sha256(hashFile));
            DownloadManager.Task task = manager.submit(new DownloadManager.Request(base + "/artifact", target,
                    hashes, expected.length, "artifact.jar", "test",
                    DownloadManager.Category.OTHER)).get(10, TimeUnit.SECONDS);
            assertEquals(DownloadManager.State.COMPLETED, task.state());
            assertEquals("aether-download", Files.readString(target));
        }
    }

    @Test
    void rejectsACorruptDownload() throws Exception {
        try (DownloadManager manager = new DownloadManager(new Http("AETHER/test", 0), 2, 0)) {
            Path target = temp.resolve("corrupt.jar");
            DownloadManager.Task task = manager.submit(new DownloadManager.Request(base + "/artifact", target,
                    Map.of("sha256", "00"), 15, "corrupt.jar", "test",
                    DownloadManager.Category.OTHER)).get(10, TimeUnit.SECONDS);
            assertEquals(DownloadManager.State.FAILED, task.state());
            assertTrue(task.error().toLowerCase().contains("checksum"));
            assertTrue(Files.notExists(target));
        }
    }

    @Test
    void reportsNetworkFailureWithoutLeakingTemporaryFiles() throws Exception {
        try (DownloadManager manager = new DownloadManager(new Http("AETHER/test", 0), 2, 0)) {
            server.stop(0);
            Path target = temp.resolve("missing.jar");
            DownloadManager.Task task = manager.submit(new DownloadManager.Request(base + "/artifact", target,
                    Map.of(), 0, "missing.jar", "test", DownloadManager.Category.OTHER))
                    .get(10, TimeUnit.SECONDS);
            assertEquals(DownloadManager.State.FAILED, task.state());
            assertTrue(Files.notExists(target));
        }
    }

    @Test
    void postJsonSendsJsonContentTypeAndPreservesErrorBody() {
        Http http = new Http("AETHER/test", 0);
        String contentType = http.postJson(base + "/json", dev.aether.core.json.Json.object().put("x", "y"),
                Map.of()).json().get("contentType").asString("");
        assertTrue(contentType.startsWith("application/json"), contentType);
        Http.HttpException error = org.junit.jupiter.api.Assertions.assertThrows(Http.HttpException.class,
                () -> http.postJson(base + "/fail", dev.aether.core.json.Json.object(), Map.of()));
        assertEquals(400, error.status());
        assertTrue(error.body().contains("authorization_pending"));
    }

    @Test
    void cancelsAnActiveDownload() throws Exception {
        try (DownloadManager manager = new DownloadManager(new Http("AETHER/test", 0), 2, 0)) {
            Path target = temp.resolve("slow.bin");
            var future = manager.submit(new DownloadManager.Request(base + "/slow", target, Map.of(),
                    1024 * 1024, "slow.bin", "test", DownloadManager.Category.OTHER));
            DownloadManager.Task active = null;
            for (int i = 0; i < 50; i++) {
                if (!manager.active().isEmpty()) {
                    active = manager.active().get(0);
                    break;
                }
                Thread.sleep(20);
            }
            assertNotNull(active);
            manager.cancel(active.id());
            DownloadManager.Task result = future.get(10, TimeUnit.SECONDS);
            assertEquals(DownloadManager.State.CANCELLED, result.state());
            assertTrue(Files.notExists(target));
        }
    }
}
