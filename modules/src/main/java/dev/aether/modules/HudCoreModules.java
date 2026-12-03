package dev.aether.modules;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

import dev.aether.core.client.GameState;
import dev.aether.core.client.HudCanvas;
import dev.aether.core.client.HudModule;
import dev.aether.core.input.Key;
import dev.aether.core.setting.Setting;
import dev.aether.render.Colors;

/** FPS, CPS, ping, coordinates, keystrokes, armour, potions, clock and session statistics. */
public final class HudCoreModules {

    private HudCoreModules() {
    }

    /* ------------------------------------------------------------------------ FPS */

    public static final class Fps extends HudModule {
        private final Setting<String> mode = choice("display_mode", "text", "text", "bar", "graph");
        private final Setting<Boolean> minimum = bool("minimum_fps", true);
        private final Setting<Boolean> average = bool("average_fps", true);
        private final Setting<Integer> textColor = color("text_color", 0xFFF5F7FF);
        private final Setting<Integer> fontSize = integer("font_size", 10, 7, 24);
        private final Setting<Boolean> shadow = bool("shadow", true);
        private final Setting<Boolean> background = bool("background", true);
        private final Setting<Integer> opacity = integer("opacity", 42, 0, 100);
        private final Setting<Integer> radius = integer("corner_radius", 6, 0, 20);
        private final Setting<Integer> interval = integer("update_interval", 250, 100, 2000);
        private final Setting<Boolean> thresholds = bool("color_thresholds", true);
        private final Deque<Float> history = new ArrayDeque<>();
        private long lastSample;

        public Fps() {
            super("fps", 0.008f, 0.008f, false);
        }

        @Override
        public void tick(GameState state, float deltaSeconds) {
            long now = System.currentTimeMillis();
            if (now - lastSample < interval.get()) return;
            lastSample = now;
            history.addLast(state.fps);
            while (history.size() > 90) history.removeFirst();
        }

        private String label(GameState state) {
            StringBuilder sb = new StringBuilder();
            sb.append(Math.round(state.fps)).append(" FPS");
            if (minimum.get()) sb.append("  ").append(Math.round(state.minFps)).append(" ").append(state.tr("hud.min"));
            if (average.get()) sb.append("  ").append(Math.round(state.averageFps)).append(" ").append(state.tr("hud.avg"));
            return sb.toString();
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            float text = canvas.textWidth(label(state), fontSize.get());
            if ("bar".equals(mode.get())) return Math.max(text, 92) + 10;
            if ("graph".equals(mode.get())) return Math.max(text, 110) + 10;
            return text + 10;
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            return canvas.lineHeight(fontSize.get()) + 6;
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            float w = width(canvas, state);
            float h = height(canvas, state);
            HudUtil.plate(canvas, x, y, w, h, radius.get(), background.get(), opacity.get());
            int color = thresholds.get() ? HudUtil.fpsColor(state.fps, true) : textColor.get();
            canvas.text(label(state), x + 5, y + 3, fontSize.get(), color, shadow.get());
            if ("bar".equals(mode.get())) {
                float pct = Math.min(1f, state.fps / 240f);
                canvas.rect(x + 5, y + h - 3.5f, (w - 10) * pct, 1.5f, 0.75f, color);
            } else if ("graph".equals(mode.get()) && history.size() > 2) {
                float graphW = w - 10;
                float step = graphW / Math.max(1, history.size() - 1);
                Float previous = null;
                int i = 0;
                for (float value : history) {
                    float px = x + 5 + i * step;
                    float py = y + h - 3 - Math.min(1f, value / 240f) * (h - 8);
                    if (previous != null) canvas.line(px - step, previous, px, py, 1f, color);
                    previous = py;
                    i++;
                }
            }
        }
    }

    /* ------------------------------------------------------------------------ CPS */

    public static final class Cps extends HudModule {
        private final Setting<Boolean> left = bool("left_click", true);
        private final Setting<Boolean> right = bool("right_click", true);
        private final Setting<Integer> window = integer("counting_window", 1000, 250, 3000);
        private final Setting<Integer> resetInterval = integer("reset_interval", 1000, 250, 5000);
        private final Setting<String> mode = choice("display_mode", "text", "text", "buttons");
        private final Setting<Integer> leftColor = color("left_color", 0xFF8C9EFF);
        private final Setting<Integer> rightColor = color("right_color", 0xFF5EEAD4);
        private final Setting<Integer> fontSize = integer("font_size", 10, 7, 24);
        private final Setting<Boolean> background = bool("background", true);
        private final Setting<Boolean> labels = bool("labels", true);
        private int shownLeft;
        private int shownRight;
        private long lastSample;

        public Cps() {
            super("cps", 0.008f, 0.052f, false);
        }

        @Override
        public void tick(GameState state, float deltaSeconds) {
            long now = System.currentTimeMillis();
            if (now - lastSample < resetInterval.get()) return;
            lastSample = now;
            shownLeft = state.cpsLeft(window.get());
            shownRight = state.cpsRight(window.get());
        }

        private String text(GameState state) {
            String l = (labels.get() ? state.tr("hud.lmb") + " " : "") + shownLeft;
            String r = (labels.get() ? state.tr("hud.rmb") + " " : "") + shownRight;
            if (left.get() && right.get()) return l + "   " + r;
            if (left.get()) return l;
            return r;
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            if ("buttons".equals(mode.get())) {
                int count = (left.get() ? 1 : 0) + (right.get() ? 1 : 0);
                return count * 30 + Math.max(0, count - 1) * 4;
            }
            return canvas.textWidth(text(state), fontSize.get()) + 10;
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            return "buttons".equals(mode.get()) ? 24 : canvas.lineHeight(fontSize.get()) + 6;
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            if ("buttons".equals(mode.get())) {
                float bx = x;
                if (left.get()) {
                    drawButton(canvas, state, bx, y, state.tr("hud.lmb"), shownLeft,
                            leftColor.get(), state.mouseDownLeft);
                    bx += 34;
                }
                if (right.get()) {
                    drawButton(canvas, state, bx, y, state.tr("hud.rmb"), shownRight,
                            rightColor.get(), state.mouseDownRight);
                }
                return;
            }
            float w = width(canvas, state);
            float h = height(canvas, state);
            HudUtil.plate(canvas, x, y, w, h, 6, background.get(), 42);
            String l = (labels.get() ? state.tr("hud.lmb") + " " : "") + shownLeft;
            String r = (labels.get() ? state.tr("hud.rmb") + " " : "") + shownRight;
            float cx = x + 5;
            if (left.get()) {
                canvas.text(l, cx, y + 3, fontSize.get(), leftColor.get(), true);
                cx += canvas.textWidth(l + "   ", fontSize.get());
            }
            if (right.get()) {
                canvas.text(r, cx, y + 3, fontSize.get(), rightColor.get(), true);
            }
        }

        private void drawButton(HudCanvas canvas, GameState state, float x, float y, String label, int value,
                                int accent, boolean down) {
            canvas.rect(x, y, 30, 24, 5, down ? Colors.withAlpha(accent, 190) : Colors.argb(80, 0, 0, 0));
            canvas.text(label, x + 4, y + 3, 7, 0xFFD7DCEA, true);
            canvas.text(Integer.toString(value), x + 4, y + 11, 9, 0xFFF5F7FF, true);
        }
    }

    /* ----------------------------------------------------------------------- Ping */

    public static final class Ping extends HudModule {
        private final Setting<String> unit = choice("display_unit", "ms", "ms", "seconds");
        private final Setting<Boolean> thresholds = bool("color_thresholds", true);
        private final Setting<Integer> interval = integer("update_interval", 500, 100, 5000);
        private final Setting<Boolean> status = bool("connection_status", true);
        private final Setting<Integer> fontSize = integer("font_size", 10, 7, 24);
        private final Setting<Boolean> background = bool("background", true);
        private int shownPing;
        private long lastSample;

        public Ping() {
            super("ping", 0.008f, 0.096f, false);
        }

        @Override
        public void tick(GameState state, float deltaSeconds) {
            long now = System.currentTimeMillis();
            if (now - lastSample < interval.get()) return;
            lastSample = now;
            shownPing = state.ping;
        }

        private String label(GameState state) {
            if (!state.serverConnected) {
                return state.inWorld && !state.worldName.isBlank()
                        ? state.worldName : state.tr("hud.singleplayer");
            }
            String value = "seconds".equals(unit.get())
                    ? String.format(Locale.ROOT, "%.3f s", shownPing / 1000.0)
                    : shownPing + " ms";
            return (status.get() ? "● " : "") + value;
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            return canvas.textWidth(label(state), fontSize.get()) + 10;
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            return canvas.lineHeight(fontSize.get()) + 6;
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            float w = width(canvas, state);
            float h = height(canvas, state);
            HudUtil.plate(canvas, x, y, w, h, 6, background.get(), 42);
            int color = state.serverConnected ? HudUtil.pingColor(shownPing, thresholds.get()) : 0xFF94A3B8;
            canvas.text(label(state), x + 5, y + 3, fontSize.get(), color, true);
        }
    }

    /* ------------------------------------------------------------------ Coordinates */

    public static final class Coordinates extends HudModule {
        private final Setting<Boolean> showX = bool("show_x", true);
        private final Setting<Boolean> showY = bool("show_y", true);
        private final Setting<Boolean> showZ = bool("show_z", true);
        private final Setting<Integer> precision = integer("decimal_precision", 1, 0, 6);
        private final Setting<String> format = choice("coordinate_format", "labels", "labels", "plain", "compact");
        private final Setting<Boolean> direction = bool("show_direction", true);
        private final Setting<Boolean> dimension = bool("show_dimension", false);
        private final Setting<Integer> textColor = color("text_color", 0xFFF5F7FF);
        private final Setting<Boolean> background = bool("background", true);

        public Coordinates() {
            super("coordinates", 0.008f, 0.008f, false);
        }

        private String label(GameState state) {
            String f = "%." + precision.get() + "f";
            String xs = String.format(Locale.ROOT, f, state.x);
            String ys = String.format(Locale.ROOT, f, state.y);
            String zs = String.format(Locale.ROOT, f, state.z);
            StringBuilder sb = new StringBuilder();
            String mode = format.get();
            if ("plain".equals(mode)) {
                if (showX.get()) sb.append(xs);
                if (showY.get()) sb.append(sb.isEmpty() ? "" : ", ").append(ys);
                if (showZ.get()) sb.append(sb.isEmpty() ? "" : ", ").append(zs);
            } else if ("compact".equals(mode)) {
                if (showX.get()) sb.append(xs);
                if (showY.get()) sb.append(" / ").append(ys);
                if (showZ.get()) sb.append(" / ").append(zs);
            } else {
                if (showX.get()) sb.append("X: ").append(xs);
                if (showY.get()) sb.append(sb.isEmpty() ? "" : "  ").append("Y: ").append(ys);
                if (showZ.get()) sb.append(sb.isEmpty() ? "" : "  ").append("Z: ").append(zs);
            }
            if (direction.get()) sb.append(sb.isEmpty() ? "" : "  ").append(state.cardinal());
            if (dimension.get()) sb.append(sb.isEmpty() ? "" : "  ").append(state.tr("dimension." + state.dimensionName().replace(' ', '_')));
            return sb.toString();
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            return canvas.textWidth(label(state), 10) + 10;
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            return canvas.lineHeight(10) + 6;
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            float w = width(canvas, state);
            float h = height(canvas, state);
            HudUtil.plate(canvas, x, y, w, h, 6, background.get(), 42);
            canvas.text(label(state), x + 5, y + 3, 10, textColor.get(), true);
        }
    }

    /* ------------------------------------------------------------------ Keystrokes */

    public static final class Keystrokes extends HudModule {
        private final Setting<Boolean> wasd = bool("wasd", true);
        private final Setting<Boolean> space = bool("space", true);
        private final Setting<Boolean> shift = bool("shift", true);
        private final Setting<Boolean> mouse = bool("mouse_buttons", true);
        private final Setting<Integer> active = color("active_color", 0xFF8C9EFF);
        private final Setting<Integer> inactive = color("inactive_color", 0x66101828);
        private final Setting<Integer> keySize = integer("key_size", 18, 10, 40);
        private final Setting<Integer> spacing = integer("spacing", 3, 0, 12);
        private final Setting<Integer> radius = integer("corner_radius", 4, 0, 14);
        private final Setting<Double> animation = decimal("animation_speed", 1.2, 0.1, 3);
        private final Setting<Boolean> cps = bool("cps_display", false);
        private final Setting<String> layout = choice("layout", "wasd", "wasd", "separate");

        public Keystrokes() {
            super("keystrokes", 0.008f, 0.76f, true);
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            int ks = keySize.get();
            int gap = spacing.get();
            if ("separate".equals(layout.get())) {
                float w = 0;
                if (wasd.get()) w += ks * 3f + gap * 2f;
                if (space.get()) w += (wasd.get() ? gap : 0) + ks * 2f + gap;
                return w;
            }
            float w = ks * 3f + gap * 2f;
            float row = 0;
            if (shift.get()) row += ks * 2f;
            if (mouse.get()) {
                if (row > 0) row += gap * 2f;
                row += ks * 2f + gap;
            }
            return Math.max(w, row);
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            int ks = keySize.get();
            int gap = spacing.get();
            if ("separate".equals(layout.get())) {
                return ks * 2 + gap;
            }
            int rows = 2;
            if (space.get()) rows++;
            if (shift.get() || mouse.get()) rows++;
            return rows * ks + (rows - 1) * gap;
        }

        private void key(HudCanvas canvas, String label, boolean down, float x, float y, float w, float h) {
            int color = down ? active.get() : inactive.get();
            canvas.rect(x, y, w, h, radius.get(), color);
            if (down) canvas.outline(x, y, w, h, radius.get(), 1, Colors.withAlpha(0xFFFFFFFF, 70));
            canvas.text(label, x + 3, y + h / 2f - 5, 8, down ? 0xFF0B1020 : 0xFFD7DCEA, false);
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            int ks = keySize.get();
            int gap = spacing.get();
            if ("separate".equals(layout.get())) {
                float cx = x;
                if (wasd.get()) {
                    key(canvas, "W", state.keyDown(Key.W), cx + ks + gap, y, ks, ks);
                    key(canvas, "A", state.keyDown(Key.A), cx, y + ks + gap, ks, ks);
                    key(canvas, "S", state.keyDown(Key.S), cx + ks + gap, y + ks + gap, ks, ks);
                    key(canvas, "D", state.keyDown(Key.D), cx + (ks + gap) * 2, y + ks + gap, ks, ks);
                    cx += (ks + gap) * 3;
                }
                if (space.get()) {
                    key(canvas, state.tr("hud.key_space"), state.keyDown(Key.SPACE), cx,
                            y + ks + gap, ks * 2 + gap, ks);
                    cx += ks * 2 + gap * 2;
                }
                return;
            }
            if (wasd.get()) {
                key(canvas, "W", state.keyDown(Key.W), x + ks + gap, y, ks, ks);
                key(canvas, "A", state.keyDown(Key.A), x, y + ks + gap, ks, ks);
                key(canvas, "S", state.keyDown(Key.S), x + ks + gap, y + ks + gap, ks, ks);
                key(canvas, "D", state.keyDown(Key.D), x + (ks + gap) * 2, y + ks + gap, ks, ks);
            }
            float row = y + (ks + gap) * 2;
            float cx = x;
            if (space.get()) {
                key(canvas, state.tr("hud.key_space"), state.keyDown(Key.SPACE), cx, row,
                        ks * 3 + gap * 2, ks);
                row += ks + gap;
                cx = x;
            }
            if (shift.get()) {
                key(canvas, state.tr("hud.key_shift"),
                        state.keyDown(Key.LEFT_SHIFT) || state.keyDown(Key.RIGHT_SHIFT), cx, row, ks * 2, ks);
                cx += ks * 2 + gap + gap;
            }
            if (mouse.get()) {
                key(canvas, state.tr("hud.lmb") + (cps.get() ? " " + state.cpsLeft(1000) : ""),
                        state.mouseDownLeft, cx, row, ks, ks);
                key(canvas, state.tr("hud.rmb") + (cps.get() ? " " + state.cpsRight(1000) : ""),
                        state.mouseDownRight, cx + ks + gap, row, ks, ks);
            }
        }
    }

    /* ----------------------------------------------------------------------- Armour */

    public static final class Armor extends HudModule {
        private final Setting<Boolean> icons = bool("armor_icons", true);
        private final Setting<Boolean> durability = bool("durability", true);
        private final Setting<Boolean> percentage = bool("durability_percentage", true);
        private final Setting<Boolean> names = bool("item_names", false);
        private final Setting<Boolean> empty = bool("empty_slots", false);
        private final Setting<String> layout = choice("layout", "vertical", "vertical", "horizontal");
        private final Setting<Integer> iconSize = integer("icon_size", 16, 10, 32);
        private final Setting<Integer> spacing = integer("spacing", 4, 0, 16);
        private final Setting<Boolean> durabilityColors = bool("durability_colors", true);

        public Armor() {
            super("armor_status", 0.94f, 0.52f, true);
        }

        private int visibleCount(GameState state) {
            int count = 0;
            for (GameState.ArmorPiece piece : state.armor) if (!piece.empty() || empty.get()) count++;
            return count;
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            if ("horizontal".equals(layout.get())) {
                return visibleCount(state) * (iconSize.get() + spacing.get());
            }
            float w = iconSize.get() + 6;
            if (names.get()) w += 70;
            if (durability.get()) w += 34;
            return Math.max(90, w);
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            if ("horizontal".equals(layout.get())) return iconSize.get() + 8;
            return visibleCount(state) * (iconSize.get() + spacing.get()) + 4;
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            float cx = x;
            float cy = y;
            for (GameState.ArmorPiece piece : state.armor) {
                if (piece.empty() && !empty.get()) continue;
                if (icons.get() && !piece.empty()) canvas.item(piece.itemId(), cx + 2, cy, iconSize.get());
                float textX = cx + iconSize.get() + 5;
                if (names.get() && !piece.empty()) {
                    canvas.text(state.tr(piece.nameKey()), textX, cy, 8, 0xFFF5F7FF, true);
                }
                if (durability.get() && !piece.empty()) {
                    int pct = piece.percent();
                    int color = HudUtil.durabilityColor(pct, durabilityColors.get());
                    float barY = cy + iconSize.get() - 3;
                    canvas.rect(cx + 2, barY, iconSize.get() - 4, 2, 1, Colors.argb(120, 0, 0, 0));
                    canvas.rect(cx + 2, barY, (iconSize.get() - 4) * pct / 100f, 2, 1, color);
                    if (percentage.get()) {
                        canvas.text(pct + "%", textX, cy + 9, 7, color, true);
                    }
                }
                cx += "horizontal".equals(layout.get()) ? iconSize.get() + spacing.get() : 0;
                cy += "horizontal".equals(layout.get()) ? 0 : iconSize.get() + spacing.get();
            }
        }
    }

    /* ---------------------------------------------------------------------- Potions */

    public static final class Potions extends HudModule {
        private final Setting<Boolean> icons = bool("icons", true);
        private final Setting<Boolean> names = bool("names", true);
        private final Setting<Boolean> duration = bool("remaining_duration", true);
        private final Setting<Boolean> amplifier = bool("amplifier", true);
        private final Setting<String> sorting = choice("sorting", "duration", "duration", "name");
        private final Setting<Boolean> compact = bool("compact_mode", false);
        private final Setting<Integer> iconSize = integer("icon_size", 9, 6, 20);
        private final Setting<Integer> textSize = integer("text_size", 9, 6, 18);

        public Potions() {
            super("potion_effects", 0.94f, 0.10f, true);
        }

        private java.util.List<GameState.Effect> sorted(GameState state) {
            java.util.List<GameState.Effect> list = new java.util.ArrayList<>(state.effects);
            if ("name".equals(sorting.get())) list.sort(java.util.Comparator.comparing(GameState.Effect::id));
            else list.sort(java.util.Comparator.comparingInt(GameState.Effect::seconds));
            return list;
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            float max = 60;
            for (GameState.Effect effect : sorted(state)) {
                String text = state.tr("effect." + effect.id());
                if (amplifier.get()) text += " " + HudUtil.effectLevel(effect.amplifier());
                if (duration.get()) text += "  " + HudUtil.duration(effect.seconds());
                max = Math.max(max, canvas.textWidth(text, textSize.get()) + (icons.get() ? iconSize.get() + 5 : 0));
            }
            return max + 10;
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            int count = sorted(state).size();
            float row = Math.max(iconSize.get(), textSize.get() + 2) + (compact.get() ? 1 : 3);
            return Math.max(1, count) * row + 4;
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            float row = Math.max(iconSize.get(), textSize.get() + 2) + (compact.get() ? 1 : 3);
            float cy = y + 2;
            for (GameState.Effect effect : sorted(state)) {
                int color = HudUtil.effectColor(effect.id());
                if (icons.get()) {
                    canvas.rect(x, cy, iconSize.get(), iconSize.get(), 2, Colors.withAlpha(color, 210));
                    canvas.text(state.tr("effect." + effect.id()).substring(0, 1), x + 2, cy + 1, 7,
                            0xFF0B1020, false);
                }
                float tx = x + (icons.get() ? iconSize.get() + 5 : 0);
                if (names.get()) {
                    String label = state.tr("effect." + effect.id());
                    if (amplifier.get() && effect.amplifier() > 0) label += " " + HudUtil.effectLevel(effect.amplifier());
                    canvas.text(label, tx, cy, textSize.get(), color, true);
                }
                if (duration.get()) {
                    String time = HudUtil.duration(effect.seconds());
                    canvas.text(time, x + width(canvas, state) - canvas.textWidth(time, textSize.get()) - 5,
                            cy, textSize.get(), 0xFFD7DCEA, true);
                }
                cy += row;
            }
        }
    }

    /* ------------------------------------------------------------------------ Clock */

    public static final class Clock extends HudModule {
        private final Setting<Boolean> twelveHour = bool("twelve_hour", false);
        private final Setting<Boolean> seconds = bool("seconds", true);
        private final Setting<Boolean> date = bool("date", false);
        private final Setting<String> zone = choice("time_zone", "system", "system", "utc");
        private final Setting<String> customFormat = text("custom_format", "");
        private final Setting<Integer> fontSize = integer("font_size", 11, 7, 28);
        private final Setting<Integer> textColor = color("color", 0xFFF5F7FF);

        public Clock() {
            super("clock", 0.90f, 0.008f, true);
        }

        private String label(GameState state) {
            java.time.ZoneId id = "utc".equals(zone.get()) ? java.time.ZoneOffset.UTC : java.time.ZoneId.systemDefault();
            java.time.LocalTime now = java.time.LocalTime.now(id);
            java.util.Locale locale = state.locale == null ? java.util.Locale.ENGLISH : state.locale;
            if (!customFormat.get().isBlank()) {
                try {
                    return java.time.format.DateTimeFormatter.ofPattern(customFormat.get(),
                            locale).format(now);
                } catch (IllegalArgumentException ignored) {
                    // fall through to the standard format
                }
            }
            String pattern = (twelveHour.get() ? "h:mm" : "HH:mm") + (seconds.get() ? ":ss" : "")
                    + (twelveHour.get() ? " a" : "");
            String time = java.time.format.DateTimeFormatter.ofPattern(pattern, locale).format(now);
            if (date.get()) {
                String day = java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d", locale)
                        .format(java.time.LocalDate.now(id));
                return day + "  " + time;
            }
            return time;
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            return canvas.textWidth(label(state), fontSize.get()) + 6;
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            return canvas.lineHeight(fontSize.get()) + 2;
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            canvas.text(label(state), x, y, fontSize.get(), textColor.get(), true);
        }
    }

    /* ---------------------------------------------------------------------- Session */

    public static final class Session extends HudModule {
        private final Setting<Boolean> timer = bool("session_timer", true);
        private final Setting<Boolean> distance = bool("distance", true);
        private final Setting<Boolean> blocks = bool("blocks_mined", true);
        private final Setting<Boolean> jumps = bool("jumps", false);
        private final Setting<Boolean> deaths = bool("deaths", true);
        private final Setting<Boolean> items = bool("items_collected", true);
        private final Setting<Boolean> reset = bool("reset_statistics", false);
        private boolean resetting;

        public Session() {
            super("session_statistics", 0.008f, 0.30f, false);
            reset.onChange(value -> {
                if (resetting || !Boolean.TRUE.equals(value)) return;
                resetting = true;
                reset.set(false);
                resetting = false;
                // Counters live in the game state; the preview resets them through a flag.
                pendingReset = true;
            });
        }

        private boolean pendingReset;

        @Override
        public void tick(GameState state, float deltaSeconds) {
            if (!pendingReset) return;
            pendingReset = false;
            state.sessionStartMillis = System.currentTimeMillis();
            state.distanceWalked = 0;
            state.blocksMined = 0;
            state.jumps = 0;
            state.deaths = 0;
            state.itemsCollected = 0;
            state.mobsKilled = 0;
            state.chatMessagesSent = 0;
        }

        private java.util.List<String> lines(GameState state) {
            java.util.List<String> lines = new java.util.ArrayList<>();
            if (timer.get()) lines.add("⏱ " + dev.aether.core.util.Fmt.duration(state.sessionSeconds()));
            if (distance.get()) lines.add("↔ " + Math.round(state.distanceWalked) + " m");
            if (blocks.get()) lines.add("⛏ " + state.blocksMined);
            if (jumps.get()) lines.add("⤒ " + state.jumps);
            if (deaths.get()) lines.add("☠ " + state.deaths);
            if (items.get()) lines.add("◆ " + state.itemsCollected);
            return lines;
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            float max = 60;
            for (String line : lines(state)) max = Math.max(max, canvas.textWidth(line, 9));
            return max + 10;
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            return Math.max(1, lines(state).size()) * 12 + 6;
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            canvas.rect(x, y, width(canvas, state), height(canvas, state), 6, Colors.argb(80, 0, 0, 0));
            float cy = y + 3;
            for (String line : lines(state)) {
                canvas.text(line, x + 5, cy, 9, 0xFFE7EBF5, true);
                cy += 12;
            }
        }
    }
}
