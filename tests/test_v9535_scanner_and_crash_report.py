"""Contracts for the v9.5.35 scanner improvements, lazy tab restore and local crash report."""
import unittest
from pathlib import Path

SRC = Path(__file__).resolve().parents[1] / "android/app/src/main/java/com/shorts/downloader"


class ScannerAndCrashReportTests(unittest.TestCase):
    def read(self, name):
        return (SRC / name).read_text(encoding="utf-8")

    def test_scanner_covers_buttons_query_links_shadow_dom_and_more_types(self):
        scanner = self.read("PageMediaScanner.java")
        for needle in ("button,[role=button],[onclick]", "data-url", "formaction", "shadowRoot",
                       "inText", "opus", "rar|7z|apk", "(?:$|[?#&;])", "MAX_RESULTS = 100",
                       "static String extensionOf"):
            self.assertIn(needle, scanner)
        # Streaming playlists remain excluded.
        self.assertIn("m3u8|mpd", scanner)
        self.assertNotIn("shouldInterceptRequest", scanner)

    def test_results_are_ranked_before_the_cap_is_applied(self):
        scanner = self.read("PageMediaScanner.java")
        self.assertIn("Collections.sort(order", scanner)
        self.assertLess(scanner.index("Collections.sort(order"), scanner.index("sorted.size() < MAX_RESULTS"))

    def test_category_uses_extension_helper_and_page_loading_warning_exists(self):
        main = self.read("MainActivity.java")
        self.assertIn("PageMediaScanner.extensionOf(entry.url)", main)
        self.assertIn("current.getProgress() < 100", main)

    def test_saved_tabs_load_lazily(self):
        main = self.read("MainActivity.java")
        for needle in ("deferredTabUrls", "restoringTabs", "loadDeferredTab(webView)",
                       "url = deferredTabUrls.get(tab)"):
            self.assertIn(needle, main)
        restore = main[main.index("private void restoreSavedTabs()"):main.index("private void loadDeferredTab")]
        self.assertNotIn("tab.loadUrl(url)", restore)

    def test_crash_report_is_local_and_wired_in(self):
        crash = self.read("CrashReport.java")
        self.assertIn("setDefaultUncaughtExceptionHandler", crash)
        self.assertIn("getHistoricalProcessExitReasons", crash)
        self.assertNotIn("HttpURLConnection", crash)
        self.assertIn("CrashReport.install(this)", self.read("BrowserApp.java"))
        self.assertIn("showPreviousCrashReport();", self.read("MainActivity.java"))


if __name__ == "__main__":
    unittest.main()
