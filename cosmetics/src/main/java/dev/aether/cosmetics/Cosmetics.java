package dev.aether.cosmetics;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.aether.core.AetherPaths;
import dev.aether.core.json.Json;
import dev.aether.core.json.JsonFile;
import dev.aether.glass.ThemeCatalog;

/**
 * Cosmetic-only customisation: themes, accents, HUD themes, crosshairs, notifications,
 * badges and menu backgrounds. Cosmetics never change gameplay.
 */
public final class Cosmetics {

    public enum Type { THEME, ACCENT, HUD_THEME, CROSSHAIR, NOTIFICATION, BADGE, BACKGROUND }

    public record Item(String id, Type type, String nameKey, String value, int colour) {
    }

    private final Path file;
    private final Map<Type, String> equipped = new LinkedHashMap<>();

    public Cosmetics() {
        this(AetherPaths.config().resolve("cosmetics.json"));
    }

    public Cosmetics(Path file) {
        this.file = file;
        load();
    }

    public static List<Item> catalogue(Type type) {
        List<Item> items = new ArrayList<>();
        switch (type) {
            case THEME -> {
                for (var theme : ThemeCatalog.all()) {
                    items.add(new Item(theme.id, type, theme.nameKey, theme.id, theme.accent));
                }
            }
            case ACCENT -> {
                for (var accent : ThemeCatalog.accents()) {
                    items.add(new Item(accent.id(), type, accent.nameKey(), accent.id(), accent.color()));
                }
            }
            case HUD_THEME -> {
                items.add(new Item("hud_aether", type, "cosmetic.hud.aether", "aether", 0xFF8C9EFF));
                items.add(new Item("hud_minimal", type, "cosmetic.hud.minimal", "minimal", 0xFFE4E4E7));
                items.add(new Item("hud_pvp", type, "cosmetic.hud.pvp", "pvp", 0xFFFF8A5C));
                items.add(new Item("hud_neon", type, "cosmetic.hud.neon", "neon", 0xFF22D3EE));
            }
            case CROSSHAIR -> {
                for (String id : List.of("vanilla", "dot", "cross", "circle", "minimal", "custom")) {
                    items.add(new Item("crosshair_" + id, type, "module.crosshair.setting.crosshair_type.option." + id,
                            id, 0xFFFFFFFF));
                }
            }
            case NOTIFICATION -> {
                items.add(new Item("notification_slide", type, "cosmetic.notification.slide", "slide", 0xFF8C9EFF));
                items.add(new Item("notification_fade", type, "cosmetic.notification.fade", "fade", 0xFF7C8CFF));
                items.add(new Item("notification_scale", type, "cosmetic.notification.scale", "scale", 0xFF5EEAD4));
            }
            case BADGE -> {
                items.add(new Item("badge_aether", type, "cosmetic.badge.aether", "aether", 0xFF8C9EFF));
                items.add(new Item("badge_founder", type, "cosmetic.badge.founder", "founder", 0xFFFBBF24));
                items.add(new Item("badge_beta", type, "cosmetic.badge.beta", "beta", 0xFF22D3EE));
                items.add(new Item("badge_none", type, "cosmetic.badge.none", "none", 0xFF94A3B8));
            }
            case BACKGROUND -> {
                items.add(new Item("background_aurora", type, "cosmetic.background.aurora", "aurora", 0xFF4C6FFF));
                items.add(new Item("background_gradient", type, "cosmetic.background.gradient", "gradient", 0xFFA855F7));
                items.add(new Item("background_solid", type, "cosmetic.background.solid", "solid", 0xFF05070D));
            }
        }
        return items;
    }

    public void load() {
        equipped.clear();
        Json json = JsonFile.read(file);
        for (Type type : Type.values()) {
            String value = json.get(type.name().toLowerCase()).asString("");
            if (!value.isBlank()) equipped.put(type, value);
        }
        if (!equipped.containsKey(Type.BADGE)) equipped.put(Type.BADGE, "badge_aether");
    }

    public void save() {
        Json json = Json.object();
        equipped.forEach((type, value) -> json.put(type.name().toLowerCase(), value));
        JsonFile.write(file, json);
    }

    public String equipped(Type type) {
        return equipped.getOrDefault(type, "");
    }

    public boolean isEquipped(Item item) {
        return item != null && item.id().equals(equipped.get(item.type()));
    }

    public void equip(Item item) {
        if (item == null) return;
        equipped.put(item.type(), item.id());
        save();
    }

    public void reset() {
        equipped.clear();
        equipped.put(Type.BADGE, "badge_aether");
        save();
    }

    public Map<Type, String> equippedAll() {
        return Map.copyOf(equipped);
    }
}
