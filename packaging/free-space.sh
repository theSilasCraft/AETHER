#!/usr/bin/env bash
# Free disk space in this checkout: delete rebuildable build output, the Gradle
# cache, the verification harness' downloaded Minecraft installs and the
# /tmp/aether-* leftovers from packaging runs, without touching dist/ or
# verification/evidence/.
#
# The three published installers are hashed before deleting and again after;
# if any of them changed, is missing, or could not be removed, this exits 1.
# Run it with DRY_RUN=1 to see what would be deleted and change nothing.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DIST="$ROOT/dist"
FILES="AETHER-1.0.0.dmg AETHER-1.0.0-windows.exe AETHER-1.0.0-linux-x64.tar.gz"
# Every target is rebuildable and ignored by git; verification/evidence/ is
# committed and deliberately absent from this list.
BUILD_TARGETS="build .gradle verification/home verification/server verification/classes"
TMP_TARGETS="/tmp/aether-*"
DRY_RUN="${DRY_RUN:-0}"

sha256() {
  if command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$1" | awk '{print $1}'
  else
    sha256sum "$1" | awk '{print $1}'
  fi
}

available_kb() {
  df -k "$ROOT" | awk 'NR == 2 {print $4}'
}

is_mount_point() {
  # mount(8) prints "<device> on <path> (<options>)"; never delete into a
  # volume that happens to be mounted at one of the temp paths.
  mount | awk -v path="$1" '$3 == path {found = 1} END {exit !found}'
}

if [ ! -f "$ROOT/build.gradle" ] || [ ! -d "$DIST" ]; then
  echo "This does not look like the AETHER checkout: $ROOT" >&2
  exit 1
fi

echo "Free space before:"
df -h "$ROOT"
BEFORE_KB="$(available_kb)"
[ -n "$BEFORE_KB" ] || {
  echo "Could not read the free space." >&2
  exit 1
}

echo
echo "Recording the published installers in dist/..."
BASELINE=""
for file in $FILES; do
  path="$DIST/$file"
  if [ ! -f "$path" ]; then
    echo "Missing $path. Nothing was deleted." >&2
    exit 1
  fi
  hash="$(sha256 "$path")"
  size="$(wc -c < "$path" | tr -d ' ')"
  echo "  $file  $size bytes  $hash"
  BASELINE="$BASELINE$file $size $hash
"
done

echo
if [ "$DRY_RUN" = "1" ]; then
  echo "Dry run: only listing what would be deleted."
else
  echo "Deleting rebuildable build output and temp leftovers..."
fi
FAILED=0
cd "$ROOT"
for target in $BUILD_TARGETS $TMP_TARGETS; do
  if [ ! -e "$target" ]; then
    continue
  fi
  case "$target" in
    *free-space.sh)
      echo "  keeping this script: $target"
      continue
      ;;
    *verification/evidence*)
      echo "  keeping committed evidence: $target"
      continue
      ;;
  esac
  if is_mount_point "$target"; then
    echo "  keeping $target: a volume is mounted there" >&2
    continue
  fi
  if [ "$DRY_RUN" = "1" ]; then
    echo "  would remove $target"
  elif rm -rf "$target"; then
    echo "  removed $target"
  else
    echo "FAIL could not remove $target; it is still there." >&2
    FAILED=1
  fi
done

echo
echo "Checking the published installers..."
for file in $FILES; do
  path="$DIST/$file"
  if [ ! -f "$path" ]; then
    echo "FAIL $file is missing from dist/." >&2
    FAILED=1
    continue
  fi
  hash="$(sha256 "$path")"
  size="$(wc -c < "$path" | tr -d ' ')"
  if printf '%s\n' "$BASELINE" | grep -qxF "$file $size $hash"; then
    echo "  unchanged $file ($size bytes)"
  else
    echo "FAIL $file changed: now $size bytes, $hash" >&2
    FAILED=1
  fi
done

echo
echo "dist/ now contains:"
ls -1 "$DIST"

AFTER_KB="$(available_kb)"
FREED_KB=$((AFTER_KB - BEFORE_KB))
echo
echo "Free space after:"
df -h "$ROOT"
awk -v kb="$FREED_KB" 'BEGIN {printf "Freed: %.0f MiB\n", kb / 1024}'

if [ "$FAILED" -ne 0 ]; then
  echo "Something above failed; see the FAIL lines." >&2
  exit 1
fi
echo "All three installers in dist/ are unchanged."
