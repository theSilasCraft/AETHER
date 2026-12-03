package dev.aether.core.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Bounded local chat history with search/filter primitives shared by chat modules. */
public final class ChatFeed {

    private static final int MAX_LINES = 600;

    private final List<GameState.ChatLine> lines = new ArrayList<>();
    private int version;

    public synchronized void add(GameState.ChatLine line) {
        if (line == null || line.text() == null || line.text().isBlank()) return;
        lines.add(line);
        while (lines.size() > MAX_LINES) lines.remove(0);
        version++;
    }

    public synchronized void addPlayer(String sender, String text) {
        add(new GameState.ChatLine(sender, text, System.currentTimeMillis(), GameState.ChatKind.PLAYER));
    }

    public synchronized void addSystem(String text) {
        add(new GameState.ChatLine("", text, System.currentTimeMillis(), GameState.ChatKind.SYSTEM));
    }

    public synchronized List<GameState.ChatLine> lines() {
        return List.copyOf(lines);
    }

    public synchronized List<GameState.ChatLine> recent(int count) {
        int from = Math.max(0, lines.size() - Math.max(0, count));
        return List.copyOf(lines.subList(from, lines.size()));
    }

    public synchronized int version() {
        return version;
    }

    public synchronized void clear() {
        lines.clear();
        version++;
    }

    /**
     * Searches the local buffer. Whole-word matching uses word boundaries around the
     * quoted query so regex metacharacters in chat cannot break the search.
     */
    public synchronized List<GameState.ChatLine> search(String query, boolean caseSensitive,
                                                        boolean wholeWord, int maxResults) {
        if (query == null || query.isBlank()) return List.of();
        String needle = query;
        Pattern pattern = null;
        if (wholeWord) {
            int flags = caseSensitive ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
            pattern = Pattern.compile("(?<![\\p{L}\\p{N}_])" + Pattern.quote(needle)
                    + "(?![\\p{L}\\p{N}_])", flags);
        }
        List<GameState.ChatLine> result = new ArrayList<>();
        for (int i = lines.size() - 1; i >= 0 && result.size() < Math.max(1, maxResults); i--) {
            GameState.ChatLine line = lines.get(i);
            String haystack = line.sender().isEmpty() ? line.text() : line.sender() + " " + line.text();
            boolean match;
            if (pattern != null) {
                match = pattern.matcher(haystack).find();
            } else if (caseSensitive) {
                match = haystack.contains(needle);
            } else {
                match = haystack.toLowerCase(Locale.ROOT).contains(needle.toLowerCase(Locale.ROOT));
            }
            if (match) result.add(line);
        }
        return result;
    }
}
