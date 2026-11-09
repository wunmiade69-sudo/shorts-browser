"""Updater checksum verification, vault KDF upgrade and Animation Studio undo coverage."""
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'android/app/src/main/java/com/shorts/downloader'


class UpdaterVerificationTests(unittest.TestCase):
    def test_updater_verifies_sha256_before_install(self):
        src = (JAVA / 'UpdateActivity.java').read_text()
        for fragment in ('UpdateVerifier.normalizeDigest', 'EXPECTED_SHA256', 'UpdateVerifier.sha256Hex',
                         'UpdateVerifier.matches', 'manager.remove(id)', 'installDownloaded(id)'):
            self.assertIn(fragment, src)
        # The installer may only be reached through promptInstall's verification or the explicit override.
        self.assertEqual(src.count('installDownloaded(id)'), 2)  # only the 'Install anyway' override and the verified path

    @unittest.skipUnless(shutil.which('javac'), 'javac not available')
    def test_update_verifier_in_real_jvm(self):
        with tempfile.TemporaryDirectory() as tmp:
            cmd = ['javac', '-d', tmp, str(JAVA / 'UpdateVerifier.java'), str(ROOT / 'tests/java/UpdateVerifierTest.java')]
            run = subprocess.run(cmd, capture_output=True, text=True, timeout=40)
            self.assertEqual(run.returncode, 0, run.stderr)
            out = subprocess.run(['java', '-cp', tmp, 'com.shorts.downloader.UpdateVerifierTest'],
                                 capture_output=True, text=True, timeout=40)
            self.assertEqual(out.returncode, 0, out.stderr)
            self.assertIn('Update verifier checks passed', out.stdout)


class VaultKdfTests(unittest.TestCase):
    def test_sha256_kdf_with_legacy_fallback_and_migration(self):
        crypto = (JAVA / 'VaultCrypto.java').read_text()
        for fragment in ('PBKDF2WithHmacSHA256', '600_000', 'WRAP_MAGIC_V3', 'needsUpgrade', 'PBKDF2WithHmacSHA1'):
            self.assertIn(fragment, crypto)
        storage = (JAVA / 'VaultStorage.java').read_text()
        self.assertIn('VaultCrypto.needsUpgrade(record)', storage)


class AnimationUndoTests(unittest.TestCase):
    def test_property_and_audio_edits_are_undoable(self):
        src = (JAVA / 'AnimationStudioActivity.java').read_text()
        self.assertGreaterEqual(src.count('new PropertyCommand('), 4)   # text, colour, resize, rename
        self.assertGreaterEqual(src.count('new AudioCommand('), 3)      # add, edit, delete
        self.assertIn('undo.size() > 100', src)


if __name__ == '__main__':
    unittest.main()
