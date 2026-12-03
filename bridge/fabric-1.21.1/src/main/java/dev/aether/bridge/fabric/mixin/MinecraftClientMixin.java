package dev.aether.bridge.fabric.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.aether.bridge.fabric.AetherBridge;
import dev.aether.core.Log;
import net.minecraft.client.MinecraftClient;

@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {

    @Inject(method = "tick()V", at = @At("TAIL"))
    private void aether$tick(CallbackInfo info) {
        try {
            AetherBridge.get((MinecraftClient) (Object) this).tick();
        } catch (Throwable t) {
            Log.error("[AETHER] bridge tick failed", t);
        }
    }
}
