"""Android 7+ UI/update contract checks (not a substitute for APK/device tests)."""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ROOT=Path(__file__).resolve().parents[1]
JAVA=ROOT/'android/app/src/main/java/com/shorts/downloader'

class CleanerAndUpdateChecks(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.cleaner=(JAVA/'StorageCleanerActivity.java').read_text()
        cls.updater=(JAVA/'UpdateActivity.java').read_text()
        cls.main=(JAVA/'MainActivity.java').read_text()
        cls.settings=(ROOT/'android/app/src/main/assets/browser.html').read_text()
        cls.workflow=(ROOT/'.github/workflows/android.yml').read_text()

    def test_cleaner_boxed_responsive_modes(self):
        for text in ('modePicker = text', 'setItems(labels', 'touchBackground','modeLabel','setStroke','ScrollView scroll', 'openHelp()', 'closeHelp()'):
            self.assertIn(text,self.cleaner)
        self.assertEqual(self.settings.count('id="openUpdates"'),1)

    def test_cleaner_subtle_animation_and_haptics(self):
        for text in ('ValueAnimator.areAnimatorsEnabled()', 'animateContent()', 'HapticFeedbackConstants.VIRTUAL_KEY', 'scanProgress.setVisibility(View.VISIBLE)', 'scanProgress.setVisibility(View.GONE)'):
            self.assertIn(text,self.cleaner)

    def test_cleaner_requires_confirmation_and_keeps_copy(self):
        for text in ('selected.clear()', 'Leave one file unchecked', 'createTrashRequest', 'DocumentsContract.deleteDocument','setPositiveButton(useAndroidTrash ?'):
            self.assertIn(text,self.cleaner)
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE',self.cleaner)

    def test_updates_only_one_settings_entry_and_native_route(self):
        self.assertIn('shorts://updates', (ROOT/'android/app/src/main/assets/browser.js').read_text())
        self.assertIn('new Intent(this, UpdateActivity.class)',self.main)
        manifest=ET.parse(ROOT/'android/app/src/main/AndroidManifest.xml').getroot()
        names=[a.attrib.get('{http://schemas.android.com/apk/res/android}name') for a in manifest.find('application').findall('activity')]
        self.assertEqual(names.count('.UpdateActivity'),1)

    def test_update_uses_public_release_and_android_installer(self):
        for word in ('shorts-browser-updates/releases/latest','compareVersions(', 'DownloadManager.Request', 'canRequestPackageInstalls()', 'ACTION_MANAGE_UNKNOWN_APP_SOURCES', 'Intent.ACTION_VIEW', 'FLAG_GRANT_READ_URI_PERMISSION','getUriForDownloadedFile','isTrustedReleaseAsset'):
            self.assertIn(word, self.updater)
        self.assertNotIn('su -c',self.updater)
        self.assertNotIn('REQUEST_DELETE_PACKAGES', self.updater)

    def test_release_signing_is_optional_and_secret_based(self):
        config=(ROOT/'android/app/build.gradle').read_text()
        self.assertIn("signingConfig signingConfigs.production",config)
        for key in ('SHORTS_KEYSTORE_BASE64','SHORTS_KEYSTORE_PASSWORD','SHORTS_KEY_ALIAS','SHORTS_KEY_PASSWORD'):
            self.assertIn('secrets.'+key,self.workflow)
        self.assertIn('assembleRelease',self.workflow)
        self.assertIn('assembleDebug',self.workflow)
        self.assertIn('signed-update-apk',self.workflow)
        self.assertNotIn('npm install',self.workflow)

    def test_min_android_and_version_bump(self):
        gradle=(ROOT/'android/app/build.gradle').read_text()
        self.assertIn('minSdk 24',gradle)
        self.assertIn('versionCode 71',gradle)
        self.assertIn('versionName "9.5.46"',gradle)

if __name__=='__main__': unittest.main()
