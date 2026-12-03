package dev.aether.modules;

import dev.aether.core.module.Module;
import dev.aether.core.module.ModuleCategory;
import dev.aether.core.module.ModuleScope;
import dev.aether.core.setting.Setting;

/**
 * Visual modules. They own real appearance settings which the client preview reads every
 * frame; a loader bridge uses the same getters for the actual game surfaces.
 */
public final class VisualModules {

    private VisualModules() {
    }

    private abstract static class Visual extends Module {
        Visual(String id) {
            super(id, ModuleCategory.VISUAL, ModuleScope.HUD_PREVIEW);
        }
    }

    public static final class Nametags extends Visual {
        public final Setting<Integer> textSize = integer("text_size", 9, 6, 20);
        public final Setting<Integer> nameColor = color("name_color", 0xFFFFFFFF);
        public final Setting<Boolean> background = bool("background", true);
        public final Setting<Integer> opacity = integer("opacity", 40, 0, 100);
        public final Setting<Boolean> outline = bool("outline", true);
        public final Setting<Boolean> shadow = bool("shadow", true);
        public final Setting<Integer> distance = integer("display_distance", 64, 8, 256);
        public final Setting<Boolean> teamInfo = bool("team_information", true);

        public Nametags() {
            super("custom_nametags");
        }
    }

    public static final class Tooltips extends Visual {
        public final Setting<Integer> background = color("background_color", 0xF00B0F18);
        public final Setting<Integer> opacity = integer("opacity", 94, 10, 100);
        public final Setting<Boolean> border = bool("border", true);
        public final Setting<Integer> radius = integer("corner_radius", 6, 0, 18);
        public final Setting<Integer> fontSize = integer("font_size", 9, 6, 18);
        public final Setting<Integer> textColor = color("text_color", 0xFFF5F7FF);
        public final Setting<String> enchantFormat = choice("enchantment_format", "coloured", "coloured", "plain", "rows");
        public final Setting<Double> animation = decimal("animation_speed", 1.0, 0, 2);

        public Tooltips() {
            super("custom_tooltips");
        }
    }

    public static final class Particles extends Visual {
        public final Setting<String> quality = choice("quality", "high", "off", "low", "medium", "high");
        public final Setting<Integer> density = integer("density", 60, 0, 100);
        public final Setting<Double> size = decimal("size", 1.0, 0.2, 3.0);
        public final Setting<Integer> opacity = integer("opacity", 80, 0, 100);
        public final Setting<String> animationQuality = choice("animation_quality", "smooth", "basic", "smooth", "cinematic");

        public Particles() {
            super("particle_customization");
        }
    }

    public static final class Glint extends Visual {
        public final Setting<Boolean> enabled = bool("enabled", true);
        public final Setting<Integer> color = color("color", 0xFFA78BFA);
        public final Setting<Integer> opacity = integer("opacity", 65, 0, 100);
        public final Setting<Double> speed = decimal("speed", 1.0, 0.1, 3.0);
        public final Setting<Integer> intensity = integer("intensity", 60, 0, 100);
        public final Setting<String> colorMode = choice("custom_color_mode", "custom", "accent", "custom", "rainbow");

        public Glint() {
            super("enchant_glint");
        }
    }

    public static final class Chat extends Visual {
        public final Setting<Integer> backgroundOpacity = integer("background_opacity", 42, 0, 100);
        public final Setting<Integer> fontSize = integer("font_size", 9, 6, 20);
        public final Setting<Integer> lineSpacing = integer("line_spacing", 11, 8, 22);
        public final Setting<Boolean> timestamps = bool("timestamps", false);
        public final Setting<Boolean> usernameColors = bool("username_colors", true);
        public final Setting<Boolean> linkHighlight = bool("link_highlighting", true);
        public final Setting<Integer> width = integer("chat_width", 320, 180, 640);
        public final Setting<Integer> height = integer("chat_height", 140, 60, 320);
        public final Setting<Integer> fade = integer("fade_time", 10, 0, 60);
        public final Setting<Boolean> compact = bool("compact_mode", false);

        public Chat() {
            super("chat_appearance");
        }
    }

    public static final class Inventory extends Visual {
        public final Setting<Integer> background = color("background", 0xE0101420);
        public final Setting<Integer> opacity = integer("opacity", 92, 10, 100);
        public final Setting<Boolean> border = bool("border", true);
        public final Setting<Integer> radius = integer("corner_radius", 10, 0, 24);
        public final Setting<Integer> slotBackground = color("slot_background", 0x33FFFFFF);
        public final Setting<Integer> slotHighlight = color("slot_highlight", 0x66FFFFFF);
        public final Setting<Boolean> hoverAnimation = bool("hover_animation", true);

        public Inventory() {
            super("inventory_appearance");
        }
    }

    public static final class BossBar extends Visual {
        public final Setting<Integer> width = integer("width", 182, 80, 400);
        public final Setting<Integer> height = integer("height", 8, 3, 24);
        public final Setting<Integer> background = color("background", 0xAA05070D);
        public final Setting<Integer> fill = color("fill_color", 0xFF8C9EFF);
        public final Setting<Integer> textColor = color("text_color", 0xFFF5F7FF);
        public final Setting<Boolean> border = bool("border", false);
        public final Setting<Integer> radius = integer("corner_radius", 4, 0, 12);
        public final Setting<Integer> textSize = integer("text_size", 9, 6, 18);

        public BossBar() {
            super("boss_bar");
        }
    }

    public static final class BlockHighlight extends Visual {
        public final Setting<Integer> outlineColor = color("outline_color", 0xFFFFFFFF);
        public final Setting<Integer> thickness = integer("thickness", 2, 1, 6);
        public final Setting<Integer> opacity = integer("opacity", 80, 0, 100);
        public final Setting<Integer> fillColor = color("fill_color", 0xFF8C9EFF);
        public final Setting<Integer> fillOpacity = integer("fill_opacity", 18, 0, 100);
        public final Setting<String> animation = choice("animation", "pulse", "none", "pulse", "fade");
        public final Setting<String> style = choice("style", "outline", "outline", "fill", "both");

        public BlockHighlight() {
            super("block_highlight");
        }
    }
}
