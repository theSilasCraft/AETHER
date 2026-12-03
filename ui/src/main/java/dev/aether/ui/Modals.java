package dev.aether.ui;

import java.awt.Graphics2D;
import java.util.function.Consumer;

import dev.aether.render.Rect;

/** Ready-made dialogs used across the launcher. */
public final class Modals {

    private Modals() {
    }

    public static Modal confirm(UiContext ctx, String titleKey, String messageKey, String confirmKey,
                                boolean danger, Runnable onConfirm) {
        return new Modal(titleKey) {
            private final TextButton confirm = new TextButton(confirmKey,
                    danger ? TextButton.Variant.DANGER : TextButton.Variant.PRIMARY, () -> {
                        requestClose();
                        onConfirm.run();
                    });
            private final TextButton cancel = new TextButton("common.cancel", this::requestClose);

            {
                confirm.bounds = new Rect(0, 0, 110, 34);
                cancel.bounds = new Rect(0, 0, 90, 34);
                add(confirm, cancel);
            }

            @Override
            protected float preferredWidth() {
                return 460;
            }

            @Override
            protected float preferredHeight() {
                return 220;
            }

            @Override
            protected void layoutContent(Rect content) {
                cancel.bounds = new Rect(content.right() - 210, content.bottom() - 34, 90, 34);
                confirm.bounds = new Rect(content.right() - 110, content.bottom() - 34, 110, 34);
            }

            @Override
            protected void paintContent(Graphics2D g, UiContext context, Rect content) {
                float y = content.y() + 6;
                for (String line : wrap(context, context.tr(messageKey), content.w() - 10, 12)) {
                    context.text(g, line, content.x(), y, 12, context.theme.textSecondary);
                    y += 19;
                }
            }
        };
    }

    public static Modal info(UiContext ctx, String titleKey, String messageKey) {
        return new Modal(titleKey) {
            private final TextButton ok = new TextButton("common.close", TextButton.Variant.PRIMARY,
                    this::requestClose);

            {
                add(ok);
            }

            @Override
            protected float preferredWidth() {
                return 480;
            }

            @Override
            protected float preferredHeight() {
                return 230;
            }

            @Override
            protected void layoutContent(Rect content) {
                ok.bounds = new Rect(content.right() - 96, content.bottom() - 34, 96, 34);
            }

            @Override
            protected void paintContent(Graphics2D g, UiContext context, Rect content) {
                float y = content.y() + 6;
                for (String line : wrap(context, context.tr(messageKey), content.w() - 8, 12)) {
                    context.text(g, line, content.x(), y, 12, context.theme.textSecondary);
                    y += 19;
                }
            }
        };
    }

    public static Modal prompt(UiContext ctx, String titleKey, String labelKey, String placeholderKey,
                               String initial, String confirmKey, Consumer<String> onConfirm) {
        return new Modal(titleKey) {
            private final TextInput input = new TextInput(initial, placeholderKey, value -> {
            }).maxLength(64);
            private final TextButton confirm = new TextButton(confirmKey, TextButton.Variant.PRIMARY, () -> {
                if (input.value().isBlank()) return;
                requestClose();
                onConfirm.accept(input.value().trim());
            });
            private final TextButton cancel = new TextButton("common.cancel", this::requestClose);

            {
                add(input, confirm, cancel);
            }

            @Override
            protected float preferredWidth() {
                return 460;
            }

            @Override
            protected float preferredHeight() {
                return 230;
            }

            @Override
            protected void layoutContent(Rect content) {
                input.bounds = new Rect(content.x(), content.y() + 22, content.w(), 38);
                cancel.bounds = new Rect(content.right() - 210, content.bottom() - 34, 90, 34);
                confirm.bounds = new Rect(content.right() - 110, content.bottom() - 34, 110, 34);
            }

            @Override
            protected void paintContent(Graphics2D g, UiContext context, Rect content) {
                context.textKey(g, labelKey, content.x(), content.y(), 11, context.theme.textMuted);
            }
        };
    }

    public static java.util.List<String> wrap(UiContext ctx, String text, float width, float size) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        for (String paragraph : text.split("\\n")) {
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.split(" ")) {
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (ctx.width(candidate, size) > width && !line.isEmpty()) {
                    lines.add(line.toString());
                    line = new StringBuilder(word);
                } else {
                    line = new StringBuilder(candidate);
                }
            }
            lines.add(line.toString());
        }
        return lines;
    }
}
