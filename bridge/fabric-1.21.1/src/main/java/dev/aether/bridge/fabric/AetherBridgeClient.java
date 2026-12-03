package dev.aether.bridge.fabric;

import dev.aether.core.Log;
import net.fabricmc.api.ClientModInitializer;

/** Fabric client entrypoint. The bridge is initialized lazily by the mixins. */
public final class AetherBridgeClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        Log.info("[AETHER] Fabric bridge " + AetherBridge.BRIDGE_VERSION
                + " loaded for Minecraft 1.21.1");
    }
}
