"""Regression tests for the standalone, Node.js-free Android browser."""
from __future__ import annotations
import re
import subprocess
import sys
import unittest
import xml.etree.ElementTree as ET
from html.parser import HTMLParser
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
HTML = ROOT / "android/app/src/main/assets/browser.html"
JS = ROOT / "android/app/src/main/assets/browser.js"
CSS = ROOT / "android/app/src/main/assets/browser.css"
WORKFLOW = ROOT / ".github/workflows/android.yml"

class MarkupAudit(HTMLParser):
    def __init__(self):
        super().__init__()
        self.ids = []
        self.svgs = 0
    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if attrs.get("id"):
            self.ids.append(attrs["id"])
        if tag == "svg":
            self.svgs += 1

class ProjectRegressionTests(unittest.TestCase):
    def test_assets_exist_and_are_not_empty(self):
        for path in (HTML, JS, CSS):
            with self.subTest(path=path.name):
                self.assertTrue(path.is_file())
                self.assertGreater(path.stat().st_size, 100)

    def test_html_has_no_duplicate_ids(self):
        parser = MarkupAudit()
        parser.feed(HTML.read_text(encoding="utf-8"))
        duplicates = sorted({item for item in parser.ids if parser.ids.count(item) > 1})
        self.assertEqual([], duplicates, f"Duplicate DOM IDs: {duplicates}")

    def test_inline_svg_is_well_formed_and_accessible(self):
        source = HTML.read_text(encoding="utf-8")
        # Parse the inline SVG fragments independently as XML.
        fragments = re.findall(r"<svg\b.*?</svg>", source, flags=re.S)
        self.assertTrue(fragments, "Expected inline SVG icon")
        for fragment in fragments:
            ET.fromstring(fragment)
        self.assertIn('aria-hidden="true"', source)

    def test_javascript_dom_ids_exist(self):
        parser = MarkupAudit()
        parser.feed(HTML.read_text(encoding="utf-8"))
        ids = set(parser.ids)
        js = JS.read_text(encoding="utf-8")
        referenced = set(re.findall(r"\\$\\(['\"]#([A-Za-z][A-Za-z0-9_-]*)['\"]\\)", js))
        self.assertFalse(referenced - ids, f"Missing IDs: {sorted(referenced - ids)}")

    def test_no_node_runtime_or_package_manager_in_ci(self):
        workflow = WORKFLOW.read_text(encoding="utf-8").lower()
        self.assertNotRegex(workflow, r"(?m)^\\s*(?:node|npm|npx)\\s")
        for path in ROOT.rglob("*"):
            if ".git" in path.parts or "build" in path.parts:
                continue
            self.assertNotIn(path.name, {"package.json", "package-lock.json", "yarn.lock", "pnpm-lock.yaml"})
            self.assertFalse(path.is_dir() and path.name == "node_modules")

    def test_checker_passes(self):
        result = subprocess.run(
            [sys.executable, str(ROOT / "scripts/check_browser_only.py")],
            cwd=ROOT, text=True, capture_output=True, check=False,
        )
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)

if __name__ == "__main__":
    unittest.main()
