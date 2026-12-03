# Architecture

AETHER is a Gradle multi-project Java 21 application. The launcher has no compile-time
dependency on Minecraft classes, so it can run without a game installation and can prepare
several versions without loading any of them.

```
The bridge is a separate client-only project (`bridge/fabric-1.21.1`); the tree below is the
launcher, which has no dependency on the bridge.

launcher (Swing desktop shell + screens + preview)
   ├─ ui -> rendering -> liquid-glass
   ├─ modules -> core (module/event/settings contracts)
   ├─ hud, profiles, settings, cosmetics, friends, social
   ├─ mod-manager -> modrinth-integration, curseforge-integration, download-engine
   ├─ modpack-manager -> mod-manager, vanilla-adapter
   ├─ authentication -> networking
   ├─ compatibility -> version-adapters
   └─ vanilla-adapter / fabric-adapter / forge-adapter / neoforge-adapter / quilt-adapter
```

## Core contracts

- `Module`: identity, category, scope, enable state, settings, keybind, conflict metadata,
  persistence and reset. Modules never own a window or a Minecraft class.
- `Setting<T>`: typed value with bounds, default, validation and change listeners. Corrupt or
  out-of-range values are coerced to a safe value on read.
- `EventBus` / module registry: module listeners persist changes at a single point.
- `HudLayout`: normalized layout for every HUD module, with snapping, guides, presets and
  undo/redo; resolution-independent.
- `GameState`: the version-independent snapshot consumed by HUD renderers. The preview fills
  it from `PreviewSimulation`; the Fabric bridge fills the same object from live Minecraft
  entities, world, scoreboard and input state.
- `HudCanvas`: a small drawing surface with text, rectangles, lines and item icons. The preview
  implements it with Java2D; `MinecraftHudCanvas` implements it with the game's `DrawContext`
  without changing module code.
- `Instance`: one isolated game directory plus memory, Java path, arguments, loader profile and
  pack metadata.
- `AetherPaths`: the single source of truth for config, instances, shared caches and exports.

## Loader adapters

`LoaderAdapter` is the boundary between launcher logic and loader-specific APIs. Each adapter
provides available loader versions and writes a launcher profile:

| Adapter | Mechanism |
|---|---|
| Vanilla | Mojang version manifest and `versions/<id>/<id>.json` |
| Fabric | `meta.fabricmc.net` loader versions and official profile JSON |
| Quilt | `meta.quiltmc.org` v3 loader versions and official profile JSON |
| Forge | official headless installer producing a version profile |
| NeoForge | official Maven metadata and headless installer |

`VersionResolver` merges `inheritsFrom` chains (libraries, arguments, main class) so a loader
profile can be launched through the same command builder as vanilla. Loader installers are
external programs and their own compatibility rules remain authoritative.

## Launch path

1. Verify the installation marker and the presence of the profile + client jar, unless the user
   requested Repair.
2. Ensure the selected loader profile exists (install it if needed).
3. Resolve Mojang metadata, download hash-verified client, libraries, natives, assets and
   Log4j configuration. Legacy virtual assets are linked or copied.
4. Write `aether-install.json` with the exact version/loader/profile key.
5. Build an argument list from the resolved profile, substituting `auth_player_name`,
   `auth_uuid`, `auth_access_token`, `natives_directory`, `classpath`, etc. Unknown
   placeholders are removed, not leaked literally.
6. Start the process on a background thread. The game output is pumped to the UI console;
   network and install work never runs on the Swing event thread.

## UI and design system

The shell uses custom-painted Swing/Java2D, not FlatLaf. `liquid-glass` supplies five material
presets (Clear, Frosted, Dark, Tinted, Ultra) and a renderer with blur, layered surfaces,
highlights, shadows, rounded clipping and animation. `ui` supplies controls with hover, press,
keyboard focus, tooltips and translated labels. Glass quality and reduced-motion settings feed
both the renderer and animation timing.

All visible text is keyed through `UiContext.tr(key, args)`. Long German strings are measured
and controls expand rather than clipping where the layout permits.

## Persistence

- `config/aether.json` — launcher/global settings, encrypted account reference
- `config/modules.json` — enabled state, settings and keybinds for all modules
- `config/hud.json` — HUD element positions, scale, opacity and layout options
- `config/profiles/<id>.json` — complete profile snapshots
- `config/friends.json` — local friends, requests, groups, privacy flags
- `config/cosmetics.json` — equipped cosmetic IDs
- `accounts.enc` + `.aether-key` — AES-GCM token vault, owner-only permissions
- `instances/<id>/` — isolated game directory and `aether-instance.json`
- `shared/versions|libraries|assets|runtimes` — shared caches

JSON parsing is strict, nesting-limited and rejects non-finite numbers. Settings are validated
and clamped on load; malformed files fall back to defaults rather than crashing the launcher.

## In-game bridge (Fabric 1.21.1)

`bridge/fabric-1.21.1` is a separate Fabric Loom project pinned to Minecraft 1.21.1, Yarn
`1.21.1+build.3` and Fabric Loader 0.20.1. It is client-only: three Mixin hooks observe the
client tick, inject at the tail of `InGameHud.render` and forward chat lines. The bridge fills
the same `GameState` the preview uses from live `ClientPlayerEntity`/`ClientWorld` data and
draws the same module catalogue through `MinecraftHudCanvas`, which implements `HudCanvas`
with `DrawContext`. `core`, `rendering`, `modules`, `hud` and `localization` are embedded in
the mod JAR, so the in-game HUD and the launcher preview run identical module code.

Verification mode (`-Daether.bridge.verify=true`) waits for 140 in-world ticks, captures a
screenshot and writes `aether-bridge-verification.json` with the rendered module ids, frame
and canvas-operation counts and a `GameState` snapshot, then stops the client. The headless
harness in `verification/` runs this through the production installer and launcher and records
the evidence in `verification/evidence/`.

Scope: this is the only in-game artifact in the repository. There is no Forge, NeoForge or
Quilt bridge and no bridge for other Minecraft versions; those combinations remain
unverified. The bridge is not bundled into the launcher distribution.

The bridge is a sibling of the launcher, not part of its dependency graph:

```
bridge/fabric-1.21.1 (Loom 1.13.6, Fabric Loader 0.20.1, Minecraft 1.21.1)
   └─ embeds core, rendering, modules, hud, localization
```
