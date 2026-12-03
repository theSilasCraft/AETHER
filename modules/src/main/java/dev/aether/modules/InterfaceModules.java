package dev.aether.modules;

import dev.aether.core.module.Module;
import dev.aether.core.module.ModuleCategory;
import dev.aether.core.module.ModuleScope;
import dev.aether.core.setting.Setting;

/** Interface modules. Their settings are bound live to the launcher shell and client screens. */
public final class InterfaceModules {

    private InterfaceModules() {
    }

    private abstract static class Interface extends Module {
        Interface(String id) {
            super(id, ModuleCategory.INTERFACE, ModuleScope.INTERFACE);
        }

        @Override
        public boolean availableInLauncher() {
            // The launcher's appearance is edited in Settings/HUD Editor. These module panels
            // describe the future in-game ClickGUI and must not present dead sliders as live.
            return false;
        }

        @Override
        public String launcherRequirementKey() {
            return "client.unavailable.settings";
        }
    }

    public static final class ClickGui extends Interface {
        public final Setting<Double> guiScale = decimal("gui_scale", 1.0, 0.75, 1.5);
        public final Setting<String> windowSize = choice("window_size", "large", "compact", "medium", "large", "full");
        public final Setting<String> categoryLayout = choice("category_layout", "sidebar", "sidebar", "tabs");
        public final Setting<Double> animationSpeed = decimal("animation_speed", 1.0, 0.2, 2.5);
        public final Setting<Boolean> backgroundBlur = bool("background_blur", true);
        public final Setting<String> glassMaterial = choice("glass_material", "frosted", "clear", "frosted", "dark", "tinted", "ultra");
        public final Setting<Integer> radius = integer("corner_radius", 16, 0, 32);
        public final Setting<String> searchBehavior = choice("search_behavior", "filter", "filter", "focus_first", "open_panel");

        public ClickGui() {
            super("click_gui");
            setKeybind(new dev.aether.core.input.Keybind(dev.aether.core.input.Key.RIGHT_SHIFT, false, false, false));
        }
    }

    public static final class HudEditor extends Interface {
        @Override
        public String launcherRequirementKey() {
            return "client.unavailable.hud_editor";
        }

        public final Setting<Boolean> grid = bool("grid", true);
        public final Setting<Integer> snapStrength = integer("snap_strength", 8, 0, 40);
        public final Setting<Boolean> guides = bool("alignment_guides", true);
        public final Setting<Boolean> preview = bool("preview", true);
        public final Setting<Boolean> defaultLayout = bool("default_layout", false);
        public final Setting<Boolean> undo = bool("undo", false);
        public final Setting<Boolean> redo = bool("redo", false);

        public HudEditor() {
            super("hud_editor");
        }
    }

    public static final class ThemeEditor extends Interface {
        @Override
        public String launcherRequirementKey() {
            return "client.unavailable.appearance";
        }

        public final Setting<Integer> accent = color("accent_color", 0xFF8C9EFF);
        public final Setting<Integer> primary = color("primary_color", 0xFFF5F7FF);
        public final Setting<Integer> secondary = color("secondary_color", 0xFFB9C0D4);
        public final Setting<Integer> background = color("background_color", 0xFF05070D);
        public final Setting<Integer> text = color("text_color", 0xFFF5F7FF);
        public final Setting<Integer> border = color("border_color", 0x32FFFFFF);
        public final Setting<String> preset = choice("theme_preset", "aurora", "aurora", "midnight", "graphite", "porcelain", "sunset", "mint", "rose", "ocean");

        public ThemeEditor() {
            super("theme_editor");
        }
    }

    public static final class NotificationEditor extends Interface {
        public final Setting<String> position = choice("position", "top_right", "top_right", "top_left", "bottom_right", "bottom_left");
        public final Setting<Integer> size = integer("size", 100, 70, 140);
        public final Setting<String> animation = choice("animation", "slide", "slide", "fade", "scale");
        public final Setting<Integer> opacity = integer("opacity", 94, 30, 100);
        public final Setting<String> glassMaterial = choice("glass_material", "frosted", "clear", "frosted", "dark", "tinted", "ultra");
        public final Setting<Boolean> sound = bool("sound", false);
        public final Setting<Integer> duration = integer("duration", 4, 1, 20);

        public NotificationEditor() {
            super("notification_editor");
        }
    }

    public static final class MainMenu extends Interface {
        public final Setting<String> background = choice("background", "aurora", "aurora", "gradient", "solid");
        public final Setting<Boolean> logo = bool("logo", true);
        public final Setting<String> buttonLayout = choice("button_layout", "grid", "grid", "list");
        public final Setting<Boolean> animation = bool("animation", true);
        public final Setting<String> glassMaterial = choice("glass_material", "frosted", "clear", "frosted", "dark", "tinted", "ultra");
        public final Setting<Integer> accent = color("accent_color", 0xFF8C9EFF);
        public final Setting<Boolean> playerProfile = bool("player_profile", true);
        public final Setting<Boolean> friendsDisplay = bool("friends_display", true);
        public final Setting<Boolean> recentServers = bool("recent_servers", true);

        public MainMenu() {
            super("main_menu");
        }
    }

    public static final class Animations extends Interface {
        @Override
        public String launcherRequirementKey() {
            return "client.unavailable.appearance";
        }

        public final Setting<Double> globalSpeed = decimal("global_speed", 1.0, 0.2, 2.5);
        public final Setting<Boolean> hover = bool("hover_animation", true);
        public final Setting<Boolean> press = bool("press_animation", true);
        public final Setting<Boolean> transitions = bool("transitions", true);
        public final Setting<Boolean> fade = bool("fade", true);
        public final Setting<Boolean> scale = bool("scale", true);
        public final Setting<Boolean> reducedMotion = bool("reduced_motion", false);

        public Animations() {
            super("animations");
        }
    }

    public static final class GlassSettings extends Interface {
        @Override
        public String launcherRequirementKey() {
            return "client.unavailable.appearance";
        }

        public final Setting<String> material = choice("material", "frosted", "clear", "frosted", "dark", "tinted", "ultra");
        public final Setting<Integer> blur = integer("blur", 80, 0, 100);
        public final Setting<Integer> transparency = integer("transparency", 32, 0, 100);
        public final Setting<Integer> reflections = integer("reflections", 48, 0, 100);
        public final Setting<Integer> edge = integer("edge_highlight", 55, 0, 100);
        public final Setting<Integer> shadow = integer("shadow", 34, 0, 100);
        public final Setting<Integer> tint = color("tint", 0x2EFFFFFF);
        public final Setting<Integer> radius = integer("corner_radius", 20, 0, 40);
        public final Setting<String> performance = choice("performance_preset", "balanced", "performance", "balanced", "ultra");

        public GlassSettings() {
            super("glass_settings");
        }
    }
}
