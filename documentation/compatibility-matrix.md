# Compatibility matrix

AETHER distinguishes **launcher support** (AETHER can create, prepare and start the
combination) from **in-game support** (the AETHER bridge is loaded inside Minecraft and its
modules render there). The two are not interchangeable.

**One in-game combination is verified: Minecraft 1.21.1 with Fabric Loader 0.20.1.** The
client-only bridge in `bridge/fabric-1.21.1` is built from this repository and was installed
and launched end to end on the verification host. It joined a world and rendered the module
catalogue through the real `GameState`/`HudCanvas` contracts (13 renderers invoked, 11 visibly
drawn with the empty verification inventory, 724 frames, 1280×720 screenshot). Every other version and loader remains **Unverified**; no Forge,
NeoForge or Quilt bridge exists. The launcher distribution does not bundle the bridge JAR; it
is built separately with `./gradlew -p bridge/fabric-1.21.1 build`. The launcher's Versions
screen reports 1.21.1 as **Verified** for Vanilla/Fabric and in-game, labels other implemented
paths **Implemented**, and keeps every other in-game row **Unverified**.

## Priority releases

Java column is the minimum runtime AETHER selects. The Vanilla path uses Mojang's official
metadata for every release. Fabric requires 1.14+; Quilt requires 1.18.2+; NeoForge requires
1.20.2+ (1.20.1 uses Forge). "Installer path" means the loader's official installer is
downloaded and executed; it is not a promise that every loader build succeeds on every
machine.

`Implemented` is code that constructs the combination from official metadata/installers.
`Verified` means the combination was exercised end-to-end on this host: hash-verified install,
real client launch and a joined world. In-game `Verified` additionally requires the bridge to
render modules in that client.

| Minecraft | Java | Vanilla path | Fabric path | Quilt path | Forge path | NeoForge path | In-game |
|---|---:|---|---|---|---|---|---|
| 1.7.10 | 8 | Implemented | Unsupported | Unsupported | Installer path | Unsupported | Unverified |
| 1.8.9 | 8 | Implemented | Unsupported | Unsupported | Installer path | Unsupported | Unverified |
| 1.12.2 | 8 | Implemented | Unsupported | Unsupported | Installer path | Unsupported | Unverified |
| 1.16.5 | 8 | Implemented | Implemented | Unsupported | Installer path | Unsupported | Unverified |
| 1.18.2 | 17 | Implemented | Implemented | Implemented | Installer path | Unsupported | Unverified |
| 1.19.2 | 17 | Implemented | Implemented | Implemented | Installer path | Unsupported | Unverified |
| 1.20.1 | 17 | Implemented | Implemented | Implemented | Installer path | Unsupported | Unverified |
| 1.20.4 | 17 | Implemented | Implemented | Implemented | Installer path | Installer path | Unverified |
| 1.20.6 | 21 | Implemented | Implemented | Implemented | Installer path | Installer path | Unverified |
| 1.21 | 21 | Implemented | Implemented | Implemented | Installer path | Installer path | Unverified |
| **1.21.1** | 21 | **Verified** | **Verified** (Fabric 0.20.1) | Implemented | Installer path | Installer path | **Verified** — Fabric bridge 1.0.0 |
| 1.21.4 | 21 | Implemented | Implemented | Implemented | Installer path | Installer path | Unverified |
| 1.21.5 | 21 | Implemented | Implemented | Implemented | Installer path | Installer path | Unverified |
| 1.21.8 | 21 | Implemented | Implemented | Implemented | Installer path | Installer path | Unverified |
| 1.21.10 | 21 | Implemented | Implemented | Implemented | Installer path | Installer path | Unverified |
| 1.21.11 | 21 | Implemented | Implemented | Implemented | Installer path | Installer path | Unverified |

### Version notes

- `1.21.1` is the only verified row. Vanilla and Fabric installs/launches were executed on
  macOS arm64 with Java 21; the Fabric client loaded the bridge and invoked 13 HUD renderers
  (11 visibly drawn with the empty verification inventory) in a world. See the evidence table below.
- `1.7.10`, `1.8.9`, `1.12.2` predate the official Fabric loader. Legacy Fabric is a separate
  project and is **not** presented as Fabric support here.
- Quilt's first supported game version in this matrix is `1.18.2`.
- NeoForge's first supported game version is `1.20.2`; `1.20.1` is served by Forge.
- Forge and NeoForge installers are official external programs. Their own compatibility rules
  still apply; AETHER surfaces the installer transcript on failure.
- Any stable release not listed is resolved from Mojang metadata. Its loader status follows the
  same rules (Fabric ≥1.14, Quilt ≥1.18.2, NeoForge ≥1.20.2); unsupported combinations are
  rejected in the instance-creation dialog. In-game status remains unverified.

## Java requirements

| Minecraft range | Required Java |
|---|---|
| 1.7.10 – 1.16.5 | Java 8 |
| 1.17 | Java 16 |
| 1.18 – 1.20.4 | Java 17 |
| 1.20.5 and newer | Java 21 |

AETHER discovers runtimes from `JAVA_HOME`, `PATH`, the platform Java directories and its
managed `shared/runtimes` directory. It never silently substitutes a too-old runtime; launch is
blocked with an actionable message.

## Verified in this delivery (Minecraft 1.21.1)

The headless harness `verification/VerifyInstalls.java` drives the production
`VanillaInstaller`, `FabricAdapter` and `GameLauncher`; the Swing shell is not part of the
install or launch path. Both instances used a pristine game directory and the same isolated
`verification/home` cache.

| Check | Result |
|---|---|
| Vanilla 1.21.1 install | Pass — 55 libraries, 8 native archives, 3,913 hash-verified assets, 9 extracted native files (arm64 `liblwjgl.dylib` present) |
| Vanilla 1.21.1 launch | Pass — client launched and joined the `AetherBridge` flat world, no crash marker |
| Fabric 1.21.1 + Loader 0.20.1 install | Pass — 63 libraries, 8 native archives, 3,913 assets, official Fabric profile |
| Fabric 1.21.1 launch | Pass — `Loading Minecraft 1.21.1 with Fabric Loader 0.20.1`, Mixin subsystem initialised, bridge loaded, world joined |
| Fabric bridge HUD | Pass — 13 HUD renderers invoked through `HudCanvas` in 724 frames (241,092 canvas operations); 11 visibly drawn (armour/potion empty); real FPS, coordinates, biome, dimension and player state |
| Bridge JAR | `aether-bridge-fabric-1.21.1-1.0.0.jar`, 315,197 bytes, SHA-256 `5822c5659a7d0320d5be077b54e83e000c1bf3762e52c72bfd64cf5176fd98bc` |
| Bridge screenshot | `verification/evidence/fabric-bridge-proof.png` (1280×720) |
| Bridge report | `verification/evidence/fabric-bridge-verification.json` |
| Raw launch logs | `verification/evidence/vanilla-launch.log`, `verification/evidence/fabric-launch.log` |
| Machine-readable results | `verification/evidence/vanilla-result.json`, `verification/evidence/fabric-result.json` |

## Other checks performed on this host

| Check | Result |
|---|---|
| Gradle build of all 29 subprojects | Pass |
| JUnit suite (92 tests) | Pass |
| Packaged macOS app launches | Pass (startup log inspected) |
| German/English catalogue parity | Pass (1,794 keys each) |
| Module catalogue and persistence | Pass |
| HUD layout, presets, undo/redo | Pass |
| Download success, checksum failure, network failure, cancellation | Pass (local HTTP fixture) |
| Token vault encryption/tamper handling | Pass |
| Zip-slip protection | Pass |

## Not verified

| Check | Result |
|---|---|
| Windows or Linux install/launch | Not performed (macOS arm64 host) |
| Minecraft versions other than 1.21.1 | Not performed |
| Quilt, Forge or NeoForge install/launch | Not performed |
| In-game bridge on any other loader or version | Not built |
| Multiplayer server join | Not performed (the automated launch used a local singleplayer world) |
| Microsoft sign-in with a real account | Not performed (requires a Microsoft account and consent; the client ID is built in) |
| Modrinth/CurseForge live import for every project | Not performed; network path implemented |

A green check in the instance list means the launcher verified files. For 1.21.1 Fabric, the
bridge report additionally proves the in-game HUD; for every other row it does not exist.
