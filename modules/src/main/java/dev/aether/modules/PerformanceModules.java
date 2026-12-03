package dev.aether.modules;

import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;

import dev.aether.core.client.GameState;
import dev.aether.core.client.HudCanvas;
import dev.aether.core.client.HudModule;
import dev.aether.core.module.Module;
import dev.aether.core.module.ModuleCategory;
import dev.aether.core.module.ModuleScope;
import dev.aether.core.setting.Setting;

/** Render distance, particles, entity detail, animation budget and live resource monitoring. */
public final class PerformanceModules {

    private PerformanceModules() {
    }

    private abstract static class Performance extends Module {
        Performance(String id) {
            super(id, ModuleCategory.PERFORMANCE, ModuleScope.INSTANCE);
        }
    }

    public static final class RenderDistance extends Performance {
        public final Setting<String> preset = choice("preset", "medium", "potato", "low", "medium", "high", "ultra", "custom");
        public final Setting<Integer> custom = integer("custom_render_distance", 12, 2, 32);
        public final Setting<Boolean> performanceMode = bool("performance_mode", false);

        public RenderDistance() {
            super("render_distance");
        }

        /** Effective Minecraft render distance, applied to options.txt on launch. */
        public int effectiveDistance() {
            return switch (preset.get()) {
                case "potato" -> 4;
                case "low" -> 8;
                case "high" -> 16;
                case "ultra" -> 24;
                case "custom" -> custom.get();
                default -> 12;
            };
        }
    }

    public static final class ParticleQuality extends Performance {
        public final Setting<String> quality = choice("quality", "default", "minimal", "reduced", "default", "enhanced");

        public ParticleQuality() {
            super("particle_quality");
        }

        public String optionsValue() {
            return switch (quality.get()) {
                case "minimal" -> "minimal";
                case "reduced" -> "decreased";
                case "enhanced" -> "all";
                default -> "all";
            };
        }
    }

    public static final class EntityRendering extends Performance {
        @Override
        public boolean availableInLauncher() {
            return false;
        }

        public final Setting<Integer> distance = integer("entity_render_distance", 100, 50, 500);
        public final Setting<String> animationQuality = choice("animation_quality", "normal", "low", "normal", "high");
        public final Setting<String> visualDetail = choice("visual_detail", "normal", "minimal", "normal", "detailed");
        public final Setting<String> preset = choice("performance_preset", "balanced", "performance", "balanced", "quality");

        public EntityRendering() {
            super("entity_rendering");
        }

        public String entityDistanceScaling() {
            return String.format(java.util.Locale.ROOT, "%.2f", distance.get() / 100.0);
        }
    }

    public static final class AnimationOptimization extends Performance {
        @Override
        public boolean availableInLauncher() {
            return false;
        }

        public final Setting<String> animationQuality = choice("animation_quality", "full", "minimal", "reduced", "full");
        public final Setting<String> transitionQuality = choice("transition_quality", "smooth", "instant", "smooth");
        public final Setting<Boolean> menuAnimations = bool("menu_animations", true);
        public final Setting<Double> uiSpeed = decimal("ui_animation_speed", 1.0, 0.2, 2.0);
        public final Setting<Boolean> reducedMotion = bool("reduced_motion", false);

        public AnimationOptimization() {
            super("animation_optimization");
        }
    }

    public static final class ResourceMonitor extends HudModule {
        private final Setting<Boolean> memory = bool("memory_monitoring", true);
        private final Setting<Boolean> cpu = bool("cpu_monitoring", true);
        private final Setting<Boolean> gpu = bool("gpu_monitoring", false);
        private final Setting<Integer> interval = integer("update_interval", 1000, 250, 5000);
        private final Setting<Integer> warning = integer("warning_threshold", 85, 50, 99);
        private long last;
        private long used;
        private long max;
        private double cpuLoad;

        public ResourceMonitor() {
            super("resource_usage_monitor", ModuleCategory.PERFORMANCE, 0.90f, 0.38f, false);
        }

        @Override
        public void tick(GameState state, float deltaSeconds) {
            long now = System.currentTimeMillis();
            if (now - last < interval.get()) return;
            last = now;
            Runtime runtime = Runtime.getRuntime();
            used = runtime.totalMemory() - runtime.freeMemory();
            max = runtime.maxMemory();
            try {
                OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
                if (os instanceof com.sun.management.OperatingSystemMXBean sun) {
                    cpuLoad = sun.getCpuLoad();
                }
            } catch (RuntimeException ignored) {
                cpuLoad = -1;
            }
        }

        @Override
        public float width(HudCanvas canvas, GameState state) {
            return 128;
        }

        @Override
        public float height(HudCanvas canvas, GameState state) {
            int rows = (memory.get() ? 1 : 0) + (cpu.get() ? 1 : 0) + (gpu.get() ? 1 : 0);
            return Math.max(1, rows) * 12 + 8;
        }

        @Override
        public void render(HudCanvas canvas, GameState state, float x, float y) {
            float w = width(canvas, state);
            canvas.rect(x, y, w, height(canvas, state), 6, dev.aether.render.Colors.argb(80, 0, 0, 0));
            float cy = y + 4;
            if (memory.get()) {
                int pct = max > 0 ? (int) Math.round(used * 100.0 / max) : 0;
                int color = pct >= warning.get() ? 0xFFFB7185 : 0xFF8C9EFF;
                canvas.text(state.tr("hud.ram") + "  " + pct + "%  " + dev.aether.core.util.Fmt.bytes(used), x + 5, cy, 8, color, true);
                cy += 12;
            }
            if (cpu.get()) {
                String value = cpuLoad < 0 ? state.tr("hud.cpu") + "  " + state.tr("hud.not_available")
                        : state.tr("hud.cpu") + "  " + Math.round(cpuLoad * 100) + "%";
                canvas.text(value, x + 5, cy, 8, 0xFF5EEAD4, true);
                cy += 12;
            }
            if (gpu.get()) {
                canvas.text(state.tr("hud.gpu") + "  " + state.tr("hud.not_available"), x + 5, cy, 8,
                        0xFF94A3B8, true);
            }
        }
    }
}
