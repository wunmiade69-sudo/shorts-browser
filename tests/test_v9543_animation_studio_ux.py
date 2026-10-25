"""Source contract tests for the v9.5.43 Animation Studio usability pass."""
from pathlib import Path
import re
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "android/app/src/main/java/com/shorts/downloader/AnimationStudioActivity.java"


class AnimationStudioUxTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.source = JAVA.read_text(encoding="utf-8")
        cls.gradle = (ROOT / "android/app/build.gradle").read_text(encoding="utf-8")
        cls.html = (ROOT / "android/app/src/main/assets/browser.html").read_text(encoding="utf-8")

    def test_home_cards_open_distinct_starter_templates(self):
        self.assertIn('() -> promptNewProject("DRAWING")', self.source)
        self.assertIn('() -> promptNewProject("MOTION")', self.source)
        self.assertIn('ensureDrawingObject();', self.source)
        self.assertIn('AnimationProject.AnimObject.text("Make it move!")', self.source)
        self.assertIn('showFirstRunGuide(template)', self.source)

    def test_first_run_guide_teaches_add_move_preview(self):
        self.assertIn('Your first animation · Add → Move → Preview', self.source)
        self.assertIn('Tap Preview to play your cartoon.', self.source)
        self.assertIn('Tap Preview to watch it move.', self.source)

    def test_preview_undo_redo_export_are_outside_scrolling_tool_row(self):
        begin = self.source.index('LinearLayout tools = new LinearLayout(this)')
        end = self.source.index('toolsScroll.addView(tools', begin)
        tools_block = self.source[begin:end]
        for label in ('"Export"', '"Undo"', '"Redo"', '"Preview"'):
            self.assertNotIn(label, tools_block)
        self.assertIn('addSmallButton(quickActions, "Undo", this::undoEdit)', self.source)
        self.assertIn('addSmallButton(quickActions, "Redo", this::redoEdit)', self.source)
        self.assertIn('this::chooseExportFormat', self.source)

    def test_visual_keyframe_lane_and_auto_key_are_present(self):
        self.assertIn('AUTO-KEY  ON', self.source)
        self.assertIn('◆ " + prop + " " + formatTime(key.timeMs)', self.source)
        self.assertIn('marker.setOnClickListener', self.source)
        self.assertIn('replaceKeyframe(movingObject, "x", dragLocalTime', self.source)
        self.assertIn('replaceKeyframe(movingObject, "y", dragLocalTime', self.source)

    def test_selection_toolbar_can_edit_duplicate_and_delete(self):
        for token in ('this::deleteSelectedObject', 'this::duplicateSelectedObject', 'this::editSelectedObject'):
            self.assertIn(token, self.source)
        self.assertIn('private void editSelectedText()', self.source)
        self.assertIn('private void chooseObjectColour()', self.source)
        self.assertIn('private void resizeSelectedObject()', self.source)
        self.assertIn('private static final class RemoveObjectsCommand', self.source)

    def test_character_root_can_be_selected_in_blank_bounds(self):
        self.assertIn('Empty space within a character\'s visible bounds selects its root', self.source)
        self.assertIn('return rootObject;', self.source)

    def test_drawing_tools_are_available_in_simple_drawing_flow(self):
        self.assertIn('if (advancedMode || drawMode || (selectedObject != null && "DRAWING".equals(selectedObject.type)))', self.source)
        self.assertIn('addToolButton(tools, "＋ Frame", this::addDrawingFrame)', self.source)

    def test_current_release_version_is_consistent(self):
        self.assertIn('versionCode 68', self.gradle)
        self.assertIn('versionName "9.5.43"', self.gradle)
        self.assertIn('Version 9.5.43', self.html)
        self.assertIn('browser.css?v=9.5.43', self.html)
        self.assertIn('browser.js?v=9.5.43', self.html)

    def test_all_java_sources_pass_syntax_audit(self):
        audit = ROOT / "tests/java/JavaSyntaxAudit.java"
        with tempfile.TemporaryDirectory() as td:
            subprocess.run(['javac', '-d', td, str(audit)], check=True, capture_output=True, text=True)
            result = subprocess.run(
                ['java', '-cp', td, 'JavaSyntaxAudit', str(ROOT / 'android/app/src/main/java/com/shorts/downloader')],
                check=True, capture_output=True, text=True)
        self.assertIn('errors: 0', result.stdout)


if __name__ == '__main__':
    unittest.main()
