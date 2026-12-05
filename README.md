# AETHER CLIENT

AETHER is a premium Minecraft Java Edition launcher and client preview for macOS, Windows and
Linux desktops. It combines an isolated multi-installation launcher, a modular client
configuration system, a Liquid Glass interface, Modrinth/CurseForge mod management and a
complete English/German UI.

**AETHER is a real, working launcher.** It is not a mock-up. A real client-only Fabric bridge
for Minecraft 1.21.1 is included in this repository and was verified end to end: the client
installed, launched, joined a world and rendered the module catalogue in-game. In-game support
for every other version and loader remains **UNVERIFIED**. See
[the honest status table](#honest-status) before reading the feature list.

## Quick start

Requirements: macOS 12+ on Apple Silicon (the packaged `.dmg` is arm64-only), 64-bit Windows
10/11 (the packaged `.exe` is x64) or a modern Linux x64 desktop (the packaged `.tar.gz` is
portable); Java 21 for building (the packaged macOS app and the Linux tarball include their own
runtime). Minecraft itself is downloaded by the launcher.

```bash
# from this directory
./gradlew :launcher:run
```

The launcher stores its data in the platform application-data directory:

- macOS: `~/Library/Application Support/AETHER`
- Windows: `%APPDATA%\AETHER`
- Linux: `~/.aether` (or `$XDG_DATA_HOME/aether`)

Use `-Daether.home=/path` or `AETHER_HOME=/path` to choose another location.

### Packaged builds

Prebuilt installers are committed in [`dist/`](dist/):
[`AETHER-1.0.0.dmg`](dist/AETHER-1.0.0.dmg) for Apple Silicon,
[`AETHER-1.0.0-windows.exe`](dist/AETHER-1.0.0-windows.exe) for 64-bit Windows and
[`AETHER-1.0.0-linux-x64.tar.gz`](dist/AETHER-1.0.0-linux-x64.tar.gz) for Linux x64. All
three are unsigned; the notes below apply to them as well.

Building from source:

A macOS `.dmg` is built locally with:

```bash
./packaging/build-macos.sh
```

The build output is `dist/AETHER-1.0.0.dmg` (57 MB, arm64-only); the intermediate app image is
left at `build/app-image/AETHER.app` (148 MB, includes an arm64 Java 21 runtime). The app is unsigned and not notarized;
on first launch macOS may require right-click → Open. A real developer-ID signing/notarization
identity is required for distribution to other Macs.

The Windows installer is cross-built on macOS (Launch4j's linker tools are macOS binaries):

```bash
./packaging/build-windows-exe.sh
```

It produces `dist/AETHER-1.0.0-windows.exe` (26 MB), a per-user NSIS installer that needs no
administrator rights and bundles a Temurin Java 21 x64 runtime, so the target PC needs no Java
installation. It installs to `%LOCALAPPDATA%\Programs\AETHER`, adds Start Menu and Desktop
shortcuts, and keeps `%APPDATA%\AETHER` on uninstall. The `.exe` is unsigned and **has not been
installed or launched on Windows by this build host** — its PE structure, NSIS payload, jars and
bundled runtime were verified, not a real Windows installation. A Windows-native portable build
is also available with [`packaging/build-windows.ps1`](packaging/build-windows.ps1). See the
build guide.

The Linux build is cross-built on macOS and bundles a Temurin Java 21 x64 runtime:

```bash
./packaging/build-linux.sh
```

It produces `dist/AETHER-1.0.0-linux-x64.tar.gz`: a portable, self-contained directory where
`AETHER/bin/aether` starts the client and `./install.sh` installs it for the current user without
root (to `~/.local/share/aether`, with a desktop entry). Like the Windows build it **has not been
launched on Linux by this build host** — the archive layout, scripts, jars and bundled runtime
architecture (x86-64) were checked, not a real Linux run.

## What is implemented

### Launcher

- Home, Play, Versions, Mods, Modpacks, Friends, Cosmetics, Profiles, Downloads, Settings and
  Account screens.
- Multiple isolated installations, each with its own game directory, mods, config, saves and
  options. Shared versions/libraries/assets cache.
- Version selection from Mojang metadata, with a curated fallback list when offline.
- Loader selection filtered by the compatibility matrix.
- Vanilla installation from Mojang metadata: client jar, libraries, natives, asset index,
  every asset object and Log4j configuration, hash-verified through the download queue.
- Fabric and Quilt loader profiles from their official meta APIs.
- Forge and NeoForge through their official headless installers.
- Java runtime discovery, per-instance memory, JVM/game arguments, server address, repair,
  duplicate, archive/delete, folder and log access.
- Microsoft sign-in with no setup: a device-code flow using the public Minecraft launcher
  client ID built into AETHER, an optional custom Entra client ID, encrypted token vault,
  multiple accounts, token refresh and session-expiry handling.
- Download queue with bounded concurrency, retries, checksum verification, progress, speed,
  cancel and cleanup.
- Opt-in update checker: an HTTPS JSON feed URL under Settings → Launcher, numeric version
  comparison and an update-page action; no fake official endpoint is bundled.
- Mod search and installation from Modrinth and CurseForge, dependency resolution, compatibility
  checks, update scanning, enable/disable/remove, restart-safe metadata.
- Isolated modpack installation, listing, updates, duplication, import/export where the source
  permits it, and removal.

### Client preview and modules

- 47 modules across HUD, Visual, Utility, Performance and Interface categories. Every module
  has an ID, name, description, category, defaults, persistence, reset and compatibility
  metadata; every setting is translated. 32 modules are wired to the preview runtime; the 15
  in-game-only modules are labelled **Not available in this build** and their controls are
  disabled instead of pretending to work.
- Real rendering for HUD modules in the preview: FPS, CPS, ping, coordinates, keystrokes,
  armour, potions, clock, session statistics and more, driven by a live `GameState`.
- HUD drag/drop editor with grid, snap, alignment guides, per-element scale/opacity, presets,
  undo/redo and persistence.
- Own waypoint management with create/edit/rename, icon, colour, notes and dimension,
  deletion, validated persistence and JSON import/export.
- ClickGUI-style module list, search, per-module setting panels, keybind capture and reset.
- Liquid Glass renderer with Clear, Frosted, Dark, Tinted and Ultra materials, blur, layered
  transparency, highlights, shadows, rounded corners, animation and quality presets.
- Theme/accent editor, notification styles, cosmetics, crosshair and interface settings.
- Profile manager storing modules, settings, keybinds, HUD layout, themes, glass,
  performance, mod profiles, interface preferences and language.
-   English and German catalogues (1,794 keys each), instant switching, English fallback,
  umlauts and layout-aware text measurement.

## Honest status

| Area | State | Evidence / limitation |
|---|---|---|
| Desktop launcher | **Implemented and run** | Rebuilt on this macOS host; 92 tests pass, all three installers were rebuilt, and the installed app passed `codesign --verify --deep --strict` and `--dump-lang` with an isolated `AETHER_HOME` (1,794 keys) |
| Vanilla install + launch | **Verified for 1.21.1** | Hash-verified install (55 libraries, 8 native archives, 3,913 assets) and a real launch into the `AetherBridge` world on this host; logs in `verification/evidence/` |
| Fabric install + launch | **Verified for 1.21.1 + loader 0.20.1** | Official meta profile, 63 libraries, 3,913 assets, joined the world with Fabric/Mixin/AETHER log lines |
| Quilt metadata + profile | **Implemented** | Official meta API adapter; not exercised live in this run |
| Forge / NeoForge | **Installer-based, not verified on this host** | Runs official installers; no claim of a successful install for every combination |
| Microsoft authentication | **Implemented, zero-setup device-code flow** | The public Minecraft launcher client ID is built in (a custom Entra ID is optional); token vault and refresh are tested, but no live Microsoft account was signed in on this build host |
| Modrinth / CurseForge | **Implemented, network-dependent** | Search/install/update code; API availability and individual project restrictions vary |
| Friends / social | **Local-first implemented; optional backend** | Local friends, requests, groups, blocks, notes and privacy work; sync/messaging needs the documented backend |
| Cosmetics | **Implemented, local only** | Cosmetic appearance only; no gameplay effect |
| In-game module bridge | **Verified for 1.21.1 Fabric only** | 13 HUD renderers invoked in-world through `GameState`/`HudCanvas`, 11 visibly drawn (the armour and potion modules have no items/effects in the empty verification inventory); 724 frames, 241,092 canvas operations, 1280×720 screenshot `verification/evidence/fabric-bridge-proof.png`; bridge JAR 315,197 bytes, SHA-256 `5822c5659a7d…98bc`. No bridge exists for other loaders or versions |
| German / English | **Implemented and tested** | 1,794 keys each, parity, fallback, module/setting and navigation coverage, umlaut test |
| macOS package | **Built** | `dist/AETHER-1.0.0.dmg`, arm64, unsigned |
| Windows package | **Built (cross-compiled), not run on Windows** | `dist/AETHER-1.0.0-windows.exe`, 26 MB, unsigned per-user NSIS installer (x64) with a Temurin JRE 21; payload verified, install/launch not executed here |
| Linux package | **Built (cross-compiled), not run on Linux** | `dist/AETHER-1.0.0-linux-x64.tar.gz`, 51 MB, portable x64 tarball with a Temurin JRE 21 and `install.sh`; layout, scripts and bundled runtime verified, not launched on Linux |
| Automated tests | **92 tests** | Run `./gradlew :tests:test`; all pass on this host |

**AETHER does not enable cheats, anti-cheat bypasses, hidden-information ESP or base finding.**
The block highlight only styles the block the player is already targeting. Cosmetics are
appearance-only. The friends system is local-first and performs no unauthorized data collection.

## Languages

Settings → General → Language switches between **English** and **Deutsch** immediately. The
choice is persisted. Translation files are in
`localization/src/main/resources/assets/aether/lang/`. See
[localization notes](documentation/localization.md).

## Repository layout

```
core/                 paths, JSON, logging, module/event/settings contracts, instances
localization/         translation catalogue loader and EN/DE assets
rendering/            Java2D drawing, fonts, colours, icons, animation primitives
liquid-glass/         glass materials and renderer
ui/                   widgets, modals, toast centre, screens framework
launcher/             Swing application, all screens, launch service, preview runtime
modules/              the 47 module implementations
hud/                  HUD layout, snapping, presets, persistence
settings/             application settings model
mod-manager/          unified mod catalogue, install/update/remove, metadata
modrinth-integration/ official Modrinth API client
curseforge-integration/ official CurseForge API client
modpack-manager/      isolated modpack lifecycle
download-engine/      concurrent download queue and verification
dependency-resolver/  dependency graph and cycle detection
bridge/fabric-1.21.1/  client-only Fabric bridge for Minecraft 1.21.1 (Loom, Mixin)
verification/          headless install/launch harness, test world and recorded evidence
authentication/       Microsoft OAuth, token vault, account store
networking/           shared HTTP client, caching and sanitised errors
compatibility/        version/loader matrix
vanilla-adapter/      Mojang metadata, installer, version resolver, game launcher
fabric-adapter/       Fabric meta integration
forge-adapter/        Forge installer integration
neoforge-adapter/     NeoForge installer integration
quilt-adapter/        Quilt meta integration
version-adapters/     Java discovery and version-independent utilities
friends/              local friends, requests, groups, privacy
social/               optional social service client
cosmetics/            cosmetic catalogue and persistence
tests/                JUnit 5 test suite
documentation/        architecture, compatibility, build, security and limitations
packaging/            reproducible macOS/Windows/Linux packaging scripts and the free-space helper
```

## Documentation

- [Architecture](documentation/architecture.md)
- [Compatibility matrix](documentation/compatibility-matrix.md)
- [Build and release](documentation/build-and-release.md)
- [Testing](documentation/testing.md)
- [Security and privacy](documentation/security.md)
- [Localization](documentation/localization.md)
- [Known limitations and roadmap](documentation/limitations.md)
- [Friends/social backend contract](documentation/backend.md)
- [Deutsche Übersicht](documentation/README.de.md)

## License and third-party content

AETHER's own source is provided as a deliverable for this project. Minecraft is a trademark of
Mojang Studios; AETHER is not affiliated with or endorsed by Mojang or Microsoft. Modrinth and
CurseForge content remains subject to each project's license and the platforms' API terms.
AETHER does not redistribute mod files; it downloads them from the official platforms and
respects restricted-download behaviour by linking to the project page.
