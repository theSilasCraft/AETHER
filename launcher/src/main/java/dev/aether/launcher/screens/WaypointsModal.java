package dev.aether.launcher.screens;

import java.awt.Graphics2D;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.swing.JFileChooser;
import javax.swing.filechooser.FileNameExtensionFilter;

import dev.aether.core.client.GameState;
import dev.aether.hud.WaypointStore;
import dev.aether.launcher.AetherApp;
import dev.aether.render.Colors;
import dev.aether.render.Fonts;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;
import dev.aether.render.Text;
import dev.aether.ui.Dropdown;
import dev.aether.ui.Modal;
import dev.aether.ui.ScrollList;
import dev.aether.ui.TextButton;
import dev.aether.ui.TextInput;
import dev.aether.ui.ToastCenter;

/**
 * Complete waypoint management: create, edit, rename, recolour, re-icon, annotate,
 * delete, import and export. Every change is written immediately and shown in the preview.
 */
public final class WaypointsModal extends Modal {

    private final AetherApp app;
    private final ScrollList<GameState.Waypoint> list;
    private final TextButton add;
    private final TextButton importButton;
    private final TextButton exportButton;
    private final TextInput name;
    private final TextInput xInput;
    private final TextInput yInput;
    private final TextInput zInput;
    private final TextInput notes;
    private final TextInput customColour;
    private final Dropdown dimension;
    private final Dropdown icon;
    private final Dropdown colour;
    private final TextButton save;
    private final TextButton delete;

    private String selectedId;
    private String draftDimension = WaypointStore.DIMENSIONS.get(0);
    private String draftIcon = "pin";
    private String draftColorToken = "blue";
    private int draftColorValue = WaypointStore.COLORS.get(0).argb();
    private Rect listArea = Rect.EMPTY;
    private Rect detail = Rect.EMPTY;

    public WaypointsModal(AetherApp app) {
        super("waypoints.title");
        this.app = app;
        this.list = new ScrollList<>(58, this::paintRow).items(app.waypoints.all()).gap(4)
                .onClick(this::select);
        this.add = new TextButton("waypoints.add", TextButton.Variant.PRIMARY, this::newWaypoint)
                .icon("plus").fontSize(10.5f);
        this.importButton = new TextButton("waypoints.import", TextButton.Variant.GHOST,
                this::importFile).icon("upload").fontSize(10);
        this.exportButton = new TextButton("waypoints.export", TextButton.Variant.GHOST,
                this::exportFile).icon("download").fontSize(10);
        this.name = new TextInput("", "waypoints.name_hint", value -> {
        }).maxLength(48);
        this.xInput = new TextInput("0", "waypoints.x", value -> {
        }).maxLength(16);
        this.yInput = new TextInput("0", "waypoints.y", value -> {
        }).maxLength(16);
        this.zInput = new TextInput("0", "waypoints.z", value -> {
        }).maxLength(16);
        this.notes = new TextInput("", "waypoints.notes_hint", value -> {
        }).maxLength(200);
        this.customColour = new TextInput("#FF8C9EFF", "waypoints.color.custom_hint", value -> {
        }).maxLength(9);
        this.dimension = new Dropdown(host(), () -> draftDimension, value -> draftDimension = value, "—")
                .options(WaypointStore.DIMENSIONS.stream()
                        .map(d -> new Dropdown.Option(d, dimensionLabel(d))).toList());
        this.icon = new Dropdown(host(), () -> draftIcon, value -> draftIcon = value, "—")
                .options(WaypointStore.ICONS.stream()
                        .map(i -> new Dropdown.Option(i, iconLabel(i))).toList());
        this.colour = new Dropdown(host(), () -> draftColorToken, value -> {
            draftColorToken = value;
            customColour.visible = "custom".equals(value);
            for (WaypointStore.ColorChoice choice : WaypointStore.COLORS) {
                if (choice.token().equals(value)) draftColorValue = choice.argb();
            }
        }, "—").options(colourOptions());
        this.save = new TextButton("waypoints.save", TextButton.Variant.PRIMARY, this::saveWaypoint)
                .icon("check").fontSize(10.5f);
        this.delete = new TextButton("waypoints.delete", TextButton.Variant.DANGER, this::deleteWaypoint)
                .icon("trash").fontSize(10);
        add(list, add, importButton, exportButton, name, xInput, yInput, zInput, notes,
                customColour, dimension, icon, colour, save, delete);
        List<GameState.Waypoint> existing = app.waypoints.all();
        if (existing.isEmpty()) newWaypoint();
        else select(existing.get(0));
    }

    private List<Dropdown.Option> colourOptions() {
        List<Dropdown.Option> options = new ArrayList<>();
        for (WaypointStore.ColorChoice choice : WaypointStore.COLORS) {
            options.add(new Dropdown.Option(choice.token(), colourLabel(choice.token())));
        }
        options.add(new Dropdown.Option("custom", app.loc.tr("waypoints.color.custom")));
        return options;
    }

    private void newWaypoint() {
        selectedId = null;
        GameState state = app.simulation.state();
        name.setValue(app.loc.tr("waypoints.new_name"));
        xInput.setValue(coordinate(state.x));
        yInput.setValue(coordinate(state.y));
        zInput.setValue(coordinate(state.z));
        notes.setValue("");
        draftDimension = WaypointStore.DIMENSIONS.contains(state.dimension)
                ? state.dimension : WaypointStore.DIMENSIONS.get(0);
        draftIcon = "pin";
        draftColorToken = WaypointStore.COLORS.get(0).token();
        draftColorValue = WaypointStore.COLORS.get(0).argb();
        customColour.setValue(String.format(Locale.ROOT, "#%08X", draftColorValue));
        list.clearSelection();
        syncButtons();
    }

    private void select(GameState.Waypoint waypoint) {
        if (waypoint == null) return;
        selectedId = waypoint.id();
        name.setValue(waypoint.name());
        xInput.setValue(coordinate(waypoint.x()));
        yInput.setValue(coordinate(waypoint.y()));
        zInput.setValue(coordinate(waypoint.z()));
        notes.setValue(waypoint.notes());
        draftDimension = waypoint.dimension();
        draftIcon = waypoint.icon() == null || waypoint.icon().isBlank() ? "pin" : waypoint.icon();
        draftColorValue = waypoint.color();
        draftColorToken = "custom";
        for (WaypointStore.ColorChoice choice : WaypointStore.COLORS) {
            if (choice.argb() == waypoint.color()) draftColorToken = choice.token();
        }
        customColour.setValue(String.format(Locale.ROOT, "#%08X", draftColorValue));
        syncButtons();
    }

    private void syncButtons() {
        delete.enabled = selectedId != null;
        customColour.visible = "custom".equals(draftColorToken);
    }

    private void saveWaypoint() {
        String cleanName = name.value().trim();
        if (cleanName.isBlank()) {
            invalid();
            return;
        }
        double x;
        double y;
        double z;
        try {
            x = parse(xInput.value());
            y = parse(yInput.value());
            z = parse(zInput.value());
        } catch (NumberFormatException e) {
            invalid();
            return;
        }
        int colour = draftColorValue;
        if ("custom".equals(draftColorToken)) {
            String hex = customColour.value().trim();
            if (!hex.matches("#?[0-9a-fA-F]{6,8}")) {
                invalid();
                return;
            }
            colour = Colors.parse(hex, draftColorValue);
        }
        try {
            if (selectedId == null) {
                GameState.Waypoint created = app.waypoints.add(cleanName, x, y, z, draftDimension,
                        colour, draftIcon, notes.value());
                selectedId = created.id();
                app.toastKey("waypoints.created", null, ToastCenter.Tone.SUCCESS);
            } else {
                app.waypoints.update(selectedId, cleanName, x, y, z, draftDimension,
                        colour, draftIcon, notes.value());
                app.toastKey("waypoints.updated", null, ToastCenter.Tone.SUCCESS);
            }
            draftColorValue = colour;
            customColour.setValue(String.format(Locale.ROOT, "#%08X", colour));
            afterChange();
        } catch (IllegalArgumentException e) {
            invalid();
        } catch (RuntimeException e) {
            app.toast(app.loc.tr("common.error"), app.friendly(e), ToastCenter.Tone.ERROR);
        }
    }

    private void deleteWaypoint() {
        if (selectedId == null) return;
        try {
            if (!app.waypoints.remove(selectedId)) return;
        } catch (RuntimeException e) {
            app.toast(app.loc.tr("common.error"), app.friendly(e), ToastCenter.Tone.ERROR);
            return;
        }
        selectedId = null;
        List<GameState.Waypoint> remaining = app.waypoints.all();
        if (remaining.isEmpty()) newWaypoint();
        else select(remaining.get(0));
        afterChange();
        app.toastKey("waypoints.deleted", null, ToastCenter.Tone.INFO);
    }

    private void afterChange() {
        app.refreshWaypoints();
        List<GameState.Waypoint> all = app.waypoints.all();
        list.items(all);
        int index = -1;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id().equals(selectedId)) index = i;
        }
        if (index >= 0) list.select(index);
        else list.clearSelection();
        syncButtons();
    }

    private void invalid() {
        app.toastKey("waypoints.invalid", null, ToastCenter.Tone.WARNING);
    }

    private void importFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(app.loc.tr("waypoints.import"));
        chooser.setFileFilter(new FileNameExtensionFilter(app.loc.tr("waypoints.file_filter"), "json"));
        if (chooser.showOpenDialog(app.window) != JFileChooser.APPROVE_OPTION) return;
        Path source = chooser.getSelectedFile().toPath();
        app.background(() -> app.waypoints.importFrom(source)).whenComplete((added, error) -> app.onEdt(() -> {
            if (error != null) {
                Throwable cause = error.getCause() == null ? error : error.getCause();
                app.toast(app.loc.tr("common.error"), app.friendly(cause), ToastCenter.Tone.ERROR);
                return;
            }
            afterChange();
            if (added == 0) {
                app.toastKey("waypoints.import_none", null, ToastCenter.Tone.INFO);
            } else {
                app.toast(app.loc.tr("waypoints.imported", added), "", ToastCenter.Tone.SUCCESS);
            }
        }));
    }

    private void exportFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(app.loc.tr("waypoints.export"));
        chooser.setSelectedFile(new File("aether-waypoints.json"));
        chooser.setFileFilter(new FileNameExtensionFilter(app.loc.tr("waypoints.file_filter"), "json"));
        if (chooser.showSaveDialog(app.window) != JFileChooser.APPROVE_OPTION) return;
        Path target = chooser.getSelectedFile().toPath();
        if (!target.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json")) {
            target = target.resolveSibling(target.getFileName() + ".json");
        }
        Path destination = target;
        app.background(() -> app.waypoints.exportTo(destination)).whenComplete((path, error) -> app.onEdt(() -> {
            if (error != null) {
                Throwable cause = error.getCause() == null ? error : error.getCause();
                app.toast(app.loc.tr("common.error"), app.friendly(cause), ToastCenter.Tone.ERROR);
                return;
            }
            app.toast(app.loc.tr("waypoints.exported", path.toString()), "", ToastCenter.Tone.SUCCESS);
        }));
    }

    /* -------------------------------------------------------------------- painting */

    @Override
    protected float preferredWidth() {
        return 780;
    }

    @Override
    protected float preferredHeight() {
        return 560;
    }

    @Override
    protected void layoutContent(Rect content) {
        float listW = Math.max(280, Math.min(310, content.w() * 0.38f));
        listArea = new Rect(content.x(), content.y() + 24, listW, content.h() - 104);
        list.bounds = listArea;
        add.bounds = new Rect(content.x(), content.bottom() - 72, listW, 30);
        float half = (listW - 8) / 2f;
        importButton.bounds = new Rect(content.x(), content.bottom() - 36, half, 30);
        exportButton.bounds = new Rect(content.x() + half + 8, content.bottom() - 36, half, 30);

        detail = new Rect(content.x() + listW + 20, content.y(),
                content.w() - listW - 20, content.h());
        float fieldW = detail.w();
        name.bounds = new Rect(detail.x(), detail.y() + 16, fieldW, 34);
        float coordW = (fieldW - 16) / 3f;
        xInput.bounds = new Rect(detail.x(), detail.y() + 82, coordW, 32);
        yInput.bounds = new Rect(detail.x() + coordW + 8, detail.y() + 82, coordW, 32);
        zInput.bounds = new Rect(detail.x() + (coordW + 8) * 2, detail.y() + 82, coordW, 32);
        float selectW = (fieldW - 16) / 3f;
        dimension.bounds = new Rect(detail.x(), detail.y() + 140, selectW, 32);
        icon.bounds = new Rect(detail.x() + selectW + 8, detail.y() + 140, selectW, 32);
        colour.bounds = new Rect(detail.x() + (selectW + 8) * 2, detail.y() + 140, selectW, 32);
        notes.bounds = new Rect(detail.x(), detail.y() + 198, fieldW, 34);
        customColour.bounds = new Rect(detail.x(), detail.y() + 262, 170, 32);
        save.bounds = new Rect(detail.x(), content.bottom() - 42, 170, 34);
        float dw = delete.preferredWidth(app.ui);
        delete.bounds = new Rect(detail.right() - dw, content.bottom() - 42, dw, 34);
        delete.enabled = selectedId != null;
    }

    @Override
    protected void paintContent(Graphics2D g, dev.aether.ui.UiContext ctx, Rect content) {
        syncButtons();
        Text.draw(g, app.loc.tr("waypoints.list"), content.x(), content.y() + 4, Fonts.semibold(10.5f),
                ctx.theme.textSecondary);
        if (app.waypoints.count() == 0) {
            Text.draw(g, app.loc.tr("waypoints.empty_title"), listArea.x(), listArea.y() + 24,
                    Fonts.semibold(11), ctx.theme.text);
            float y = listArea.y() + 44;
            for (String line : dev.aether.ui.Modals.wrap(ctx, app.loc.tr("waypoints.empty_body"),
                    listArea.w() - 10, 9.5f)) {
                Text.draw(g, line, listArea.x(), y, Fonts.ui(9.5f), ctx.theme.textMuted);
                y += 15;
            }
        }
        Text.draw(g, app.loc.tr("waypoints.name"), detail.x(), detail.y() + 2, Fonts.ui(9.5f),
                ctx.theme.textMuted);
        Text.draw(g, app.loc.tr("waypoints.coordinates"), detail.x(), detail.y() + 68, Fonts.ui(9.5f),
                ctx.theme.textMuted);
        Text.draw(g, app.loc.tr("waypoints.dimension"), detail.x(), detail.y() + 126, Fonts.ui(9.5f),
                ctx.theme.textMuted);
        Text.draw(g, app.loc.tr("waypoints.icon"), detail.x() + (detail.w() - 16) / 3f + 8,
                detail.y() + 126, Fonts.ui(9.5f), ctx.theme.textMuted);
        Text.draw(g, app.loc.tr("waypoints.color"), detail.x() + ((detail.w() - 16) / 3f + 8) * 2,
                detail.y() + 126, Fonts.ui(9.5f), ctx.theme.textMuted);
        Text.draw(g, app.loc.tr("waypoints.notes"), detail.x(), detail.y() + 184, Fonts.ui(9.5f),
                ctx.theme.textMuted);
        if (customColour.visible) {
            Text.draw(g, app.loc.tr("waypoints.color.custom_hint"), detail.x(), detail.y() + 248,
                    Fonts.ui(9.5f), ctx.theme.textMuted);
        }
        Shapes.fillRound(g, detail.x() + save.bounds.w() + 12, save.bounds.y() + 7, 12, 12, 6,
                draftColorValue);
    }

    private void paintRow(Graphics2D g, dev.aether.ui.UiContext ctx, GameState.Waypoint waypoint,
                          Rect row, boolean hovered, boolean selected) {
        Shapes.fillRound(g, row.x(), row.y(), row.w(), row.h(), 10,
                Colors.withAlpha(0xFFFFFFFF, selected ? 26 : hovered ? 15 : 6));
        if (selected) {
            Shapes.strokeRound(g, row.x() + 0.5f, row.y() + 0.5f, row.w() - 1, row.h() - 1, 10, 1,
                    Colors.withAlpha(ctx.theme.accent, 120));
        }
        Shapes.fill(g, Shapes.circle(row.x() + 16, row.y() + 18, 4), waypoint.color());
        Text.draw(g, waypoint.name(), row.x() + 28, row.y() + 10, Fonts.semibold(10.5f),
                ctx.theme.text);
        String details = dimensionLabel(waypoint.dimension()) + "  ·  " + coordinate(waypoint.x())
                + " / " + coordinate(waypoint.y()) + " / " + coordinate(waypoint.z());
        Text.draw(g, dev.aether.core.util.Fmt.truncate(details, 44), row.x() + 28, row.y() + 28,
                Fonts.ui(8.5f), ctx.theme.textMuted);
        if (waypoint.notes() != null && !waypoint.notes().isBlank()) {
            Text.draw(g, dev.aether.core.util.Fmt.truncate(waypoint.notes(), 30),
                    row.x() + 28, row.y() + 43, Fonts.ui(8), ctx.theme.textMuted);
        }
    }

    /* --------------------------------------------------------------------- helpers */

    private String dimensionLabel(String value) {
        String suffix = value != null && value.contains(":")
                ? value.substring(value.indexOf(':') + 1) : value;
        String key = "waypoints.dimension." + suffix;
        String translated = app.loc.tr(key);
        return translated.equals(key) ? String.valueOf(suffix) : translated;
    }

    private String iconLabel(String value) {
        String key = "waypoints.icon." + value;
        String translated = app.loc.tr(key);
        return translated.equals(key) ? value : translated;
    }

    private String colourLabel(String value) {
        String key = "waypoints.color." + value;
        String translated = app.loc.tr(key);
        return translated.equals(key) ? value : translated;
    }

    private static String coordinate(double value) {
        if (!Double.isFinite(value)) return "0";
        double rounded = Math.round(value * 100.0) / 100.0;
        if (rounded == Math.rint(rounded)) return Long.toString((long) rounded);
        return String.format(Locale.ROOT, "%.2f", rounded);
    }

    private static double parse(String value) {
        if (value == null || value.isBlank()) throw new NumberFormatException("empty");
        double parsed = Double.parseDouble(value.trim().replace(',', '.'));
        if (!Double.isFinite(parsed)) throw new NumberFormatException("not finite");
        return parsed;
    }
}
