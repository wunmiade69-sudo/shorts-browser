#!/usr/bin/env python3
"""Verify the built iOS .app declares a real executable before XCTest installs it."""
from __future__ import annotations

import os
import plistlib
import sys
from pathlib import Path


def fail(message: str) -> int:
    print(f"ERROR: {message}", file=sys.stderr)
    return 1


def main() -> int:
    if len(sys.argv) != 2:
        return fail("Usage: verify_app_bundle.py /path/to/ShortsBrowser.app")

    app_path = Path(sys.argv[1]).expanduser().resolve()
    info_path = app_path / "Info.plist"
    if not app_path.is_dir():
        return fail(f"app bundle not found: {app_path}")
    if not info_path.is_file():
        return fail(f"Info.plist is missing: {info_path}")

    try:
        with info_path.open("rb") as handle:
            info = plistlib.load(handle)
    except (OSError, plistlib.InvalidFileException, ValueError) as exc:
        return fail(f"cannot read app Info.plist: {exc}")

    executable = info.get("CFBundleExecutable")
    if not isinstance(executable, str) or not executable.strip():
        return fail("CFBundleExecutable is missing or empty")
    if executable in {"$(EXECUTABLE_NAME)", "${EXECUTABLE_NAME}"} or Path(executable).name != executable:
        return fail(f"CFBundleExecutable is unresolved or unsafe: {executable!r}")

    executable_path = app_path / executable
    if not executable_path.is_file() or not os.access(executable_path, os.X_OK):
        return fail(f"declared executable is missing or not executable: {executable_path}")

    bundle_id = info.get("CFBundleIdentifier")
    if bundle_id != "com.shorts.downloader":
        return fail(f"unexpected bundle identifier: {bundle_id!r}")
    package_type = info.get("CFBundlePackageType")
    if package_type != "APPL":
        return fail(f"unexpected CFBundlePackageType: {package_type!r}")

    print(f"PASS: {app_path.name} contains executable {executable} (bundle {bundle_id})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
