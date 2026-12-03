# Build and release guide

## Prerequisites

- JDK 21 (the Gradle toolchain requests Java 21).
- macOS: Xcode command-line tools only if you want to sign/notarize; `jpackage` ships with the
  JDK.
- Windows: JDK 21 for the native portable build. `jpackage --type app-image` does not need
  WiX. The cross-built NSIS installer instead needs `makensis` (`brew install makensis` on
  macOS), plus `curl` and `unzip`.
- Network access for the first dependency resolution and for live Minecraft/mod APIs.

The project does not use third-party runtime libraries; JUnit 5 is test-only.

## Build and test

```bash
./gradlew build
./gradlew :tests:test --console=plain
./gradlew :launcher:run
```

On Windows use `gradlew.bat`. `build` compiles every module and runs the test suite.
`installDist` creates a runnable distribution with all module jars:

```bash
./gradlew :launcher:installDist
launcher/build/install/launcher/bin/launcher
```

## macOS `.dmg`

```bash
./packaging/build-macos.sh
```

This runs the build, renders the app icon from the product's own brand mark, creates a
self-contained arm64 app image with the JDK runtime, adds an `/Applications` shortcut, then a
`.dmg`. Intel Macs need a build made with an x86_64 JDK; this image does not run there.
Outputs:

- `build/app-image/AETHER.app` (staging app image)
- `dist/AETHER-1.0.0.dmg`

The app is ad-hoc/unsigned. To distribute it without Gatekeeper warnings, sign with a Developer
ID Application certificate and notarize:

```bash
codesign --deep --force --options runtime --sign "Developer ID Application: ..." build/app-image/AETHER.app
xcrun notarytool submit dist/AETHER-1.0.0.dmg --keychain-profile AETHER --wait
xcrun stapler staple dist/AETHER-1.0.0.dmg
```

Those commands require credentials that are intentionally not stored in this repository.

## Windows installer `.exe` (cross-build)

`packaging/build-windows-exe.sh` builds a self-contained Windows installer on macOS:

```bash
./packaging/build-windows-exe.sh
```

It is macOS-only because Launch4j's linker helpers in its macOS distribution are Mach-O
binaries; use `packaging/build-windows.ps1` on Windows. Requirements: JDK 21, `curl`, `unzip`,
NSIS (`brew install makensis`) and, on Apple Silicon, Rosetta 2 for Launch4j. The first run downloads a pinned Temurin 21 JRE for Windows x64
(SHA-256 verified) and Launch4j into `build/windows-package/cache`.

The result, `dist/AETHER-1.0.0-windows.exe`, is a per-user NSIS installer containing:

- a Launch4j `AETHER.exe` launcher with the AETHER icon and version metadata;
- the 28 application jars produced by `:launcher:installDist`;
- a private Temurin 21 x64 JRE in `runtime/` (64-bit Windows 10/11 required), so no Java
  installation is required on the PC;
- an uninstaller plus Start Menu and Desktop shortcuts, registered under HKCU without admin
  rights. Uninstalling keeps `%APPDATA%\AETHER`.

The installer is unsigned. On macOS, `makensis` must run under a UTF-8 locale; the script sets
one because NSIS 3.13 otherwise aborts with `std::bad_alloc` (NSIS bug #1333).

**This host is macOS: the `.exe` was built and its PE/NSIS payload verified, but it has not been
installed or launched on Windows.** Do not describe it as tested on Windows until that has
happened.

## Windows portable app image (built on Windows)

Run from PowerShell on Windows:

```powershell
.\packaging\build-windows.ps1
```

It builds `dist\AETHER\AETHER.exe` and
`dist\AETHER-1.0.0-windows-portable.zip`. The `.exe` is a jpackage app-image launcher, not a
signed installer. **This project's build host is macOS, so the Windows script was not executed
or tested on Windows.** The script fails loudly if `jpackage` or the Gradle build fails; do not
present the result as tested on Windows until it has been run there.

For a signed installer you would add an Authenticode certificate and use `jpackage --type msi`
(WiX required), then sign the MSI. That is a distribution decision, not something AETHER can
verify from this machine.

## Linux

```bash
./gradlew :launcher:installDist
# or
jpackage --type app-image --name AETHER --input launcher/build/install/launcher/lib \
  --main-jar launcher-1.0.0.jar --main-class dev.aether.launcher.AetherLauncher \
  --dest dist --java-options -Xmx2G
```

Linux packaging was not visually tested; the Swing/Java2D code is platform-neutral but desktop
font/rendering differences should be checked before publishing.

## Version and metadata

- Gradle version: `1.0.0` (`build.gradle`).
- Launcher version string in the game arguments: `1.0.0`.
- Localization catalogues: `localization/src/main/resources/assets/aether/lang/`.
- No secrets, API keys or signing identities belong in the repository. CurseForge key and
  Microsoft client ID are entered by the user at runtime; the token vault is encrypted at rest.
