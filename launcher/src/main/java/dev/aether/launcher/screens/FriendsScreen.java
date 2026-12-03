package dev.aether.launcher.screens;

import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;

import dev.aether.friends.Friend;
import dev.aether.friends.FriendRequest;
import dev.aether.friends.FriendsApi;
import dev.aether.launcher.AetherApp;
import dev.aether.render.Colors;
import dev.aether.render.Fonts;
import dev.aether.render.Icons;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;
import dev.aether.render.Text;
import dev.aether.social.SocialService;
import dev.aether.ui.Dropdown;
import dev.aether.ui.Modals;
import dev.aether.ui.ScrollList;
import dev.aether.ui.TabBar;
import dev.aether.ui.TextButton;
import dev.aether.ui.TextInput;
import dev.aether.ui.ToastCenter;
import dev.aether.ui.Toggle;

/** Local-first friends, request and privacy management with optional authenticated sync. */
public final class FriendsScreen extends LauncherScreen {

    private enum Mode { FRIENDS, REQUESTS, SETTINGS }

    private Mode mode = Mode.FRIENDS;
    private String query = "";
    private String groupFilter = "";
    private String selectedFriendId;
    private FriendRequest selectedRequest;
    private List<Friend> friends = List.of();
    private List<FriendRequest> requests = List.of();
    private ScrollList<Friend> friendList;
    private ScrollList<FriendRequest> requestList;
    private Rect detail = Rect.EMPTY;
    private TextInput backendUrl;
    private TextInput backendToken;

    public FriendsScreen(AetherApp app) {
        super(app);
    }

    @Override
    public String id() {
        return "friends";
    }

    @Override
    public String titleKey() {
        return "friends.title";
    }

    @Override
    public String subtitleKey() {
        return "friends.subtitle";
    }

    @Override
    public String icon() {
        return "users";
    }

    @Override
    public String searchPlaceholderKey() {
        return "friends.search";
    }

    @Override
    public void onShow() {
        friends = app.friends.all();
        requests = app.friends.requests();
        layout();
    }

    @Override
    public void onSearch(String text) {
        query = text == null ? "" : text.trim();
        refreshLists();
        layout();
    }

    private void refreshLists() {
        List<Friend> all = app.friends.search(query);
        if (!groupFilter.isBlank()) {
            all = all.stream().filter(f -> f.group.equals(groupFilter)).toList();
        }
        friends = all;
        requests = app.friends.requests();
    }

    private Friend selectedFriend() {
        return selectedFriendId == null ? null : app.friends.find(selectedFriendId).orElse(null);
    }

    @Override
    public void layout() {
        clearWidgets();
        TabBar tabs = new TabBar(List.of(new TabBar.Tab("friends", "friends.tab.friends"),
                new TabBar.Tab("requests", "friends.tab.requests"),
                new TabBar.Tab("settings", "friends.tab.settings")),
                mode.name().toLowerCase(java.util.Locale.ROOT));
        tabs.bounds = new Rect(area.x(), area.y(), 360, 32);
        tabs.onSelect(id -> {
            mode = switch (id) {
                case "requests" -> Mode.REQUESTS;
                case "settings" -> Mode.SETTINGS;
                default -> Mode.FRIENDS;
            };
            layout();
        });
        add(tabs);

        if (mode == Mode.SETTINGS) {
            buildSettings();
            return;
        }
        float listW = Math.max(330, Math.min(390, area.w() * 0.36f));
        float top = area.y() + 44;
        detail = new Rect(area.x() + listW + 16, top, area.w() - listW - 16, area.bottom() - top);
        if (mode == Mode.FRIENDS) buildFriends(listW, top);
        else buildRequests(listW, top);
    }

    private void buildFriends(float listW, float top) {
        refreshLists();
        List<Dropdown.Option> groups = new ArrayList<>();
        groups.add(new Dropdown.Option("", ctx.tr("friends.all_groups")));
        for (String group : app.friends.groups()) {
            groups.add(new Dropdown.Option(group, group));
        }
        Dropdown group = new Dropdown(host(), () -> groupFilter, value -> {
            groupFilter = value;
            refreshLists();
            layout();
        }, "friends.group").options(groups);
        group.bounds = new Rect(area.x(), area.y() + 40, 150, 30);
        add(group);
        TextButton add = new TextButton("friends.add", TextButton.Variant.PRIMARY, this::addFriend)
                .icon("plus").fontSize(10.5f);
        add.bounds = new Rect(area.x() + 158, area.y() + 40, 118, 30);
        add(add);
        TextButton sync = new TextButton("friends.sync", TextButton.Variant.GHOST, this::sync).icon("refresh")
                .fontSize(10.5f);
        sync.bounds = new Rect(area.x() + 284, area.y() + 40, 100, 30);
        add(sync);
        friendList = new ScrollList<>(60, this::paintFriend).items(friends).gap(5).onClick(friend -> {
            selectedFriendId = friend.id;
            layout();
        });
        friendList.bounds = new Rect(area.x(), top + 34, listW, area.bottom() - top - 34);
        add(friendList);
        for (int i = 0; i < friends.size(); i++) {
            if (friends.get(i).id.equals(selectedFriendId)) friendList.select(i);
        }
        buildFriendActions();
    }

    private void buildFriendActions() {
        Friend friend = selectedFriend();
        if (friend == null) return;
        TextButton message = new TextButton("friends.message", TextButton.Variant.SECONDARY, () -> message(friend))
                .icon("users").fontSize(10.5f);
        message.bounds = new Rect(detail.x() + 20, detail.bottom() - 52, 130, 36);
        message.enabled = app.social.available();
        add(message);
        TextButton favourite = new TextButton(friend.favourite ? "friends.unfavourite" : "friends.favourite",
                TextButton.Variant.GHOST, () -> {
                    app.friends.toggleFavourite(friend);
                    refreshLists();
                    layout();
                }).icon("star").fontSize(10);
        favourite.bounds = new Rect(detail.x() + 158, detail.bottom() - 52, 130, 36);
        add(favourite);
        TextButton block = new TextButton(friend.blocked ? "friends.unblock" : "friends.block",
                TextButton.Variant.GHOST, () -> {
                    boolean blocked = !friend.blocked;
                    app.friends.setBlocked(friend, blocked);
                    if (app.friendsApi.configured()) {
                        app.background(() -> {
                            app.friendsApi.block(friend.id, blocked);
                            return true;
                        }).whenComplete((ok, error) -> app.onEdt(() -> {
                            if (error != null) {
                                app.friends.setBlocked(friend, !blocked);
                                app.toast(ctx.tr("friends.sync_failed"), app.friendly(error),
                                        ToastCenter.Tone.ERROR);
                            }
                            refreshLists();
                            layout();
                        }));
                    }
                    refreshLists();
                    layout();
                }).icon("shield").fontSize(10);
        block.bounds = new Rect(detail.x() + 296, detail.bottom() - 52, 120, 36);
        add(block);
        TextButton remove = new TextButton("friends.remove", TextButton.Variant.DANGER, () -> {
            shell.showModal(Modals.confirm(ctx, "friends.remove", "friends.remove_confirm", "friends.remove",
                    true, () -> {
                        Runnable localRemove = () -> {
                            app.friends.remove(friend.id);
                            selectedFriendId = null;
                            refreshLists();
                            layout();
                        };
                        if (!app.friendsApi.configured()) {
                            localRemove.run();
                            return;
                        }
                        app.background(() -> {
                            app.friendsApi.remove(friend.id);
                            return true;
                        }).whenComplete((ok, error) -> app.onEdt(() -> {
                            if (error != null) {
                                app.toast(ctx.tr("friends.sync_failed"), app.friendly(error),
                                        ToastCenter.Tone.ERROR);
                                return;
                            }
                            localRemove.run();
                        }));
                    }));
        }).icon("trash");
        float rw = remove.preferredWidth(ctx);
        remove.bounds = new Rect(detail.right() - 20 - rw, detail.bottom() - 52, rw, 36);
        add(remove);
        TextButton group = new TextButton("friends.change_group", TextButton.Variant.GHOST, () ->
                shell.showModal(Modals.prompt(ctx, "friends.change_group", "friends.group_name",
                        "friends.group_hint", friend.group, "common.apply", name -> {
                            app.friends.setGroup(friend, name);
                            refreshLists();
                            layout();
                        }))).icon("users").fontSize(9.5f);
        group.bounds = new Rect(detail.x() + 20, detail.bottom() - 96, 130, 30);
        add(group);
        TextButton report = new TextButton("friends.report", TextButton.Variant.GHOST,
                () -> report(friend)).fontSize(9.5f);
        report.bounds = new Rect(detail.right() - 20 - rw - 100, detail.bottom() - 96, 96, 30);
        report.enabled = app.social.available();
        add(report);
    }

    private void buildRequests(float listW, float top) {
        TextButton add = new TextButton("friends.request", TextButton.Variant.SECONDARY, this::sendRequest)
                .icon("plus").fontSize(10.5f);
        add.bounds = new Rect(area.x(), area.y() + 40, 140, 30);
        add(add);
        TextButton sync = new TextButton("friends.sync", TextButton.Variant.GHOST, this::sync).icon("refresh")
                .fontSize(10.5f);
        sync.bounds = new Rect(area.x() + 148, area.y() + 40, 100, 30);
        add(sync);
        requestList = new ScrollList<>(58, this::paintRequest).items(requests).gap(5).onClick(request -> {
            selectedRequest = request;
            layout();
        });
        requestList.bounds = new Rect(area.x(), top + 34, listW, area.bottom() - top - 34);
        add(requestList);
        if (selectedRequest != null && selectedRequest.pending()) {
            TextButton accept = new TextButton("friends.accept", TextButton.Variant.PRIMARY,
                    () -> answer(selectedRequest, true)).icon("check");
            accept.bounds = new Rect(detail.x() + 20, detail.bottom() - 52, 120, 36);
            add(accept);
            TextButton reject = new TextButton("friends.reject", TextButton.Variant.DANGER,
                    () -> answer(selectedRequest, false));
            reject.bounds = new Rect(detail.x() + 148, detail.bottom() - 52, 120, 36);
            add(reject);
        }
    }

    private void buildSettings() {
        detail = new Rect(area.x(), area.y() + 44, area.w(), area.bottom() - area.y() - 44);
        float y = detail.y() + 60;
        backendUrl = new TextInput(app.config.friendBackendUrl, "friends.backend_url", value -> {
        }).maxLength(300);
        backendUrl.bounds = new Rect(detail.x() + 20, y, detail.w() - 200, 38);
        add(backendUrl);
        backendToken = new TextInput(app.config.friendBackendToken, "friends.backend_token", value -> {
        }).maxLength(600).masked();
        backendToken.bounds = new Rect(detail.x() + 20, y + 80, detail.w() - 200, 38);
        add(backendToken);
        TextButton save = new TextButton("common.save", TextButton.Variant.PRIMARY, () -> {
            app.config.friendBackendUrl = backendUrl.value().trim();
            app.config.friendBackendToken = backendToken.value().trim();
            app.configStore.saveSoon();
            app.toastKey("toast.saved", null, ToastCenter.Tone.SUCCESS);
            layout();
        });
        save.bounds = new Rect(detail.right() - 150, y + 80, 120, 38);
        add(save);
        Toggle share = new Toggle(() -> app.friends.shareStatus, value -> {
            app.friends.shareStatus = value;
            app.friends.save();
            app.config.friendPrivacyStatus = value;
            app.configStore.saveSoon();
            if (app.friendsApi.configured()) app.background(() -> {
                app.friendsApi.updatePrivacy(value, app.friends.allowRequests);
                return true;
            });
        }).label("friends.share_status");
        share.bounds = new Rect(detail.x() + 20, y + 168, 280, 26);
        add(share);
        Toggle requestsToggle = new Toggle(() -> app.friends.allowRequests, value -> {
            app.friends.allowRequests = value;
            app.friends.save();
            app.config.friendAllowRequests = value;
            app.configStore.saveSoon();
        }).label("friends.allow_requests");
        requestsToggle.bounds = new Rect(detail.x() + 20, y + 204, 280, 26);
        add(requestsToggle);
        Toggle notify = new Toggle(() -> app.friends.notifyRequests, value -> {
            app.friends.notifyRequests = value;
            app.friends.save();
        }).label("friends.notify_requests");
        notify.bounds = new Rect(detail.x() + 20, y + 240, 280, 26);
        add(notify);
    }

    private void paintFriend(Graphics2D g, dev.aether.ui.UiContext ctx, Friend friend, Rect row,
                             boolean hovered, boolean selected) {
        Shapes.fillRound(g, row.x(), row.y(), row.w(), row.h(), 12,
                Colors.withAlpha(0xFFFFFFFF, selected ? 26 : hovered ? 15 : 6));
        if (selected) {
            Shapes.strokeRound(g, row.x() + 0.5f, row.y() + 0.5f, row.w() - 1, row.h() - 1, 12, 1,
                    Colors.withAlpha(ctx.theme.accent, 120));
        }
        Shapes.fillRound(g, row.x() + 12, row.y() + 12, 34, 34, 17,
                Colors.withAlpha(friend.favourite ? ctx.theme.accent : ctx.theme.info, 42));
        Text.drawCentered(g, friend.initial(), row.x() + 29, row.y() + 20, Fonts.semibold(12),
                friend.favourite ? ctx.theme.accent : ctx.theme.info);
        Text.draw(g, friend.name, row.x() + 56, row.y() + 12, Fonts.semibold(11), ctx.theme.text);
        String status = friend.blocked ? ctx.tr("friends.blocked")
                : "online".equals(friend.status) ? ctx.tr("friends.online")
                : friend.synced ? ctx.tr("friends.offline") : ctx.tr("friends.local_only");
        Text.draw(g, status + " · " + friend.group, row.x() + 56, row.y() + 30, Fonts.ui(8.5f),
                friend.blocked ? ctx.theme.danger : "online".equals(friend.status) ? ctx.theme.success
                        : ctx.theme.textMuted);
        Shapes.fill(g, Shapes.circle(row.right() - 16, row.y() + 16, 3),
                "online".equals(friend.status) ? ctx.theme.success : ctx.theme.textMuted);
    }

    private void paintRequest(Graphics2D g, dev.aether.ui.UiContext ctx, FriendRequest request, Rect row,
                              boolean hovered, boolean selected) {
        Shapes.fillRound(g, row.x(), row.y(), row.w(), row.h(), 12,
                Colors.withAlpha(0xFFFFFFFF, selected ? 24 : hovered ? 14 : 6));
        Icons.draw(g, request.incoming() ? "download" : "upload", row.x() + 12, row.y() + 12, 16,
                request.incoming() ? ctx.theme.success : ctx.theme.info, 1.5f);
        Text.draw(g, request.name, row.x() + 38, row.y() + 10, Fonts.semibold(10.5f), ctx.theme.text);
        Text.draw(g, (request.incoming() ? ctx.tr("friends.incoming") : ctx.tr("friends.outgoing"))
                + (request.message.isBlank() ? "" : " · " + request.message),
                row.x() + 38, row.y() + 27, Fonts.ui(8.5f), ctx.theme.textMuted);
        if (!request.pending()) {
            Text.draw(g, ctx.tr("friends." + request.status), row.right() - 74, row.y() + 16,
                    Fonts.ui(8.5f), ctx.theme.textSecondary);
        }
    }

    @Override
    public void paintContent(Graphics2D g) {
        ctx.card(g, detail);
        if (mode == Mode.SETTINGS) {
            paintSettings(g);
        } else if (mode == Mode.REQUESTS) {
            paintRequestDetail(g);
        } else {
            paintFriendDetail(g);
        }
        super.paintContent(g);
    }

    private void paintFriendDetail(Graphics2D g) {
        Friend friend = selectedFriend();
        if (friend == null) {
            emptyState(g, detail, "users", "friends.empty_title", "friends.empty_body");
            return;
        }
        Shapes.fillRound(g, detail.x() + 20, detail.y() + 22, 66, 66, 22,
                Colors.withAlpha(ctx.theme.accent, 46));
        Text.drawCentered(g, friend.initial(), detail.x() + 53, detail.y() + 43, Fonts.semibold(26),
                ctx.theme.accent);
        Text.draw(g, friend.name, detail.x() + 102, detail.y() + 30, Fonts.semibold(20), ctx.theme.text);
        Text.draw(g, "online".equals(friend.status) ? ctx.tr("friends.online") : ctx.tr("friends.offline"),
                detail.x() + 102, detail.y() + 54, Fonts.ui(9.5f),
                "online".equals(friend.status) ? ctx.theme.success : ctx.theme.textMuted);
        pill(g, friend.group, detail.x() + 102, detail.y() + 68, ctx.theme.info);
        if (friend.blocked) pill(g, ctx.tr("friends.blocked"), detail.x() + 220, detail.y() + 68,
                ctx.theme.danger);
        Text.draw(g, friend.uuid.isBlank() ? ctx.tr("friends.local_uuid") : friend.uuid, detail.x() + 20,
                detail.y() + 118, Fonts.mono(8.5f), ctx.theme.textMuted);
        Text.draw(g, ctx.tr("friends.note"), detail.x() + 20, detail.y() + 146, Fonts.ui(9),
                ctx.theme.textMuted);
        float y = detail.y() + 166;
        for (String line : Modals.wrap(ctx, friend.note.isBlank() ? ctx.tr("friends.no_note") : friend.note,
                detail.w() - 40, 10)) {
            Text.draw(g, line, detail.x() + 20, y, Fonts.ui(10), ctx.theme.textSecondary);
            y += 16;
        }
        if (!app.social.available()) {
            Text.draw(g, ctx.tr("friends.backend_required"), detail.x() + 20, detail.y() + 238,
                    Fonts.ui(9), ctx.theme.warning);
            for (String line : Modals.wrap(ctx, ctx.tr("friends.backend_required_body"),
                    detail.w() - 40, 9.5f)) {
                Text.draw(g, line, detail.x() + 20, detail.y() + 258, Fonts.ui(9.5f), ctx.theme.textMuted);
                y += 15;
            }
        }
        Text.draw(g, ctx.tr("friends.local_note"), detail.x() + 20, detail.bottom() - 118,
                Fonts.ui(8.5f), ctx.theme.textMuted);
    }

    private void paintRequestDetail(Graphics2D g) {
        if (selectedRequest == null) {
            emptyState(g, detail, "users", "friends.requests_empty_title", "friends.requests_empty_body");
            return;
        }
        Text.draw(g, selectedRequest.name, detail.x() + 20, detail.y() + 32, Fonts.semibold(18),
                ctx.theme.text);
        Text.draw(g, ctx.tr(selectedRequest.incoming() ? "friends.incoming" : "friends.outgoing"),
                detail.x() + 20, detail.y() + 56, Fonts.ui(9.5f), ctx.theme.textSecondary);
        float y = detail.y() + 86;
        for (String line : Modals.wrap(ctx, selectedRequest.message.isBlank()
                ? ctx.tr("friends.no_message") : selectedRequest.message, detail.w() - 40, 10.5f)) {
            Text.draw(g, line, detail.x() + 20, y, Fonts.ui(10.5f), ctx.theme.textSecondary);
            y += 17;
        }
    }

    private void paintSettings(Graphics2D g) {
        Text.draw(g, ctx.tr("friends.backend"), detail.x() + 20, detail.y() + 24, Fonts.semibold(15),
                ctx.theme.text);
        for (String line : Modals.wrap(ctx, ctx.tr("friends.backend_body"), detail.w() - 40, 10)) {
            // text is painted below the fields to keep the layout calm
        }
        Text.draw(g, ctx.tr("friends.backend_url"), detail.x() + 20, detail.y() + 46, Fonts.ui(9),
                ctx.theme.textMuted);
        Text.draw(g, ctx.tr("friends.backend_token"), detail.x() + 20, detail.y() + 126, Fonts.ui(9),
                ctx.theme.textMuted);
        Text.draw(g, ctx.tr("friends.backend_status", app.friendsApi.configured()
                        ? ctx.tr("friends.configured") : ctx.tr("friends.not_configured")),
                detail.x() + 20, detail.y() + 186, Fonts.ui(9.5f),
                app.friendsApi.configured() ? ctx.theme.success : ctx.theme.warning);
        float y = detail.y() + 300;
        for (String line : Modals.wrap(ctx, ctx.tr("friends.backend_body"), detail.w() - 40, 9.5f)) {
            Text.draw(g, line, detail.x() + 20, y, Fonts.ui(9.5f), ctx.theme.textMuted);
            y += 15;
        }
        Text.draw(g, ctx.tr("friends.privacy"), detail.x() + 20, detail.y() + 154, Fonts.semibold(11),
                ctx.theme.textSecondary);
    }

    private void addFriend() {
        shell.showModal(Modals.prompt(ctx, "friends.add", "friends.name", "friends.name_hint", "", "friends.add",
                name -> {
                    try {
                        app.friends.add(name, "", "friends", "");
                        selectedFriendId = null;
                        onShow();
                        app.toastKey("toast.friend_added", null, ToastCenter.Tone.SUCCESS);
                    } catch (RuntimeException e) {
                        app.toast(ctx.tr("common.error"), app.friendly(e), ToastCenter.Tone.ERROR);
                    }
                }));
    }

    /** Sends a request through the backend first; local state changes only after success. */
    private void sendRequest() {
        shell.showModal(Modals.prompt(ctx, "friends.request", "friends.name", "friends.name_hint", "",
                "friends.send", name -> {
                    if (!app.friendsApi.configured()) {
                        app.toast(ctx.tr("friends.backend_required"),
                                ctx.tr("friends.backend_required_body"), ToastCenter.Tone.WARNING);
                        return;
                    }
                    app.background(() -> {
                        app.friendsApi.sendRequest(name);
                        return true;
                    }).whenComplete((ok, error) -> app.onEdt(() -> {
                        if (error != null) {
                            app.toast(ctx.tr("common.error"), app.friendly(error),
                                    ToastCenter.Tone.ERROR);
                            return;
                        }
                        app.friends.request(name, "");
                        onShow();
                        app.toastKey("toast.request_sent", null, ToastCenter.Tone.SUCCESS);
                    }));
                }));
    }

    /** Answers a request through the backend first; a failure leaves the request pending. */
    private void answer(FriendRequest request, boolean accept) {
        if (request == null) return;
        if (!app.friendsApi.configured()) {
            app.toast(ctx.tr("friends.backend_required"), ctx.tr("friends.backend_required_body"),
                    ToastCenter.Tone.WARNING);
            return;
        }
        app.background(() -> {
            if (accept) app.friendsApi.accept(request.id);
            else app.friendsApi.reject(request.id);
            return true;
        }).whenComplete((ok, error) -> app.onEdt(() -> {
            if (error != null) {
                app.toast(ctx.tr("common.error"), app.friendly(error), ToastCenter.Tone.ERROR);
                return;
            }
            if (accept) app.friends.accept(request);
            else app.friends.reject(request);
            selectedRequest = null;
            onShow();
            app.toastKey(accept ? "toast.request_accepted" : "toast.request_rejected", null,
                    accept ? ToastCenter.Tone.SUCCESS : ToastCenter.Tone.INFO);
        }));
    }

    private void sync() {
        if (!app.friendsApi.configured()) {
            app.toast(ctx.tr("friends.backend_required"), ctx.tr("friends.backend_required_body"),
                    ToastCenter.Tone.WARNING);
            return;
        }
        async(() -> app.friendsApi.fetch().orElse(null), snapshot -> {
            if (snapshot == null) {
                app.toastKey("toast.sync_failed", null, ToastCenter.Tone.ERROR);
                return;
            }
            for (FriendsApi.RemoteFriend remote : snapshot.friends()) {
                Friend existing = app.friends.find(remote.id()).orElse(null);
                if (existing == null) existing = app.friends.find(remote.name()).orElse(null);
                if (existing == null) {
                    existing = app.friends.add(remote.name(), remote.id(), remote.group(), "");
                }
                existing.status = remote.status();
                existing.group = remote.group();
                existing.favourite = remote.favourite();
                existing.blocked = remote.blocked();
                existing.synced = true;
                app.friends.update(existing);
            }
            for (FriendsApi.RemoteRequest remote : snapshot.requests()) {
                boolean present = app.friends.requests().stream().anyMatch(request ->
                        request.name.equalsIgnoreCase(remote.name()) && request.pending());
                if (!present) app.friends.addIncoming(remote.name(), remote.message());
            }
            onShow();
            app.toastKey("toast.synced", null, ToastCenter.Tone.SUCCESS);
        }, this::notifyError);
    }

    private void message(Friend friend) {
        if (!app.social.available()) {
            app.toast(ctx.tr("friends.backend_required"), null, ToastCenter.Tone.WARNING);
            return;
        }
        shell.showModal(new ChatModal(friend));
    }

    private void report(Friend friend) {
        if (!app.social.available()) return;
        shell.showModal(Modals.prompt(ctx, "friends.report", "friends.report_reason",
                "friends.report_reason_hint", "", "friends.report", reason ->
                        app.background(() -> {
                            app.social.report(friend.uuid.isBlank() ? friend.name : friend.uuid, reason);
                            return true;
                        }).whenComplete((ok, error) -> app.onEdt(() -> {
                            if (error != null) {
                                app.toast(ctx.tr("common.error"), app.friendly(error), ToastCenter.Tone.ERROR);
                            } else {
                                app.toastKey("toast.reported", null, ToastCenter.Tone.INFO);
                            }
                        }))));
    }

    private final class ChatModal extends dev.aether.ui.Modal {
        private final Friend friend;
        private final ScrollList<SocialService.Message> messages;
        private final TextInput input;
        private final TextButton send;

        ChatModal(Friend friend) {
            super("friends.chat_title");
            this.friend = friend;
            messages = new ScrollList<>(46, (java.awt.Graphics2D g, dev.aether.ui.UiContext ctx,
                                            SocialService.Message message, Rect row, boolean hovered,
                                            boolean selected) -> {
                Shapes.fillRound(g, row.x(), row.y(), row.w(), row.h(), 8,
                        Colors.withAlpha(0xFFFFFFFF, 7));
                Text.draw(g, message.sender(), row.x() + 10, row.y() + 8, Fonts.semibold(9),
                        ctx.theme.accent);
                Text.draw(g, message.body(), row.x() + 10, row.y() + 24, Fonts.ui(9.5f), ctx.theme.text);
            }).items(app.social.conversation(friend.uuid.isBlank() ? friend.id : friend.uuid)).gap(4);
            input = new TextInput("", "friends.message_hint", value -> {
            }).maxLength(500);
            send = new TextButton("friends.send", TextButton.Variant.PRIMARY, this::send);
            add(messages, input, send);
        }

        private void send() {
            String body = input.value().trim();
            if (body.isBlank()) return;
            String target = friend.uuid.isBlank() ? friend.id : friend.uuid;
            app.background(() -> app.social.send(target, body)).whenComplete((message, error) -> app.onEdt(() -> {
                if (error != null) {
                    app.toast(ctx.tr("common.error"), app.friendly(error), ToastCenter.Tone.ERROR);
                } else {
                    input.setValue("");
                    messages.items(app.social.conversation(target));
                }
            }));
        }

        @Override
        protected float preferredWidth() {
            return 560;
        }

        @Override
        protected float preferredHeight() {
            return 460;
        }

        @Override
        protected void layoutContent(Rect content) {
            messages.bounds = new Rect(content.x(), content.y(), content.w(), content.h() - 54);
            input.bounds = new Rect(content.x(), content.bottom() - 42, content.w() - 100, 36);
            send.bounds = new Rect(content.right() - 90, content.bottom() - 42, 90, 36);
        }

        @Override
        protected void paintContent(Graphics2D g, dev.aether.ui.UiContext ctx, Rect content) {
            ctx.text(g, app.social.available() ? ctx.tr("friends.chat_private")
                    : ctx.tr("friends.backend_required"), content.x(), content.y() - 14, 8.5f,
                    ctx.theme.textMuted);
        }
    }
}
