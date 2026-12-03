package dev.aether.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Lightweight logger: rotating file, console ring buffer and live listeners. */
public final class Log {

    public enum Level { DEBUG, INFO, WARN, ERROR }

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final int MAX_MEMORY_LINES = 2000;
    private static final long MAX_FILE_BYTES = 2 * 1024 * 1024;
    private static final Deque<String> RING = new ArrayDeque<>();
    private static final List<Consumer<String>> LISTENERS = new CopyOnWriteArrayList<>();
    private static final Object FILE_LOCK = new Object();
    private static volatile Level threshold = Level.INFO;
    private static volatile boolean fileLogging = true;

    private Log() {
    }

    public static void setThreshold(Level level) {
        threshold = level == null ? Level.INFO : level;
    }

    public static void setFileLogging(boolean enabled) {
        fileLogging = enabled;
    }

    public static void debug(String message) {
        log(Level.DEBUG, message, null);
    }

    public static void info(String message) {
        log(Level.INFO, message, null);
    }

    public static void warn(String message) {
        log(Level.WARN, message, null);
    }

    public static void error(String message) {
        log(Level.ERROR, message, null);
    }

    public static void error(String message, Throwable t) {
        log(Level.ERROR, message, t);
    }

    public static void log(Level level, String message, Throwable t) {
        if (level.ordinal() < threshold.ordinal()) return;
        String line = "[" + LocalTime.now().format(TIME) + "] [" + level + "] " + message;
        synchronized (RING) {
            RING.addLast(line);
            while (RING.size() > MAX_MEMORY_LINES) RING.removeFirst();
        }
        for (Consumer<String> listener : LISTENERS) {
            try {
                listener.accept(line);
            } catch (RuntimeException ignored) {
                // A broken listener must never break logging.
            }
        }
        if (level == Level.ERROR) {
            System.err.println(line);
            if (t != null) t.printStackTrace(System.err);
        } else {
            System.out.println(line);
        }
        if (t != null) {
            String trace = stackTrace(t);
            synchronized (RING) {
                RING.addLast(trace);
            }
            for (Consumer<String> listener : LISTENERS) {
                try {
                    listener.accept(trace);
                } catch (RuntimeException ignored) {
                    // ignore
                }
            }
        }
        appendToFile(line, t);
    }

    private static String stackTrace(Throwable t) {
        StringBuilder sb = new StringBuilder();
        sb.append(t);
        for (StackTraceElement e : t.getStackTrace()) {
            sb.append("\n    at ").append(e);
        }
        Throwable cause = t.getCause();
        if (cause != null) {
            sb.append("\nCaused by: ").append(cause);
        }
        return sb.toString();
    }

    private static void appendToFile(String line, Throwable t) {
        if (!fileLogging) return;
        try {
            Path file = AetherPaths.logs().resolve("aether.log");
            synchronized (FILE_LOCK) {
                if (Files.isRegularFile(file) && Files.size(file) > MAX_FILE_BYTES) {
                    Files.move(file, file.resolveSibling("aether.log.1"),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                Files.writeString(file, line + "\n", StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                if (t != null) {
                    Files.writeString(file, stackTrace(t) + "\n", StandardCharsets.UTF_8,
                            StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // Logging must not throw.
        }
    }

    public static List<String> recent(int max) {
        synchronized (RING) {
            List<String> all = new ArrayList<>(RING);
            int from = Math.max(0, all.size() - Math.max(0, max));
            return List.copyOf(all.subList(from, all.size()));
        }
    }

    public static void clearMemory() {
        synchronized (RING) {
            RING.clear();
        }
    }

    public static void addListener(Consumer<String> listener) {
        if (listener != null) LISTENERS.add(listener);
    }

    public static void removeListener(Consumer<String> listener) {
        LISTENERS.remove(listener);
    }

    public static String logFilePath() {
        return AetherPaths.logs().resolve("aether.log").toString();
    }

    public static void installUncaughtHandler() {
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) ->
                error("Uncaught exception on thread " + thread.getName(), throwable));
    }
}
