#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SOURCE="$ROOT/android/app/src/main/assets"
DEST="$ROOT/ios/ShortsBrowseriOS/BrowserAssets"
MODE="${1:-sync}"
if [[ ! -d "$SOURCE" ]]; then
  echo "Android browser asset source is missing: $SOURCE" >&2
  exit 2
fi
mkdir -p "$DEST"
if [[ "$MODE" == "--check" ]]; then
  diff -qr "$SOURCE" "$DEST"
  echo "PASS: iOS browser assets match the Android shared asset source."
else
  rm -rf "$DEST"
  mkdir -p "$DEST"
  cp -a "$SOURCE"/. "$DEST"/
  echo "Synced $(find "$DEST" -type f | wc -l | tr -d ' ') shared browser assets into iOS resources."
fi
