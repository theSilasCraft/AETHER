package dev.aether.core.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Zip extraction hardened against path traversal. Every entry is resolved against the
 * destination and rejected if it escapes it. Directories are created explicitly and
 * symlink entries are never materialised.
 */
public final class ZipSafety {

    private ZipSafety() {
    }

    public static void extract(Path zipFile, Path destination) throws IOException {
        extract(zipFile, destination, entry -> true);
    }

    public static void extract(Path zipFile, Path destination, EntryFilter filter) throws IOException {
        Path root = destination.toAbsolutePath().normalize();
        Files.createDirectories(root);
        try (ZipFile zip = new ZipFile(zipFile.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (name == null || name.isEmpty()) continue;
                if (filter != null && !filter.accept(name)) continue;
                Path target = root.resolve(name).normalize();
                if (!target.startsWith(root)) {
                    throw new IOException("Blocked zip entry outside destination: " + name);
                }
                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                    continue;
                }
                Files.createDirectories(target.getParent());
                try (InputStream in = zip.getInputStream(entry)) {
                    Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    public static void extractPrefix(Path zipFile, Path destination, String prefix) throws IOException {
        String normalised = prefix.endsWith("/") ? prefix : prefix + "/";
        extract(zipFile, destination, name -> name.startsWith(normalised));
    }

    public static List<String> list(Path zipFile) throws IOException {
        List<String> names = new ArrayList<>();
        try (ZipFile zip = new ZipFile(zipFile.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                names.add(entries.nextElement().getName());
            }
        }
        return names;
    }

    public static void copyEntry(Path zipFile, String entryName, Path target) throws IOException {
        try (ZipFile zip = new ZipFile(zipFile.toFile())) {
            ZipEntry entry = zip.getEntry(entryName);
            if (entry == null) throw new IOException("Missing zip entry " + entryName);
            Files.createDirectories(target.getParent());
            try (InputStream in = zip.getInputStream(entry);
                 OutputStream out = Files.newOutputStream(target)) {
                in.transferTo(out);
            }
        }
    }

    @FunctionalInterface
    public interface EntryFilter {
        boolean accept(String entryName);
    }
}
