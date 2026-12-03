package dev.aether.download;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import dev.aether.core.AetherPaths;
import dev.aether.core.Log;
import dev.aether.core.util.Checksums;
import dev.aether.core.util.Fmt;
import dev.aether.net.Http;

/**
 * Concurrent, cancellable download queue.
 *
 * <p>Files are streamed to a temporary file, verified against every supplied hash and only
 * then moved into place. A failed verification deletes the temporary file, so a corrupt
 * download can never be launched as a library or mod.</p>
 */
public final class DownloadManager implements AutoCloseable {

    public enum Category { GAME, LIBRARY, ASSET, MOD, MODPACK, RUNTIME, OTHER }

    public enum State { QUEUED, RUNNING, VERIFYING, COMPLETED, FAILED, CANCELLED }

    public record Request(String url, Path target, Map<String, String> hashes, long expectedSize,
                          String label, String source, Category category) {
        public static Request of(String url, Path target, String label, Category category) {
            return new Request(url, target, Map.of(), 0, label, "", category);
        }
    }

    public static final class Task {
        private final String id = UUID.randomUUID().toString();
        private final Request request;
        private final CompletableFuture<Task> future = new CompletableFuture<>();
        private final long createdAt = System.currentTimeMillis();
        private final AtomicBoolean cancelled = new AtomicBoolean();
        private volatile State state = State.QUEUED;
        private volatile long downloaded;
        private volatile long total;
        private volatile String error = "";
        private volatile int attempts;
        private volatile long startedAt;
        private volatile long finishedAt;
        private volatile double speed;
        private volatile InputStream stream;

        Task(Request request) {
            this.request = request;
            this.total = Math.max(0, request.expectedSize());
        }

        public String id() {
            return id;
        }

        public Request request() {
            return request;
        }

        public State state() {
            return state;
        }

        public long downloaded() {
            return downloaded;
        }

        public long total() {
            return total;
        }

        public long createdAt() {
            return createdAt;
        }

        public long finishedAt() {
            return finishedAt;
        }

        public String error() {
            return error;
        }

        public int attempts() {
            return attempts;
        }

        public double speed() {
            return speed;
        }

        public boolean active() {
            return state == State.QUEUED || state == State.RUNNING || state == State.VERIFYING;
        }

        public float progress() {
            if (state == State.COMPLETED) return 1f;
            if (total <= 0) return 0f;
            return Math.max(0f, Math.min(1f, downloaded / (float) total));
        }

        public long etaSeconds() {
            if (speed <= 1 || total <= 0 || downloaded >= total) return -1;
            return Math.round((total - downloaded) / speed);
        }

        public String displaySize() {
            return total > 0 ? Fmt.bytes(total) : Fmt.bytes(downloaded);
        }

        public String displaySpeed() {
            return speed > 0 ? Fmt.speed(speed) : "—";
        }

        private void notifyListeners() {
            // handled by the manager
        }

        @Override
        public String toString() {
            return request.label() + " [" + state + " " + Math.round(progress() * 100) + "%]";
        }
    }

    private final Http http;
    private final int retries;
    private final ExecutorService executor;
    private final Map<String, Task> tasks = new ConcurrentHashMap<>();
    private final List<Consumer<Task>> listeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final Path tempDir;

    public DownloadManager(Http http, int concurrency, int retries) {
        this.http = http;
        this.retries = Math.max(0, retries);
        int workers = Math.max(1, Math.min(12, concurrency));
        AtomicInteger counter = new AtomicInteger();
        this.executor = Executors.newFixedThreadPool(workers, runnable -> {
            Thread thread = new Thread(runnable, "aether-download-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        this.tempDir = AetherPaths.ensure(AetherPaths.downloads());
    }

    public void addListener(Consumer<Task> listener) {
        if (listener != null) listeners.add(listener);
    }

    public CompletableFuture<Task> submit(Request request) {
        Task task = new Task(request);
        tasks.put(task.id(), task);
        notify(task);
        executor.submit(() -> run(task));
        return task.future;
    }

    public CompletableFuture<Void> downloadAll(Collection<Request> requests) {
        List<CompletableFuture<Task>> futures = new ArrayList<>();
        for (Request request : requests) futures.add(submit(request));
        return CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new));
    }

    private void run(Task task) {
        if (task.cancelled.get()) {
            finish(task, State.CANCELLED, "Cancelled");
            return;
        }
        task.state = State.RUNNING;
        task.startedAt = System.currentTimeMillis();
        notify(task);
        try {
            Path target = task.request.target();
            Files.createDirectories(target.toAbsolutePath().getParent());
            if (isAlreadyValid(task)) {
                task.downloaded = task.total = Files.size(target);
                finish(task, State.COMPLETED, "");
                return;
            }
            Path temp = tempDir.resolve(task.id() + ".part");
            long attempt = 0;
            while (true) {
                try {
                    attempt++;
                    task.attempts = (int) attempt;
                    fetch(task, temp);
                    if (task.cancelled.get()) {
                        Files.deleteIfExists(temp);
                        finish(task, State.CANCELLED, "Cancelled");
                        return;
                    }
                    task.state = State.VERIFYING;
                    notify(task);
                    if (!task.request.hashes().isEmpty()) {
                        boolean valid = Checksums.verify(temp, task.request.hashes());
                        if (!valid) {
                            Files.deleteIfExists(temp);
                            throw new IOException("Checksum verification failed for " + task.request.label());
                        }
                    }
                    try {
                        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING,
                                StandardCopyOption.ATOMIC_MOVE);
                    } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                    task.total = Math.max(task.downloaded, task.total);
                    finish(task, State.COMPLETED, "");
                    return;
                } catch (Exception e) {
                    if (task.cancelled.get() || e instanceof InterruptedException) {
                        Files.deleteIfExists(temp);
                        finish(task, State.CANCELLED, "Cancelled");
                        return;
                    }
                    if (attempt > retries) {
                        Files.deleteIfExists(temp);
                        finish(task, State.FAILED, friendly(e));
                        return;
                    }
                    Log.warn("Retrying download " + task.request.label() + " (" + attempt + "/" + retries + "): "
                            + e.getMessage());
                    Thread.sleep(Math.min(4000, 400L * attempt));
                }
            }
        } catch (Exception e) {
            finish(task, State.FAILED, friendly(e));
        }
    }

    private boolean isAlreadyValid(Task task) throws IOException {
        Path target = task.request.target();
        if (!Files.isRegularFile(target)) return false;
        if (!task.request.hashes().isEmpty()) return Checksums.verify(target, task.request.hashes());
        if (task.request.expectedSize() > 0) return Files.size(target) == task.request.expectedSize();
        return false;
    }

    private void fetch(Task task, Path temp) throws IOException, InterruptedException {
        HttpResponse<InputStream> response = http.stream(task.request.url(), Map.of());
        long length = 0;
        String contentLength = response.headers().firstValue("Content-Length").orElse("");
        if (!contentLength.isBlank()) {
            try {
                length = Long.parseLong(contentLength.trim());
            } catch (NumberFormatException ignored) {
                length = 0;
            }
        }
        if (length > 0) task.total = Math.max(task.total, length);
        AtomicBoolean cancelled = task.cancelled;
        long windowStart = System.currentTimeMillis();
        long windowBytes = 0;
        try (InputStream in = response.body(); OutputStream out = Files.newOutputStream(temp,
                java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.TRUNCATE_EXISTING)) {
            task.stream = in;
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) {
                if (cancelled.get()) throw new InterruptedException("Cancelled");
                out.write(buffer, 0, read);
                task.downloaded += read;
                windowBytes += read;
                long now = System.currentTimeMillis();
                if (now - windowStart >= 250) {
                    task.speed = windowBytes * 1000.0 / Math.max(1, now - windowStart);
                    windowBytes = 0;
                    windowStart = now;
                    notify(task);
                }
            }
            out.flush();
        } finally {
            task.stream = null;
            task.speed = 0;
        }
        if (task.total <= 0) task.total = task.downloaded;
    }

    private String friendly(Exception e) {
        if (e instanceof Http.HttpException httpException) {
            return switch (httpException.status()) {
                case 401, 403 -> "Access denied (HTTP " + httpException.status() + ") — the file may be restricted";
                case 404 -> "File not found (HTTP 404)";
                case 429 -> "Rate limited by the server — try again in a moment";
                case 0 -> "Network unavailable: " + e.getMessage();
                default -> "Server error (HTTP " + httpException.status() + ")";
            };
        }
        String message = e.getMessage();
        return message == null || message.isBlank() ? "Download failed" : message;
    }

    private void finish(Task task, State state, String error) {
        task.state = state;
        task.error = error == null ? "" : error;
        task.finishedAt = System.currentTimeMillis();
        task.speed = 0;
        notify(task);
        task.future.complete(task);
        if (state == State.FAILED) Log.warn("Download failed: " + task.request.label() + " — " + task.error);
        else if (state == State.COMPLETED) Log.debug("Downloaded " + task.request.label());
    }

    private void notify(Task task) {
        for (Consumer<Task> listener : listeners) {
            try {
                listener.accept(task);
            } catch (RuntimeException ignored) {
                // UI listeners must not break the queue
            }
        }
    }

    public void cancel(String taskId) {
        Task task = tasks.get(taskId);
        if (task == null || !task.active()) return;
        task.cancelled.set(true);
        try {
            if (task.stream != null) task.stream.close();
        } catch (IOException ignored) {
            // best effort
        }
    }

    public void cancelAll() {
        for (Task task : tasks.values()) if (task.active()) cancel(task.id());
    }

    public Task get(String id) {
        return tasks.get(id);
    }

    public List<Task> tasks() {
        List<Task> list = new ArrayList<>(tasks.values());
        list.sort((a, b) -> Long.compare(b.createdAt(), a.createdAt()));
        return list;
    }

    public List<Task> active() {
        return tasks.values().stream().filter(Task::active).toList();
    }

    public int queuedCount() {
        return (int) tasks.values().stream().filter(t -> t.state() == State.QUEUED).count();
    }

    public int activeCount() {
        return active().size();
    }

    public long totalActiveBytes() {
        return active().stream().mapToLong(Task::total).sum();
    }

    public void clearFinished() {
        tasks.values().removeIf(t -> !t.active());
    }

    public void retry(Task task) {
        if (task == null || task.active()) return;
        tasks.remove(task.id());
        submit(task.request());
    }

    public Map<String, Integer> stats() {
        Map<String, Integer> stats = new LinkedHashMap<>();
        for (State state : State.values()) {
            stats.put(state.name().toLowerCase(Locale.ROOT),
                    (int) tasks.values().stream().filter(t -> t.state() == state).count());
        }
        return stats;
    }

    @Override
    public void close() {
        cancelAll();
        executor.shutdownNow();
    }
}
