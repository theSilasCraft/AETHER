package dev.aether.bridge.fabric;

import java.util.ArrayDeque;
import java.util.Deque;

import dev.aether.core.client.HudCanvas;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/** Minecraft implementation of the shared {@link HudCanvas}; all coordinates are GUI pixels. */
public final class MinecraftHudCanvas implements HudCanvas {

    private final MinecraftClient client;
    private final DrawContext context;
    private final Deque<int[]> clips = new ArrayDeque<>();
    private float originX;
    private float originY;
    private float scale = 1f;
    private int operations;

    public MinecraftHudCanvas(MinecraftClient client, DrawContext context) {
        this.client = client;
        this.context = context;
    }

    public void setOrigin(float x, float y, float scale) {
        this.originX = x;
        this.originY = y;
        this.scale = scale <= 0 ? 1f : scale;
    }

    public int operations() {
        return operations;
    }

    @Override
    public void text(String text, float x, float y, float size, int argb, boolean shadow) {
        if (text == null || text.isEmpty()) return;
        float fontScale = Math.max(0.25f, size / 9f);
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(x, y, 0);
        matrices.scale(fontScale, fontScale, 1);
        context.drawText(client.textRenderer, text, 0, 0, argb, shadow);
        matrices.pop();
        operations++;
    }

    @Override
    public float textWidth(String text, float size) {
        if (text == null || text.isEmpty()) return 0;
        return client.textRenderer.getWidth(text) * Math.max(0.25f, size / 9f);
    }

    @Override
    public float lineHeight(float size) {
        return size * 1.15f + 1;
    }

    @Override
    public void rect(float x, float y, float width, float height, float radius, int argb) {
        if (width <= 0 || height <= 0) return;
        float r = Math.max(0, Math.min(radius, Math.min(width, height) / 2f));
        if (r < 0.5f) {
            fill(x, y, width, height, argb);
            return;
        }
        int rows = Math.max(1, Math.round(height));
        for (int row = 0; row < rows; row++) {
            float dy = row + 0.5f;
            float inset = 0;
            if (dy < r) {
                float d = r - dy;
                inset = r - (float) Math.sqrt(Math.max(0, r * r - d * d));
            } else if (dy > height - r) {
                float d = dy - (height - r);
                inset = r - (float) Math.sqrt(Math.max(0, r * r - d * d));
            }
            fill(x + inset, y + row, Math.max(0, width - inset * 2), 1, argb);
        }
    }

    @Override
    public void outline(float x, float y, float width, float height, float radius, float thickness,
                        int argb) {
        if (width <= 0 || height <= 0) return;
        float t = Math.max(1, thickness);
        float r = Math.max(0, Math.min(radius, Math.min(width, height) / 2f));
        line(x + r, y, x + width - r, y, t, argb);
        line(x + r, y + height, x + width - r, y + height, t, argb);
        line(x, y + r, x, y + height - r, t, argb);
        line(x + width, y + r, x + width, y + height - r, t, argb);
        if (r > 0) {
            arc(x + r, y + r, r, 180, 90, t, argb);
            arc(x + width - r, y + r, r, 270, 90, t, argb);
            arc(x + width - r, y + height - r, r, 0, 90, t, argb);
            arc(x + r, y + height - r, r, 90, 90, t, argb);
        }
    }

    @Override
    public void gradientV(float x, float y, float width, float height, float radius, int topArgb,
                          int bottomArgb) {
        if (width <= 0 || height <= 0) return;
        context.fillGradient(Math.round(x), Math.round(y), Math.round(x + width), Math.round(y + height),
                topArgb, bottomArgb);
        operations++;
    }

    @Override
    public void circle(float centreX, float centreY, float radius, int argb) {
        if (radius <= 0) return;
        int rows = Math.max(1, Math.round(radius * 2));
        for (int row = 0; row < rows; row++) {
            float dy = row - radius + 0.5f;
            float half = (float) Math.sqrt(Math.max(0, radius * radius - dy * dy));
            fill(centreX - half, centreY + dy, half * 2, 1, argb);
        }
    }

    @Override
    public void ring(float centreX, float centreY, float radius, float thickness, int argb) {
        if (radius <= 0) return;
        float t = Math.max(1, thickness);
        int segments = Math.max(16, Math.round(radius * 4));
        for (int i = 0; i < segments; i++) {
            double a1 = Math.PI * 2 * i / segments;
            double a2 = Math.PI * 2 * (i + 1) / segments;
            line(centreX + (float) Math.cos(a1) * radius,
                    centreY + (float) Math.sin(a1) * radius,
                    centreX + (float) Math.cos(a2) * radius,
                    centreY + (float) Math.sin(a2) * radius, t, argb);
        }
    }

    @Override
    public void arc(float centreX, float centreY, float radius, float startDegrees, float sweepDegrees,
                    float thickness, int argb) {
        if (radius <= 0 || Math.abs(sweepDegrees) < 0.1f) return;
        float t = Math.max(1, thickness);
        int segments = Math.max(4, Math.round(Math.abs(sweepDegrees) / 6f));
        float previousX = 0;
        float previousY = 0;
        for (int i = 0; i <= segments; i++) {
            double angle = Math.toRadians(startDegrees + sweepDegrees * i / segments);
            float px = centreX + (float) Math.cos(angle) * radius;
            float py = centreY + (float) Math.sin(angle) * radius;
            if (i > 0) line(previousX, previousY, px, py, t, argb);
            previousX = px;
            previousY = py;
        }
    }

    @Override
    public void line(float x1, float y1, float x2, float y2, float thickness, int argb) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy))));
        float half = Math.max(0.5f, thickness / 2f);
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            float px = x1 + dx * t;
            float py = y1 + dy * t;
            fill(px - half, py - half, half * 2, half * 2, argb);
        }
    }

    @Override
    public void item(String itemId, float x, float y, float size) {
        if (itemId == null || itemId.isBlank() || size <= 0) return;
        Identifier id = Identifier.tryParse(itemId);
        if (id == null) return;
        Item item = Registries.ITEM.get(id);
        if (item == Items.AIR) return;
        ItemStack stack = new ItemStack(item);
        MatrixStack matrices = context.getMatrices();
        float itemScale = size / 16f;
        matrices.push();
        matrices.translate(x, y, 0);
        matrices.scale(itemScale, itemScale, 1);
        context.drawItem(stack, 0, 0);
        matrices.pop();
        operations++;
    }

    @Override
    public void pushClip(float x, float y, float width, float height) {
        int x1 = Math.round(originX + x * scale);
        int y1 = Math.round(originY + y * scale);
        int x2 = Math.round(originX + (x + width) * scale);
        int y2 = Math.round(originY + (y + height) * scale);
        clips.push(new int[]{x1, y1, x2, y2});
        context.enableScissor(x1, y1, x2, y2);
        operations++;
    }

    @Override
    public void popClip() {
        if (clips.isEmpty()) return;
        clips.pop();
        int[] previous = clips.peek();
        if (previous == null) {
            context.disableScissor();
        } else {
            context.enableScissor(previous[0], previous[1], previous[2], previous[3]);
        }
        operations++;
    }

    private void fill(float x, float y, float width, float height, int argb) {
        int x1 = Math.round(x);
        int y1 = Math.round(y);
        int x2 = Math.round(x + width);
        int y2 = Math.round(y + height);
        if (x2 <= x1 || y2 <= y1) return;
        context.fill(x1, y1, x2, y2, argb);
        operations++;
    }
}
