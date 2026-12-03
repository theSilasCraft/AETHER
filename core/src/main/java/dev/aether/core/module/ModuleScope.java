package dev.aether.core.module;

/**
 * Where a module's behaviour actually runs today. The launcher surfaces this honestly so
 * no module is presented as an in-game hook before the loader bridge is installed.
 */
public enum ModuleScope {
    /** Renders inside the AETHER HUD preview and HUD editor using real module code. */
    HUD_PREVIEW,
    /** Changes the launcher/ClickGUI appearance and behaviour directly. */
    INTERFACE,
    /** Provides a real service usable in the launcher (files, formatting, chat tooling). */
    UTILITY,
    /** Applies to a game instance by writing Minecraft options or launch parameters. */
    INSTANCE
}
