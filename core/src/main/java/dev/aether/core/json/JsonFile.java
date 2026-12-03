package dev.aether.core.json;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Set;

import dev.aether.core.Log;

/** Atomic, fault-tolerant JSON file access used by every persisted AETHER subsystem. */
public final class JsonFile {

    private JsonFile() {
    }

    public static Json read(Path path) {
        if (path == null || !Files.isRegularFile(path)) return Json.object();
        try {
            String text = Files.readString(path, StandardCharsets.UTF_8);
            if (text.isBlank()) return Json.object();
            Json parsed = Json.parse(text);
            return parsed.isObject() ? parsed : Json.object();
        } catch (IOException | Json.JsonException e) {
            Log.warn("Could not read configuration " + path.getFileName() + ": " + e.getMessage());
            quarantine(path);
            return Json.object();
        }
    }

    public static Json readArrayOrObject(Path path) {
        if (path == null || !Files.isRegularFile(path)) return Json.object();
        try {
            String text = Files.readString(path, StandardCharsets.UTF_8);
            return text.isBlank() ? Json.object() : Json.parse(text);
        } catch (IOException | Json.JsonException e) {
            quarantine(path);
            return Json.object();
        }
    }

    /**
     * Writes atomically: a temporary sibling is flushed, optionally hardened to owner-only
     * permissions and then moved over the target so a crash never leaves a half file.
     */
    public static void write(Path path, Json value, boolean privateFile) {
        if (path == null || value == null) return;
        try {
            writeNow(path, value, privateFile);
        } catch (IOException e) {
            Log.error("Could not save " + path + ": " + e.getMessage());
        }
    }

    /** Same atomic write, but reports failure so callers can avoid claiming success. */
    public static void writeChecked(Path path, Json value) {
        if (path == null || value == null) {
            throw new IllegalArgumentException("A path and value are required");
        }
        try {
            writeNow(path, value, false);
        } catch (IOException e) {
            throw new IllegalStateException("Could not save " + path + ": " + e.getMessage(), e);
        }
    }

    /**
     * Reads a JSON object without quarantining the file on failure. Used for user-selected
     * imports, where renaming the source file would destroy data the user did not ask to edit.
     */
    public static Json readStrict(Path path) {
        if (path == null || !Files.isRegularFile(path)) {
            throw new IllegalArgumentException("The selected file does not exist");
        }
        try {
            String text = Files.readString(path, StandardCharsets.UTF_8);
            if (text.isBlank()) throw new IllegalArgumentException("The selected file is empty");
            Json parsed = Json.parse(text);
            if (!parsed.isObject()) {
                throw new IllegalArgumentException("The selected file is not a JSON object");
            }
            return parsed;
        } catch (IOException | Json.JsonException e) {
            throw new IllegalArgumentException("The selected file is not valid JSON", e);
        }
    }

    private static void writeNow(Path path, Json value, boolean privateFile) throws IOException {
        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
        Files.writeString(tmp, value.pretty(), StandardCharsets.UTF_8);
        if (privateFile) harden(tmp);
        try {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
        }
        if (privateFile) harden(path);
    }

    public static void write(Path path, Json value) {
        write(path, value, false);
    }

    private static void harden(Path path) {
        try {
            if (Files.getFileStore(path).supportsFileAttributeView("posix")) {
                Files.setPosixFilePermissions(path, Set.of(
                        PosixFilePermission.OWNER_READ,
                        PosixFilePermission.OWNER_WRITE));
            }
        } catch (IOException | UnsupportedOperationException ignored) {
            // Non-POSIX platform: the file still lives inside the user profile.
        }
    }

    private static void quarantine(Path path) {
        try {
            Path broken = path.resolveSibling(path.getFileName() + ".broken");
            Files.move(path, broken, StandardCopyOption.REPLACE_EXISTING);
            Log.warn("Moved invalid configuration to " + broken.getFileName());
        } catch (IOException ignored) {
            // Nothing else we can do; the caller falls back to defaults.
        }
    }
}
