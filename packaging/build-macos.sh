#!/usr/bin/env bash
# Build a self-contained, unsigned macOS app image and .dmg.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

VERSION="$(sed -n "s/^[[:space:]]*version = '\([^']*\)'.*/\1/p" build.gradle | head -1)"
VERSION="${VERSION:-1.0.0}"
ICON_DIR="$ROOT/build/icons"

if ! command -v jpackage >/dev/null 2>&1; then
  echo "jpackage was not found. Install JDK 21 and put its bin directory on PATH." >&2
  exit 1
fi
if ! command -v iconutil >/dev/null 2>&1; then
  echo "iconutil was not found. It ships with the Xcode command-line tools." >&2
  exit 1
fi

./gradlew build :launcher:installDist --console=plain

# The launcher's own brand mark, rendered at every icon size.
rm -rf "$ICON_DIR"
RENDERING_JAR="$(ls -1 rendering/build/libs/rendering-*.jar | grep -v -- '-sources' | head -1)"
java -cp "$RENDERING_JAR" packaging/IconRenderer.java "$ICON_DIR"
ICONSET="$ICON_DIR/AETHER.iconset"
mkdir -p "$ICONSET"
for size in 16 32 128 256 512; do
  cp "$ICON_DIR/AETHER-$size.png" "$ICONSET/icon_${size}x${size}.png"
  cp "$ICON_DIR/AETHER-$((size * 2)).png" "$ICONSET/icon_${size}x${size}@2x.png"
done
iconutil -c icns "$ICONSET" -o "$ICON_DIR/AETHER.icns"

APP_IMAGE="$ROOT/build/app-image"
rm -rf "$APP_IMAGE" "dist/AETHER-$VERSION.dmg"
mkdir -p "$APP_IMAGE" dist

MAIN_JAR="$(basename "$(ls -1 launcher/build/install/launcher/lib/launcher-*.jar | grep -v -- '-sources' | head -1)")"

jpackage \
  --type app-image \
  --name AETHER \
  --app-version "$VERSION" \
  --input launcher/build/install/launcher/lib \
  --main-jar "$MAIN_JAR" \
  --main-class dev.aether.launcher.AetherLauncher \
  --dest "$APP_IMAGE" \
  --icon "$ICON_DIR/AETHER.icns" \
  --mac-package-identifier dev.aether.launcher \
  --mac-package-name "AETHER Client" \
  --java-options "-Xmx2G" \
  --java-options "-Dfile.encoding=UTF-8" \
  --vendor "AETHER" \
  --description "AETHER Minecraft Java launcher and client"

# jpackage's dmg step copies the whole runtime a second time into its temporary
# directory, which fails on a nearly full disk for no benefit. Stage the app with
# an /Applications shortcut (APFS clones keep this free) and let hdiutil compress it.
STAGE="$ROOT/build/dmg-staging"
rm -rf "$STAGE"
mkdir -p "$STAGE"
if ! cp -Rc "$APP_IMAGE/AETHER.app" "$STAGE/AETHER.app" 2>/dev/null; then
  rm -rf "$STAGE/AETHER.app"
  cp -R "$APP_IMAGE/AETHER.app" "$STAGE/AETHER.app"
fi
ln -s /Applications "$STAGE/Applications"

hdiutil create \
  -volname "AETHER Client" \
  -srcfolder "$STAGE" \
  -ov \
  -format UDZO \
  "dist/AETHER-$VERSION.dmg"

rm -rf "$STAGE"

echo "Built:"
ls -lh "dist/AETHER-$VERSION.dmg"
shasum -a 256 "dist/AETHER-$VERSION.dmg"
echo "The app is unsigned; right-click > Open on first launch or sign/notarize for distribution."
