package dev.aether.core.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/** Streaming checksum helpers used for download integrity verification. */
public final class Checksums {

    private Checksums() {
    }

    public static String of(Path file, String algorithm) throws IOException {
        MessageDigest digest = digest(algorithm);
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) {
                digest.update(buffer, 0, read);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    public static String sha1(Path file) throws IOException {
        return of(file, "SHA-1");
    }

    public static String sha256(Path file) throws IOException {
        return of(file, "SHA-256");
    }

    public static String sha512(Path file) throws IOException {
        return of(file, "SHA-512");
    }

    /**
     * Verifies all available hashes. Unknown algorithms are skipped, but at least one
     * hash must be supplied, otherwise the check fails closed.
     */
    public static boolean verify(Path file, java.util.Map<String, String> expected) throws IOException {
        if (expected == null || expected.isEmpty()) return false;
        boolean checked = false;
        for (var entry : expected.entrySet()) {
            String algorithm = normalise(entry.getKey());
            if (algorithm == null || entry.getValue() == null || entry.getValue().isBlank()) continue;
            checked = true;
            String actual = of(file, algorithm);
            if (!actual.equalsIgnoreCase(entry.getValue())) return false;
        }
        return checked;
    }

    private static String normalise(String key) {
        if (key == null) return null;
        return switch (key.toLowerCase(Locale.ROOT)) {
            case "sha1", "sha-1" -> "SHA-1";
            case "sha256", "sha-256" -> "SHA-256";
            case "sha512", "sha-512" -> "SHA-512";
            default -> null;
        };
    }

    private static MessageDigest digest(String algorithm) {
        try {
            return MessageDigest.getInstance(algorithm);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalArgumentException("Unsupported digest " + algorithm, e);
        }
    }
}
