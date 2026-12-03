#!/usr/bin/env bash
# Cross-build the self-contained Windows installer from macOS: a per-user NSIS setup
# executable with a private Temurin Java 21 runtime and a Launch4j launcher.
#
# This is the macOS counterpart to packaging/build-windows.ps1 (which needs a
# Windows host and jpackage). The result is unsigned. First run downloads a Windows
# JRE and Launch4j into build/windows-package/cache.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

VERSION="$(sed -n "s/^[[:space:]]*version = '\([^']*\)'.*/\1/p" build.gradle | head -1)"
VERSION="${VERSION:-1.0.0}"
JRE_URL="https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2/OpenJDK21U-jre_x64_windows_hotspot_21.0.13.1_2.zip"
JRE_SHA256="e15ee1e54a5a3b38027a09cedfa87bc3348d7dd3ce50866dd3d9671d7fffc6c1"
LAUNCH4J_URL="https://downloads.sourceforge.net/project/launch4j/launch4j-3/3.50/launch4j-3.50-macosx-x86.tgz"
LAUNCH4J_SHA256="683dfd53ac892ce11497336a25f3bc51d57398ae1621b78aa9ca6b73fbd7fe69"

BUILD="$ROOT/build/windows-package"
STAGE="$BUILD/stage"
CACHE="$BUILD/cache"
TOOLS="$BUILD/tools"
ICON_DIR="$ROOT/build/win-icons"
OUT="$ROOT/dist/AETHER-$VERSION-windows.exe"

need() {
  command -v "$1" >/dev/null 2>&1 || {
    echo "Missing '$1'. $2" >&2
    exit 1
  }
}

need java "Install JDK 21 and put its bin directory on PATH."
need curl "Install curl."
need unzip "Install unzip."
need makensis "Install NSIS (for example: brew install makensis)."

if [ "$(uname -s)" != "Darwin" ]; then
  echo "This cross-build uses Launch4j's macOS linker tools; run it on macOS." >&2
  echo "On Windows, use packaging/build-windows.ps1 instead." >&2
  exit 1
fi

sha256() {
  if command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$1" | awk '{print $1}'
  else
    sha256sum "$1" | awk '{print $1}'
  fi
}

verify_sha() {
  local actual
  actual="$(sha256 "$1")"
  if [ "$actual" != "$2" ]; then
    echo "Checksum mismatch for $1" >&2
    echo "  expected $2" >&2
    echo "  actual   $actual" >&2
    exit 1
  fi
}

# Launch4j's macOS distribution is an Intel build; Apple Silicon needs Rosetta 2.
if [ "$(uname -s)" = "Darwin" ] && [ "$(uname -m)" = "arm64" ]; then
  if ! arch -x86_64 /usr/bin/true >/dev/null 2>&1; then
    echo "Launch4j needs Rosetta 2 on Apple Silicon: softwareupdate --install-rosetta" >&2
    exit 1
  fi
fi

./gradlew build :launcher:installDist --console=plain

rm -rf "$ICON_DIR"
RENDERING_JAR="$(ls -1 rendering/build/libs/rendering-*.jar | grep -v -- '-sources' | head -1)"
java -cp "$RENDERING_JAR" packaging/IconRenderer.java "$ICON_DIR"

mkdir -p "$CACHE" "$TOOLS" "$ROOT/dist"
rm -rf "$STAGE"
mkdir -p "$STAGE/app" "$STAGE/runtime"

echo "Preparing the private Windows Java runtime..."
if [ ! -f "$CACHE/jre.zip" ]; then
  curl -fL --retry 3 -o "$CACHE/jre.zip" "$JRE_URL"
fi
if [ "$(sha256 "$CACHE/jre.zip")" != "$JRE_SHA256" ]; then
  echo "Cached JRE archive is incomplete; downloading it again." >&2
  rm -f "$CACHE/jre.zip"
  curl -fL --retry 3 -o "$CACHE/jre.zip" "$JRE_URL"
fi
verify_sha "$CACHE/jre.zip" "$JRE_SHA256"

JRE_EXTRACT="$BUILD/jre-extract"
rm -rf "$JRE_EXTRACT"
mkdir -p "$JRE_EXTRACT"
unzip -q "$CACHE/jre.zip" -d "$JRE_EXTRACT"
JRE_HOME="$(find "$JRE_EXTRACT" -mindepth 1 -maxdepth 1 -type d | head -1)"
if [ ! -f "$JRE_HOME/bin/javaw.exe" ] || [ ! -f "$JRE_HOME/bin/java.exe" ]; then
  echo "Unexpected Java runtime layout in $JRE_HOME" >&2
  exit 1
fi
cp -R "$JRE_HOME/." "$STAGE/runtime/"
rm -rf "$JRE_EXTRACT"

cp launcher/build/install/launcher/lib/*.jar "$STAGE/app/"

echo "Building the Windows launcher..."
if [ ! -f "$TOOLS/launch4j/launch4j.jar" ]; then
  if [ ! -f "$CACHE/launch4j.tgz" ]; then
    curl -fL --retry 3 -o "$CACHE/launch4j.tgz" "$LAUNCH4J_URL"
  fi
  if [ "$(sha256 "$CACHE/launch4j.tgz")" != "$LAUNCH4J_SHA256" ]; then
    echo "Cached Launch4j archive is incomplete; downloading it again." >&2
    rm -f "$CACHE/launch4j.tgz"
    curl -fL --retry 3 -o "$CACHE/launch4j.tgz" "$LAUNCH4J_URL"
  fi
  verify_sha "$CACHE/launch4j.tgz" "$LAUNCH4J_SHA256"
  rm -rf "$TOOLS/launch4j"
  tar xzf "$CACHE/launch4j.tgz" -C "$TOOLS"
fi

CONFIG="$BUILD/launch4j.xml"
{
  echo '<?xml version="1.0" encoding="UTF-8"?>'
  echo '<launch4jConfig>'
  echo '  <dontWrapJar>true</dontWrapJar>'
  echo '  <headerType>gui</headerType>'
  echo "  <outfile>$STAGE/AETHER.exe</outfile>"
  echo '  <errTitle>AETHER</errTitle>'
  echo '  <chdir>.</chdir>'
  echo '  <priority>normal</priority>'
  echo '  <stayAlive>false</stayAlive>'
  echo '  <restartOnCrash>false</restartOnCrash>'
  echo "  <icon>$ICON_DIR/AETHER.ico</icon>"
  echo '  <classPath>'
  echo '    <mainClass>dev.aether.launcher.AetherLauncher</mainClass>'
  for jar in "$STAGE"/app/*.jar; do
    printf '    <cp>app\\%s</cp>\n' "$(basename "$jar")"
  done
  echo '  </classPath>'
  echo '  <jre>'
  echo '    <path>runtime</path>'
  echo '    <requires64Bit>true</requires64Bit>'
  echo '    <minVersion>21</minVersion>'
  echo '    <maxVersion></maxVersion>'
  echo '    <options>'
  echo '      <opt>-Xmx2G</opt>'
  echo '      <opt>-Dfile.encoding=UTF-8</opt>'
  echo '    </options>'
  echo '  </jre>'
  echo '  <versionInfo>'
  echo "    <fileVersion>$VERSION.0</fileVersion>"
  echo "    <txtFileVersion>$VERSION</txtFileVersion>"
  echo '    <fileDescription>AETHER Minecraft launcher</fileDescription>'
  echo '    <copyright>AETHER</copyright>'
  echo "    <productVersion>$VERSION.0</productVersion>"
  echo "    <txtProductVersion>$VERSION</txtProductVersion>"
  echo '    <productName>AETHER</productName>'
  echo '    <companyName>AETHER</companyName>'
  echo '    <internalName>AETHER</internalName>'
  echo '    <originalFilename>AETHER.exe</originalFilename>'
  echo '  </versionInfo>'
  echo '</launch4jConfig>'
} > "$CONFIG"

java -Djava.awt.headless=true -jar "$TOOLS/launch4j/launch4j.jar" "$CONFIG"

if [ ! -f "$STAGE/AETHER.exe" ]; then
  echo "Launch4j did not produce AETHER.exe" >&2
  exit 1
fi

echo "Compiling the installer..."
rm -f "$OUT"
# makensis on macOS converts NSIS strings through iconv; with the default (non-UTF-8)
# locale it fails with "std::bad_alloc" (NSIS bug #1333). An explicit UTF-8 locale
# makes the conversion succeed.
UTF8_LOCALE="$(locale -a 2>/dev/null | grep -iE '^(en_US|C)\.(UTF-8|utf8)$' | head -1 || true)"
if [ -n "$UTF8_LOCALE" ]; then
  export LC_ALL="$UTF8_LOCALE"
  export LANG="$UTF8_LOCALE"
fi
makensis -V2 \
  -DAPP_VERSION="$VERSION" \
  -DSTAGE_DIR="$STAGE" \
  -DOUTFILE="$OUT" \
  -DICON_PATH="$ICON_DIR/AETHER.ico" \
  packaging/windows/installer.nsi

if [ ! -f "$OUT" ]; then
  echo "makensis did not produce $OUT" >&2
  exit 1
fi

echo "Built:"
ls -lh "$OUT"
echo "SHA-256: $(sha256 "$OUT")"
echo "The installer is unsigned and was built on $(uname -s); it has not been run on Windows."
