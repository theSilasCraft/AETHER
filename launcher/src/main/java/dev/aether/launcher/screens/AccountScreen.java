package dev.aether.launcher.screens;

import java.awt.Graphics2D;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

import javax.swing.Timer;

import dev.aether.auth.AccountStore;
import dev.aether.auth.MicrosoftAuth;
import dev.aether.core.json.Json;
import dev.aether.launcher.AetherApp;
import dev.aether.render.Colors;
import dev.aether.render.Fonts;
import dev.aether.render.Icons;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;
import dev.aether.render.Text;
import dev.aether.ui.Modal;
import dev.aether.ui.Modals;
import dev.aether.ui.ScrollList;
import dev.aether.ui.TextButton;
import dev.aether.ui.TextInput;
import dev.aether.ui.ToastCenter;

/** Official Microsoft device-code sign-in, multiple accounts and offline launch settings. */
public final class AccountScreen extends LauncherScreen {

    private ScrollList<AccountStore.Account> accounts;
    private TextButton signIn;
    private TextButton refresh;
    private TextButton remove;
    private TextInput clientId;
    private TextInput offlineName;
    private TextButton saveClient;
    private TextButton saveOffline;
    private DeviceModal deviceModal;
    private Timer pollTimer;
    private volatile boolean polling;
    private String flowError = "";

    public AccountScreen(AetherApp app) {
        super(app);
    }

    @Override
    public String id() {
        return "account";
    }

    @Override
    public String titleKey() {
        return "account.title";
    }

    @Override
    public String subtitleKey() {
        return "account.subtitle";
    }

    @Override
    public String icon() {
        return "account";
    }

    @Override
    public void onShow() {
        layout();
    }

    @Override
    public void layout() {
        clearWidgets();
        float leftW = Math.max(300, Math.min(360, area.w() * 0.34f));
        Rect listRect = new Rect(area.x(), area.y() + 44, leftW, area.h() - 104);
        List<AccountStore.Account> all = app.accounts.all();
        accounts = new ScrollList<>(62, this::paintAccount).items(all).gap(6).onClick(account -> {
            app.accounts.select(account.id);
            app.config.selectedAccount = account.id;
            app.configStore.saveSoon();
            app.simulation.state().accountName = account.name;
            layout();
        });
        accounts.bounds = listRect;
        add(accounts);
        for (int i = 0; i < all.size(); i++) {
            AccountStore.Account selected = app.accounts.selected();
            if (selected != null && all.get(i).id.equals(selected.id)) accounts.select(i);
        }
        signIn = new TextButton("account.sign_in", TextButton.Variant.PRIMARY, this::beginSignIn)
                .icon("globe").minWidth(160);
        float sw = signIn.preferredWidth(ctx);
        signIn.bounds = new Rect(area.x(), area.bottom() - 42, sw, 38);
        add(signIn);
        TextButton add = new TextButton("account.add", TextButton.Variant.GHOST, this::beginSignIn).icon("plus");
        float aw = add.preferredWidth(ctx);
        add.bounds = new Rect(area.x() + sw + 8, area.bottom() - 42, aw, 38);
        add(add);

        Rect right = new Rect(area.x() + leftW + 20, area.y(), area.w() - leftW - 20,
                area.h());
        float fieldY = right.y() + 88;
        clientId = new TextInput(app.config.microsoftClientId, "account.client_id_placeholder", value -> {
        }).maxLength(64);
        clientId.bounds = new Rect(right.x() + 22, fieldY + 20, right.w() - 176, 38);
        add(clientId);
        saveClient = new TextButton("common.save", TextButton.Variant.SECONDARY, () -> {
            app.config.microsoftClientId = clientId.value().trim();
            app.configStore.saveSoon();
            app.toastKey("toast.saved", null, ToastCenter.Tone.SUCCESS);
            layout();
        });
        saveClient.bounds = new Rect(right.right() - 142, fieldY + 20, 120, 38);
        add(saveClient);

        float offlineY = right.y() + 190;
        offlineName = new TextInput(app.config.offlineName, "account.offline_name", value -> {
        }).maxLength(16);
        offlineName.bounds = new Rect(right.x() + 22, offlineY + 20, right.w() - 176, 38);
        add(offlineName);
        saveOffline = new TextButton("common.save", TextButton.Variant.SECONDARY, () -> {
            String clean = offlineName.value().replaceAll("[^A-Za-z0-9_]", "");
            if (clean.length() < 3) {
                app.toast(ctx.tr("account.invalid_name"), null, ToastCenter.Tone.WARNING);
                return;
            }
            app.config.offlineName = clean.substring(0, Math.min(16, clean.length()));
            app.configStore.saveSoon();
            app.toastKey("toast.saved", null, ToastCenter.Tone.SUCCESS);
            layout();
        });
        saveOffline.bounds = new Rect(right.right() - 142, offlineY + 20, 120, 38);
        add(saveOffline);

        AccountStore.Account selected = app.accounts.selected();
        refresh = new TextButton("account.refresh", TextButton.Variant.SECONDARY, () -> refresh(selected));
        refresh.bounds = new Rect(right.x() + 22, right.bottom() - 96, 140, 34);
        refresh.visible = selected != null;
        add(refresh);
        remove = new TextButton("account.sign_out", TextButton.Variant.DANGER, () -> signOut(selected));
        remove.bounds = new Rect(right.x() + 172, right.bottom() - 96, 140, 34);
        remove.visible = selected != null;
        add(remove);
        this.right = right;
    }

    private Rect right = Rect.EMPTY;

    private void paintAccount(Graphics2D g, dev.aether.ui.UiContext ctx, AccountStore.Account account,
                              Rect row, boolean hovered, boolean selected) {
        Shapes.fillRound(g, row.x(), row.y(), row.w(), row.h(), 13,
                Colors.withAlpha(0xFFFFFFFF, selected ? 26 : hovered ? 16 : 8));
        if (selected) {
            Shapes.strokeRound(g, row.x() + 0.5f, row.y() + 0.5f, row.w() - 1, row.h() - 1, 13, 1,
                    Colors.withAlpha(ctx.theme.accent, 130));
        }
        BufferedImage skin = account.skinUrl == null || account.skinUrl.isBlank() ? null
                : app.icons.get(account.skinUrl);
        if (skin != null) {
            g.drawImage(skin, (int) row.x() + 13, (int) row.y() + 13, 36, 36, null);
        } else {
            Shapes.fillRound(g, row.x() + 13, row.y() + 13, 36, 36, 10,
                    Colors.withAlpha(ctx.theme.accent, 50));
            Text.drawCentered(g, account.name.isBlank() ? "?" : account.name.substring(0, 1).toUpperCase(),
                    row.x() + 31, row.y() + 22, Fonts.semibold(14), ctx.theme.accent);
        }
        Text.draw(g, account.name, row.x() + 60, row.y() + 13, Fonts.semibold(11.5f), ctx.theme.text);
        String detail = account.expired() ? ctx.tr("account.expired") : ctx.tr("account.active");
        Text.draw(g, detail, row.x() + 60, row.y() + 31, Fonts.ui(9), account.expired()
                ? ctx.theme.warning : ctx.theme.success);
        if (account.id.equals(app.accounts.selected() == null ? "" : app.accounts.selected().id)) {
            Shapes.fill(g, Shapes.circle(row.right() - 16, row.y() + 16, 3), ctx.theme.accent);
        }
    }

    @Override
    public void paintContent(Graphics2D g) {
        float leftW = Math.max(300, Math.min(360, area.w() * 0.34f));
        Rect rightPanel = new Rect(area.x() + leftW + 20, area.y(), area.w() - leftW - 20, area.h());
        ctx.card(g, rightPanel);
        ctx.glow(g, new Rect(rightPanel.x(), rightPanel.y(), rightPanel.w(), 170), 0.2f);
        Text.draw(g, ctx.tr("account.microsoft"), rightPanel.x() + 22, rightPanel.y() + 22,
                Fonts.semibold(16), ctx.theme.text);
        String intro = ctx.tr("account.intro");
        float iy = rightPanel.y() + 50;
        for (String line : Modals.wrap(ctx, intro, rightPanel.w() - 44, 10)) {
            Text.draw(g, line, rightPanel.x() + 22, iy, Fonts.ui(10), ctx.theme.textSecondary);
            iy += 16;
        }
        Text.draw(g, ctx.tr("account.client_id"), rightPanel.x() + 22, rightPanel.y() + 82, Fonts.ui(9.5f),
                ctx.theme.textMuted);
        Text.draw(g, ctx.tr("account.client_id_hint"), rightPanel.x() + 22, rightPanel.y() + 152,
                Fonts.ui(9), ctx.theme.textMuted);
        Text.draw(g, ctx.tr("account.offline"), rightPanel.x() + 22, rightPanel.y() + 184, Fonts.ui(9.5f),
                ctx.theme.textMuted);
        Text.draw(g, ctx.tr("account.offline_hint"), rightPanel.x() + 22, rightPanel.y() + 254,
                Fonts.ui(9), ctx.theme.textMuted);

        AccountStore.Account selected = app.accounts.selected();
        if (selected != null) {
            float y = rightPanel.y() + 292;
            ctx.divider(g, rightPanel.x() + 22, y, rightPanel.w() - 44);
            Text.draw(g, ctx.tr("account.current"), rightPanel.x() + 22, y + 16, Fonts.ui(9.5f),
                    ctx.theme.textMuted);
            Text.draw(g, selected.name, rightPanel.x() + 22, y + 38, Fonts.semibold(18), ctx.theme.text);
            Text.draw(g, selected.id, rightPanel.x() + 22, y + 62, Fonts.mono(9), ctx.theme.textSecondary);
            String expiry = selected.expired() ? ctx.tr("account.expired")
                    : ctx.tr("account.expires", DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                    .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(selected.expiresAt)));
            Text.draw(g, expiry, rightPanel.x() + 22, y + 82, Fonts.ui(9.5f),
                    selected.expired() ? ctx.theme.warning : ctx.theme.success);
            Text.draw(g, ctx.tr("account.token_note"), rightPanel.x() + 22, y + 104, Fonts.ui(9),
                    ctx.theme.textMuted);
        } else {
            float y = rightPanel.y() + 292;
            ctx.divider(g, rightPanel.x() + 22, y, rightPanel.w() - 44);
            Text.draw(g, ctx.tr("account.none_title"), rightPanel.x() + 22, y + 18, Fonts.semibold(13),
                    ctx.theme.text);
            for (String line : Modals.wrap(ctx, ctx.tr("account.none_body"), rightPanel.w() - 44, 10)) {
                Text.draw(g, line, rightPanel.x() + 22, y + 40, Fonts.ui(10), ctx.theme.textMuted);
                y += 15;
            }
        }
        if (!flowError.isBlank()) {
            Text.draw(g, flowError, rightPanel.x() + 22, rightPanel.bottom() - 122, Fonts.ui(9.5f),
                    ctx.theme.danger);
        }
        super.paintContent(g);
    }

    private void beginSignIn() {
        String id = app.config.microsoftClientId.trim();
        if (id.isBlank()) {
            flowError = ctx.tr("account.client_id_required");
            app.toast(ctx.tr("account.client_id_required"), ctx.tr("account.client_id_hint"),
                    ToastCenter.Tone.WARNING);
            layout();
            return;
        }
        flowError = "";
        async(() -> app.auth.requestDeviceCode(id), this::showDevice, this::signInFailed);
    }

    private void showDevice(MicrosoftAuth.DeviceCode code) {
        deviceModal = new DeviceModal(code);
        shell.showModal(deviceModal);
        if (pollTimer != null) pollTimer.stop();
        int interval = Math.max(2, code.interval());
        pollTimer = new Timer(interval * 1000, event -> poll(code));
        pollTimer.setRepeats(true);
        pollTimer.start();
        poll(code);
    }

    private void poll(MicrosoftAuth.DeviceCode code) {
        if (polling) return;
        polling = true;
        String client = app.config.microsoftClientId;
        app.background(() -> app.auth.pollToken(client, code.deviceCode())).whenComplete((json, error) ->
                app.onEdt(() -> {
                    polling = false;
                    if (deviceModal == null) {
                        stopPolling();
                        return;
                    }
                    if (error != null) {
                        deviceModal.status = app.friendly(error);
                        stopPolling();
                        return;
                    }
                    if (json == null) return;
                    String access = json.get("access_token").asString("");
                    if (access.isBlank()) return;
                    stopPolling();
                    deviceModal.status = ctx.tr("account.completing");
                    String refreshToken = json.get("refresh_token").asString("");
                    app.background(() -> app.auth.complete(client, access, refreshToken))
                            .whenComplete((session, failure) -> app.onEdt(() -> {
                                if (failure != null) {
                                    deviceModal.status = app.friendly(failure);
                                    return;
                                }
                                AccountStore.Account account = app.accounts.add(session);
                                app.config.selectedAccount = account.id;
                                app.configStore.saveSoon();
                                app.simulation.state().accountName = account.name;
                                shell.closeModal();
                                deviceModal = null;
                                app.toast(ctx.tr("account.signed_in", account.name), null,
                                        ToastCenter.Tone.SUCCESS);
                                layout();
                            }));
                }));
    }

    private void stopPolling() {
        if (pollTimer != null) pollTimer.stop();
    }

    private void signInFailed(Throwable error) {
        flowError = app.friendly(error);
        layout();
        app.toast(ctx.tr("account.sign_in_failed"), flowError, ToastCenter.Tone.ERROR);
    }

    private void refresh(AccountStore.Account account) {
        if (account == null) return;
        if (app.config.microsoftClientId.isBlank()) {
            app.toast(ctx.tr("account.client_id_required"), null, ToastCenter.Tone.WARNING);
            return;
        }
        async(() -> app.auth.refresh(app.config.microsoftClientId, account.refreshToken),
                session -> {
                    app.accounts.add(session);
                    app.toastKey("account.refreshed", null, ToastCenter.Tone.SUCCESS);
                    layout();
                }, this::notifyError);
    }

    private void signOut(AccountStore.Account account) {
        if (account == null) return;
        shell.showModal(Modals.confirm(ctx, "account.sign_out", "account.sign_out_confirm",
                "account.sign_out", true, () -> {
                    app.accounts.remove(account.id);
                    app.config.selectedAccount = app.accounts.selected() == null ? ""
                            : app.accounts.selected().id;
                    app.configStore.saveSoon();
                    app.simulation.state().accountName = app.config.offlineName;
                    layout();
                    app.toastKey("account.signed_out", null, ToastCenter.Tone.INFO);
                }));
    }

    private final class DeviceModal extends Modal {
        private final MicrosoftAuth.DeviceCode code;
        private final TextButton open;
        private final TextButton copy;
        private final TextButton cancel;
        private String status = "";

        DeviceModal(MicrosoftAuth.DeviceCode code) {
            super("account.sign_in_title");
            this.code = code;
            this.status = app.loc.tr("account.waiting");
            open = new TextButton("account.open_browser", TextButton.Variant.PRIMARY,
                    () -> app.openUrl(code.verificationUri())).minWidth(150);
            copy = new TextButton("account.copy_code", TextButton.Variant.SECONDARY, () -> {
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(
                        new StringSelection(code.userCode()), null);
                app.toastKey("account.code_copied", null, ToastCenter.Tone.SUCCESS);
            });
            cancel = new TextButton("common.cancel", () -> {
                stopPolling();
                deviceModal = null;
                requestClose();
            });
            add(open, copy, cancel);
        }

        @Override
        public void requestClose() {
            stopPolling();
            deviceModal = null;
            super.requestClose();
        }

        @Override
        protected float preferredWidth() {
            return 520;
        }

        @Override
        protected float preferredHeight() {
            return 330;
        }

        @Override
        protected void layoutContent(Rect content) {
            copy.bounds = new Rect(content.x(), content.y() + 130, 140, 36);
            open.bounds = new Rect(content.x() + 150, content.y() + 130, 160, 36);
            cancel.bounds = new Rect(content.right() - 100, content.bottom() - 36, 100, 36);
        }

        @Override
        protected void paintContent(Graphics2D g, dev.aether.ui.UiContext ctx, Rect content) {
            String instruction = ctx.tr("account.device_instructions", code.verificationUri());
            float y = content.y() + 4;
            for (String line : Modals.wrap(ctx, instruction, content.w(), 10.5f)) {
                ctx.text(g, line, content.x(), y, 10.5f, ctx.theme.textSecondary);
                y += 16;
            }
            Rect codeBox = new Rect(content.centerX() - 100, content.y() + 52, 200, 62);
            ctx.inset(g, codeBox, 12, 1f);
            Text.drawCentered(g, code.userCode(), codeBox.centerX(), codeBox.y() + 18, Fonts.mono(26),
                    ctx.theme.accent);
            ctx.text(g, status, content.x(), content.y() + 180, 10, status.contains("failed")
                    || status.toLowerCase(java.util.Locale.ROOT).contains("error")
                    ? ctx.theme.danger : ctx.theme.textMuted);
            spinnerAt(g, content.x(), content.y() + 196, 16);
            ctx.text(g, ctx.tr("account.never_password"), content.x(), content.y() + 198, 9,
                    ctx.theme.textMuted);
        }
    }
}
