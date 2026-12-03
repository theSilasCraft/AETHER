package dev.aether.launcher;

import java.util.List;
import java.util.Locale;
import java.util.Random;

import dev.aether.core.client.GameState;
import dev.aether.core.input.Key;
import dev.aether.core.mc.LoaderType;
import dev.aether.i18n.Localizer;

/**
 * Drives the client preview. It produces the same GameState a loader bridge would, so every
 * HUD module runs its real rendering code against changing, plausible data.
 */
public final class PreviewSimulation {

    private final GameState state = new GameState();
    private final Random random = new Random(42);
    private float fpsSmoothed = 143f;
    private float sinceChat;
    private float sinceStep;
    private float sinceJump;
    private String lastSender = "";

    public PreviewSimulation(Localizer localizer) {
        state.serverConnected = true;
        state.serverName = "play.aether.gg";
        state.serverAddress = "play.aether.gg";
        state.serverVersion = "1.21.11";
        state.serverPlayerCount = 128;
        state.minecraftVersion = "1.21.11";
        state.loader = LoaderType.FABRIC;
        state.accountName = "Silas";
        state.translator = localizer::tr;
        state.locale = localizer.language().locale();
        state.worldTimeTicks = 6200;
        state.ping = 18;
        state.fps = 143;
        state.averageFps = 138;
        seedInventory();
        seedWorld();
        seedChat();
    }

    public GameState state() {
        return state;
    }

    public void setTranslator(Localizer localizer) {
        state.translator = localizer::tr;
        state.locale = localizer.language().locale();
    }

    private void seedInventory() {
        state.hotbar.set(0, new GameState.HeldItem("minecraft:diamond_sword", "item.diamond_sword", 1, 1, 18, 1561,
                List.of(new GameState.Enchant("sharpness", 5), new GameState.Enchant("unbreaking", 3))));
        state.hotbar.set(1, new GameState.HeldItem("minecraft:netherite_pickaxe", "item.netherite_pickaxe", 1, 1,
                132, 2031, List.of(new GameState.Enchant("efficiency", 5))));
        state.hotbar.set(2, new GameState.HeldItem("minecraft:golden_apple", "item.golden_apple", 12, 64, 0, 0,
                List.of()));
        state.hotbar.set(3, new GameState.HeldItem("minecraft:ender_pearl", "item.ender_pearl", 16, 16, 0, 0,
                List.of()));
        state.hotbar.set(4, new GameState.HeldItem("minecraft:oak_planks", "block.oak_planks", 64, 64, 0, 0,
                List.of()));
        state.hotbar.set(5, new GameState.HeldItem("minecraft:water_bucket", "item.water_bucket", 1, 1, 0, 0,
                List.of()));
        state.hotbar.set(6, new GameState.HeldItem("minecraft:torch", "block.torch", 48, 64, 0, 0, List.of()));
        state.hotbar.set(7, new GameState.HeldItem("minecraft:shield", "item.shield", 1, 1, 44, 336, List.of()));
        state.offhand = new GameState.HeldItem("minecraft:totem_of_undying", "item.totem", 1, 1, 0, 0, List.of());
        state.armor.add(new GameState.ArmorPiece("minecraft:netherite_helmet", "item.netherite_helmet", 112, 407));
        state.armor.add(new GameState.ArmorPiece("minecraft:netherite_chestplate", "item.netherite_chestplate",
                188, 592));
        state.armor.add(new GameState.ArmorPiece("minecraft:netherite_leggings", "item.netherite_leggings",
                151, 555));
        state.armor.add(new GameState.ArmorPiece("minecraft:netherite_boots", "item.netherite_boots", 97, 481));
        state.effects.add(new GameState.Effect("speed", 1, 214, false));
        state.effects.add(new GameState.Effect("haste", 0, 146, false));
        state.effects.add(new GameState.Effect("night_vision", 0, 392, false));
        state.effects.add(new GameState.Effect("absorption", 2, 88, false));
        state.selectedSlot = 0;
    }

    private void seedWorld() {
        state.tabList.add(new GameState.TabEntry("Silas", 18, false));
        state.tabList.add(new GameState.TabEntry("EchoVale", 24, false));
        state.tabList.add(new GameState.TabEntry("NovaByte", 31, false));
        state.tabList.add(new GameState.TabEntry("Lumen", 46, true));
        state.tabList.add(new GameState.TabEntry("Kaltwind", 58, false));
        state.tabList.add(new GameState.TabEntry("Aurelia", 82, false));
        state.scoreboardTitle = "AETHER NETWORK";
        state.scoreboard.add(new GameState.ScoreLine(state.tr("preview.score.online"), "128"));
        state.scoreboard.add(new GameState.ScoreLine(state.tr("preview.score.ping"), "18 ms"));
        state.scoreboard.add(new GameState.ScoreLine(state.tr("preview.score.session"), "01:24:12"));
        state.scoreboard.add(new GameState.ScoreLine(state.tr("preview.score.rank"), "AETHER+"));
        state.players.add(new GameState.PlayerTag("EchoVale", "Aqua", 8.4, 32, true));
        state.players.add(new GameState.PlayerTag("NovaByte", "Gold", 15.2, -64, false));
        state.players.add(new GameState.PlayerTag("Lumen", "Admin", 23.7, 118, false));
    }

    private void seedChat() {
        state.chat.addSystem("AETHER 1.0.0 · Fabric 0.16 · 1.21.11");
        state.chat.addPlayer("EchoVale", state.tr("preview.chat.glass"));
        state.chat.addPlayer("NovaByte", state.tr("preview.chat.clutch"));
        state.chat.addPlayer("Lumen", state.tr("preview.chat.welcome"));
        state.chat.addSystem(state.tr("preview.chat.achievement"));
        state.chat.addPlayer("Silas", state.tr("preview.chat.testing"));
    }

    public void tick(float deltaSeconds) {
        state.fps = 120 + random.nextInt(45);
        fpsSmoothed += (state.fps - fpsSmoothed) * Math.min(1, deltaSeconds * 1.6f);
        state.averageFps = Math.round(fpsSmoothed);
        state.minFps = Math.max(58, state.averageFps - 47);
        state.frameTimeMs = 1000f / Math.max(1, state.fps);
        state.ping = 16 + random.nextInt(8);
        state.worldTimeTicks = (state.worldTimeTicks + Math.round(deltaSeconds * 20)) % 24000;
        state.experienceProgress += deltaSeconds * 0.004f;
        if (state.experienceProgress >= 1) {
            state.experienceProgress = 0;
            state.experienceLevel++;
        }
        state.distanceWalked += deltaSeconds * 2.6;
        if (random.nextFloat() < deltaSeconds * 0.12f) state.blocksMined++;
        if (random.nextFloat() < deltaSeconds * 0.05f) state.itemsCollected++;
        sinceChat += deltaSeconds;
        if (sinceChat > 14 && random.nextFloat() < deltaSeconds * 0.6f) {
            sinceChat = 0;
            String[] names = {"EchoVale", "NovaByte", "Lumen", "Kaltwind"};
            String[] lines = {state.tr("preview.chat.raid"), state.tr("preview.chat.update"),
                    state.tr("preview.chat.build"), state.tr("preview.chat.restock"),
                    state.tr("preview.chat.ping")};
            String sender = names[random.nextInt(names.length)];
            if (sender.equals(lastSender)) sender = names[(random.nextInt(names.length) + 1) % names.length];
            lastSender = sender;
            state.chat.addPlayer(sender, lines[random.nextInt(lines.length)]);
        }
        // Animate a plausible hotbar selection every now and then.
        if (random.nextFloat() < deltaSeconds * 0.12f) {
            state.selectedSlot = (state.selectedSlot + 1) % 9;
        }
    }

    public void key(Key key, boolean down) {
        state.setKey(key, down);
        if (down && key == Key.SPACE) {
            state.jumps++;
        }
        if (down && (key == Key.W || key == Key.A || key == Key.S || key == Key.D)) {
            state.distanceWalked += 0.4;
        }
    }

    public void click(boolean right) {
        if (right) state.clickRight();
        else state.clickLeft();
    }

    public void addChatLine(String text, boolean system) {
        if (system) state.chat.addSystem(text);
        else state.chat.addPlayer(state.accountName, text);
    }

    public void sendChat(String text) {
        if (text == null || text.isBlank()) return;
        state.chat.addPlayer(state.accountName, text);
        state.chatMessagesSent++;
    }

    public void resetSession() {
        long now = System.currentTimeMillis();
        state.sessionStartMillis = now;
        state.distanceWalked = 0;
        state.blocksMined = 0;
        state.jumps = 0;
        state.deaths = 0;
        state.itemsCollected = 0;
        state.mobsKilled = 0;
        state.chatMessagesSent = 0;
    }

    public String formattedSession() {
        long seconds = state.sessionSeconds();
        return String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60);
    }
}
