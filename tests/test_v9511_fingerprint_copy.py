"""Android fingerprint key wrapper compatibility and concise media terminology."""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT=Path(__file__).resolve().parents[1]
JAVA=ROOT/'android/app/src/main/java/com/shorts/downloader'

class FingerprintAndCopyTests(unittest.TestCase):
    def test_compatibility_envelope_in_real_jvm(self):
        with tempfile.TemporaryDirectory() as tmp:
            cmd=['javac','-d',tmp,str(JAVA/'VaultBiometricEnvelope.java'),
                 str(ROOT/'tests/java/VaultBiometricEnvelopeTest.java')]
            build=subprocess.run(cmd,capture_output=True,text=True,timeout=25)
            self.assertEqual(build.returncode,0,build.stderr)
            run=subprocess.run(['java','-cp',tmp,'com.shorts.downloader.VaultBiometricEnvelopeTest'],
                               capture_output=True,text=True,timeout=20)
            self.assertEqual(run.returncode,0,run.stderr)
            self.assertIn('cryptography checks passed',run.stdout)

    def test_biometric_v1_backward_compatible_and_v2_authenticated(self):
        bio=(JAVA/'VaultBiometrics.java').read_text()
        store=(JAVA/'VaultStorage.java').read_text()
        vault=(JAVA/'VaultActivity.java').read_text()
        for fragment in ('AES/GCM/NoPadding','AES/CBC/NoPadding','AUTH_BIOMETRIC_STRONG',
                         'setUserAuthenticationRequired(true)','BiometricPrompt.CryptoObject',
                         'VaultBiometricEnvelope.integrityTag'):
            self.assertIn(fragment,bio)
        self.assertIn('saveBiometricCompatible(',store)
        self.assertIn("data[3] == '1'",store)
        self.assertIn("data[3] == '2'",store)
        self.assertIn('validIntegrityTag(master, parts[0], parts[1], parts[2])',vault)
        self.assertIn('store.list(master)',vault)
        self.assertIn('store.saveBiometricCompatible(iv, encrypted, tag)',vault)

    def test_clean_vault_and_media_terms(self):
        vault=(JAVA/'VaultActivity.java').read_text()
        html=(ROOT/'android/app/src/main/assets/browser.html').read_text()
        for label in ('Add photos','Add videos','Add music or files','Vault settings',
                      'Save a copy to your phone','Delete from vault'):
            self.assertIn('"'+label+'"',vault)
        for unnecessary in ('IllegalBlockSizeException)', 'AES-256-GCM encryption  ·  Android Keystore',
                            'View privately","', 'Encrypted import complete'):
            self.assertNotIn(unnecessary,vault)
        self.assertIn('Browse, play and save.',html)
        self.assertNotIn('Everything in<br><em>one place.',html)

if __name__=='__main__':unittest.main()
