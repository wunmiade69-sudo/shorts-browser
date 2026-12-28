"""v9.5.59 regression checks: filtered direct page downloads and a professional selector.

Source/JVM checks only; native Android visuals still need a device or emulator.
"""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "android/app/src/main/java/com/shorts/downloader"


class DirectDownloadScannerTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.scanner = (JAVA / "PageMediaScanner.java").read_text(encoding="utf-8")
        cls.policy = (JAVA / "DirectDownloadPolicy.java").read_text(encoding="utf-8")
        cls.main = (JAVA / "MainActivity.java").read_text(encoding="utf-8")
        cls.sheet = cls.main.split("private void showDownloadSelectionSheet(", 1)[1].split(
            "\n    private ", 1)[0]

    def test_scanner_keeps_required_scan_tokens_and_shrinks_results_before_push(self):
        for token in ("MAX_RESULTS = 100", "static String extensionOf", "m3u8|mpd",
                      "button,[role=button],[onclick]", "a[href],video[src],audio[src],source[src]",
                      "data-url", "formaction", "shadowRoot", "inText", "opus", "rar|7z|apk",
                      "meta[property],meta[name]", "og:video", "og:audio", "el.contentDocument",
                      "scan(el.contentDocument)", "doc.baseURI", "currentSrc",
                      "add(location.href,document.title||", "isDownloadAction(el)",
                      "el.hasAttribute(\\\"download\\\")", "kind=\\\"download\\\"",
                      "String kind = item.optString(\"kind\", \"link\")",
                      "filename:String(fileName||"):
            with self.subTest(token=token):
                self.assertIn(token, self.scanner)
        add_body = self.scanner.split("function add(raw,label,kind,fileName,mime,base,weak)", 1)[1].split(
            "function rawFor(el)", 1)[0]
        self.assertIn("if(seen[key])return;", add_body)
        self.assertIn("if(weak)return;", add_body)
        self.assertLess(add_body.index("if(weak)return;"), add_body.index("out.push({url:u.href"))
        self.assertIn("cleanTitle(label,u,hint)", add_body)

    def test_scanner_delegates_filter_dedupe_and_titles_to_policy(self):
        parse = self.scanner.split("static ArrayList<Entry> parse(String value)", 1)[1]
        for token in ("DirectDownloadPolicy.shouldKeep(kind, url, fileHint, mime, weak)",
                      "DirectDownloadPolicy.canonicalKey(url)",
                      "DirectDownloadPolicy.displayTitle(",
                      "DirectDownloadPolicy.hasDirectExtension(url, fileHint)"):
            self.assertIn(token, parse)
        self.assertLess(parse.index("DirectDownloadPolicy.shouldKeep"),
                        parse.index("Collections.sort(order"))
        self.assertLess(parse.index("Collections.sort(order"), parse.index("sorted.size() < MAX_RESULTS"))

    def test_js_applies_matching_junk_and_tracking_filters(self):
        for token in ("directMime", "tracking", "pageLike", "storeHost", "sharePath", "authPath",
                      "canonical(u)", "seen[key]", "fileFromUrl", "cleanTitle", "basename"):
            self.assertIn(token, self.scanner)

    def test_policy_jvm_behaviour(self):
        with tempfile.TemporaryDirectory() as folder:
            compile_cmd = ["javac", "-d", folder,
                           str(JAVA / "DirectDownloadPolicy.java"),
                           str(ROOT / "tests/java/DirectDownloadPolicyTest.java")]
            result = subprocess.run(compile_cmd, capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            runtime = subprocess.run(["java", "-cp", folder, "com.shorts.downloader.DirectDownloadPolicyTest"],
                                     capture_output=True, text=True, timeout=20)
            self.assertEqual(runtime.returncode, 0, runtime.stdout + runtime.stderr)
            self.assertIn("passed", runtime.stdout)


class ProfessionalDownloadSheetTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.main = (JAVA / "MainActivity.java").read_text(encoding="utf-8")
        cls.sheet = cls.main.split("private void showDownloadSelectionSheet(", 1)[1].split(
            "\n    private ", 1)[0]
        cls.media = cls.main.split("void showPageDownloads()", 1)[1].split(
            "private String downloadLinkCategory", 1)[0]

    def test_sheet_has_professional_header_counts_and_empty_filters_hidden(self):
        for snippet in ('sheetText("Page downloads", 19, WHITE)',
                        "DirectDownloadPolicy.hostLabel(pageUrl)",
                        "int videoCount = 0, audioCount = 0, otherCount = 0;",
                        'if (!"All".equals(category) && categoryCount == 0) continue;',
                        'category + " · " + categoryCount',
                        'sheetText("None selected", 11, MUTED)',
                        "selectedSummary.setText(count == 0 ? \"None selected\" : count + \" selected\");",
                        "selectedSummary.setTextColor(count == 0 ? MUTED : GOLD);"):
            self.assertIn(snippet, self.sheet)

    def test_sheet_rows_show_host_and_filename_detail_and_icon_contracts(self):
        for snippet in ("DirectDownloadPolicy.detailLine(file.url, file.filenameHint)",
                        "icon.setImageResource(downloadLinkIcon(kind));",
                        "icon.setColorFilter(downloadLinkTint(kind));",
                        "icon.setBackground(panelShape(downloadLinkPlate(kind), 11));",
                        'icon.setContentDescription(kind + " file");',
                        "TextView kindLabel = sheetText(kind, 10, downloadLinkTint(kind));",
                        "TextView fileName = sheetText(file.title, 13, WHITE);",
                        'checkbox.setContentDescription("Select " + file.title);',
                        "rowCard.setOnClickListener(v -> checkbox.toggle());",
                        "rowShape.setStroke(dp(1), isChecked ? GOLD : Color.rgb(45, 52, 66));"):
            self.assertIn(snippet, self.sheet)

    def test_footer_is_compact_and_dialog_is_centered(self):
        for snippet in ('downloads.setText("Open Downloads");',
                        'paste.setText("Paste file link");',
                        "secondaryActions.setOrientation(LinearLayout.HORIZONTAL);",
                        "window.setGravity(Gravity.CENTER);",
                        "int contentHeight = dp(352) + Math.min(entries.size(), 4) * dp(72);",
                        "window.setLayout(Math.min(screenWidth - dp(24), dp(424)), dialogHeight);"):
            self.assertIn(snippet, self.sheet)
        self.assertNotIn("window.setGravity(Gravity.RIGHT | Gravity.TOP)", self.sheet)

    def test_category_uses_hint_fallbacks_and_clean_empty_copy(self):
        self.assertIn("PageMediaScanner.extensionOf(entry.url)", self.main)
        self.assertIn("DirectDownloadPolicy.fileExtension(entry.filenameHint)", self.main)
        self.assertIn("DirectDownloadPolicy.fileExtension(DirectDownloadPolicy.filenameFromUrl(entry.url))", self.main)
        self.assertIn('setTitle("No direct files found")', self.media)
        self.assertIn('setPositiveButton("Paste file link"', self.main)
        self.assertIn("app stores and streams are skipped", self.media)
        self.assertNotIn('setTitle("Available files"', self.main)

    def test_existing_selection_controls_are_preserved(self):
        for token in ("selectAll.setOnCheckedChangeListener",
                      "download.setEnabled(count > 0)",
                      "download.setOnClickListener",
                      "pageUrl.equals(source.getUrl())",
                      "enqueueBrowserDownload(file.url",
                      "for (CheckBox row : filteredRows) row.setChecked(false);",
                      "for (String category : new String[]{\"All\", \"Videos\", \"Music\", \"Files\"})"):
            self.assertIn(token, self.sheet)
        self.assertRegex(self.sheet, r"for \(CheckBox row : filteredRows\) row\.setChecked\(false\);")


if __name__ == "__main__":
    unittest.main()
