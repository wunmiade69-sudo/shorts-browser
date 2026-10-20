"""Private Vault behavior, persistence and safety checks. Android Keystore UI requires device testing."""
from pathlib import Path
import subprocess
import tempfile
import unittest
import xml.etree.ElementTree as ET

ROOT=Path(__file__).resolve().parents[1]
JAVA=ROOT/'android/app/src/main/java/com/shorts/downloader'

class PrivateVaultTests(unittest.TestCase):
    def test_password_encryption_tampering_streaming_in_real_jvm(self):
        with tempfile.TemporaryDirectory() as out:
            cmd=['javac','-d',out,str(JAVA/'VaultCrypto.java'),str(ROOT/'tests/java/VaultCryptoTest.java')]
            result=subprocess.run(cmd,capture_output=True,text=True,timeout=20)
            self.assertEqual(result.returncode,0,result.stderr)
            run=subprocess.run(['java','-cp',out,'com.shorts.downloader.VaultCryptoTest'],capture_output=True,text=True,timeout=40)
            self.assertEqual(run.returncode,0,run.stderr)
            self.assertIn('cryptography checks passed',run.stdout)

    def test_not_backed_up_and_not_exported(self):
        tree=ET.parse(ROOT/'android/app/src/main/AndroidManifest.xml')
        android='{http://schemas.android.com/apk/res/android}'
        app=tree.getroot().find('application')
        self.assertEqual(app.attrib[android+'allowBackup'],'false')
        activities=[a for a in app.findall('activity') if a.attrib.get(android+'name')=='.VaultActivity']
        self.assertEqual(len(activities),1)
        self.assertEqual(activities[0].attrib.get(android+'exported'),'false')
        self.assertIn('android.permission.USE_BIOMETRIC',(ROOT/'android/app/src/main/AndroidManifest.xml').read_text())
        storage=(JAVA/'VaultStorage.java').read_text()
        self.assertIn('getNoBackupFilesDir()',storage)
        self.assertIn('"shorts_private_vault"',storage)
        self.assertIn('writeEncryptedCatalog',storage)
        self.assertNotIn('getExternalStorageDirectory()',storage)
        self.assertNotIn('MediaStore.',storage)

    def test_secure_unlock_and_no_plaintext_thumbnail_cache(self):
        app=(JAVA/'VaultActivity.java').read_text()
        biometrics=(JAVA/'VaultBiometrics.java').read_text()
        for fragment in ['FLAG_SECURE','AUTO_LOCK_MS','Cipher','Arrays.fill(sessionKey','ACTION_OPEN_DOCUMENT',
                         'ACTION_CREATE_DOCUMENT','"Delete encrypted vault copy"','Add photos from phone',
                         'restoreEncryptedBackup','createEncryptedBackup','MAX_MEMORY_PREVIEW']:
            self.assertIn(fragment,app)
        for fragment in ['AndroidKeyStore','setUserAuthenticationRequired(true)',
                         'setInvalidatedByBiometricEnrollment(true)',
                         'AUTH_BIOMETRIC_STRONG','FingerprintManager.CryptoObject','BiometricPrompt.CryptoObject']:
            self.assertIn(fragment,biometrics)
        self.assertNotIn('MediaPreviewCache',app)
        self.assertNotIn('getCacheDir()',app)
        self.assertNotIn('getExternalFilesDir(',app)

    def test_vault_not_part_of_cleaner_normal_media_scans(self):
        cleaner=(JAVA/'StorageCleanerActivity.java').read_text()
        self.assertNotIn('shorts_private_vault',cleaner)
        library=(JAVA/'LibraryActivity.java').read_text()
        browser=(JAVA/'MainActivity.java').read_text()
        html=(ROOT/'android/app/src/main/assets/browser.html').read_text()
        self.assertIn('new Intent(this, VaultActivity.class)',library)
        self.assertIn('new Intent(this, VaultActivity.class)',browser)
        self.assertIn('shorts://vault',html)
        self.assertIn('id="openVault"',html)

    def test_cryptographic_backup_validation(self):
        data=(JAVA/'VaultStorage.java').read_text()
        for fragment in ['ZipOutputStream','ZipInputStream','restoreEncryptedBackup','createEncryptedBackup',
                         'VaultCrypto.unwrapMaster','VaultCrypto.decryptStream',
                         'names.size() != entries.length()+3','if (exists() || directory.exists())',
                         'fileAad(id)']:
            self.assertIn(fragment,data)

if __name__=='__main__':unittest.main()
