package dev.aether.core.client;

import dev.aether.core.module.Module;
import dev.aether.core.module.ModuleCategory;
import dev.aether.core.module.ModuleScope;

/**
 * A module that draws itself on the HUD. Size is measured from real content, so the HUD
 * editor and preview never guess dimensions.
 */
public abstract class HudModule extends Module {

    private final float defaultX;
    private final float defaultY;
    private final boolean resizable;

    protected HudModule(String id, float defaultX, float defaultY, boolean resizable) {
        this(id, ModuleCategory.HUD, defaultX, defaultY, resizable);
    }

    protected HudModule(String id, ModuleCategory category, float defaultX, float defaultY,
                        boolean resizable) {
        super(id, category, ModuleScope.HUD_PREVIEW);
        this.defaultX = defaultX;
        this.defaultY = defaultY;
        this.resizable = resizable;
    }

    public final float defaultX() {
        return defaultX;
    }

    public final float defaultY() {
        return defaultY;
    }

    public final boolean resizable() {
        return resizable;
    }

    public abstract float width(HudCanvas canvas, GameState state);

    public abstract float height(HudCanvas canvas, GameState state);

    public abstract void render(HudCanvas canvas, GameState state, float x, float y);

    /** Convenience used by several modules: draw a translucent rounded label plate. */
    protected static void plate(HudCanvas canvas, float x, float y, float w, float h, float radius, int argb) {
        if ((argb >>> 24) == 0) return;
        canvas.rect(x, y, w, h, radius, argb);
    }
}
