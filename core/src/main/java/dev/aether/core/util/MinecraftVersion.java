package dev.aether.core.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Minecraft version ordering. Handles dotted numeric releases as well as pre-releases and
 * release candidates, e.g. {@code 1.20.5-pre2 < 1.20.5 < 1.21.11}.
 */
public final class MinecraftVersion {

    private MinecraftVersion() {
    }

    public static int compare(String a, String b) {
        List<Token> left = tokenize(a);
        List<Token> right = tokenize(b);
        int max = Math.max(left.size(), right.size());
        for (int i = 0; i < max; i++) {
            Token l = i < left.size() ? left.get(i) : Token.ZERO;
            Token r = i < right.size() ? right.get(i) : Token.ZERO;
            int cmp = l.compareTo(r);
            if (cmp != 0) return cmp;
        }
        return 0;
    }

    public static boolean isRelease(String version) {
        if (version == null) return false;
        String v = version.toLowerCase(Locale.ROOT);
        return !(v.contains("snapshot") || v.contains("pre") || v.contains("rc") || v.contains("alpha")
                || v.contains("beta") || v.contains("combat") || v.contains("experimental")
                || v.matches("\\d{2}w\\d{2}[a-z]"));
    }

    public static int major(String version) {
        List<Integer> nums = numbers(version);
        return nums.isEmpty() ? 0 : nums.get(0);
    }

    public static int minor(String version) {
        List<Integer> nums = numbers(version);
        return nums.size() > 1 ? nums.get(1) : 0;
    }

    public static int patch(String version) {
        List<Integer> nums = numbers(version);
        return nums.size() > 2 ? nums.get(2) : 0;
    }

    public static List<Integer> numbers(String version) {
        List<Integer> result = new ArrayList<>();
        if (version == null) return result;
        for (String part : version.split("[^0-9]+")) {
            if (part.isEmpty()) continue;
            try {
                result.add(Integer.parseInt(part));
            } catch (NumberFormatException ignored) {
                // ignore absurdly long segments
            }
        }
        return result;
    }

    public static String base(String version) {
        if (version == null) return "";
        int cut = version.length();
        for (String marker : new String[]{"-pre", "-rc", "-snapshot", "-alpha", "-beta"}) {
            int i = version.indexOf(marker);
            if (i >= 0) cut = Math.min(cut, i);
        }
        return version.substring(0, cut);
    }

    private static List<Token> tokenize(String version) {
        List<Token> tokens = new ArrayList<>();
        if (version == null || version.isBlank()) return tokens;
        String normalised = version.toLowerCase(Locale.ROOT)
                .replace("release", "")
                .replace("snapshot", "")
                .trim();
        for (String part : normalised.split("[.\\-_+ ]+")) {
            if (part.isEmpty()) continue;
            if (part.matches("\\d+")) {
                tokens.add(new Token(true, Integer.parseInt(part), ""));
            } else if (part.matches("pre\\d*") || part.matches("rc\\d*") || part.equals("pre")
                    || part.equals("rc")) {
                int n = 0;
                String digits = part.replaceAll("[^0-9]", "");
                if (!digits.isEmpty()) n = Integer.parseInt(digits);
                int rank = part.startsWith("pre") ? 1 : 2;
                tokens.add(new Token(false, n, rank == 1 ? "pre" : "rc"));
            } else {
                tokens.add(new Token(false, 0, part));
            }
        }
        return tokens;
    }

    private record Token(boolean numeric, int value, String suffix) implements Comparable<Token> {
        static final Token ZERO = new Token(true, 0, "");

        @Override
        public int compareTo(Token other) {
            if (numeric && other.numeric) return Integer.compare(value, other.value);
            if (numeric != other.numeric) {
                // A release (numeric end of string) sorts above a pre-release suffix.
                return numeric ? 1 : -1;
            }
            if (!suffix.equals(other.suffix)) return suffix.compareTo(other.suffix);
            return Integer.compare(value, other.value);
        }
    }
}
