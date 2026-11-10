"""Regression contracts for default browser chooser and strong biometric gate."""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / 'android/app/src/main'
JAVA = SRC / 'java/com/shorts/downloader'

class BrowserAndBiometricTests(unittest.TestCase):
    def test_web_links_are_offered_in_android_browser_chooser(self):
        tree = ET.parse(SRC/'AndroidManifest.xml')
        ns = '{http://schemas.android.com/apk/res/android}'
        act = next(a for a in tree.getroot().find('application').findall('activity')
                   if a.get(ns+'name') == '.MainActivity')
        self.assertEqual(act.get(ns+'exported'), 'true')
        filters = act.findall('intent-filter')
        matching = []
        for filt in filters:
            actions = {e.get(ns+'name') for e in filt.findall('action')}
            cats = {e.get(ns+'name') for e in filt.findall('category')}
            schemes = {e.get(ns+'scheme') for e in filt.findall('data')}
            if 'android.intent.action.VIEW' in actions and {'http','https'} <= schemes:
                matching.append(cats)
        self.assertTrue(matching)
        self.assertTrue(any({'android.intent.category.DEFAULT','android.intent.category.BROWSABLE'} <= c for c in matching))
        main = (JAVA/'MainActivity.java').read_text()
        for fragment in ('openExternalWebIntent(getIntent())', 'onNewIntent(Intent intent)',
                         'Intent.ACTION_VIEW', 'isHttpPage(incoming)', 'RoleManager.ROLE_BROWSER',
                         'createRequestRoleIntent', 'requestDefaultBrowser()'):
            self.assertIn(fragment, main)
        html = (SRC/'assets/browser.html').read_text()
        js = (SRC/'assets/browser.js').read_text()
        self.assertIn('id="chooseDefaultBrowser"', html)
        self.assertIn('shorts://defaultbrowser', js)

    def test_version_and_assets(self):
        gradle = (ROOT/'android/app/build.gradle').read_text()
        html = (SRC/'assets/browser.html').read_text()
        self.assertIn('versionCode 80', gradle)
        self.assertIn('versionName "9.5.55"', gradle)
        self.assertIn('browser.js?v=9.5.55', html)
        self.assertIn('browser.css?v=9.5.55', html)

    def test_fingerprint_strong_keystore_gate_and_previous_data(self):
        b = (JAVA/'VaultBiometrics.java').read_text()
        s = (JAVA/'VaultStorage.java').read_text()
        activity = (JAVA/'VaultActivity.java').read_text()
        for required in ('setAllowedAuthenticators(', 'BIOMETRIC_STRONG',
                         'setUserAuthenticationParameters(15, KeyProperties.AUTH_BIOMETRIC_STRONG)',
                         'setUserAuthenticationRequired(true)', 'promptStrongFingerprint(',
                         'prepareAfterStrongFingerprint(', 'AES/GCM/NoPadding'):
            self.assertIn(required, b)
        self.assertIn('saveBiometricTimed(', s)
        for marker in ("data[3] == '1'", "data[3] == '2'", "data[3] == '3'"):
            self.assertIn(marker, s)
        self.assertIn('store.saveBiometricCompatible(iv, encrypted, tag)', activity)
        self.assertIn('store.list(master)', activity)
        self.assertIn('store.saveBiometricCompatible(iv, encrypted, tag)', activity)
        self.assertIn('VaultBiometrics.prompt(this, encrypt, callback)', activity)

if __name__ == '__main__': unittest.main()
