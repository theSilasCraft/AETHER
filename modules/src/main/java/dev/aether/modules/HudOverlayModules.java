package dev.aether.modules;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import dev.aether.core.client.GameState;
import dev.aether.core.client.HudCanvas;
import dev.aether.core.client.HudModule;
import dev.aether.core.mc.LoaderType;
import dev.aether.core.setting.Setting;
import dev.aether.render.Colors;

/** Direction, biome, server, memory, watermark, crosshair, scoreboard and tab list. */
public final class HudOverlayModules {

    private HudOverlayModules() {
    }

    /* -------------------------------------------------------------------- Direction */

    public static final class Direction extends HudModule {
        private final Setting<String> style = choice("compass_style", "bar", "bar", "text", "degrees");
        private final Setting<Boolean> cardinal = bool("cardinal_directions", true);
        private final Setting<Boolean> degrees = bool("degree_display", true);
        private final Setting<Integer> size = integer("size", 10, 7, 24);
        private final Setting<Integer> color = color("color", 0xFFF5F7FF);
        private final Setting<Boolean> background = bool("background", true);

        public Direction() {
            super("direction_indicator", 0.44f, 0.012f, true);
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            if ("bar".equals(style.get())) return 150;
            String text = state.cardinal() + (degrees.get() ? "  " + Math.round(state.yaw) + "°" : "");
            return canvas.textWidth(text, size.get()) + 10;
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            return "bar".equals(style.get()) ? 22 : canvas.lineHeight(size.get()) + 6;
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            if ("bar".equals(style.get())) {
                float w = 150;
                HudUtil.plate(canvas, x, y, w, 22, 11, background.get(), 46);
                float centre = x + w / 2;
                String[] marks = {"S", "SW", "W", "NW", "N", "NE", "E", "SE", "S"};
                int[] offsets = {0, -20, -40, -60, -80, -100, -120, -140, -160};
                double heading = ((state.yaw % 360) + 360) % 360;
                for (int i = 0; i < marks.length; i++) {
                    double markAngle = i * 45.0;
                    double diff = ((markAngle - heading + 540) % 360) - 180;
                    float px = centre + (float) (diff / 45.0 * 22);
                    if (px < x + 8 || px > x + w - 8) continue;
                    boolean major = i % 2 == 0;
                    canvas.text(marks[i], px - 2, y + (major ? 5 : 8), major ? 9 : 7,
                            major ? color.get() : 0xFF94A3B8, false);
                }
                canvas.rect(centre - 0.75f, y + 17, 1.5f, 3, 0.75f, Colors.withAlpha(0xFFFFFFFF, 200));
                if (degrees.get()) {
                    String text = Math.round(state.yaw) + "°";
                    canvas.text(text, x + w - canvas.textWidth(text, 7) - 4, y + 4, 7, 0xFF94A3B8, false);
                }
                return;
            }
            float w = width(canvas, state);
            float h = height(canvas, state);
            HudUtil.plate(canvas, x, y, w, h, 6, background.get(), 42);
            StringBuilder sb = new StringBuilder();
            if (cardinal.get()) sb.append(state.cardinal());
            if (degrees.get()) sb.append(sb.isEmpty() ? "" : "  ").append(Math.round(state.yaw)).append("°");
            canvas.text(sb.toString(), x + 5, y + 3, size.get(), color.get(), true);
        }
    }

    /* ------------------------------------------------------------------------ Biome */

    public static final class Biome extends HudModule {
        private final Setting<Boolean> biomeName = bool("biome_name", true);
        private final Setting<Boolean> dimension = bool("dimension", true);
        private final Setting<Boolean> capitalise = bool("capitalization", true);
        private final Setting<String> labels = text("custom_labels", "");
        private final Setting<Integer> textSize = integer("text_size", 10, 7, 22);
        private final Setting<Integer> color = color("color", 0xFFF5F7FF);

        public Biome() {
            super("biome_display", 0.74f, 0.012f, false);
        }

        private Map<String, String> labelMap() {
            Map<String, String> map = new HashMap<>();
            for (String pair : labels.get().split(";")) {
                int eq = pair.indexOf('=');
                if (eq > 0) map.put(pair.substring(0, eq).trim().toLowerCase(Locale.ROOT),
                        pair.substring(eq + 1).trim());
            }
            return map;
        }

        private String pretty(String value) {
            String key = value.toLowerCase(Locale.ROOT);
            String custom = labelMap().get(key);
            if (custom != null) return custom;
            String text = value.replace('_', ' ');
            if (!capitalise.get()) return text;
            StringBuilder sb = new StringBuilder();
            for (String word : text.split(" ")) {
                if (word.isEmpty()) continue;
                if (!sb.isEmpty()) sb.append(' ');
                sb.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
            }
            return sb.toString();
        }

        private String label(GameState state) {
            StringBuilder sb = new StringBuilder();
            if (biomeName.get()) sb.append(pretty(state.biomeName()));
            if (dimension.get()) sb.append(sb.isEmpty() ? "" : "  ·  ").append(pretty(state.dimensionName()));
            return sb.toString();
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            return canvas.textWidth(label(state), textSize.get()) + 6;
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            return canvas.lineHeight(textSize.get()) + 2;
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            canvas.text(label(state), x, y, textSize.get(), color.get(), true);
        }
    }

    /* ----------------------------------------------------------------------- Server */

    public static final class ServerInfo extends HudModule {
        private final Setting<Boolean> name = bool("server_name", true);
        private final Setting<Boolean> address = bool("address", true);
        private final Setting<Boolean> hideSensitive = bool("hide_sensitive_information", false);
        private final Setting<Boolean> version = bool("version", false);
        private final Setting<Boolean> status = bool("connection_status", true);
        private final Setting<Boolean> compact = bool("compact_mode", false);

        public ServerInfo() {
            super("server_information", 0.74f, 0.06f, true);
        }

        private String label(GameState state) {
            if (!state.inWorld) return state.tr("hud.not_in_world");
            if (!state.serverConnected) return state.worldName.isBlank()
                    ? state.tr("hud.singleplayer") : state.worldName;
            StringBuilder sb = new StringBuilder();
            if (status.get()) sb.append("● ");
            if (name.get()) sb.append(state.serverDisplay());
            if (address.get()) {
                String addr = state.serverAddress;
                if (hideSensitive.get() && addr.contains(".")) {
                    int firstDot = addr.indexOf('.');
                    addr = addr.substring(0, Math.max(1, firstDot)) + ".***.***";
                }
                sb.append(sb.isEmpty() ? "" : (compact.get() ? " " : "  ")).append(addr);
            }
            if (version.get() && !state.serverVersion.isBlank()) {
                sb.append(sb.isEmpty() ? "" : "  ").append(state.serverVersion);
            }
            return sb.toString();
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            return canvas.textWidth(label(state), 9) + 8;
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            return canvas.lineHeight(9) + 4;
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            int color = state.serverConnected ? 0xFF4ADE80 : 0xFF94A3B8;
            canvas.text(label(state), x, y, 9, color, true);
        }
    }

    /* ----------------------------------------------------------------------- Memory */

    public static final class Memory extends HudModule {
        private final Setting<Boolean> used = bool("used_memory", true);
        private final Setting<Boolean> allocated = bool("allocated_memory", true);
        private final Setting<Boolean> maximum = bool("maximum_memory", false);
        private final Setting<Boolean> percentage = bool("percentage", true);
        private final Setting<Integer> warning = integer("warning_threshold", 80, 40, 98);
        private final Setting<Integer> interval = integer("update_interval", 1000, 250, 5000);
        private long lastSample;
        private long usedBytes;
        private long allocatedBytes;
        private long maxBytes;

        public Memory() {
            super("memory_monitor", 0.90f, 0.30f, false);
        }

        @Override
        public void tick(GameState state, float deltaSeconds) {
            long now = System.currentTimeMillis();
            if (now - lastSample < interval.get()) return;
            lastSample = now;
            Runtime runtime = Runtime.getRuntime();
            usedBytes = runtime.totalMemory() - runtime.freeMemory();
            allocatedBytes = runtime.totalMemory();
            maxBytes = runtime.maxMemory();
        }

        private String label() {
            StringBuilder sb = new StringBuilder();
            if (used.get()) sb.append(dev.aether.core.util.Fmt.bytes(usedBytes));
            if (allocated.get()) sb.append(sb.isEmpty() ? "" : " / ").append(dev.aether.core.util.Fmt.bytes(allocatedBytes));
            if (maximum.get()) sb.append(sb.isEmpty() ? "" : " / ").append(dev.aether.core.util.Fmt.bytes(maxBytes));
            if (percentage.get() && maxBytes > 0) {
                sb.append(sb.isEmpty() ? "" : "  ").append(Math.round(usedBytes * 100.0 / maxBytes)).append('%');
            }
            if (sb.isEmpty()) sb.append(dev.aether.core.util.Fmt.bytes(usedBytes));
            return sb.toString();
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            return Math.max(canvas.textWidth(label(), 9) + 10, 96);
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            return canvas.lineHeight(9) + 8;
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            float w = width(canvas, state);
            canvas.rect(x, y, w, height(canvas, state), 6, Colors.argb(80, 0, 0, 0));
            int pct = maxBytes > 0 ? (int) Math.round(usedBytes * 100.0 / maxBytes) : 0;
            int color = pct >= warning.get() ? 0xFFFB7185 : 0xFF8C9EFF;
            canvas.text(label(), x + 5, y + 3, 9, color, true);
            canvas.rect(x + 5, y + height(canvas, state) - 4, (w - 10) * Math.min(1f, pct / 100f), 1.5f, 0.75f, color);
        }
    }

    /* -------------------------------------------------------------------- Watermark */

    public static final class Watermark extends HudModule {
        private final Setting<Boolean> logo = bool("logo", true);
        private final Setting<Boolean> clientName = bool("client_name", true);
        private final Setting<Boolean> version = bool("version", true);
        private final Setting<Boolean> mcVersion = bool("minecraft_version", true);
        private final Setting<Boolean> loader = bool("loader", true);
        private final Setting<String> logoStyle = choice("logo_style", "mark", "mark", "wordmark", "dot");
        private final Setting<Integer> accent = color("accent_color", 0xFF8C9EFF);
        private final Setting<Integer> size = integer("size", 11, 7, 28);

        public Watermark() {
            super("watermark", 0.008f, 0.94f, false);
        }

        private String label(GameState state) {
            StringBuilder sb = new StringBuilder();
            if (clientName.get()) sb.append("AETHER");
            if (version.get()) sb.append(sb.isEmpty() ? "" : " ").append(state.clientVersion);
            if (mcVersion.get()) sb.append(sb.isEmpty() ? "" : "  ·  ").append(state.minecraftVersion);
            if (loader.get()) sb.append(sb.isEmpty() ? "" : "  ·  ").append(state.loader.displayName());
            return sb.toString();
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            float text = canvas.textWidth(label(state), size.get());
            return text + (logo.get() ? size.get() + 8 : 0) + 4;
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            return Math.max(size.get() + 4, 18);
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            float cx = x;
            if (logo.get()) {
                float s = size.get() + 4;
                if ("dot".equals(logoStyle.get())) {
                    canvas.circle(x + s / 2, y + s / 2, s / 2.4f, accent.get());
                } else {
                    canvas.rect(x, y, s, s, 4, accent.get());
                    canvas.text("A", x + s / 2 - 3, y + 2, size.get(), 0xFF0B1020, false);
                }
                cx += s + 4;
            }
            canvas.text(label(state), cx, y + 2, size.get(), 0xFFF5F7FF, true);
        }
    }

    /* -------------------------------------------------------------------- Crosshair */

    public static final class Crosshair extends HudModule {
        private final Setting<String> type = choice("crosshair_type", "vanilla", "vanilla", "dot", "cross",
                "circle", "minimal", "custom");
        private final Setting<Integer> color = color("color", 0xFFFFFFFF);
        private final Setting<Integer> size = integer("size", 9, 4, 30);
        private final Setting<Integer> thickness = integer("thickness", 2, 1, 6);
        private final Setting<Integer> gap = integer("gap", 3, 0, 12);
        private final Setting<Boolean> outline = bool("outline", true);
        private final Setting<Boolean> centreDot = bool("center_dot", false);
        private final Setting<Integer> opacity = integer("opacity", 100, 10, 100);
        private final Setting<Boolean> dynamic = bool("dynamic_color", false);

        public Crosshair() {
            super("crosshair", 0.49f, 0.49f, false);
        }

        private int resolvedColor(GameState state) {
            int base = color.get();
            if (dynamic.get() && state.mouseDownLeft) base = Colors.mix(base, 0xFFFB7185, 0.65f);
            int alpha = Math.round(255 * Math.max(0.1f, Math.min(1f, opacity.get() / 100f)));
            return Colors.withAlpha(base, alpha);
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            return size.get() * 2 + 4;
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            return size.get() * 2 + 4;
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            float cx = x + width(canvas, state) / 2f;
            float cy = y + height(canvas, state) / 2f;
            int c = resolvedColor(state);
            int outlineColor = Colors.withAlpha(0xFF000000, Colors.alpha(c) / 2);
            switch (type.get()) {
                case "dot" -> {
                    if (outline.get()) canvas.circle(cx, cy, thickness.get() / 2f + 1, outlineColor);
                    canvas.circle(cx, cy, thickness.get() / 2f, c);
                }
                case "cross" -> {
                    float half = size.get() / 2f;
                    if (outline.get()) {
                        line(canvas, cx - half - 1, cy, cx - gap.get() - 1, cy, thickness.get() + 2, outlineColor);
                        line(canvas, cx + gap.get() + 1, cy, cx + half + 1, cy, thickness.get() + 2, outlineColor);
                        line(canvas, cx, cy - half - 1, cx, cy - gap.get() - 1, thickness.get() + 2, outlineColor);
                        line(canvas, cx, cy + gap.get() + 1, cx, cy + half + 1, thickness.get() + 2, outlineColor);
                    }
                    line(canvas, cx - half, cy, cx - gap.get(), cy, thickness.get(), c);
                    line(canvas, cx + gap.get(), cy, cx + half, cy, thickness.get(), c);
                    line(canvas, cx, cy - half, cx, cy - gap.get(), thickness.get(), c);
                    line(canvas, cx, cy + gap.get(), cx, cy + half, thickness.get(), c);
                    if (centreDot.get()) canvas.circle(cx, cy, thickness.get() / 2f, c);
                }
                case "circle" -> {
                    if (outline.get()) canvas.ring(cx, cy, size.get() / 2f + 1, thickness.get() + 2, outlineColor);
                    canvas.ring(cx, cy, size.get() / 2f, thickness.get(), c);
                    if (centreDot.get()) canvas.circle(cx, cy, thickness.get() / 2f, c);
                }
                case "minimal" -> {
                    float half = size.get() / 3f;
                    line(canvas, cx - half, cy, cx + half, cy, thickness.get(), c);
                    line(canvas, cx, cy - half, cx, cy + half, thickness.get(), c);
                }
                case "custom" -> {
                    float half = size.get() / 2f;
                    line(canvas, cx - half, cy - half, cx - gap.get(), cy - gap.get(), thickness.get(), c);
                    line(canvas, cx + gap.get(), cy - gap.get(), cx + half, cy - half, thickness.get(), c);
                    line(canvas, cx - half, cy + half, cx - gap.get(), cy + gap.get(), thickness.get(), c);
                    line(canvas, cx + gap.get(), cy + gap.get(), cx + half, cy + half, thickness.get(), c);
                }
                default -> {
                    // "vanilla" draws the familiar full-size cross.
                    float half = 9;
                    line(canvas, cx - half, cy, cx + half, cy, 2, c);
                    line(canvas, cx, cy - half, cx, cy + half, 2, c);
                }
            }
        }

        private void line(HudCanvas canvas, float x1, float y1, float x2, float y2, float t, int c) {
            canvas.line(x1, y1, x2, y2, t, c);
        }
    }

    /* ------------------------------------------------------------------ Scoreboard */

    public static final class Scoreboard extends HudModule {
        private final Setting<Boolean> background = bool("background", true);
        private final Setting<Integer> opacity = integer("opacity", 55, 0, 100);
        private final Setting<Integer> titleColor = color("title_color", 0xFFF5F7FF);
        private final Setting<Integer> textColor = color("text_color", 0xFFD7DCEA);
        private final Setting<Integer> lineSpacing = integer("line_spacing", 11, 8, 20);
        private final Setting<Integer> fontSize = integer("font_size", 9, 6, 18);
        private final Setting<Boolean> border = bool("border", false);
        private final Setting<Integer> radius = integer("corner_radius", 4, 0, 16);

        public Scoreboard() {
            super("scoreboard", 0.945f, 0.30f, true);
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            float max = canvas.textWidth(state.scoreboardTitle, fontSize.get());
            for (GameState.ScoreLine line : state.scoreboard) {
                max = Math.max(max, canvas.textWidth(line.label() + "  " + line.value(), fontSize.get()));
            }
            return max + 10;
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            return lineSpacing.get() * (state.scoreboard.size() + 1) + 6;
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            float w = width(canvas, state);
            float h = height(canvas, state);
            HudUtil.plate(canvas, x, y, w, h, radius.get(), background.get(), opacity.get());
            if (border.get()) canvas.outline(x, y, w, h, radius.get(), 1, Colors.withAlpha(0xFFFFFFFF, 40));
            float cy = y + 3;
            canvas.text(state.scoreboardTitle, x + 5, cy, fontSize.get(), titleColor.get(), true);
            cy += lineSpacing.get();
            for (GameState.ScoreLine line : state.scoreboard) {
                canvas.text(line.label(), x + 5, cy, fontSize.get(), textColor.get(), true);
                canvas.text(line.value(), x + w - canvas.textWidth(line.value(), fontSize.get()) - 5, cy,
                        fontSize.get(), textColor.get(), true);
                cy += lineSpacing.get();
            }
        }
    }

    /* --------------------------------------------------------------------- Tab List */

    public static final class TabList extends HudModule {
        private final Setting<Boolean> background = bool("background", true);
        private final Setting<String> header = text("header", "AETHER CLIENT");
        private final Setting<String> footer = text("footer", "aetherclient.net");
        private final Setting<Integer> textSize = integer("text_size", 8, 6, 16);
        private final Setting<Integer> nameColor = color("name_color", 0xFFE7EBF5);
        private final Setting<Boolean> ping = bool("ping_display", true);
        private final Setting<Boolean> border = bool("border", false);
        private final Setting<Integer> radius = integer("corner_radius", 4, 0, 16);

        public TabList() {
            super("tablist", 0.44f, 0.02f, true);
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            float max = canvas.textWidth(header.get(), textSize.get() + 1);
            for (GameState.TabEntry entry : state.tabList) {
                max = Math.max(max, canvas.textWidth(entry.name(), textSize.get()) + 28);
            }
            return Math.max(150, max + 12);
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            int rows = Math.max(1, (state.tabList.size() + 1) / 2);
            return rows * (textSize.get() + 6) + 30;
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            float w = width(canvas, state);
            float h = height(canvas, state);
            HudUtil.plate(canvas, x, y, w, h, radius.get(), background.get(), 55);
            if (border.get()) canvas.outline(x, y, w, h, radius.get(), 1, Colors.withAlpha(0xFFFFFFFF, 36));
            canvas.text(header.get(), x + w / 2 - canvas.textWidth(header.get(), textSize.get() + 1) / 2,
                    y + 5, textSize.get() + 1, 0xFFFFFFFF, true);
            float top = y + textSize.get() + 12;
            int perColumn = Math.max(1, (state.tabList.size() + 1) / 2);
            float columnWidth = (w - 12) / 2f;
            for (int i = 0; i < state.tabList.size(); i++) {
                GameState.TabEntry entry = state.tabList.get(i);
                int column = i / perColumn;
                int row = i % perColumn;
                float ex = x + 6 + column * columnWidth;
                float ey = top + row * (textSize.get() + 6);
                canvas.text(entry.name(), ex, ey, textSize.get(), nameColor.get(), true);
                if (ping.get()) {
                    String ms = entry.ping() + "ms";
                    canvas.text(ms, ex + columnWidth - canvas.textWidth(ms, textSize.get()) - 6, ey,
                            textSize.get() - 1, HudUtil.pingColor(entry.ping(), true), false);
                }
            }
            canvas.text(footer.get(), x + w / 2 - canvas.textWidth(footer.get(), textSize.get()) / 2,
                    y + h - textSize.get() - 6, textSize.get(), 0xFF9AA4B8, true);
        }
    }
}
