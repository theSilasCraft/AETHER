package dev.aether.render;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/**
 * Original vector icon set drawn on a 24×24 grid. Icons are strokes, so they stay crisp at
 * every interface scale and never need image assets.
 */
public final class Icons {

    private Icons() {
    }

    public static void draw(Graphics2D g, String name, float x, float y, float size, int color, float weight) {
        if (name == null || (color >>> 24) == 0) return;
        Graphics2D g2 = (Graphics2D) g.create();
        g2.translate(x, y);
        float scale = size / 24f;
        g2.scale(scale, scale);
        g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(Colors.awt(color));
        g2.setStroke(new BasicStroke(weight, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (name) {
            case "home" -> {
                g2.draw(Shapes.polyline(3, 11, 12, 3, 21, 11));
                g2.draw(new RoundRectangle2D.Float(5, 10, 14, 11, 3, 3));
                g2.draw(new RoundRectangle2D.Float(10, 14, 4, 7, 1, 1));
            }
            case "play" -> {
                Path2D p = new Path2D.Float();
                p.moveTo(8, 5);
                p.lineTo(19, 12);
                p.lineTo(8, 19);
                p.closePath();
                g2.fill(p);
            }
            case "stop" -> g2.fill(new RoundRectangle2D.Float(6, 6, 12, 12, 2, 2));
            case "layers" -> {
                g2.draw(Shapes.polyline(12, 3, 21, 8, 12, 13, 3, 8, 12, 3));
                g2.draw(Shapes.polyline(3, 12, 12, 17, 21, 12));
                g2.draw(Shapes.polyline(3, 16, 12, 21, 21, 16));
            }
            case "box" -> {
                g2.draw(new RoundRectangle2D.Float(3, 7, 18, 13, 2, 2));
                g2.draw(Shapes.polyline(3, 11, 21, 11));
                g2.draw(new RoundRectangle2D.Float(10, 11, 4, 4, 1, 1));
                g2.draw(Shapes.polyline(8, 7, 10, 4, 14, 4, 16, 7));
            }
            case "grid" -> {
                g2.draw(new RoundRectangle2D.Float(3, 3, 7, 7, 2, 2));
                g2.draw(new RoundRectangle2D.Float(14, 3, 7, 7, 2, 2));
                g2.draw(new RoundRectangle2D.Float(3, 14, 7, 7, 2, 2));
                g2.draw(new RoundRectangle2D.Float(14, 14, 7, 7, 2, 2));
            }
            case "users" -> {
                g2.draw(new Ellipse2D.Float(9, 3, 7, 7));
                g2.draw(Shapes.polyline(3, 21, 3, 18, 6, 14, 12, 14, 15, 18, 15, 21));
                g2.draw(Shapes.polyline(17, 5, 19, 6, 19, 9, 17, 10));
                g2.draw(Shapes.polyline(18, 15, 21, 18, 21, 21));
            }
            case "user" -> {
                g2.draw(new Ellipse2D.Float(8, 3, 8, 8));
                g2.draw(Shapes.polyline(4, 21, 4, 19, 8, 14, 16, 14, 20, 19, 20, 21));
            }
            case "sparkles" -> {
                g2.draw(Shapes.polyline(12, 2, 13.6f, 8.4f, 20, 10, 13.6f, 11.6f, 12, 18, 10.4f, 11.6f,
                        4, 10, 10.4f, 8.4f, 12, 2));
                g2.draw(Shapes.polyline(19, 15, 19.8f, 17.2f, 22, 18, 19.8f, 18.8f, 19, 21, 18.2f, 18.8f,
                        16, 18, 18.2f, 17.2f, 19, 15));
            }
            case "download" -> {
                g2.draw(Shapes.polyline(12, 3, 12, 15));
                g2.draw(Shapes.polyline(7, 10, 12, 15, 17, 10));
                g2.draw(Shapes.polyline(4, 18, 4, 21, 20, 21, 20, 18));
            }
            case "upload" -> {
                g2.draw(Shapes.polyline(12, 21, 12, 9));
                g2.draw(Shapes.polyline(7, 14, 12, 9, 17, 14));
                g2.draw(Shapes.polyline(4, 6, 4, 3, 20, 3, 20, 6));
            }
            case "settings" -> {
                g2.draw(new Ellipse2D.Float(8.5f, 8.5f, 7, 7));
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI / 4 * i;
                    float x1 = (float) (12 + Math.cos(angle) * 7.5);
                    float y1 = (float) (12 + Math.sin(angle) * 7.5);
                    float x2 = (float) (12 + Math.cos(angle) * 10);
                    float y2 = (float) (12 + Math.sin(angle) * 10);
                    g2.draw(new java.awt.geom.Line2D.Float(x1, y1, x2, y2));
                }
            }
            case "sliders" -> {
                g2.draw(new java.awt.geom.Line2D.Float(3, 7, 21, 7));
                g2.draw(new java.awt.geom.Line2D.Float(3, 12, 21, 12));
                g2.draw(new java.awt.geom.Line2D.Float(3, 17, 21, 17));
                g2.fill(new Ellipse2D.Float(6, 4.5f, 5, 5));
                g2.fill(new Ellipse2D.Float(14, 9.5f, 5, 5));
                g2.fill(new Ellipse2D.Float(9, 14.5f, 5, 5));
            }
            case "account" -> {
                g2.draw(new Ellipse2D.Float(3, 3, 18, 18));
                g2.draw(new Ellipse2D.Float(9, 7, 6, 6));
                g2.draw(Shapes.polyline(6, 19, 7, 15, 17, 15, 18, 19));
            }
            case "search" -> {
                g2.draw(new Ellipse2D.Float(4, 4, 12, 12));
                g2.draw(new java.awt.geom.Line2D.Float(16, 16, 21, 21));
            }
            case "close" -> {
                g2.draw(new java.awt.geom.Line2D.Float(6, 6, 18, 18));
                g2.draw(new java.awt.geom.Line2D.Float(18, 6, 6, 18));
            }
            case "check" -> g2.draw(Shapes.polyline(4, 12, 10, 18, 20, 6));
            case "chevron-down" -> g2.draw(Shapes.polyline(5, 9, 12, 16, 19, 9));
            case "chevron-up" -> g2.draw(Shapes.polyline(5, 15, 12, 8, 19, 15));
            case "chevron-right" -> g2.draw(Shapes.polyline(9, 5, 16, 12, 9, 19));
            case "chevron-left" -> g2.draw(Shapes.polyline(15, 5, 8, 12, 15, 19));
            case "plus" -> {
                g2.draw(new java.awt.geom.Line2D.Float(12, 4, 12, 20));
                g2.draw(new java.awt.geom.Line2D.Float(4, 12, 20, 12));
            }
            case "minus" -> g2.draw(new java.awt.geom.Line2D.Float(4, 12, 20, 12));
            case "trash" -> {
                g2.draw(Shapes.polyline(4, 6, 20, 6));
                g2.draw(Shapes.polyline(9, 6, 9, 3, 15, 3, 15, 6));
                g2.draw(new RoundRectangle2D.Float(6, 6, 12, 15, 2, 2));
                g2.draw(new java.awt.geom.Line2D.Float(10, 10, 10, 17));
                g2.draw(new java.awt.geom.Line2D.Float(14, 10, 14, 17));
            }
            case "refresh" -> {
                g2.draw(new java.awt.geom.Arc2D.Float(4, 4, 16, 16, 45, 270, java.awt.geom.Arc2D.OPEN));
                g2.draw(Shapes.polyline(17, 2, 20, 6, 16, 8));
            }
            case "folder" -> {
                g2.draw(new Path2D.Float() {{
                    moveTo(3, 6);
                    lineTo(9, 6);
                    lineTo(11, 9);
                    lineTo(21, 9);
                    lineTo(21, 20);
                    lineTo(3, 20);
                    closePath();
                }});
            }
            case "star" -> {
                Path2D p = new Path2D.Float();
                for (int i = 0; i < 10; i++) {
                    double angle = -Math.PI / 2 + i * Math.PI / 5;
                    float r = i % 2 == 0 ? 9 : 4;
                    float px = (float) (12 + Math.cos(angle) * r);
                    float py = (float) (12 + Math.sin(angle) * r);
                    if (i == 0) p.moveTo(px, py);
                    else p.lineTo(px, py);
                }
                p.closePath();
                g2.draw(p);
            }
            case "globe" -> {
                g2.draw(new Ellipse2D.Float(3, 3, 18, 18));
                g2.draw(new Ellipse2D.Float(8, 3, 8, 18));
                g2.draw(new java.awt.geom.Line2D.Float(3, 12, 21, 12));
            }
            case "shield" -> {
                g2.draw(new Path2D.Float() {{
                    moveTo(12, 3);
                    lineTo(20, 6);
                    lineTo(20, 12);
                    quadTo(20, 18, 12, 21);
                    quadTo(4, 18, 4, 12);
                    lineTo(4, 6);
                    closePath();
                }});
                g2.draw(Shapes.polyline(8, 12, 11, 15, 16, 9));
            }
            case "cpu" -> {
                g2.draw(new RoundRectangle2D.Float(6, 6, 12, 12, 2, 2));
                g2.draw(new RoundRectangle2D.Float(10, 10, 4, 4, 1, 1));
                for (float p : new float[]{9, 12, 15}) {
                    g2.draw(new java.awt.geom.Line2D.Float(p, 2, p, 6));
                    g2.draw(new java.awt.geom.Line2D.Float(p, 18, p, 22));
                    g2.draw(new java.awt.geom.Line2D.Float(2, p, 6, p));
                    g2.draw(new java.awt.geom.Line2D.Float(18, p, 22, p));
                }
            }
            case "palette" -> {
                g2.draw(new java.awt.geom.Arc2D.Float(3, 3, 18, 18, 30, 300, java.awt.geom.Arc2D.OPEN));
                g2.fill(new Ellipse2D.Float(7, 7, 3, 3));
                g2.fill(new Ellipse2D.Float(13, 6, 3, 3));
                g2.fill(new Ellipse2D.Float(16, 11, 3, 3));
                g2.fill(new Ellipse2D.Float(8, 14, 3, 3));
            }
            case "monitor" -> {
                g2.draw(new RoundRectangle2D.Float(2, 4, 20, 13, 2, 2));
                g2.draw(new java.awt.geom.Line2D.Float(8, 21, 16, 21));
                g2.draw(new java.awt.geom.Line2D.Float(12, 17, 12, 21));
            }
            case "info" -> {
                g2.draw(new Ellipse2D.Float(3, 3, 18, 18));
                g2.fill(new Ellipse2D.Float(11, 6, 2.4f, 2.4f));
                g2.draw(new java.awt.geom.Line2D.Float(12, 11, 12, 18));
            }
            case "warning" -> {
                g2.draw(new Path2D.Float() {{
                    moveTo(12, 3);
                    lineTo(22, 20);
                    lineTo(2, 20);
                    closePath();
                }});
                g2.draw(new java.awt.geom.Line2D.Float(12, 9, 12, 14));
                g2.fill(new Ellipse2D.Float(11, 16.4f, 2.2f, 2.2f));
            }
            case "power" -> {
                g2.draw(new java.awt.geom.Arc2D.Float(4, 5, 16, 16, 60, 240, java.awt.geom.Arc2D.OPEN));
                g2.draw(new java.awt.geom.Line2D.Float(12, 2, 12, 10));
            }
            case "edit" -> {
                g2.draw(Shapes.polyline(4, 20, 5, 15, 16, 4, 20, 8, 9, 19, 4, 20));
                g2.draw(new java.awt.geom.Line2D.Float(14, 6, 18, 10));
            }
            case "copy" -> {
                g2.draw(new RoundRectangle2D.Float(8, 8, 12, 12, 2, 2));
                g2.draw(new Path2D.Float() {{
                    moveTo(16, 8);
                    lineTo(16, 6);
                    quadTo(16, 4, 14, 4);
                    lineTo(6, 4);
                    quadTo(4, 4, 4, 6);
                    lineTo(4, 14);
                    quadTo(4, 16, 6, 16);
                    lineTo(8, 16);
                }});
            }
            case "external" -> {
                g2.draw(Shapes.polyline(14, 4, 20, 4, 20, 10));
                g2.draw(new java.awt.geom.Line2D.Float(20, 4, 11, 13));
                g2.draw(new Path2D.Float() {{
                    moveTo(18, 14);
                    lineTo(18, 20);
                    lineTo(4, 20);
                    lineTo(4, 6);
                    lineTo(10, 6);
                }});
            }
            case "heart" -> g2.draw(new Path2D.Float() {{
                moveTo(12, 20);
                curveTo(6, 15, 3, 12, 3, 8);
                curveTo(3, 5, 5, 3, 8, 3);
                curveTo(10, 3, 11, 4, 12, 6);
                curveTo(13, 4, 14, 3, 16, 3);
                curveTo(19, 3, 21, 5, 21, 8);
                curveTo(21, 12, 18, 15, 12, 20);
                closePath();
            }});
            case "clock" -> {
                g2.draw(new Ellipse2D.Float(3, 3, 18, 18));
                g2.draw(Shapes.polyline(12, 7, 12, 12, 16, 14));
            }
            case "pin" -> {
                g2.draw(new Path2D.Float() {{
                    moveTo(12, 21);
                    curveTo(7, 15, 5, 12, 5, 9);
                    curveTo(5, 5, 8, 3, 12, 3);
                    curveTo(16, 3, 19, 5, 19, 9);
                    curveTo(19, 12, 17, 15, 12, 21);
                    closePath();
                }});
                g2.draw(new Ellipse2D.Float(9.5f, 6.5f, 5, 5));
            }
            case "portal" -> {
                g2.draw(new RoundRectangle2D.Float(3, 2, 18, 20, 10, 10));
                g2.draw(new RoundRectangle2D.Float(8, 7, 8, 10, 5, 5));
            }
            case "flag" -> {
                g2.draw(new java.awt.geom.Line2D.Float(6, 3, 6, 21));
                g2.draw(Shapes.polyline(6, 4, 19, 7, 6, 10));
            }
            case "crosshair" -> {
                g2.draw(new Ellipse2D.Float(4, 4, 16, 16));
                g2.draw(new java.awt.geom.Line2D.Float(12, 1, 12, 6));
                g2.draw(new java.awt.geom.Line2D.Float(12, 18, 12, 23));
                g2.draw(new java.awt.geom.Line2D.Float(1, 12, 6, 12));
                g2.draw(new java.awt.geom.Line2D.Float(18, 12, 23, 12));
            }
            case "wifi" -> {
                g2.draw(new java.awt.geom.Arc2D.Float(3, 5, 18, 18, 40, 100, java.awt.geom.Arc2D.OPEN));
                g2.draw(new java.awt.geom.Arc2D.Float(7, 9, 10, 10, 40, 100, java.awt.geom.Arc2D.OPEN));
                g2.fill(new Ellipse2D.Float(10.5f, 16.5f, 3, 3));
            }
            case "moon" -> g2.draw(new java.awt.geom.Arc2D.Float(4, 2, 18, 20, 70, 220,
                    java.awt.geom.Arc2D.OPEN));
            case "sun" -> {
                g2.draw(new Ellipse2D.Float(8, 8, 8, 8));
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI / 4 * i;
                    g2.draw(new java.awt.geom.Line2D.Float(
                            (float) (12 + Math.cos(a) * 8), (float) (12 + Math.sin(a) * 8),
                            (float) (12 + Math.cos(a) * 10.5), (float) (12 + Math.sin(a) * 10.5)));
                }
            }
            case "aether" -> {
                g2.draw(new Ellipse2D.Float(3, 3, 18, 18));
                Path2D p = new Path2D.Float();
                p.moveTo(8, 16);
                p.lineTo(12, 7);
                p.lineTo(16, 16);
                p.moveTo(9.6f, 13);
                p.lineTo(14.4f, 13);
                g2.draw(p);
            }
            case "dots" -> {
                g2.fill(new Ellipse2D.Float(5, 11, 3, 3));
                g2.fill(new Ellipse2D.Float(10.5f, 11, 3, 3));
                g2.fill(new Ellipse2D.Float(16, 11, 3, 3));
            }
            default -> {
                Shape fallback = new Ellipse2D.Float(5, 5, 14, 14);
                g2.draw(fallback);
            }
        }
        g2.dispose();
    }
}
