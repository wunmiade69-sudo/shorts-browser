"""v9.5.58 UI polish checks: warm light palette, native tab cards/badge and download-sheet icons.

These are source-level contracts; native Android visuals still require device/emulator verification.
"""
from pathlib import Path
import re
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "android/app/src/main/assets"
SRC = ROOT / "android/app/src/main/java/com/shorts/downloader"
DRAWABLES = ROOT / "android/app/src/main/res/drawable"


def _relative_luminance(hex_color):
    value = hex_color.lstrip("#")
    channels = [int(value[i:i + 2], 16) / 255.0 for i in (0, 2, 4)]
    linear = [c / 12.92 if c <= 0.07928 else ((c + 0.055) / 1.055) ** 2.4 for c in channels]
    return 0.2126 * linear[0] + 0.7152 * linear[1] + 0.0722 * linear[2]


def _contrast(foreground, background):
    a = _relative_luminance(foreground)
    b = _relative_luminance(background)
    lighter, darker = max(a, b), min(a, b)
    return (lighter + 0.05) / (darker + 0.05)


class LightThemePolishTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.html = (ASSETS / "browser.html").read_text(encoding="utf-8")
        cls.css = (ASSETS / "browser.css").read_text(encoding="utf-8")
        cls.js = (ASSETS / "browser.js").read_text(encoding="utf-8")
        cls.polish_css = cls.css.split("/* v9.5.58", 1)[1]

    def test_light_palette_is_warm_paper_and_brass_with_readable_contrast(self):
        for token in (
                "html[data-theme=\"light\"]{",
                "color-scheme:light;",
                "--bg:#f5f2ec;",
                "--surface:#fffdf9;",
                "--surface-2:#f1ece3;",
                "--border:#e2dbce;",
                "--text:#1c1a17;",
                "--muted:#686157;",
                "--brand:#8a5a12;",
                "--brand-2:#7a4f0e;"):
            self.assertIn(token, self.polish_css)
        # Body text, muted copy and brass actions clear WCAG AA on light surfaces.
        self.assertGreaterEqual(_contrast("#1c1a17", "#f5f2ec"), 7.0)
        self.assertGreaterEqual(_contrast("#686157", "#f5f2ec"), 4.5)
        self.assertGreaterEqual(_contrast("#8a5a12", "#fffdf9"), 4.5)
        self.assertGreaterEqual(_contrast("#ffffff", "#8a5a12"), 4.5)
        self.assertGreaterEqual(_contrast("#7a4f0e", "#fffdf9"), 4.5)

    def test_light_mode_repaints_hero_nav_search_settings_guide_and_privacy(self):
        for selector in (
                "html[data-theme=\"light\"] .hero-card{",
                "html[data-theme=\"light\"] .hero-search{",
                "html[data-theme=\"light\"] .action-tile{",
                "html[data-theme=\"light\"] .bottom-nav{",
                "html[data-theme=\"light\"] .bottom-nav .bottom-item.active{",
                "html[data-theme=\"light\"] .search-submit{background:var(--brand);color:#fff}",
                "html[data-theme=\"light\"] .settings-card{",
                "html[data-theme=\"light\"] .privacy-shield-card{",
                "html[data-theme=\"light\"] .privacy-shield-orbit{display:none}",
                "html[data-theme=\"light\"] .guide-dialog{",
                "html[data-theme=\"light\"] .guide-actions .guide-next{background:var(--brand);color:#fff}"):
            self.assertIn(selector, self.polish_css)
        # Dark brand identity stays dark/gold; the active nav item no longer uses a clipped top stripe.
        self.assertIn(".hero-card{background:linear-gradient(155deg,#1c2029,#141820)", self.polish_css)
        self.assertIn(".bottom-nav .bottom-item.active{background:rgba(212,168,79,.11);color:var(--brand-2);box-shadow:none}",
                      self.polish_css)
        self.assertNotIn("env(safe-area-inset-bottom)", self.polish_css)

    def test_theme_aware_tile_plates_replace_inline_home_colors(self):
        self.assertIn('class="tile-icon reading"', self.html)
        self.assertIn('class="tile-icon studio"', self.html)
        self.assertNotIn('style="background:#302b44', self.html)
        self.assertNotIn('style="background:rgba(129,105,211', self.html)
        for rule in (".tile-icon.reading{background:#302b44;color:#dbcbff}",
                     ".tile-icon.studio{background:rgba(129,105,211,.17);color:#c6b8ff}",
                     'html[data-theme="light"] .tile-icon.reading{background:#f0e9f8;color:#5d3d86}',
                     'html[data-theme="light"] .tile-icon.studio{background:#eeebfa;color:#514196}'):
            self.assertIn(rule, self.polish_css)

    def test_theme_color_metadata_matches_the_webview_backgrounds(self):
        self.assertIn("theme === 'light' ? '#f5f2ec' : '#0f1115'", self.js)
        self.assertNotIn("theme === 'light' ? '#f4f5f7'", self.js)


class NativeTabCardPolishTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.main = (SRC / "MainActivity.java").read_text(encoding="utf-8")
        cls.dialog = cls.main.split("private void showTabsDialog()", 1)[1].split(
            "/** Saves a small picture", 1)[0]
        cls.capture = cls.main.split("private Bitmap captureTabPreview(WebView tab)", 1)[1].split(
            "private void closeCurrentTab", 1)[0]
        cls.badge = cls.main.split("private void addTabCountButton", 1)[1].split(
            "private void showFullScreenVideo", 1)[0]

    def test_preview_is_cover_cropped_from_the_top_instead_of_letterboxed(self):
        self.assertIn("float scale = Math.max(width / (float) measuredWidth, height / (float) measuredHeight);",
                      self.capture)
        self.assertIn("canvas.translate(offsetX, 0f);", self.capture)
        self.assertIn("float offsetX = (width - measuredWidth * scale) / 2f;", self.capture)
        self.assertNotIn("Math.min(width / (float) measuredWidth", self.capture)
        self.assertNotIn('sheetText("Tab preview"', self.capture)
        # Compact memory contract remains unchanged.
        self.assertIn("Bitmap.Config.RGB_565", self.capture)
        self.assertIn("dp(176)", self.capture)
        self.assertIn("dp(128)", self.capture)

    def test_tab_cards_clip_rounded_preview_and_supply_a_fallback_tile(self):
        self.assertIn("previewFrame.setClipToOutline(true);", self.dialog)
        self.assertIn("previewShape.setCornerRadius(dp(12));", self.dialog)
        self.assertIn("preview.setScaleType(ImageView.ScaleType.CENTER_CROP);", self.dialog)
        self.assertIn("previewFrame.addView(preview, new FrameLayout.LayoutParams(-1, -1));", self.dialog)
        self.assertNotIn("preview.setBackgroundColor(Color.rgb(13, 16, 22));", self.dialog)
        for token in ('sheetText("CURRENT", 8, panel)',
                      "String seed = appTab ? (searchTab ? \"Search\" : settingsTab ? \"Settings\" : \"Shorts Browser\")",
                      'TextView hint = sheetText(appTab ? "On-device" : "Tap to open", 10, muted);',
                      'if (appTab) location = "On-device page";'):
            self.assertIn(token, self.dialog)
        # App pages no longer show the internal asset host in tab cards.
        self.assertIn("trimmed.contains(\"appassets.androidplatform.net\")", self.dialog)
        self.assertIn('displayName = appTab ? "Start page" : "New tab";', self.dialog)
        self.assertIn('if (searchTab) displayName = "Search";', self.dialog)
        self.assertIn('else if (settingsTab) displayName = "Settings";', self.dialog)

    def test_tab_badge_is_end_aligned_and_expands_for_two_digits(self):
        self.assertIn("new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.TOP | Gravity.END)", self.badge)
        self.assertIn("panelShape(Color.rgb(212, 168, 79), 8)", self.badge)
        self.assertNotIn("tabCountBadge.setTranslationX(dp(13));", self.badge)
        self.assertNotIn("badgeLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;", self.badge)
        self.assertIn("tabCountBadge.setTextSize(9)", self.badge)
        self.assertIn("int width = dp(count > 9 ? 23 : 16);", self.badge)
        self.assertIn("badgeLp.width = width;", self.badge)
        self.assertIn("tabCountBadge.setText(Integer.toString(count));", self.badge)
        self.assertIn("tabCountBadge.setPadding(count > 9 ? dp(3) : 0, 0, count > 9 ? dp(3) : 0, 0);", self.badge)


class DownloadSheetIconTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.main = (SRC / "MainActivity.java").read_text(encoding="utf-8")
        cls.sheet = cls.main.split("private void showDownloadSelectionSheet(", 1)[1].split(
            "\n    private ", 1)[0]
        cls.icons = cls.main.split("private int downloadLinkIcon(String kind)", 1)[1].split(
            "private int downloadLinkTint(String kind)", 1)[0]

    def test_each_download_type_maps_to_its_vector_drawable(self):
        for mapping in (
                'if ("VIDEO".equals(kind)) return R.drawable.ic_file_video;',
                'if ("AUDIO".equals(kind)) return R.drawable.ic_file_audio;',
                'if ("PDF".equals(kind) || "DOCUMENT".equals(kind)) return R.drawable.ic_file_document;',
                'if ("ARCHIVE".equals(kind)) return R.drawable.ic_file_archive;',
                'if (kind != null && kind.startsWith("APP")) return R.drawable.ic_file_app;',
                'return R.drawable.ic_file_generic;'):
            self.assertIn(mapping, self.icons)
        ns = {"a": "http://schemas.android.com/apk/res/android"}
        for name in ("ic_file_video", "ic_file_audio", "ic_file_document", "ic_file_archive",
                     "ic_file_app", "ic_file_generic"):
            with self.subTest(icon=name):
                root = ET.parse(DRAWABLES / f"{name}.xml").getroot()
                self.assertEqual("vector", root.tag)
                self.assertEqual(root.attrib[f"{{{ns['a']}}}viewportWidth"], "24")

    def test_sheet_rows_show_icon_plate_metadata_and_keep_checkbox_selection_contract(self):
        for snippet in (
                "icon.setImageResource(downloadLinkIcon(kind));",
                "icon.setColorFilter(downloadLinkTint(kind));",
                "icon.setBackground(panelShape(downloadLinkPlate(kind), 11));",
                'icon.setContentDescription(kind + " file");',
                "TextView kindLabel = sheetText(kind, 10, downloadLinkTint(kind));",
                "TextView fileName = sheetText(file.title, 13, WHITE);",
                "checkbox.setContentDescription(\"Select \" + file.title);",
                "rowCard.setOnClickListener(v -> checkbox.toggle());",
                "rowCards.get(j).setVisibility(shown ? View.VISIBLE : View.GONE);",
                "filteredRows.get(j).setVisibility(shown ? View.VISIBLE : View.GONE);",
                "rowShape.setStroke(dp(1), isChecked ? GOLD : Color.rgb(45, 52, 66));"):
            self.assertIn(snippet, self.sheet)
        self.assertNotIn('checkbox.setText(downloadLinkCategory(entries.get(i))', self.main)
        self.assertRegex(self.sheet, re.compile(r"for \(CheckBox row : filteredRows\) row\.setChecked\(false\);"))


if __name__ == "__main__":
    unittest.main()
