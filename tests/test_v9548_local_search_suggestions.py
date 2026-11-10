from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]

class LocalSearchSuggestionTests(unittest.TestCase):
    def test_suggestions_are_built_from_existing_local_data(self):
        js = (ROOT / 'android/app/src/main/assets/browser.js').read_text()
        self.assertIn('function renderSearchSuggestions(rawQuery)', js)
        self.assertIn('getSearchHistory()', js)
        self.assertIn('getRecents()', js)
        self.assertIn("addEventListener('input'", js)
        self.assertIn("addEventListener('keydown'", js)

    def test_suggestions_use_safe_text_rendering_and_are_bounded(self):
        js = (ROOT / 'android/app/src/main/assets/browser.js').read_text()
        self.assertIn('label.textContent = term', js)
        self.assertIn('.slice(0, 6)', js)
        self.assertNotIn('innerHTML = term', js)

    def test_no_remote_suggestion_endpoint_or_new_permission(self):
        js = (ROOT / 'android/app/src/main/assets/browser.js').read_text()
        manifest = (ROOT / 'android/app/src/main/AndroidManifest.xml').read_text()
        self.assertNotIn('suggestqueries', js.lower())
        self.assertNotIn('autocomplete.googleapis', js.lower())
        self.assertNotIn('READ_CONTACTS', manifest)

    def test_release_identity_is_incremented_without_package_change(self):
        app = (ROOT / 'android/app/build.gradle').read_text()
        self.assertIn('versionCode 81', app)
        self.assertIn('versionName "9.5.56"', app)
        self.assertIn('applicationId "com.shorts.downloader"', app)

if __name__ == '__main__':
    unittest.main()
