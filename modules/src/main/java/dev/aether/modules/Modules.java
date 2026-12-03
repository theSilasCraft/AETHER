package dev.aether.modules;

import dev.aether.core.module.ModuleRegistry;

/** Builds the complete AETHER module catalogue. */
public final class Modules {

    private Modules() {
    }

    public static ModuleRegistry createRegistry() {
        ModuleRegistry registry = new ModuleRegistry();

        // HUD
        registry.register(new HudCoreModules.Fps());
        registry.register(new HudCoreModules.Cps());
        registry.register(new HudCoreModules.Ping());
        registry.register(new HudCoreModules.Coordinates());
        registry.register(new HudCoreModules.Keystrokes());
        registry.register(new HudCoreModules.Armor());
        registry.register(new HudCoreModules.Potions());
        registry.register(new HudCoreModules.Clock());
        registry.register(new HudCoreModules.Session());
        registry.register(new HudOverlayModules.Direction());
        registry.register(new HudOverlayModules.Biome());
        registry.register(new HudOverlayModules.ServerInfo());
        registry.register(new HudOverlayModules.Memory());
        registry.register(new HudOverlayModules.Watermark());
        registry.register(new HudOverlayModules.Crosshair());
        registry.register(new HudOverlayModules.Scoreboard());
        registry.register(new HudOverlayModules.TabList());

        // Visual
        registry.register(new VisualModules.Nametags());
        registry.register(new VisualModules.Tooltips());
        registry.register(new VisualModules.Particles());
        registry.register(new VisualModules.Glint());
        registry.register(new VisualModules.Chat());
        registry.register(new VisualModules.Inventory());
        registry.register(new VisualModules.BossBar());
        registry.register(new VisualModules.BlockHighlight());

        // Utility
        registry.register(new UtilityModules.ChatTimestamps());
        registry.register(new UtilityModules.ChatSearch());
        registry.register(new UtilityModules.ChatFilters());
        registry.register(new UtilityModules.Screenshots());
        registry.register(new UtilityModules.CoordinateCopy());
        registry.register(new UtilityModules.ItemInfo());
        registry.register(new UtilityModules.Waypoints());
        registry.register(new UtilityModules.WorldInfo());
        registry.register(new UtilityModules.RecipeBook());
        registry.register(new UtilityModules.Notifications());

        // Performance
        registry.register(new PerformanceModules.RenderDistance());
        registry.register(new PerformanceModules.ParticleQuality());
        registry.register(new PerformanceModules.EntityRendering());
        registry.register(new PerformanceModules.AnimationOptimization());
        registry.register(new PerformanceModules.ResourceMonitor());

        // Interface
        registry.register(new InterfaceModules.ClickGui());
        registry.register(new InterfaceModules.HudEditor());
        registry.register(new InterfaceModules.ThemeEditor());
        registry.register(new InterfaceModules.NotificationEditor());
        registry.register(new InterfaceModules.MainMenu());
        registry.register(new InterfaceModules.Animations());
        registry.register(new InterfaceModules.GlassSettings());

        return registry;
    }

    /** Enables the curated default layout used on a fresh profile. */
    public static void applyDefaultLayout(ModuleRegistry registry) {
        for (String id : new String[]{"fps", "cps", "ping", "coordinates", "keystrokes", "armor_status",
                "potion_effects", "clock", "session_statistics", "direction_indicator", "biome_display",
                "watermark", "crosshair"}) {
            registry.find(id).ifPresent(m -> registry.setEnabled(m, true));
        }
        registry.find("custom_tooltips").ifPresent(m -> m.setEnabled(true));
        registry.find("particle_customization").ifPresent(m -> m.setEnabled(true));
        registry.find("chat_appearance").ifPresent(m -> m.setEnabled(true));
        registry.find("chat_timestamps").ifPresent(m -> m.setEnabled(true));
        registry.find("animations").ifPresent(m -> m.setEnabled(true));
    }
}
