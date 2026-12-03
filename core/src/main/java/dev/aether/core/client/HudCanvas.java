package dev.aether.core.client;

/**
 * Minimal 2D canvas the HUD modules draw on. Implementations exist for Java2D in the
 * launcher and can be written for a Minecraft renderer without touching module code.
 * Coordinates are in Minecraft GUI pixels.
 */
public interface HudCanvas {

    void text(String text, float x, float y, float size, int argb, boolean shadow);

    float textWidth(String text, float size);

    float lineHeight(float size);

    void rect(float x, float y, float width, float height, float radius, int argb);

    void outline(float x, float y, float width, float height, float radius, float thickness, int argb);

    void gradientV(float x, float y, float width, float height, float radius, int topArgb, int bottomArgb);

    void circle(float centreX, float centreY, float radius, int argb);

    void ring(float centreX, float centreY, float radius, float thickness, int argb);

    void arc(float centreX, float centreY, float radius, float startDegrees, float sweepDegrees,
             float thickness, int argb);

    void line(float x1, float y1, float x2, float y2, float thickness, int argb);

    /** Procedural item glyph; implementations may draw a Sprite instead. */
    void item(String itemId, float x, float y, float size);

    void pushClip(float x, float y, float width, float height);

    void popClip();
}
