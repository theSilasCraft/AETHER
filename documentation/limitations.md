# Known limitations and next milestones

This is the honest boundary of the delivered build. None of these are hidden by fake buttons.

## Not included or only partly included

1. **In-game bridge scope.** A real client-only Fabric bridge for Minecraft 1.21.1 is built
   (`bridge/fabric-1.21.1`) and verified end to end: install, launch, world join and 13 HUD
   renderers invoked through `GameState`/`HudCanvas` (11 visibly drawn; the empty verification
   inventory leaves the armour and potion modules nothing to draw). Forge, NeoForge and Quilt bridges and
   bridges for other Minecraft versions do not exist, so those rows stay `UNVERIFIED`. The
   launcher distribution does not bundle the bridge JAR. The tuned in-game defaults (14px keys,
   mouse keys off, biome without dimension, clock without seconds, watermark above the hotbar)
   seed only a fresh profile; an existing `aether-hud.json` is respected.
2. **A hosted friends service, chat relay or moderation backend.** The local friend store and
   an optional HTTP contract are implemented; the operator must supply the server. See
   [backend.md](backend.md).
3. **A signed/notarized installer.** The macOS `.dmg`, the Windows `.exe` and the Linux
   `.tar.gz` are all built but unsigned. The Windows per-user NSIS installer was cross-built on
   macOS; its structure and payload were verified, but it has not been installed or launched on
   Windows by this build host. The Linux tarball was likewise assembled and verified on macOS
   (layout, scripts, jars, x86-64 runtime), but it has not been launched on Linux, and the
   desktop font/rendering should be checked there before publishing.
4. **Live verification of every Minecraft/loader combination.** Vanilla 1.21.1 and Fabric
   1.21.1 (loader 0.20.1) were installed and launched end to end on this host; the rest of the
   matrix was not executed here.
5. **A real Microsoft account test.** The zero-setup device-code flow is implemented with the
   built-in public launcher client ID (a custom Entra ID is optional); completing it requires a
   Microsoft account and consent, which this build host did not provide. No password is ever
   requested.
6. **A server-side CurseForge proxy or API key.** The user supplies the CurseForge key. Modrinth
   needs no key. Restricted projects are linked, not bypassed.
7. **Third-party mod screenshots/descriptions translated.** They stay in their original
   language by design.

## Hard limits of older versions

- 1.7.10–1.16.5 require Java 8. A Java 21-only machine cannot launch them; AETHER reports the
  missing runtime instead of pretending.
- Legacy Fabric is not official Fabric and is not offered. Forge/NeoForge installers are
  external and may reject old or new combinations independently of AETHER.
- Some very old versions use legacy assets/virtual layouts; AETHER handles the virtual asset
  mapping, but live testing is still required.
- Modern glass blur/reflection quality depends on the desktop GPU and Java2D pipeline; the
  performance presets provide fallbacks. The in-game renderer would need its own shader path.

## Social/cosmetic honesty

Cosmetics change only appearance (theme, accent, HUD style, crosshair, notification style,
badge, menu background). They never change gameplay, reach, hitboxes, visibility or loot.
The block highlight works on the block the player is already targeting; there is no
hidden-information ESP.

## Roadmap (in order)

1. Port the verified 1.21.1 Fabric bridge to 1.20.1 (LTS) and to Quilt, Forge and NeoForge,
   preserving the same `GameState` and `HudCanvas` contracts.
2. Add signed macOS/Windows packaging and a CI matrix that installs/launches at least one
   vanilla, Fabric, Forge and NeoForge combination per Java family.
3. Add a small reference friends backend (or integrate a managed service) with end-to-end
   authorization tests.
4. Add automated UI smoke tests for both languages and all 13 screens.
5. Expand the translation workflow and a glossary review by a native German Minecraft player.

## What "implemented" means here

A feature is implemented when its code path exists and has a test or a real manual check. It is
**not** called implemented merely because a button exists. For example, the mod search screen
calls the real official APIs and handles failures; it is not a static mock. The in-game module
surface exists for Fabric 1.21.1 only and is labelled as such.
