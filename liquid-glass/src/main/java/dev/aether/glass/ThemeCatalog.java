package dev.aether.glass;

import java.util.ArrayList;
import java.util.List;

import dev.aether.render.Colors;

/** Original AETHER palettes. All themes ship in light and dark where meaningful. */
public final class ThemeCatalog {

    private static final List<Theme> THEMES = new ArrayList<>();
    private static final List<Accent> ACCENTS = List.of(
            new Accent("aurora", 0xFF7C8CFF, 0xFF9F8CFF),
            new Accent("azure", 0xFF4C8DFF, 0xFF61C3FF),
            new Accent("cyan", 0xFF22D3EE, 0xFF67E8F9),
            new Accent("mint", 0xFF4ADE80, 0xFF86EFAC),
            new Accent("lime", 0xFFA3E635, 0xFFD9F99D),
            new Accent("amber", 0xFFFBBF24, 0xFFFDE68A),
            new Accent("sunset", 0xFFFF8A5C, 0xFFFFB088),
            new Accent("rose", 0xFFFF6B9D, 0xFFFFA3C2),
            new Accent("violet", 0xFFA78BFA, 0xFFC4B5FD),
            new Accent("magenta", 0xFFE879F9, 0xFFF0ABFC),
            new Accent("graphite", 0xFFD4D4D8, 0xFFF4F4F5),
            new Accent("aether", 0xFF8B7CFF, 0xFF5EEAD4));

    static {
        THEMES.add(new Theme("aurora", "theme.aurora", false,
                Colors.parse("#05070D", 0), Colors.parse("#0B1020", 0),
                Colors.parse("#4C6FFF", 0), Colors.parse("#A855F7", 0), Colors.parse("#22D3EE", 0),
                Colors.parse("#7C8CFF", 0), Colors.parse("#A78BFA", 0),
                Colors.parse("#F5F7FF", 0), Colors.parse("#B9C0D4", 0), Colors.parse("#7C869E", 0),
                Colors.withAlpha(0xFFFFFFFF, 50), Colors.withAlpha(0xFFFFFFFF, 22),
                Colors.parse("#121725", 0), Colors.withAlpha(0xFFFFFFFF, 16),
                Colors.parse("#4ADE80", 0), Colors.parse("#FBBF24", 0), Colors.parse("#FB7185", 0),
                Colors.parse("#60A5FA", 0), 20f, 1f));

        THEMES.add(new Theme("midnight", "theme.midnight", false,
                Colors.parse("#03060C", 0), Colors.parse("#071226", 0),
                Colors.parse("#1E3A8A", 0), Colors.parse("#0EA5E9", 0), Colors.parse("#6D28D9", 0),
                Colors.parse("#60A5FA", 0), Colors.parse("#38BDF8", 0),
                Colors.parse("#EFF6FF", 0), Colors.parse("#B6C4DA", 0), Colors.parse("#7686A0", 0),
                Colors.withAlpha(0xFFFFFFFF, 54), Colors.withAlpha(0xFFFFFFFF, 20),
                Colors.parse("#0B1424", 0), Colors.withAlpha(0xFFFFFFFF, 14),
                Colors.parse("#34D399", 0), Colors.parse("#FBBF24", 0), Colors.parse("#F87171", 0),
                Colors.parse("#38BDF8", 0), 18f, 1f));

        THEMES.add(new Theme("graphite", "theme.graphite", false,
                Colors.parse("#08080A", 0), Colors.parse("#141418", 0),
                Colors.parse("#3F3F46", 0), Colors.parse("#52525B", 0), Colors.parse("#27272A", 0),
                Colors.parse("#E4E4E7", 0), Colors.parse("#A1A1AA", 0),
                Colors.parse("#FAFAFA", 0), Colors.parse("#C4C4CC", 0), Colors.parse("#8A8A93", 0),
                Colors.withAlpha(0xFFFFFFFF, 42), Colors.withAlpha(0xFFFFFFFF, 18),
                Colors.parse("#1A1A1F", 0), Colors.withAlpha(0xFFFFFFFF, 12),
                Colors.parse("#4ADE80", 0), Colors.parse("#FBBF24", 0), Colors.parse("#F87171", 0),
                Colors.parse("#A1A1AA", 0), 16f, 1f));

        THEMES.add(new Theme("porcelain", "theme.porcelain", true,
                Colors.parse("#EFF2F8", 0), Colors.parse("#DCE3EF", 0),
                Colors.parse("#A5B4FC", 0), Colors.parse("#F9A8D4", 0), Colors.parse("#93C5FD", 0),
                Colors.parse("#4F46E5", 0), Colors.parse("#7C3AED", 0),
                Colors.parse("#0B1020", 0), Colors.parse("#3F4759", 0), Colors.parse("#6B7280", 0),
                Colors.withAlpha(0xFF0B1020, 26), Colors.withAlpha(0xFF0B1020, 14),
                Colors.parse("#FFFFFF", 0), Colors.withAlpha(0xFFFFFFFF, 90),
                Colors.parse("#15803D", 0), Colors.parse("#B45309", 0), Colors.parse("#BE123C", 0),
                Colors.parse("#1D4ED8", 0), 20f, 1f));

        THEMES.add(new Theme("sunset", "theme.sunset", false,
                Colors.parse("#12060A", 0), Colors.parse("#1D0A10", 0),
                Colors.parse("#FB7185", 0), Colors.parse("#F59E0B", 0), Colors.parse("#7C3AED", 0),
                Colors.parse("#FF8A5C", 0), Colors.parse("#FFB088", 0),
                Colors.parse("#FFF7F2", 0), Colors.parse("#E8C4C4", 0), Colors.parse("#A07C86", 0),
                Colors.withAlpha(0xFFFFFFFF, 48), Colors.withAlpha(0xFFFFFFFF, 20),
                Colors.parse("#1B0D14", 0), Colors.withAlpha(0xFFFFFFFF, 14),
                Colors.parse("#4ADE80", 0), Colors.parse("#FBBF24", 0), Colors.parse("#FB7185", 0),
                Colors.parse("#38BDF8", 0), 22f, 1f));

        THEMES.add(new Theme("mint", "theme.mint", false,
                Colors.parse("#04100C", 0), Colors.parse("#061A14", 0),
                Colors.parse("#34D399", 0), Colors.parse("#22D3EE", 0), Colors.parse("#A3E635", 0),
                Colors.parse("#4ADE80", 0), Colors.parse("#86EFAC", 0),
                Colors.parse("#ECFDF5", 0), Colors.parse("#B6D4C8", 0), Colors.parse("#73988A", 0),
                Colors.withAlpha(0xFFFFFFFF, 44), Colors.withAlpha(0xFFFFFFFF, 18),
                Colors.parse("#081812", 0), Colors.withAlpha(0xFFFFFFFF, 12),
                Colors.parse("#34D399", 0), Colors.parse("#FBBF24", 0), Colors.parse("#F87171", 0),
                Colors.parse("#22D3EE", 0), 20f, 1f));

        THEMES.add(new Theme("rose", "theme.rose", false,
                Colors.parse("#12060C", 0), Colors.parse("#1B0912", 0),
                Colors.parse("#F472B6", 0), Colors.parse("#C084FC", 0), Colors.parse("#FB7185", 0),
                Colors.parse("#FF6B9D", 0), Colors.parse("#FFA3C2", 0),
                Colors.parse("#FFF5FA", 0), Colors.parse("#E4BECE", 0), Colors.parse("#9C7585", 0),
                Colors.withAlpha(0xFFFFFFFF, 46), Colors.withAlpha(0xFFFFFFFF, 18),
                Colors.parse("#190A12", 0), Colors.withAlpha(0xFFFFFFFF, 14),
                Colors.parse("#4ADE80", 0), Colors.parse("#FBBF24", 0), Colors.parse("#FB7185", 0),
                Colors.parse("#38BDF8", 0), 22f, 1f));

        THEMES.add(new Theme("ocean", "theme.ocean", false,
                Colors.parse("#020A10", 0), Colors.parse("#04141F", 0),
                Colors.parse("#0284C7", 0), Colors.parse("#06B6D4", 0), Colors.parse("#3B82F6", 0),
                Colors.parse("#38BDF8", 0), Colors.parse("#67E8F9", 0),
                Colors.parse("#F0F9FF", 0), Colors.parse("#B6CFE0", 0), Colors.parse("#7495A8", 0),
                Colors.withAlpha(0xFFFFFFFF, 46), Colors.withAlpha(0xFFFFFFFF, 18),
                Colors.parse("#071723", 0), Colors.withAlpha(0xFFFFFFFF, 14),
                Colors.parse("#34D399", 0), Colors.parse("#FBBF24", 0), Colors.parse("#F87171", 0),
                Colors.parse("#38BDF8", 0), 18f, 1f));
    }

    private ThemeCatalog() {
    }

    public static List<Theme> all() {
        return List.copyOf(THEMES);
    }

    public static Theme byId(String id, boolean lightFallback) {
        for (Theme theme : THEMES) {
            if (theme.id.equalsIgnoreCase(id)) return theme;
        }
        return lightFallback ? THEMES.get(3) : THEMES.get(0);
    }

    public static Theme defaultTheme() {
        return THEMES.get(0);
    }

    public static List<Accent> accents() {
        return ACCENTS;
    }

    public static Accent accent(String id) {
        for (Accent accent : ACCENTS) {
            if (accent.id().equals(id)) return accent;
        }
        return ACCENTS.get(0);
    }

    public static Accent accentByColor(int color) {
        for (Accent accent : ACCENTS) {
            if (accent.color() == color) return accent;
        }
        return ACCENTS.get(0);
    }

    public record Accent(String id, int color, int secondary) {
        public String nameKey() {
            return "accent." + id;
        }
    }
}
