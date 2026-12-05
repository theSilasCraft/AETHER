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
import dev.aether.launcher.AetherApp;
import dev.aether.render.Colors;
import dev.aether.render.Fonts;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;
import dev.aether.render.Text;
import dev.aether.ui.Modal;
import dev.aether.ui.Modals;
import dev.aether.ui.ScrollList;
import dev.aether.ui.TextButton;
import dev.aether.ui.TextInput;
import dev.aether.ui.ToastCenter;

/**
 * Direct Microsoft sign-in with no setup: the public launcher client ID is built in and
 * resolved automatically, the browser opens on the click and the code is copied for the user.
 * Multiple accounts, session refresh and offline profiles remain available.
 */
public final class AccountScreen extends LauncherScreen {

    private ScrollList<AccountStore.Account> accounts;
    private TextButton signIn;
    private TextButton refresh;
    private TextButton remove;
    private TextInput offlineName;
    private TextButton saveOffline;
    private DeviceModal deviceModal;
    private Timer pollTimer;
    private volatile boolean polling;
    private String flowError = "";
    private String activeClientId = "";
    private long flowId;
    private int pollInterval = 5;
    private Rect right = Rect.EMPTY;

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
        Rect listRect = new Rect(area.x(), area.y() + 44, leftW, area.h() - 44);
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

        Rect right = new Rect(area.x() + leftW + 20, area.y(), area.w() - leftW - 20, area.h());
        float x = right.x() + 22;
        float width = right.w() - 44;
        signIn = new TextButton(all.isEmpty() ? "account.sign_in" : "account.add",
                TextButton.Variant.PRIMARY, this::beginSignIn).icon("globe").minWidth(210);
        signIn.bounds = new Rect(x, right.y() + 112, Math.min(250, width), 40);
        add(signIn);

        float offlineY = right.bottom() - 140;
        offlineName = new TextInput(app.config.offlineName, "account.offline_name", value -> {
        }).maxLength(16);
        offlineName.bounds = new Rect(x, offlineY + 66, Math.max(120, width - 106), 36);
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
        saveOffline.bounds = new Rect(right.right() - 22 - 96, offlineY + 66, 96, 36);
        add(saveOffline);

        AccountStore.Account selected = app.accounts.selected();
        float statusY = right.y() + 205;
        refresh = new TextButton("account.refresh", TextButton.Variant.SECONDARY,
                () -> refresh(selected));
        refresh.bounds = new Rect(x, statusY + 146, 140, 34);
        refresh.visible = selected != null;
        add(refresh);
        remove = new TextButton("account.sign_out", TextButton.Variant.DANGER,
                () -> signOut(selected));
        remove.bounds = new Rect(x + 150, statusY + 146, 140, 34);
        remove.visible = selected != null;
        add(remove);
        this.right = right;
    }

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
        if (right.w() <= 0) return;
        ctx.card(g, right);
        ctx.glow(g, new Rect(right.x(), right.y(), right.w(), 190), 0.2f);
        Text.draw(g, ctx.tr("account.microsoft"), right.x() + 22, right.y() + 22,
                Fonts.semibold(16), ctx.theme.text);

        String source = ctx.tr(app.usesBuiltInMicrosoftClientId()
                ? "account.client_id_built_in" : "account.client_id_custom");
        float sourceWidth = Math.min(right.w() - 260, ctx.width(source, 9) + 20);
        if (sourceWidth > 0) {
            float sourceX = right.right() - 22 - sourceWidth;
            Shapes.fillRound(g, sourceX, right.y() + 15, sourceWidth, 20, 10,
                    Colors.withAlpha(ctx.theme.accent, 22));
            Text.draw(g, source, sourceX + 10, right.y() + 21, Fonts.ui(9), ctx.theme.accent);
        }

        float introY = right.y() + 50;
        String intro = ctx.tr(app.usesBuiltInMicrosoftClientId()
                ? "account.intro" : "account.intro_custom");
        for (String line : Modals.wrap(ctx, intro, right.w() - 44, 10)) {
            Text.draw(g, line, right.x() + 22, introY, Fonts.ui(10), ctx.theme.textSecondary);
            introY += 16;
        }

        String caption = flowError.isBlank()
                ? ctx.tr(app.usesBuiltInMicrosoftClientId()
                        ? "account.auto_client_note" : "account.custom_client_note")
                : flowError;
        int captionColour = flowError.isBlank() ? ctx.theme.textMuted : ctx.theme.danger;
        float captionY = right.y() + 164;
        for (String line : Modals.wrap(ctx, caption, right.w() - 44, 9)) {
            Text.draw(g, line, right.x() + 22, captionY, Fonts.ui(9), captionColour);
            captionY += 14;
        }
        if (loading) {
            spinnerAt(g, signIn.bounds.right() + 16, right.y() + 124, 16);
        }

        float statusY = right.y() + 205;
        ctx.divider(g, right.x() + 22, statusY, right.w() - 44);
        AccountStore.Account selected = app.accounts.selected();
        if (selected != null) {
            Text.draw(g, ctx.tr("account.current"), right.x() + 22, statusY + 18, Fonts.ui(9.5f),
                    ctx.theme.textMuted);
            Text.draw(g, selected.name, right.x() + 22, statusY + 42, Fonts.semibold(18),
                    ctx.theme.text);
            Text.draw(g, selected.id, right.x() + 22, statusY + 66, Fonts.mono(9),
                    ctx.theme.textSecondary);
            String expiry = selected.expired() ? ctx.tr("account.expired")
                    : ctx.tr("account.expires", DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                    .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(selected.expiresAt)));
            Text.draw(g, expiry, right.x() + 22, statusY + 86, Fonts.ui(9.5f),
                    selected.expired() ? ctx.theme.warning : ctx.theme.success);
            float noteY = statusY + 106;
            for (String line : Modals.wrap(ctx, ctx.tr("account.token_note"), right.w() - 44, 9)) {
                Text.draw(g, line, right.x() + 22, noteY, Fonts.ui(9), ctx.theme.textMuted);
                noteY += 14;
            }
        } else {
            Text.draw(g, ctx.tr("account.none_title"), right.x() + 22, statusY + 20,
                    Fonts.semibold(13), ctx.theme.text);
            float bodyY = statusY + 42;
            for (String line : Modals.wrap(ctx, ctx.tr("account.none_body"), right.w() - 44, 10)) {
                Text.draw(g, line, right.x() + 22, bodyY, Fonts.ui(10), ctx.theme.textMuted);
                bodyY += 16;
            }
        }

        float offlineY = right.bottom() - 140;
        ctx.divider(g, right.x() + 22, offlineY, right.w() - 44);
        Text.draw(g, ctx.tr("account.offline"), right.x() + 22, offlineY + 18, Fonts.semibold(12),
                ctx.theme.text);
        float hintY = offlineY + 36;
        for (String line : Modals.wrap(ctx, ctx.tr("account.offline_hint"), right.w() - 44, 8.5f)) {
            Text.draw(g, line, right.x() + 22, hintY, Fonts.ui(8.5f), ctx.theme.textMuted);
            hintY += 13;
        }
        Text.draw(g, ctx.tr("account.never_password"), right.x() + 22, right.bottom() - 22,
                Fonts.ui(8.5f), ctx.theme.textMuted);
        super.paintContent(g);
    }

    private void beginSignIn() {
        if (loading) return;
        long flow = ++flowId;
        flowError = "";
        activeClientId = app.microsoftClientId();
        if (!MicrosoftAuth.isValidClientId(activeClientId)) {
            flowError = ctx.tr("account.client_id_invalid");
            app.toast(flowError, ctx.tr("account.client_id_hint"), ToastCenter.Tone.WARNING);
            layout();
            return;
        }
        async(() -> app.auth.requestDeviceCode(activeClientId),
                code -> showDevice(code, flow), error -> signInFailed(error, flow));
    }

    private void showDevice(MicrosoftAuth.DeviceCode code, long flow) {
        if (flow != flowId) return;
        boolean copied = copyCode(code.userCode());
        boolean opened = app.openUrl(code.verificationUrl());
        String status;
        if (opened) {
            status = ctx.tr(copied ? "account.browser_opened" : "account.browser_opened_no_copy");
        } else {
            status = ctx.tr(copied ? "account.code_copied_manual" : "account.waiting");
        }
        deviceModal = new DeviceModal(code, status);
        shell.showModal(deviceModal);
        pollInterval = Math.max(2, code.interval());
        startPollTimer(code, flow);
        poll(code, flow);
    }

    private void startPollTimer(MicrosoftAuth.DeviceCode code, long flow) {
        if (pollTimer != null) pollTimer.stop();
        pollTimer = new Timer(pollInterval * 1000, event -> poll(code, flow));
        pollTimer.setRepeats(true);
        pollTimer.start();
    }

    private void poll(MicrosoftAuth.DeviceCode code, long flow) {
        if (polling) return;
        polling = true;
        String client = activeClientId;
        app.background(() -> app.auth.pollToken(client, code.deviceCode())).whenComplete((json, error) ->
                app.onEdt(() -> {
                    polling = false;
                    if (flow != flowId || deviceModal == null) {
                        stopPolling();
                        return;
                    }
                    if (error != null) {
                        Throwable cause = error.getCause() == null ? error : error.getCause();
                        if (cause instanceof MicrosoftAuth.AuthException auth
                                && "slow_down".equals(auth.code())) {
                            pollInterval = Math.min(60, pollInterval + 5);
                            startPollTimer(code, flow);
                            return;
                        }
                        deviceModal.setStatus(app.friendly(cause), true);
                        stopPolling();
                        return;
                    }
                    if (json == null) return;
                    String access = json.get("access_token").asString("");
                    if (access.isBlank()) return;
                    stopPolling();
                    deviceModal.setStatus(ctx.tr("account.completing"), false);
                    String refreshToken = json.get("refresh_token").asString("");
                    app.background(() -> app.auth.complete(client, access, refreshToken))
                            .whenComplete((session, failure) -> app.onEdt(() -> {
                                if (flow != flowId || deviceModal == null) return;
                                if (failure != null) {
                                    Throwable cause = failure.getCause() == null ? failure : failure.getCause();
                                    deviceModal.setStatus(app.friendly(cause), true);
                                    return;
                                }
                                AccountStore.Account account = app.accounts.add(session);
                                app.config.selectedAccount = account.id;
                                app.configStore.saveSoon();
                                app.simulation.state().accountName = account.name;
                                shell.closeModal();
                                deviceModal = null;
                                flowError = "";
                                app.toast(ctx.tr("account.signed_in", account.name), null,
                                        ToastCenter.Tone.SUCCESS);
                                layout();
                            }));
                }));
    }

    private boolean copyCode(String code) {
        if (code == null || code.isBlank()) return false;
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(code), null);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void stopPolling() {
        if (pollTimer != null) pollTimer.stop();
    }

    private void signInFailed(Throwable error, long flow) {
        if (flow != flowId) return;
        flowError = app.friendly(error);
        layout();
        app.toast(ctx.tr("account.sign_in_failed"), flowError, ToastCenter.Tone.ERROR);
    }

    private void refresh(AccountStore.Account account) {
        if (account == null) return;
        String clientId = account.effectiveClientId(app.microsoftClientId());
        async(() -> app.auth.refresh(clientId, account.refreshToken), session -> {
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
        private boolean statusError;

        DeviceModal(MicrosoftAuth.DeviceCode code, String status) {
            super("account.sign_in_title");
            this.code = code;
            this.status = status;
            open = new TextButton("account.open_browser", TextButton.Variant.PRIMARY,
                    () -> app.openUrl(code.verificationUrl())).minWidth(150);
            copy = new TextButton("account.copy_code", TextButton.Variant.SECONDARY, () -> {
                if (copyCode(code.userCode())) {
                    app.toastKey("account.code_copied", null, ToastCenter.Tone.SUCCESS);
                }
            });
            cancel = new TextButton("common.cancel", () -> {
                stopPolling();
                deviceModal = null;
                requestClose();
            });
            add(open, copy, cancel);
        }

        void setStatus(String text, boolean error) {
            this.status = text;
            this.statusError = error;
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
            String instruction = ctx.tr("account.device_instructions");
            float y = content.y() + 4;
            for (String line : Modals.wrap(ctx, instruction, content.w(), 10.5f)) {
                ctx.text(g, line, content.x(), y, 10.5f, ctx.theme.textSecondary);
                y += 16;
            }
            Rect codeBox = new Rect(content.centerX() - 100, content.y() + 52, 200, 62);
            ctx.inset(g, codeBox, 12, 1f);
            Text.drawCentered(g, code.userCode(), codeBox.centerX(), codeBox.y() + 18, Fonts.mono(26),
                    ctx.theme.accent);
            float statusY = content.y() + 182;
            if (!statusError) spinnerAt(g, content.x(), statusY, 16);
            int statusColour = statusError ? ctx.theme.danger : ctx.theme.textMuted;
            float statusTextY = statusY + 2;
            int drawn = 0;
            for (String line : Modals.wrap(ctx, status, content.w() - 26, 9.5f)) {
                if (drawn++ >= 2) break;
                ctx.text(g, line, content.x() + 24, statusTextY, 9.5f, statusColour);
                statusTextY += 14;
            }
        }
    }
}
