#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
REPO_ROOT="$(cd "$ROOT/../.." && pwd)"
if ! command -v swiftc >/dev/null 2>&1; then
  echo "swiftc is required for the syntax-only check" >&2
  exit 2
fi
find "$ROOT/Sources" "$ROOT/Tests" -name '*.swift' -print0 | xargs -0 swiftc -frontend -parse
bash "$REPO_ROOT/scripts/sync_ios_browser_assets.sh" --check
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT
swiftc "$ROOT/Sources/Learning/LAMPPortalConfiguration.swift" "$ROOT/Scripts/config-sanity.swift" -o "$TMP_DIR/config-sanity"
"$TMP_DIR/config-sanity"
echo "PASS: Swift syntax, shared asset parity and portable LAMP host/permission policy checks. This is not an Xcode/iOS SDK build."
