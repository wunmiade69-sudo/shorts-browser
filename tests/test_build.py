"""Offline compatibility checks; requires only Python, bash, and a JDK for Java tests."""
from __future__ import annotations

from pathlib import Path
import os
import subprocess
import tempfile
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
JAVA_SRC = ROOT / "android/app/src/main/java/com/shorts/downloader"

class CompatibilityTests(unittest.TestCase):
    def test_workflow_android_sdk_is_provisioned_explicitly(self):
        workflow = (ROOT / ".github/workflows/android.yml").read_text()
        self.assertIn("ubuntu-24.04", workflow)
        self.assertIn("bash scripts/install_android_sdk.sh", workflow)
        self.assertNotIn("android-actions/setup-android@v3", workflow)
        self.assertIn("gradle -p android assembleDebug", workflow)
        self.assertIn("actions/upload-artifact@v4", workflow)

    def test_job_env_uses_allowed_github_context(self):
        """The runner context is not allowed in jobs.<job_id>.env."""
        source = (ROOT / ".github/workflows/android.yml").read_text()
        job_env = source.split("    env:\n", 1)[1].split("    steps:\n", 1)[0]
        self.assertNotIn("runner.", job_env, "Runner context cannot be used in job env")
        self.assertIn("${{ github.workspace }}/.android-sdk", (ROOT / ".github/workflows/android.yml").read_text())

    def test_shell_script_syntax(self):
        subprocess.run(["bash", "-n", str(ROOT / "scripts/install_android_sdk.sh")], check=True)

    def test_sdk_installation_existing_tools_no_network(self):
        with tempfile.TemporaryDirectory() as tmp:
            sdk = Path(tmp) / "sdk"
            tool = sdk / "cmdline-tools/latest/bin/sdkmanager"
            tool.parent.mkdir(parents=True)
            tool.write_text("""#!/usr/bin/env bash
set -e
if [[ "$1" == "--version" ]]; then echo 'mock-sdkmanager'; exit 0; fi
if [[ "$2" == "--install" ]]; then
  if [[ "$3" == 'platforms;android-36' ]]; then mkdir -p "$ANDROID_SDK_ROOT/platforms/android-36"; touch "$ANDROID_SDK_ROOT/platforms/android-36/android.jar"; fi
  if [[ "$3" == 'build-tools;35.0.0' ]]; then mkdir -p "$ANDROID_SDK_ROOT/build-tools/35.0.0"; touch "$ANDROID_SDK_ROOT/build-tools/35.0.0/aapt2"; fi
fi
""")
            tool.chmod(0o755)
            result = subprocess.run(["bash", str(ROOT / "scripts/install_android_sdk.sh")],
                                    env={**os.environ, "ANDROID_SDK_ROOT": str(sdk), "ANDROID_HOME": str(sdk)},
                                    capture_output=True, text=True, timeout=10)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            self.assertIn("Android SDK ready", result.stdout)

    def test_playback_math_behaviour_using_java(self):
        with tempfile.TemporaryDirectory() as folder:
            compile_cmd = ["javac", "-d", folder,
                           str(JAVA_SRC / "PlaybackMath.java"),
                           str(ROOT / "tests/java/PlaybackMathTest.java")]
            result = subprocess.run(compile_cmd, capture_output=True, text=True, timeout=15)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            runtime = subprocess.run(["java", "-cp", folder, "com.shorts.downloader.PlaybackMathTest"],
                                     capture_output=True, text=True, timeout=10)
            self.assertEqual(runtime.returncode, 0, runtime.stdout + runtime.stderr)

    def test_android_launcher_vector_valid_and_branded(self):
        icon = ROOT / "android/app/src/main/res/drawable/ic_launcher.xml"
        root = ET.parse(icon).getroot()
        paths = root.findall("path")
        self.assertGreaterEqual(len(paths), 4)
        self.assertIn("#D4A84F", icon.read_text())
        self.assertIn("#E7C774", icon.read_text())

    def test_video_player_accessible_controls(self):
        src = (JAVA_SRC / "VideoPlayerActivity.java").read_text()
        for required in ("Video timeline", "Rewind 10 seconds", "Forward 10 seconds", "Brightness",
                         "Volume", "Playback speed", "Rotate video", "onPause", "onDestroy"):
            with self.subTest(required=required):
                self.assertIn(required, src)
        self.assertNotIn("MediaController", src)

if __name__ == "__main__":
    unittest.main()
