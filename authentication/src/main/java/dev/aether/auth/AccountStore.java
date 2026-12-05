package dev.aether.auth;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.aether.core.AetherPaths;
import dev.aether.core.json.Json;

/** Multiple Microsoft accounts, persisted in the encrypted token vault. */
public final class AccountStore {

    public static final class Account {
        public String id = "";
        public String name = "";
        public String skinUrl = "";
        public String accessToken = "";
        public String refreshToken = "";
        public long expiresAt;
        public String xuid = "";
        /** The Microsoft application ID that issued this session's refresh token. */
        public String clientId = "";
        public long addedAt = System.currentTimeMillis();

        public boolean expired() {
            return System.currentTimeMillis() > expiresAt - 60_000;
        }

        /** The ID that issued this session, or {@code fallback} for accounts saved before it was tracked. */
        public String effectiveClientId(String fallback) {
            return clientId == null || clientId.isBlank() ? fallback : clientId;
        }

        public Json write() {
            return Json.object()
                    .put("id", id).put("name", name).put("skin", skinUrl)
                    .put("accessToken", accessToken).put("refreshToken", refreshToken)
                    .put("expiresAt", expiresAt).put("xuid", xuid).put("clientId", clientId)
                    .put("addedAt", addedAt);
        }

        public static Account from(Json json) {
            Account account = new Account();
            account.id = json.get("id").asString("");
            account.name = json.get("name").asString("");
            account.skinUrl = json.get("skin").asString("");
            account.accessToken = json.get("accessToken").asString("");
            account.refreshToken = json.get("refreshToken").asString("");
            account.expiresAt = json.get("expiresAt").asLong(0);
            account.xuid = json.get("xuid").asString("");
            account.clientId = json.get("clientId").asString("");
            account.addedAt = json.get("addedAt").asLong(System.currentTimeMillis());
            return account;
        }
    }

    private final MicrosoftAuth.TokenVault vault;
    private final List<Account> accounts = new ArrayList<>();
    private String selectedId = "";

    public AccountStore() {
        this(AetherPaths.config());
    }

    public AccountStore(Path directory) {
        this.vault = new MicrosoftAuth.TokenVault(directory);
        load();
    }

    public void load() {
        accounts.clear();
        Json root = vault.read();
        selectedId = root.get("selected").asString("");
        for (Json entry : root.get("accounts").values()) {
            Account account = Account.from(entry);
            if (!account.id.isBlank()) accounts.add(account);
        }
    }

    public void save() {
        Json array = Json.array();
        for (Account account : accounts) array.add(account.write());
        vault.write(Json.object().put("selected", selectedId).put("accounts", array));
    }

    public List<Account> all() {
        return List.copyOf(accounts);
    }

    public Optional<Account> find(String id) {
        return accounts.stream().filter(a -> a.id.equals(id)).findFirst();
    }

    public Account selected() {
        return accounts.stream().filter(a -> a.id.equals(selectedId)).findFirst()
                .orElse(accounts.isEmpty() ? null : accounts.get(0));
    }

    public void select(String id) {
        if (find(id).isPresent()) {
            selectedId = id;
            save();
        }
    }

    /** Adds or replaces the account for the same Minecraft UUID. */
    public Account add(MicrosoftAuth.Session session) {
        Account account = accounts.stream().filter(a -> a.id.equals(session.accountId())).findFirst()
                .orElseGet(Account::new);
        account.id = session.accountId();
        account.name = session.name();
        account.skinUrl = session.skinUrl();
        account.accessToken = session.accessToken();
        account.refreshToken = session.refreshToken();
        account.expiresAt = session.expiresAt();
        account.xuid = session.xuid();
        if (session.clientId() != null && !session.clientId().isBlank()) {
            account.clientId = session.clientId();
        }
        if (!accounts.contains(account)) accounts.add(account);
        selectedId = account.id;
        save();
        return account;
    }

    public void remove(String id) {
        accounts.removeIf(a -> a.id.equals(id));
        if (id.equals(selectedId)) selectedId = accounts.isEmpty() ? "" : accounts.get(0).id;
        save();
    }

    public int size() {
        return accounts.size();
    }
}
