package dev.aether.ui;

import java.awt.Cursor;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import dev.aether.render.Colors;
import dev.aether.render.Icons;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;

/** Glass select control. The option list is shown in the shell's popup layer. */
public final class Dropdown extends Widget {

    public record Option(String id, String label) {
    }

    private PopupHost hostRef;
    private final Supplier<String> getter;
    private final Consumer<String> setter;
    private final String placeholderKey;
    private List<Option> options = List.of();
    private Menu menu;
    private float fontSize = 11.5f;

    private PopupHost host() {
        return hostRef;
    }

    public Dropdown(PopupHost host, Supplier<String> getter, Consumer<String> setter, String placeholderKey) {
        this.hostRef = host;
        this.getter = getter;
        this.setter = setter;
        this.placeholderKey = placeholderKey;
        this.focusable = true;
    }

    public Dropdown host(PopupHost host) {
        this.hostRef = host;
        return this;
    }

    public Dropdown options(List<Option> options) {
        this.options = options == null ? List.of() : List.copyOf(options);
        return this;
    }

    public Dropdown fontSize(float size) {
        this.fontSize = size;
        return this;
    }

    public List<Option> options() {
        return options;
    }

    public Option selected() {
        String value = getter.get();
        for (Option option : options) if (option.id().equals(value)) return option;
        return null;
    }

    public String display(UiContext ctx) {
        Option option = selected();
        if (option != null) return option.label();
        return placeholderKey == null ? "—" : ctx.tr(placeholderKey);
    }

    @Override
    public void paint(Graphics2D g, UiContext ctx) {
        boolean open = menu != null && host() != null && host().popup() == menu;
        float radius = Math.min(ctx.theme.radius * 0.55f, bounds.h() / 2f);
        ctx.panel(g, bounds, radius, open ? 2 : 0);
        if (open) {
            Shapes.strokeRound(g, bounds.x() + 0.5f, bounds.y() + 0.5f, bounds.w() - 1, bounds.h() - 1,
                    radius, 1.4f, Colors.withAlpha(ctx.theme.accent, 170));
        }
        String text = display(ctx);
        float available = bounds.w() - 40;
        while (ctx.width(text, fontSize) > available && text.length() > 2) {
            text = text.substring(0, text.length() - 1);
        }
        ctx.text(g, text, bounds.x() + 12, bounds.centerY() - fontSize / 2f - 1, fontSize,
                selected() == null ? ctx.theme.textMuted : ctx.theme.text);
        Icons.draw(g, "chevron", bounds.right() - 22, bounds.centerY() - 6, 12, ctx.theme.textMuted, 1.6f);
    }

    @Override
    public boolean mouseReleased(float x, float y, int button) {
        boolean inside = bounds.contains(x, y);
        press.set(0);
        if (!inside || !enabled) return inside;
        if (host() == null) return true;
        if (menu != null && host().popup() == menu) {
            host().closePopup();
            menu = null;
        } else {
            menu = new Menu();
            host().showPopup(menu);
        }
        return true;
    }

    @Override
    public Cursor cursor() {
        return Cursor.getPredefinedCursor(Cursor.HAND_CURSOR);
    }

    private final class Menu extends Widget {

        private float rowHeight = 32;
        private int hovered = -1;
        private float scroll;

        Menu() {
            Rect view = host().viewport();
            Rect anchor = Dropdown.this.bounds;
            float height = Math.min(options.size() * rowHeight + 8, 280);
            float width = Math.max(anchor.w(), 160);
            float x = Math.min(anchor.x(), view.right() - width - 8);
            float y = anchor.bottom() + 4;
            if (y + height > view.bottom() - 8 && anchor.y() - height - 4 > view.y() + 8) {
                y = anchor.y() - height - 4;
            }
            y = Math.max(view.y() + 8, Math.min(y, view.bottom() - height - 8));
            this.bounds = new Rect(x, y, width, height);
        }

        @Override
        public void paint(Graphics2D g, UiContext ctx) {
            ctx.panel(g, bounds, 12, 4);
            Shapes.strokeRound(g, bounds.x() + 0.5f, bounds.y() + 0.5f, bounds.w() - 1, bounds.h() - 1, 12, 1f,
                    Colors.withAlpha(0xFFFFFFFF, 26));
            Graphics2D g2 = (Graphics2D) g.create();
            g2.clipRect((int) bounds.x() + 4, (int) bounds.y() + 4, (int) bounds.w() - 8, (int) bounds.h() - 8);
            float rowY = bounds.y() + 4 - scroll;
            for (int i = 0; i < options.size(); i++) {
                Option option = options.get(i);
                Rect row = new Rect(bounds.x() + 4, rowY, bounds.w() - 8, rowHeight);
                boolean selected = option.id().equals(getter.get());
                if (i == hovered) {
                    Shapes.fillRound(g2, row.x(), row.y() + 1, row.w(), row.h() - 2, 8,
                            Colors.withAlpha(ctx.theme.accent, 40));
                } else if (selected) {
                    Shapes.fillRound(g2, row.x(), row.y() + 1, row.w(), row.h() - 2, 8,
                            Colors.withAlpha(ctx.theme.accent, 20));
                }
                ctx.text(g2, option.label(), row.x() + 10, row.centerY() - 7, 11,
                        selected ? ctx.theme.accent : ctx.theme.text);
                if (selected) {
                    Icons.draw(g2, "check", row.right() - 24, row.centerY() - 7, 14, ctx.theme.accent, 1.8f);
                }
                rowY += rowHeight;
            }
            g2.dispose();
        }

        @Override
        public boolean mouseMoved(float x, float y) {
            hovered = indexAt(x, y);
            return bounds.contains(x, y);
        }

        private int indexAt(float x, float y) {
            if (options.isEmpty()) return -1;
            float local = y - bounds.y() - 4 + scroll;
            int index = (int) (local / rowHeight);
            if (local < 0 || index >= options.size() || x < bounds.x() + 4 || x > bounds.right() - 4) return -1;
            return index;
        }

        @Override
        public boolean mousePressed(float x, float y, int button) {
            return bounds.contains(x, y);
        }

        @Override
        public boolean mouseReleased(float x, float y, int button) {
            int index = indexAt(x, y);
            if (index >= 0) {
                setter.accept(options.get(index).id());
                host().closePopup();
                menu = null;
                return true;
            }
            if (!bounds.contains(x, y)) {
                host().closePopup();
                menu = null;
            }
            return bounds.contains(x, y);
        }

        @Override
        public boolean mouseWheel(float x, float y, float delta) {
            if (!bounds.contains(x, y)) return false;
            float content = options.size() * rowHeight + 8;
            scroll = Math.max(0, Math.min(Math.max(0, content - bounds.h()), scroll - delta * 24));
            return true;
        }
    }
}
