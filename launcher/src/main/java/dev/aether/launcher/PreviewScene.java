package dev.aether.launcher;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import dev.aether.core.client.GameState;
import dev.aether.core.client.HudModule;
import dev.aether.core.module.Module;
import dev.aether.hud.HudLayout;
import dev.aether.modules.UtilityModules;
import dev.aether.modules.VisualModules;
import dev.aether.render.Colors;
import dev.aether.render.Fonts;
import dev.aether.render.Icons;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;

/**
 * A stylised first-person scene plus the actual HUD modules. The scene is clearly labelled as
 * a simulation in the UI; it exists so module rendering, layout, visual settings and the HUD
 * editor can be used and verified without claiming an in-game bridge is installed.
 */
public final class PreviewScene {

    private final AetherApp app;
    private final SwingHudCanvas measure;
    private float time;
    private int tooltipSlot = -1;
    private float tooltipShownAt;
    public boolean showChat = true;
    public boolean showInventory;
    public boolean showRecipes;

    private static final int VW = 640;
    private static final int VH = 360;

    public PreviewScene(AetherApp app) {
        this.app = app;
        BufferedImage scratch = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = scratch.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        this.measure = new SwingHudCanvas(g);
    }

    public GameState state() {
        return app.simulation.state();
    }

    public void tick(float deltaSeconds) {
        time += deltaSeconds;
        app.simulation.tick(deltaSeconds);
        app.modules.tick(state(), deltaSeconds);
    }

    public void paint(Graphics2D graphics, Rect area, boolean editor, String selectedId) {
        Graphics2D g = (Graphics2D) graphics.create();
        Shape clip = new RoundRectangle2D.Float(area.x(), area.y(), area.w(), area.h(), 18, 18);
        g.clip(clip);
        drawWorld(g, area);
        drawWaypoints(g, area);
        Graphics2D virtual = (Graphics2D) g.create();
        virtual.translate(area.x(), area.y());
        float scale = area.w() / (float) VW;
        virtual.scale(scale, scale);
        SwingHudCanvas canvas = new SwingHudCanvas(virtual);
        if (!editor) {
            drawWorldOverlays(canvas, g);
        }
        drawModules(canvas, editor, selectedId);
        if (editor) drawEditorLayer(virtual, selectedId);
        virtual.dispose();
        g.dispose();
    }

    /* ---------------------------------------------------------------------- world */

    private void drawWorld(Graphics2D g, Rect area) {
        GameState s = state();
        long ticks = s.worldTimeTicks % 24000;
        float day = daylight(ticks);
        int skyTop = Colors.mix(0xFF050914, 0xFF3E7BD6, day);
        int skyBottom = Colors.mix(0xFF0B1430, 0xFFBBD9F5, day);
        g.setPaint(new java.awt.GradientPaint(area.x(), area.y(), Colors.awt(skyTop),
                area.x(), area.y() + area.h() * 0.7f, Colors.awt(skyBottom)));
        g.fillRect((int) area.x(), (int) area.y(), (int) area.w(), (int) area.h());

        Random random = new Random(17);
        if (day < 0.35f) {
            for (int i = 0; i < 90; i++) {
                float x = area.x() + random.nextFloat() * area.w();
                float y = area.y() + random.nextFloat() * area.h() * 0.6f;
                float size = 0.6f + random.nextFloat() * 1.6f;
                int alpha = (int) (120 + 135 * (1 - day) * (0.4f + random.nextFloat() * 0.6f));
                g.setColor(Colors.awt(Colors.withAlpha(0xFFFFFFFF, alpha)));
                g.fill(new java.awt.geom.Ellipse2D.Float(x, y, size, size));
            }
        }

        float sunProgress = (ticks % 24000) / 24000f;
        float sunX = area.x() + area.w() * (0.12f + sunProgress * 0.76f);
        float sunY = area.y() + area.h() * (0.54f - (float) Math.sin(sunProgress * Math.PI) * 0.42f);
        float bodySize = area.w() * 0.045f;
        boolean moon = day < 0.35f;
        int bodyColour = moon ? 0xFFE7ECFF : 0xFFFFF2C4;
        g.setColor(Colors.awt(Colors.withAlpha(bodyColour, 40)));
        g.fill(new java.awt.geom.Ellipse2D.Float(sunX - bodySize * 1.8f, sunY - bodySize * 1.8f,
                bodySize * 3.6f, bodySize * 3.6f));
        g.setColor(Colors.awt(bodyColour));
        g.fill(new java.awt.geom.Ellipse2D.Float(sunX - bodySize, sunY - bodySize, bodySize * 2, bodySize * 2));
        if (moon) {
            g.setColor(Colors.awt(Colors.withAlpha(skyTop, 210)));
            g.fill(new java.awt.geom.Ellipse2D.Float(sunX - bodySize * 0.35f, sunY - bodySize * 1.1f,
                    bodySize * 1.8f, bodySize * 1.8f));
        }

        // Clouds: three parallax layers, very soft.
        for (int layer = 0; layer < 3; layer++) {
            float speed = 6 + layer * 4;
            float baseY = area.y() + area.h() * (0.16f + layer * 0.055f);
            int cloudAlpha = (int) (34 - layer * 8);
            g.setColor(Colors.awt(Colors.withAlpha(0xFFFFFFFF, cloudAlpha)));
            for (int i = 0; i < 5; i++) {
                float x = area.x() + ((i * 0.23f + time * speed / area.w() * 0.01f) % 1.3f - 0.15f) * area.w();
                float w = area.w() * (0.12f + (i % 3) * 0.035f);
                float h = area.h() * 0.018f;
                g.fill(new RoundRectangle2D.Float(x, baseY + (i % 2) * 7, w, h, h, h));
                g.fill(new RoundRectangle2D.Float(x + w * 0.18f, baseY - h * 0.9f, w * 0.55f, h * 1.4f,
                        h, h));
            }
        }

        // Distant mountain ranges.
        drawMountains(g, area, 0.58f, 0.20f, Colors.mix(skyBottom, 0xFF1B2A44, 0.55f), 41, 0.55f);
        drawMountains(g, area, 0.64f, 0.15f, Colors.mix(skyBottom, 0xFF152033, 0.7f), 9, 1f);

        // Ground.
        float horizon = area.y() + area.h() * 0.67f;
        g.setPaint(new java.awt.GradientPaint(area.x(), horizon, Colors.awt(Colors.mix(0xFF2B7A3E, 0xFF173A24, 1 - day)),
                area.x(), area.y() + area.h(), Colors.awt(Colors.mix(0xFF0D1F14, 0xFF08120C, 1 - day))));
        g.fillRect((int) area.x(), (int) horizon, (int) area.w(), (int) (area.h() - (horizon - area.y())));

        // A lake reflecting the sky.
        g.setColor(Colors.awt(Colors.withAlpha(Colors.mix(0xFF173A5E, 0xFF5FA8D8, day), 150)));
        g.fill(new java.awt.geom.Ellipse2D.Float(area.x() + area.w() * 0.55f, horizon + area.h() * 0.10f,
                area.w() * 0.42f, area.h() * 0.12f));
        g.setColor(Colors.awt(Colors.withAlpha(0xFFFFFFFF, 26)));
        for (int i = 0; i < 6; i++) {
            g.fill(new Rectangle2D.Float(area.x() + area.w() * (0.60f + i * 0.055f),
                    horizon + area.h() * (0.12f + (i % 2) * 0.02f), area.w() * 0.035f, 1.2f));
        }

        // Trees on the left and right.
        drawTree(g, area, area.x() + area.w() * 0.08f, horizon + area.h() * 0.02f, area.w() * 0.075f, day);
        drawTree(g, area, area.x() + area.w() * 0.18f, horizon + area.h() * 0.07f, area.w() * 0.05f, day);
        drawTree(g, area, area.x() + area.w() * 0.87f, horizon + area.h() * 0.03f, area.w() * 0.08f, day);
        drawTree(g, area, area.x() + area.w() * 0.78f, horizon + area.h() * 0.09f, area.w() * 0.045f, day);

        // Grass blades near the camera.
        g.setColor(Colors.awt(Colors.withAlpha(0xFF60C56F, 80)));
        Random grass = new Random(5);
        for (int i = 0; i < 80; i++) {
            float x = area.x() + grass.nextFloat() * area.w();
            float y = area.y() + area.h() * (0.78f + grass.nextFloat() * 0.2f);
            float h = 3 + grass.nextFloat() * 7;
            g.setStroke(new BasicStroke(1.2f));
            g.draw(new java.awt.geom.Line2D.Float(x, y, x + grass.nextFloat() * 3 - 1.5f, y - h));
        }

        // Vignette for depth.
        g.setPaint(new java.awt.RadialGradientPaint(
                new java.awt.geom.Point2D.Float(area.centerX(), area.centerY()),
                Math.max(area.w(), area.h()) * 0.7f,
                new float[]{0.55f, 1f},
                new Color[]{new Color(0, 0, 0, 0), new Color(0, 0, 0, 90)}));
        g.fillRect((int) area.x(), (int) area.y(), (int) area.w(), (int) area.h());
        drawBlockHighlight(g, area, horizon);
        drawParticles(g, area);
    }

    private float daylight(long ticks) {
        if (ticks < 1000) return 0.25f + ticks / 1000f * 0.5f;
        if (ticks < 11500) return 1f;
        if (ticks < 13500) return 1f - (ticks - 11500) / 2000f * 0.75f;
        if (ticks < 22500) return 0.25f;
        return 0.25f + (ticks - 22500) / 1500f * 0.75f;
    }

    private void drawMountains(Graphics2D g, Rect area, float horizon, float height, int colour,
                               int seed, float alpha) {
        Random random = new Random(seed);
        Path2D path = new Path2D.Float();
        float baseY = area.y() + area.h() * horizon;
        path.moveTo(area.x(), baseY);
        int steps = 9;
        for (int i = 0; i <= steps; i++) {
            float x = area.x() + area.w() * i / steps;
            float y = baseY - area.h() * height * (0.25f + random.nextFloat() * 0.75f);
            path.lineTo(x, y);
        }
        path.lineTo(area.right(), baseY);
        path.lineTo(area.right(), area.bottom());
        path.lineTo(area.x(), area.bottom());
        path.closePath();
        g.setColor(Colors.awt(Colors.withAlpha(colour, Math.round(alpha * 255))));
        g.fill(path);
        // Snow caps.
        g.setColor(Colors.awt(Colors.withAlpha(0xFFE6EEFF, 60)));
        g.fill(new java.awt.geom.Ellipse2D.Float(area.x() + area.w() * 0.3f,
                baseY - area.h() * height * 0.82f, area.w() * 0.07f, area.h() * 0.025f));
    }

    private void drawTree(Graphics2D g, Rect area, float x, float baseY, float size, float day) {
        g.setColor(Colors.awt(Colors.mix(0xFF3B2416, 0xFF1A0F08, 1 - day)));
        g.fill(new Rectangle2D.Float(x - size * 0.07f, baseY - size * 1.2f, size * 0.14f, size * 1.25f));
        int leaf = Colors.mix(0xFF0F2A17, 0xFF2F7D44, day);
        g.setColor(Colors.awt(leaf));
        for (int i = 0; i < 3; i++) {
            float w = size * (1f - i * 0.22f);
            float y = baseY - size * (0.9f + i * 0.55f);
            Path2D crown = new Path2D.Float();
            crown.moveTo(x - w / 2, y);
            crown.lineTo(x + w / 2, y);
            crown.lineTo(x, y - size * 0.85f);
            crown.closePath();
            g.fill(crown);
        }
    }

    private void drawBlockHighlight(Graphics2D g, Rect area, float horizon) {
        VisualModules.BlockHighlight module = visual("block_highlight", VisualModules.BlockHighlight.class);
        if (module == null || !module.isEnabled()) return;
        float w = area.w() * 0.10f;
        float h = w * 0.62f;
        float x = area.centerX() - w / 2 + area.w() * 0.03f;
        float y = horizon + area.h() * 0.13f;
        float pulse = module.animation.get().equals("pulse") ? (float) (0.7 + Math.sin(time * 3.2) * 0.3) : 1f;
        int outline = module.outlineColor.get();
        int fill = module.fillColor.get();
        boolean drawFill = module.style.get().equals("fill") || module.style.get().equals("both");
        boolean drawOutline = !module.style.get().equals("fill");
        if (drawFill) {
            g.setColor(Colors.awt(Colors.withAlpha(fill, Math.round(module.fillOpacity.get() * 2.55f))));
            g.fill(new java.awt.Polygon(new int[]{(int) x, (int) (x + w), (int) (x + w * 0.82f), (int) (x + 2)},
                    new int[]{(int) y, (int) (y + h * 0.25f), (int) (y + h * 0.8f), (int) (y + h * 0.55f)}, 4));
        }
        if (drawOutline) {
            g.setStroke(new BasicStroke(module.thickness.get()));
            g.setColor(Colors.awt(Colors.withAlpha(outline, Math.round(module.opacity.get() * 2.55f * pulse))));
            Path2D cube = new Path2D.Float();
            cube.moveTo(x, y + h * 0.55f);
            cube.lineTo(x, y + h * 0.2f);
            cube.lineTo(x + w * 0.45f, y);
            cube.lineTo(x + w * 0.95f, y + h * 0.2f);
            cube.lineTo(x + w * 0.95f, y + h * 0.6f);
            cube.lineTo(x + w * 0.5f, y + h);
            cube.lineTo(x, y + h * 0.55f);
            cube.moveTo(x + w * 0.45f, y);
            cube.lineTo(x + w * 0.45f, y + h * 0.45f);
            cube.lineTo(x + w * 0.95f, y + h * 0.2f);
            cube.moveTo(x + w * 0.45f, y + h * 0.45f);
            cube.lineTo(x, y + h * 0.55f);
            g.draw(cube);
        }
    }

    private void drawParticles(Graphics2D g, Rect area) {
        VisualModules.Particles module = visual("particle_customization", VisualModules.Particles.class);
        if (module == null || !module.isEnabled() || module.quality.get().equals("off")) return;
        int count = (int) (module.density.get() * 0.6f);
        Random random = new Random(11);
        float size = module.size.get().floatValue();
        float motion = switch (module.animationQuality.get()) {
            case "basic" -> 0.5f;
            case "cinematic" -> 1.5f;
            default -> 1f;
        };
        for (int i = 0; i < count; i++) {
            float x = area.x() + ((random.nextFloat() + time * 0.008f * motion * (0.3f + random.nextFloat())) % 1f) * area.w();
            float y = area.y() + (random.nextFloat() * 0.9f - time * 0.01f * motion % 0.9f) * area.h();
            float r = (1.2f + random.nextFloat() * 2.2f) * size;
            int alpha = Math.round(module.opacity.get() * 2.2f * (0.35f + random.nextFloat() * 0.65f));
            g.setColor(Colors.awt(Colors.withAlpha(0xFFBFE3FF, Math.min(220, alpha))));
            g.fill(new java.awt.geom.Ellipse2D.Float(x, y, r, r));
        }
    }

    private void drawWaypoints(Graphics2D g, Rect area) {
        UtilityModules.Waypoints module = utility("waypoints", UtilityModules.Waypoints.class);
        if (module == null || !module.isEnabled()) return;
        int iconSize = module.iconSize.get();
        for (GameState.Waypoint waypoint : state().waypoints) {
            if (module.dimensionFilter.get().equals("current") && !waypoint.dimension().equals(state().dimension)) {
                continue;
            }
            double distance = state().distanceTo(waypoint);
            float screenX = area.x() + area.w() * (0.55f + (float) Math.sin(waypoint.x() * 0.01) * 0.18f);
            float screenY = area.y() + area.h() * 0.44f;
            float markerY = screenY - iconSize * 2.4f;
            float box = Math.max(14, iconSize * 1.6f);
            g.setColor(Colors.awt(Colors.withAlpha(0xFF050810, 190)));
            g.fill(new java.awt.geom.Ellipse2D.Float(screenX - box / 2f, markerY - box / 2f, box, box));
            g.setStroke(new BasicStroke(1.2f));
            g.setColor(Colors.awt(Colors.withAlpha(waypoint.color(), 220)));
            g.draw(new java.awt.geom.Line2D.Float(screenX, screenY, screenX, markerY));
            g.fill(new java.awt.geom.Ellipse2D.Float(screenX - 2, screenY - 2, 4, 4));
            String marker = waypoint.icon() == null || waypoint.icon().isBlank()
                    ? "pin" : waypoint.icon();
            Icons.draw(g, marker, screenX - box / 2f + 2.5f, markerY - box / 2f + 2.5f, box - 5,
                    waypoint.color(), 1.6f);
            if (module.labels.get()) {
                g.setFont(Fonts.semibold(9));
                String label = waypoint.name() + (module.distance.get()
                        ? "  " + String.format(Locale.ROOT, "%d m", Math.round(distance)) : "");
                float labelY = markerY - box / 2f - 5;
                g.setColor(Colors.awt(0xFF050810));
                g.drawString(label, screenX + 6, labelY + 1);
                g.setColor(Colors.awt(waypoint.color()));
                g.drawString(label, screenX + 5, labelY);
            }
        }
    }

    /* -------------------------------------------------------------------- overlays */

    private void drawWorldOverlays(SwingHudCanvas canvas, Graphics2D g) {
        Graphics2D v = canvas.graphics();
        drawBossBar(canvas);
        if (showChat) drawChat(canvas);
        drawNametags(canvas);
        drawHotbar(canvas, v);
        drawVitals(canvas);
        drawTooltip(canvas);
        if (showInventory) drawInventory(canvas, v);
    }

    private void drawBossBar(SwingHudCanvas canvas) {
        VisualModules.BossBar module = visual("boss_bar", VisualModules.BossBar.class);
        if (module == null || !module.isEnabled()) return;
        float width = module.width.get();
        float height = module.height.get();
        float x = (VW - width) / 2f;
        float y = 18;
        int radius = module.radius.get();
        if (module.border.get()) {
            canvas.outline(x - 1, y - 1, width + 2, height + 2, radius + 1, 1, Colors.withAlpha(0xFFFFFFFF, 50));
        }
        canvas.rect(x, y, width, height, radius, module.background.get());
        float fill = width * 0.63f;
        canvas.gradientV(x, y, fill, height, radius, module.fill.get(),
                Colors.darken(module.fill.get(), 0.25f));
        String bossName = app.loc.tr("preview.boss_name");
        canvas.text(bossName, x + width / 2f - canvas.textWidth(bossName, module.textSize.get()) / 2f,
                y + height + 4 + module.textSize.get(), module.textSize.get(), module.textColor.get(), true);
    }

    private void drawChat(SwingHudCanvas canvas) {
        VisualModules.Chat chat = visual("chat_appearance", VisualModules.Chat.class);
        UtilityModules.ChatTimestamps stamps = utility("chat_timestamps", UtilityModules.ChatTimestamps.class);
        UtilityModules.ChatFilters filters = utility("chat_filters", UtilityModules.ChatFilters.class);
        int width = chat == null ? 300 : chat.width.get();
        int height = chat == null ? 130 : chat.height.get();
        float size = chat == null ? 9 : chat.fontSize.get();
        float lineSpace = chat == null ? 11 : (chat.compact.get() ? chat.lineSpacing.get() * 0.85f
                : chat.lineSpacing.get());
        int opacity = chat == null ? 40 : chat.backgroundOpacity.get();
        float x = 8;
        float y = 286;
        List<GameState.ChatLine> lines = state().chat.recent(8);
        if (chat != null && chat.fade.get() > 0) {
            long cutoff = System.currentTimeMillis() - chat.fade.get() * 1000L;
            lines = lines.stream().filter(line -> line.millis() >= cutoff).toList();
        }
        float rowY = y + 4;
        Graphics2D g = canvas.graphics();
        if (opacity > 0) {
            canvas.rect(x - 4, y, width, height, 5, Colors.withAlpha(0xFF05070D, Math.round(opacity * 1.8f)));
        }
        for (GameState.ChatLine line : lines) {
            String text = line.text();
            String sender = line.sender();
            boolean highlighted = false;
            if (filters != null && filters.isEnabled()) {
                UtilityModules.ChatFilters.Result result = filters.apply(text);
                if (result.muted()) continue;
                text = result.text();
                highlighted = result.highlighted();
            }
            if (stamps != null && stamps.isEnabled()) {
                text = stamps.format(new GameState.ChatLine(line.sender(), text, line.millis(), line.kind()));
            } else if (chat != null && chat.timestamps.get()) {
                String stamp = java.time.format.DateTimeFormatter.ofPattern("HH:mm", state().locale)
                        .format(java.time.Instant.ofEpochMilli(line.millis())
                                .atZone(java.time.ZoneId.systemDefault()));
                text = "[" + stamp + "] " + text;
            }
            int senderColour = chat == null || chat.usernameColors.get()
                    ? senderColour(sender) : 0xFFE8ECF7;
            String shown = sender.isEmpty() ? text : sender + " » " + text;
            float drawX = x;
            float drawY = rowY + canvas.lineHeight(size);
            int colour = highlighted ? (filters == null ? 0xFFFFD166 : filters.highlightColor.get()) : 0xFFE6EBF5;
            if (!sender.isEmpty() && (chat == null || chat.usernameColors.get())) {
                String prefix = sender + " » ";
                canvas.text(prefix, drawX, drawY, size, senderColour, true);
                drawX += canvas.textWidth(prefix, size);
                if (chat != null && chat.linkHighlight.get()
                        && (text.startsWith("http") || text.contains("aether.gg"))) {
                    colour = 0xFF7FD7FF;
                }
                canvas.text(text, drawX, drawY, size, colour, true);
            } else {
                canvas.text(shown, drawX, drawY, size, colour, true);
            }
            rowY += lineSpace;
            if (rowY > y + height - 6) break;
        }
    }

    private int senderColour(String name) {
        if (name == null || name.isBlank()) return 0xFFE6EBF5;
        int hash = Math.abs(name.hashCode());
        float[] palette = {0f, 0.12f, 0.34f, 0.52f, 0.72f, 0.86f};
        return java.awt.Color.HSBtoRGB(palette[hash % palette.length], 0.55f, 1f);
    }

    private void drawNametags(SwingHudCanvas canvas) {
        VisualModules.Nametags module = visual("custom_nametags", VisualModules.Nametags.class);
        if (module == null || !module.isEnabled()) return;
        float y = 214;
        int index = 0;
        for (GameState.PlayerTag tag : state().players) {
            if (tag.distance() > module.distance.get()) {
                index++;
                continue;
            }
            float x = 250 + index * 92;
            // Blocky player silhouette.
            Graphics2D g = canvas.graphics();
            g.setColor(Colors.awt(Colors.withAlpha(0xFF1E2A44, 220)));
            g.fill(new RoundRectangle2D.Float(x - 9, y + 14, 18, 26, 4, 4));
            g.setColor(Colors.awt(Colors.withAlpha(0xFF8C9EFF, 200)));
            g.fill(new RoundRectangle2D.Float(x - 6, y + 4, 12, 12, 3, 3));
            g.setColor(Colors.awt(Colors.withAlpha(0xFF23324D, 200)));
            g.fill(new Rectangle2D.Float(x - 7, y + 40, 5, 12));
            g.fill(new Rectangle2D.Float(x + 2, y + 40, 5, 12));
            String name = tag.name();
            String team = module.teamInfo.get() && !tag.team().isBlank() ? " [" + tag.team() + "]" : "";
            String label = name + team;
            float width = canvas.textWidth(label, module.textSize.get()) + 12;
            if (module.background.get()) {
                int alpha = Math.round(module.opacity.get() * 2.55f);
                canvas.rect(x - width / 2f, y - 14, width, module.textSize.get() + 8, 4,
                        Colors.withAlpha(0xFF05070D, alpha));
            }
            if (module.outline.get()) {
                canvas.outline(x - width / 2f, y - 14, width, module.textSize.get() + 8, 4, 1,
                        Colors.withAlpha(0xFFFFFFFF, 50));
            }
            int colour = tag.friend() ? 0xFF7EE0B8 : module.nameColor.get();
            canvas.text(label, x - width / 2f + 6, y - 2, module.textSize.get(), colour, module.shadow.get());
            index++;
            if (index >= 3) break;
        }
    }

    private void drawHotbar(SwingHudCanvas canvas, Graphics2D g) {
        float slot = 26;
        float gap = 2;
        float total = 9 * slot + 8 * gap;
        float x = (VW - total) / 2f;
        float y = 318;
        canvas.rect(x - 5, y - 5, total + 10, slot + 10, 6, Colors.withAlpha(0xFF05070D, 170));
        canvas.outline(x - 5, y - 5, total + 10, slot + 10, 6, 1, Colors.withAlpha(0xFFFFFFFF, 40));
        for (int i = 0; i < 9; i++) {
            float sx = x + i * (slot + gap);
            boolean selected = i == state().selectedSlot;
            canvas.rect(sx, y, slot, slot, 4, Colors.withAlpha(selected ? 0xFFFFFFFF : 0xFFB8C2D8,
                    selected ? 46 : 22));
            if (selected) {
                canvas.outline(sx - 1, y - 1, slot + 2, slot + 2, 5, 1.6f, 0xFFF4F7FF);
            }
            GameState.HeldItem item = i < state().hotbar.size() ? state().hotbar.get(i) : null;
            if (item != null) {
                canvas.item(item.itemId(), sx + 5, y + 5, slot - 10);
                if (item.count() > 1) {
                    canvas.text(Integer.toString(item.count()), sx + slot - 8, y + slot - 6, 8, 0xFFFFFFFF, true);
                }
                if (selected) drawGlint(canvas, g, sx, y, slot);
            }
        }
        // Offhand.
        canvas.rect(x - 32, y, slot, slot, 4, Colors.withAlpha(0xFFB8C2D8, 24));
        if (state().offhand != null) {
            canvas.item(state().offhand.itemId(), x - 27, y + 5, slot - 10);
        }
        // Selected item name.
        GameState.HeldItem held = state().hotbar.get(Math.min(state().selectedSlot, state().hotbar.size() - 1));
        if (held != null) {
            String name = app.loc.tr(held.nameKey());
            canvas.text(name, VW / 2f - canvas.textWidth(name, 11) / 2f, y - 16, 11, 0xFFFFFFFF, true);
        }
    }

    private void drawGlint(SwingHudCanvas canvas, Graphics2D g, float x, float y, float size) {
        VisualModules.Glint glint = visual("enchant_glint", VisualModules.Glint.class);
        if (glint == null || !glint.isEnabled() || !glint.enabled.get()) return;
        int colour = switch (glint.colorMode.get()) {
            case "accent" -> app.config.accent;
            case "rainbow" -> Color.HSBtoRGB((time * 0.15f) % 1f, 0.6f, 1f);
            default -> glint.color.get();
        };
        Shape previous = g.getClip();
        g.clip(new RoundRectangle2D.Float(x, y, size, size, 5, 5));
        float bandX = x - size + (time * 26 * glint.speed.get().floatValue()) % (size * 3);
        float intensity = Math.max(0, Math.min(100, glint.intensity.get())) / 100f;
        g.setPaint(new java.awt.GradientPaint(bandX, y, Colors.awt(Colors.withAlpha(colour, 0)),
                bandX + size, y + size, Colors.awt(Colors.withAlpha(colour,
                Math.round(glint.opacity.get() * 2.55f * 0.7f * intensity)))));
        g.fill(new Rectangle2D.Float(bandX, y, size * 0.55f, size));
        g.setClip(previous);
    }

    private void drawVitals(SwingHudCanvas canvas) {
        float y = 305;
        float x = VW / 2f - 120;
        for (int i = 0; i < 10; i++) {
            boolean full = i < Math.round(state().health / 2f);
            canvas.rect(x + i * 9, y, 7, 5, 1.5f, full ? 0xFFFF5A6E : Colors.withAlpha(0xFFFF5A6E, 50));
        }
        for (int i = 0; i < 10; i++) {
            boolean full = i < Math.round(state().food / 2f);
            canvas.rect(x + 240 - i * 9, y, 7, 5, 1.5f, full ? 0xFFE8B45A : Colors.withAlpha(0xFFE8B45A, 50));
        }
        canvas.rect(VW / 2f - 120, y + 9, 240, 3, 1.5f, Colors.withAlpha(0xFFFFFFFF, 30));
        canvas.gradientV(VW / 2f - 120, y + 9, 240 * state().experienceProgress, 3, 1.5f, 0xFF7EF0B0,
                0xFF2ED47A);
        canvas.text(Integer.toString(state().experienceLevel), VW / 2f - 3, y + 2, 8, 0xFFB9FFD3, true);
        if (state().armorPoints > 0) {
            canvas.text("⛨ " + state().armorPoints, x, y - 13, 8, 0xFFD8E2F5, true);
        }
        if (state().effects.size() > 0) {
            canvas.text("✦ " + state().effects.size() + " " + app.loc.tr("preview.effects"), VW - 86, 306, 8,
                    0xFFD8E2F5, true);
        }
    }

    private void drawTooltip(SwingHudCanvas canvas) {
        VisualModules.Tooltips tooltip = visual("custom_tooltips", VisualModules.Tooltips.class);
        if (tooltip == null || !tooltip.isEnabled()) return;
        int slot = Math.min(state().selectedSlot, 8);
        GameState.HeldItem item = state().hotbar.get(slot);
        if (item == null) return;
        if (slot != tooltipSlot) {
            tooltipSlot = slot;
            tooltipShownAt = time;
        }
        double speed = Math.max(0.0, Math.min(2.0, tooltip.animation.get()));
        float progress = speed <= 0 ? 1f
                : (float) Math.min(1.0, (time - tooltipShownAt) / Math.max(0.05, 0.24 / speed));
        float size = tooltip.fontSize.get();
        String name = app.loc.tr(item.nameKey());
        float width = Math.max(120, canvas.textWidth(name, size) + 18);
        float x = VW - width - 18;
        float y = 210 + (1f - progress) * 6f;
        int bg = tooltip.background.get();
        int alpha = Math.round(tooltip.opacity.get() * 2.55f * progress);
        canvas.rect(x, y, width, 42, tooltip.radius.get(), Colors.withAlpha(bg, alpha));
        if (tooltip.border.get()) {
            canvas.outline(x, y, width, 42, tooltip.radius.get(), 1,
                    Colors.withAlpha(0xFFFFFFFF, Math.round(55 * progress)));
        }
        canvas.text(name, x + 8, y + size + 3, size,
                Colors.withAlpha(tooltip.textColor.get(), Math.round(255 * progress)), true);
        StringBuilder enchants = new StringBuilder();
        for (GameState.Enchant enchant : item.enchants()) {
            String label = app.loc.tr("enchantment." + enchant.id()) + " " + roman(enchant.level());
            enchants.append(enchants.isEmpty() ? "" : (tooltip.enchantFormat.get().equals("rows") ? "\n" : " · "))
                    .append(label);
        }
        if (enchants.isEmpty()) enchants.append(app.loc.tr("preview.no_enchants"));
        canvas.text(enchants.toString(), x + 8, y + size * 2 + 7, size - 1,
                tooltip.enchantFormat.get().equals("coloured") ? 0xFFB7A6FF : 0xFFAEB8CC, false);
        if (item.hasDurability()) {
            float percent = item.durabilityPercent() / 100f;
            canvas.rect(x + 8, y + 37, width - 16, 2, 1, Colors.withAlpha(0xFFFFFFFF, 30));
            canvas.rect(x + 8, y + 37, (width - 16) * percent, 2, 1,
                    percent > 0.5f ? 0xFF7EE0B8 : percent > 0.2f ? 0xFFFBBF24 : 0xFFFF6B6B);
        }
    }

    private String roman(int value) {
        return switch (value) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> Integer.toString(value);
        };
    }

    private void drawInventory(SwingHudCanvas canvas, Graphics2D g) {
        VisualModules.Inventory inventory = visual("inventory_appearance", VisualModules.Inventory.class);
        int bg = inventory == null ? 0xE0101420 : inventory.background.get();
        int opacity = inventory == null ? 92 : inventory.opacity.get();
        int radius = inventory == null ? 10 : inventory.radius.get();
        float panelW = 300;
        float panelH = 178;
        float x = (VW - panelW) / 2f;
        float y = (VH - panelH) / 2f;
        canvas.rect(x, y, panelW, panelH, radius, Colors.withAlpha(bg, Math.round(opacity * 2.55f)));
        if (inventory == null || inventory.border.get()) {
            canvas.outline(x, y, panelW, panelH, radius, 1, Colors.withAlpha(0xFFFFFFFF, 60));
        }
        canvas.text(app.loc.tr("preview.inventory"), x + 12, y + 18, 11, 0xFFF5F7FF, true);
        float slot = 27;
        float gap = 3;
        float gridX = x + 12;
        float gridY = y + 30;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                float sx = gridX + col * (slot + gap);
                float sy = gridY + row * (slot + gap);
                canvas.rect(sx, sy, slot, slot, 4, inventory == null ? 0x33FFFFFF
                        : inventory.slotBackground.get());
                int index = row * 9 + col;
                if (index < 9 && state().hotbar.get(index) != null) {
                    canvas.item(state().hotbar.get(index).itemId(), sx + 5, sy + 5, slot - 10);
                }
            }
        }
        // Armor column.
        for (int i = 0; i < 4; i++) {
            float sx = gridX;
            float sy = gridY + 3 * (slot + gap) + 8 + i * (slot + 5);
            canvas.rect(sx, sy, slot, slot, 4, inventory == null ? 0x33FFFFFF : inventory.slotBackground.get());
            if (i < state().armor.size()) canvas.item(state().armor.get(i).itemId(), sx + 5, sy + 5, slot - 10);
        }
        // Inventory hotbar row.
        float hy = gridY + 3 * (slot + gap) + 10;
        for (int i = 0; i < 9; i++) {
            float sx = gridX + i * (slot + gap);
            canvas.rect(sx, hy, slot, slot, 4, inventory == null ? 0x33FFFFFF : inventory.slotBackground.get());
            if (inventory != null && inventory.hoverAnimation.get() && i == state().selectedSlot) {
                float pulse = 0.35f + 0.25f * (float) Math.sin(time * 4.0);
                canvas.rect(sx, hy, slot, slot, 4,
                        Colors.withAlpha(inventory.slotHighlight.get(), Math.round(pulse * 255)));
            }
            if (state().hotbar.get(i) != null) {
                canvas.item(state().hotbar.get(i).itemId(), sx + 5, hy + 5, slot - 10);
            }
        }
        if (showRecipes) {
            UtilityModules.RecipeBook recipe = utility("recipe_book", UtilityModules.RecipeBook.class);
            float rx = x + panelW + 8;
            float rw = 116;
            canvas.rect(rx, y, rw, 130, 8, recipe == null ? 0xE0101420 : Colors.withAlpha(recipe.background.get(), 235));
            canvas.text(app.loc.tr("preview.recipes"), rx + 10, y + 16, 9, 0xFFF5F7FF, true);
            int button = recipe == null ? 20 : recipe.buttonSize.get();
            for (int i = 0; i < 6; i++) {
                float bx = rx + 10 + (i % 2) * (button + 6);
                float by = y + 26 + (i / 2) * (button + 6);
                canvas.rect(bx, by, button, button, recipe == null ? 6 : 4, 0x33FFFFFF);
                canvas.item("minecraft:crafting_table", bx + 3, by + 3, button - 6);
            }
        }
        canvas.text(app.loc.tr("preview.close_hint"), x + 12, y + panelH - 10, 8,
                Colors.withAlpha(0xFFFFFFFF, 120), false);
    }

    /* --------------------------------------------------------------------- modules */

    private void drawModules(SwingHudCanvas canvas, boolean editor, String selectedId) {
        HudLayout layout = app.hud;
        for (Module module : app.modules.all()) {
            if (!(module instanceof HudModule hud)) continue;
            if (!editor && !hud.isEnabled()) continue;
            HudLayout.Placement placement = layout.get(hud.id());
            float baseWidth = Math.max(2, hud.width(measure, state()));
            float baseHeight = Math.max(2, hud.height(measure, state()));
            float elementScale = Math.max(0.6f, Math.min(2.2f, placement.scale));
            float width = baseWidth * elementScale;
            float height = baseHeight * elementScale;
            if (!editor && placement.opacity <= 0.05f) continue;
            float x = placement.x * (VW - width);
            float y = placement.y * (VH - height);
            Graphics2D g = canvas.graphics();
            Shape previous = g.getClip();
            g.setClip(0, 0, VW, VH);
            Graphics2D layer = (Graphics2D) g.create();
            layer.translate(x, y);
            float alpha = editor ? (hud.isEnabled() ? Math.max(0.55f, placement.opacity) : 0.4f)
                    : placement.opacity;
            if (alpha < 1f) {
                layer.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER,
                        Math.max(0.05f, Math.min(1f, alpha))));
            }
            if (editor && hud.id().equals(selectedId)) {
                layer.setColor(Colors.awt(Colors.withAlpha(app.config.accent, 220)));
                layer.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                        1, new float[]{4, 3}, 0));
                layer.draw(new RoundRectangle2D.Float(-4, -3, baseWidth + 8, baseHeight + 6, 5, 5));
            }
            layer.scale(elementScale, elementScale);
            SwingHudCanvas inner = new SwingHudCanvas(layer);
            hud.render(inner, state(), 0, 0);
            layer.dispose();
            g.setClip(previous);
        }
    }

    private void drawEditorLayer(Graphics2D g, String selectedId) {
        g.setColor(Colors.awt(Colors.withAlpha(0xFFFFFFFF, 16)));
        g.setStroke(new BasicStroke(0.6f));
        for (int x = 0; x <= VW; x += 32) {
            g.draw(new java.awt.geom.Line2D.Float(x, 0, x, VH));
        }
        for (int y = 0; y <= VH; y += 32) {
            g.draw(new java.awt.geom.Line2D.Float(0, y, VW, y));
        }
        g.setColor(Colors.awt(Colors.withAlpha(app.config.accent, 50)));
        g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1,
                new float[]{5, 5}, 0));
        g.draw(new java.awt.geom.Line2D.Float(VW / 2f, 0, VW / 2f, VH));
        g.draw(new java.awt.geom.Line2D.Float(0, VH / 2f, VW, VH / 2f));
        g.setColor(Colors.awt(Colors.withAlpha(0xFF05070D, 150)));
        g.fill(new RoundRectangle2D.Float(8, 8, 132, 22, 8, 8));
        g.setFont(Fonts.semibold(9));
        g.setColor(Colors.awt(0xFFE8ECF7));
        g.drawString(app.loc.tr("hud.editor.canvas_hint"), 16, 22);
    }

    /* -------------------------------------------------------------------- hit test */

    public String hitTest(Rect area, float mouseX, float mouseY) {
        float scale = area.w() / (float) VW;
        float vx = (mouseX - area.x()) / scale;
        float vy = (mouseY - area.y()) / scale;
        List<Module> all = app.modules.all();
        for (int i = all.size() - 1; i >= 0; i--) {
            Module module = all.get(i);
            if (!(module instanceof HudModule hud)) continue;
            if (!hud.isEnabled()) continue;
            HudLayout.Placement placement = app.hud.get(hud.id());
            float width = hud.width(measure, state()) * placement.scale;
            float height = hud.height(measure, state()) * placement.scale;
            float x = placement.x * (VW - width);
            float y = placement.y * (VH - height);
            if (vx >= x - 6 && vx <= x + width + 6 && vy >= y - 6 && vy <= y + height + 6) {
                return hud.id();
            }
        }
        return null;
    }

    public Rect elementRect(Rect area, String moduleId) {
        Module module = app.modules.find(moduleId).orElse(null);
        if (!(module instanceof HudModule hud)) return Rect.EMPTY;
        float scale = area.w() / (float) VW;
        HudLayout.Placement placement = app.hud.get(moduleId);
        float width = hud.width(measure, state()) * placement.scale;
        float height = hud.height(measure, state()) * placement.scale;
        return new Rect(area.x() + placement.x * (VW - width) * scale,
                area.y() + placement.y * (VH - height) * scale, width * scale, height * scale);
    }

    public HudModule hud(String id) {
        Module module = app.modules.find(id).orElse(null);
        return module instanceof HudModule hud ? hud : null;
    }

    public HudLayout.Placement placement(String id) {
        return app.hud.get(id);
    }

    public void move(String id, float normalisedX, float normalisedY) {
        app.hud.move(id, normalisedX, normalisedY);
        app.saveHud();
    }

    @SuppressWarnings("unchecked")
    private <T extends Module> T visual(String id, Class<T> type) {
        Module module = app.modules.find(id).orElse(null);
        return type.isInstance(module) ? (T) module : null;
    }

    @SuppressWarnings("unchecked")
    private <T extends Module> T utility(String id, Class<T> type) {
        Module module = app.modules.find(id).orElse(null);
        return type.isInstance(module) ? (T) module : null;
    }

    public String selectedHint(String id) {
        HudModule hud = hud(id);
        if (hud == null) return "";
        return hud.width(measure, state()) + " × " + hud.height(measure, state());
    }

    public void save() {
        app.saveHud();
    }

}
