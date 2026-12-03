#!/usr/bin/env bash
# Build the portable, self-contained Linux x64 build from macOS: a tarball with the
# launcher jars, a private Temurin Java 21 runtime and a per-user install script.
#
# This is the Linux counterpart to packaging/build-macos.sh and
# packaging/build-windows-exe.sh. Like the Windows cross-build it runs on macOS and
# never executes the result; it assembles and verifies the archive only. The first
# run downloads a Linux JRE into build/linux-package/cache.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

VERSION="$(sed -n "s/^[[:space:]]*version = '\([^']*\)'.*/\1/p" build.gradle | head -1)"
VERSION="${VERSION:-1.0.0}"
JRE_URL="https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2/OpenJDK21U-jre_x64_linux_hotspot_21.0.13.1_2.tar.gz"
JRE_SHA256="18f44fab9065217f3ba61d0eef8a7b5f3c3713aa7293001b0d4ac10ede3850f0"

BUILD="$ROOT/build/linux-package"
CACHE="$BUILD/cache"
NAME="AETHER-$VERSION-linux-x64"
STAGE="$BUILD/stage/$NAME"
ICON_DIR="$ROOT/build/linux-icons"
OUT="$ROOT/dist/$NAME.tar.gz"

need() {
  command -v "$1" >/dev/null 2>&1 || {
    echo "Missing '$1'. $2" >&2
    exit 1
  }
}

need java "Install JDK 21 and put its bin directory on PATH."
need curl "Install curl."
need tar "Install tar."

sha256() {
  if command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$1" | awk '{print $1}'
  else
    sha256sum "$1" | awk '{print $1}'
  fi
}

./gradlew build :launcher:installDist --console=plain

# The launcher's own brand mark, rendered at every icon size.
rm -rf "$ICON_DIR"
RENDERING_JAR="$(ls -1 rendering/build/libs/rendering-*.jar | grep -v -- '-sources' | head -1)"
java -cp "$RENDERING_JAR" packaging/IconRenderer.java "$ICON_DIR"

mkdir -p "$CACHE" "$ROOT/dist"
rm -rf "$BUILD/stage" "$OUT"
mkdir -p "$STAGE/AETHER/bin" "$STAGE/AETHER/lib" "$STAGE/AETHER/runtime" "$STAGE/AETHER/icons"

echo "Preparing the private Linux Java runtime..."
if [ ! -f "$CACHE/jre.tar.gz" ]; then
  curl -fL --retry 3 -o "$CACHE/jre.tar.gz" "$JRE_URL"
fi
if [ "$(sha256 "$CACHE/jre.tar.gz")" != "$JRE_SHA256" ]; then
  echo "Cached JRE archive does not match the pinned checksum; downloading it again." >&2
  rm -f "$CACHE/jre.tar.gz"
  curl -fL --retry 3 -o "$CACHE/jre.tar.gz" "$JRE_URL"
fi
if [ "$(sha256 "$CACHE/jre.tar.gz")" != "$JRE_SHA256" ]; then
  echo "Checksum mismatch for the Linux JRE archive." >&2
  exit 1
fi

JRE_EXTRACT="$BUILD/jre-extract"
rm -rf "$JRE_EXTRACT"
mkdir -p "$JRE_EXTRACT"
tar xzf "$CACHE/jre.tar.gz" -C "$JRE_EXTRACT"
JRE_HOME="$(find "$JRE_EXTRACT" -mindepth 1 -maxdepth 1 -type d | head -1)"
if [ ! -x "$JRE_HOME/bin/java" ]; then
  echo "Unexpected Java runtime layout in $JRE_HOME" >&2
  exit 1
fi
cp -R "$JRE_HOME/." "$STAGE/AETHER/runtime/"
rm -rf "$JRE_EXTRACT"

cp launcher/build/install/launcher/lib/*.jar "$STAGE/AETHER/lib/"
cp "$ICON_DIR/AETHER-256.png" "$STAGE/AETHER/icons/aether.png"

cat > "$STAGE/AETHER/bin/aether" <<'SCRIPT'
#!/bin/sh
# Launch the AETHER client with its bundled Java runtime.
set -eu

HERE=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)

if [ ! -x "$HERE/runtime/bin/java" ]; then
  echo "The bundled Java runtime is missing from $HERE/runtime." >&2
  exit 1
fi

exec "$HERE/runtime/bin/java" \
  -Xmx2G \
  -Dfile.encoding=UTF-8 \
  -cp "$HERE/lib/*" \
  dev.aether.launcher.AetherLauncher "$@"
SCRIPT
chmod +x "$STAGE/AETHER/bin/aether"

cat > "$STAGE/install.sh" <<'SCRIPT'
#!/bin/sh
# Install AETHER for the current user: no root, no system directories.
set -eu

HERE=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
APP="$HERE/AETHER"
PREFIX="${AETHER_PREFIX:-${XDG_DATA_HOME:-$HOME/.local/share}}"
BIN="${XDG_BIN_HOME:-$HOME/.local/bin}"
TARGET="$PREFIX/aether"
APPS="$PREFIX/applications"
ICONS="$PREFIX/icons/hicolor/256x256/apps"

if [ ! -x "$APP/bin/aether" ]; then
  echo "Run this from the unpacked release folder: AETHER/bin/aether is missing." >&2
  exit 1
fi

mkdir -p "$BIN" "$APPS" "$ICONS"
rm -rf "$TARGET"
mkdir -p "$TARGET"
cp -R "$APP/." "$TARGET/"

cp "$TARGET/icons/aether.png" "$ICONS/aether.png"
ln -sf "$TARGET/bin/aether" "$BIN/aether"

cat > "$APPS/aether.desktop" <<ENTRY
[Desktop Entry]
Type=Application
Name=AETHER
Comment=Minecraft Java Edition launcher and client
Exec=$TARGET/bin/aether
Icon=aether
Terminal=false
Categories=Game;
ENTRY
chmod +x "$APPS/aether.desktop"

if command -v update-desktop-database >/dev/null 2>&1; then
  update-desktop-database "$APPS" >/dev/null 2>&1 || true
fi

echo "Installed AETHER to $TARGET"
echo "Start it with: $BIN/aether"
SCRIPT
chmod +x "$STAGE/install.sh"

cat > "$STAGE/README.md" <<'DOC'
# AETHER 1.0.0 for Linux (x64)

Portable, self-contained build: it bundles a Temurin Java 21 runtime, so the
target machine needs no Java installation.

## Run it

    ./AETHER/bin/aether

## Install it for your user (no root)

    ./install.sh

This copies the build to `~/.local/share/aether`, links `~/.local/bin/aether` and
adds a desktop entry. Set `AETHER_PREFIX` or `XDG_DATA_HOME` to install elsewhere.

## Notes

- x86-64 only and unsigned.
- Built and verified on macOS: the archive layout, the scripts, the jar set and the
  bundled runtime architecture were checked, but the build was **not launched on
  Linux**. See the repository's `documentation/limitations.md`.
DOC

tar czf "$OUT" -C "$BUILD/stage" "$NAME"

echo "Built:"
ls -lh "$OUT"
sha256 "$OUT"
echo "The archive is unsigned and was assembled on $(uname -s); it has not been run on Linux."
