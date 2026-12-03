package dev.aether.launcher.screens;

import java.awt.Graphics2D;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import dev.aether.launcher.AetherApp;
import dev.aether.profiles.Profile;
import dev.aether.render.Colors;
import dev.aether.render.Fonts;
import dev.aether.render.Icons;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;
import dev.aether.render.Text;
import dev.aether.ui.Modals;
import dev.aether.ui.ScrollList;
import dev.aether.ui.TextButton;
import dev.aether.ui.ToastCenter;

/** Complete profile lifecycle, including validated import/export. */
public final class ProfilesScreen extends LauncherScreen {

    private List<Profile> profiles = List.of();
    private String selectedId;
    private ScrollList<Profile> list;
    private Rect detail = Rect.EMPTY;

    public ProfilesScreen(AetherApp app) {
        super(app);
    }

    @Override
    public String id() {
        return "profiles";
    }

    @Override
    public String titleKey() {
        return "profiles.title";
    }

    @Override
    public String subtitleKey() {
        return "profiles.subtitle";
    }

    @Override
    public String icon() {
        return "user";
    }

    @Override
    public void onShow() {
        profiles = app.profiles.all();
        if (selectedId == null || app.profiles.find(selectedId).isEmpty()) {
            Profile def = app.profiles.defaultProfile();
            selectedId = def == null ? null : def.id;
        }
        layout();
    }

    private Profile selected() {
        return app.profiles.find(selectedId).orElse(null);
    }

    @Override
    public void layout() {
        clearWidgets();
        profiles = app.profiles.all();
        if (selectedId == null || app.profiles.find(selectedId).isEmpty()) {
            selectedId = profiles.isEmpty() ? null : profiles.get(0).id;
        }
        float listW = Math.max(310, Math.min(380, area.w() * 0.34f));
        TextButton create = new TextButton("profiles.create", TextButton.Variant.PRIMARY, this::create)
                .icon("plus").fontSize(10.5f);
        create.bounds = new Rect(area.x(), area.y(), 130, 32);
        add(create);
        TextButton importButton = new TextButton("profiles.import", TextButton.Variant.SECONDARY,
                this::importProfile).icon("upload").fontSize(10.5f);
        importButton.bounds = new Rect(area.x() + 138, area.y(), 120, 32);
        add(importButton);
        list = new ScrollList<>(72, this::paintProfile).items(profiles).gap(6).onClick(profile -> {
            selectedId = profile.id;
            layout();
        });
        list.bounds = new Rect(area.x(), area.y() + 46, listW, area.bottom() - area.y() - 46);
        add(list);
        for (int i = 0; i < profiles.size(); i++) {
            if (profiles.get(i).id.equals(selectedId)) list.select(i);
        }
        detail = new Rect(list.bounds.right() + 16, area.y() + 46, area.w() - listW - 16,
                area.bottom() - area.y() - 46);
        Profile profile = selected();
        if (profile == null) return;
        TextButton apply = new TextButton("profiles.apply", TextButton.Variant.PRIMARY,
                () -> apply(profile)).icon("check");
        apply.bounds = new Rect(detail.x() + 20, detail.bottom() - 52, 130, 36);
        add(apply);
        TextButton defaultButton = new TextButton("profiles.make_default", TextButton.Variant.SECONDARY,
                () -> {
                    app.profiles.setDefault(profile);
                    onShow();
                    app.toastKey("toast.profile_default", null, ToastCenter.Tone.SUCCESS);
                });
        defaultButton.enabled = !profile.isDefault;
        defaultButton.bounds = new Rect(detail.x() + 158, detail.bottom() - 52, 150, 36);
        add(defaultButton);
        TextButton duplicate = new TextButton("profiles.duplicate", TextButton.Variant.GHOST, () -> {
            shell.showModal(Modals.prompt(ctx, "profiles.duplicate", "profiles.name", "profiles.name_hint",
                    profile.name + " Copy", "profiles.duplicate", name -> {
                        app.profiles.duplicate(profile, name);
                        onShow();
                    }));
        });
        duplicate.bounds = new Rect(detail.x() + 316, detail.bottom() - 52, 130, 36);
        add(duplicate);
        TextButton rename = new TextButton("profiles.rename", TextButton.Variant.GHOST, () -> {
            shell.showModal(Modals.prompt(ctx, "profiles.rename", "profiles.name", "profiles.name_hint",
                    profile.name, "profiles.rename", name -> {
                        app.profiles.rename(profile, name);
                        onShow();
                    }));
        }).icon("edit");
        rename.bounds = new Rect(detail.x() + 20, detail.bottom() - 96, 120, 32);
        add(rename);
        TextButton export = new TextButton("profiles.export", TextButton.Variant.GHOST,
                () -> export(profile)).icon("download");
        export.bounds = new Rect(detail.x() + 148, detail.bottom() - 96, 120, 32);
        add(export);
        TextButton reset = new TextButton("profiles.reset", TextButton.Variant.GHOST, () -> {
            shell.showModal(Modals.confirm(ctx, "profiles.reset", "profiles.reset_confirm", "profiles.reset",
                    false, () -> {
                        app.profiles.reset(profile);
                        onShow();
                        app.toastKey("toast.profile_reset", null, ToastCenter.Tone.INFO);
                    }));
        }).icon("refresh");
        reset.bounds = new Rect(detail.x() + 276, detail.bottom() - 96, 120, 32);
        add(reset);
        TextButton delete = new TextButton("common.delete", TextButton.Variant.DANGER, () -> {
            shell.showModal(Modals.confirm(ctx, "profiles.delete", "profiles.delete_confirm", "common.delete",
                    true, () -> {
                        app.profiles.delete(profile);
                        selectedId = null;
                        onShow();
                    }));
        }).icon("trash");
        float dw = delete.preferredWidth(ctx);
        delete.bounds = new Rect(detail.right() - 20 - dw, detail.bottom() - 96, dw, 32);
        add(delete);
    }

    private void paintProfile(Graphics2D g, dev.aether.ui.UiContext ctx, Profile profile, Rect row,
                              boolean hovered, boolean selected) {
        Shapes.fillRound(g, row.x(), row.y(), row.w(), row.h(), 13,
                Colors.withAlpha(0xFFFFFFFF, selected ? 26 : hovered ? 14 : 6));
        if (selected) {
            Shapes.strokeRound(g, row.x() + 0.5f, row.y() + 0.5f, row.w() - 1, row.h() - 1, 13, 1,
                    Colors.withAlpha(ctx.theme.accent, 130));
        }
        Shapes.fillRound(g, row.x() + 14, row.y() + 14, 40, 40, 13,
                Colors.withAlpha(profile.isDefault ? ctx.theme.accent : ctx.theme.info, 42));
        Icons.draw(g, profile.isDefault ? "star" : "user", row.x() + 24, row.y() + 24, 20,
                profile.isDefault ? ctx.theme.accent : ctx.theme.info, 1.6f);
        Text.draw(g, profile.name, row.x() + 66, row.y() + 14, Fonts.semibold(11.5f), ctx.theme.text);
        Text.draw(g, ctx.tr("profiles.summary", profile.modules.size(), profile.hud.size()),
                row.x() + 66, row.y() + 34, Fonts.ui(8.5f), ctx.theme.textMuted);
        if (profile.isDefault) {
            Text.draw(g, ctx.tr("profiles.default"), row.right() - 68, row.y() + 14, Fonts.ui(8.5f),
                    ctx.theme.accent);
        }
        String updated = java.time.Instant.ofEpochMilli(profile.updatedAt)
                .atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString();
        Text.draw(g, updated, row.right() - 78, row.y() + 32, Fonts.ui(8), ctx.theme.textMuted);
    }

    @Override
    public void paintContent(Graphics2D g) {
        ctx.card(g, detail);
        ctx.glow(g, new Rect(detail.x(), detail.y(), detail.w(), 150), 0.18f);
        Profile profile = selected();
        if (profile == null) {
            emptyState(g, detail, "user", "profiles.empty_title", "profiles.empty_body");
            super.paintContent(g);
            return;
        }
        Text.draw(g, profile.name, detail.x() + 20, detail.y() + 26, Fonts.semibold(20), ctx.theme.text);
        Text.draw(g, profile.id, detail.x() + 20, detail.y() + 50, Fonts.mono(9), ctx.theme.textMuted);
        if (profile.isDefault) pill(g, ctx.tr("profiles.default"), detail.x() + 20, detail.y() + 64,
                ctx.theme.accent);
        pill(g, profile.language.equalsIgnoreCase("de_de") ? "Deutsch" : "English",
                detail.x() + 20 + (profile.isDefault ? 90 : 0), detail.y() + 64, ctx.theme.info);
        int y = (int) detail.y() + 112;
        Text.draw(g, ctx.tr("profiles.contains"), detail.x() + 20, y, Fonts.semibold(11),
                ctx.theme.textSecondary);
        String[] rows = {
                ctx.tr("profiles.modules_captured"),
                ctx.tr("profiles.hud_captured"),
                ctx.tr("profiles.theme_captured"),
                ctx.tr("profiles.glass_captured"),
                ctx.tr("profiles.interface_captured"),
                ctx.tr("profiles.performance_captured")
        };
        for (String line : rows) {
            Icons.draw(g, "check", detail.x() + 20, y + 22, 12, ctx.theme.success, 1.6f);
            Text.draw(g, line, detail.x() + 38, y + 20, Fonts.ui(10), ctx.theme.textSecondary);
            y += 24;
        }
        Text.draw(g, ctx.tr("profiles.updated", java.time.Instant.ofEpochMilli(profile.updatedAt)
                        .atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()),
                detail.right() - 190, detail.y() + 26, Fonts.ui(9), ctx.theme.textMuted);
        super.paintContent(g);
    }

    private void create() {
        shell.showModal(Modals.prompt(ctx, "profiles.create", "profiles.name", "profiles.name_hint", "",
                "profiles.create", name -> {
                    Profile profile = app.profiles.create(name);
                    app.captureProfile(profile);
                    selectedId = profile.id;
                    onShow();
                    app.toastKey("toast.profile_created", null, ToastCenter.Tone.SUCCESS);
                }));
    }

    private void apply(Profile profile) {
        app.applyProfile(profile);
        onShow();
    }

    private void export(Profile profile) {
        async(() -> app.profiles.exportProfile(profile, null), path -> {
            app.toast(ctx.tr("toast.profile_exported"), path.toString(), ToastCenter.Tone.SUCCESS);
            app.openFolder(path.getParent());
        }, this::notifyError);
    }

    private void importProfile() {
        javax.swing.JFileChooser chooser = new javax.swing.JFileChooser();
        chooser.setDialogTitle(ctx.tr("profiles.import"));
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("AETHER Profile (.json)",
                "json"));
        if (chooser.showOpenDialog(shell) != javax.swing.JFileChooser.APPROVE_OPTION) return;
        Path file = chooser.getSelectedFile().toPath();
        async(() -> app.profiles.importProfile(file), profile -> {
            selectedId = profile.id;
            onShow();
            app.toastKey("toast.profile_imported", null, ToastCenter.Tone.SUCCESS);
        }, this::notifyError);
    }
}
