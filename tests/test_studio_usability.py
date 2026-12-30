"""Source contracts for the native studio UX; not a substitute for device tests."""
from pathlib import Path
import unittest

SRC = Path(__file__).resolve().parents[1] / 'android/app/src/main/java/com/shorts/downloader'


class StudioUsabilityTests(unittest.TestCase):
    def read(self, name):
        return (SRC / (name + '.java')).read_text()

    def test_launcher_prioritises_creative_actions_and_separates_utilities(self):
        source = self.read('MediaStudioActivity')
        for label in ('Edit photo', 'Edit video', 'Create animation', 'Choose a tool', 'File utilities'):
            self.assertIn('"' + label + '"', source)
        for destination in ('PhotoStudioActivity', 'VideoStudioActivity', 'AnimationStudioActivity', 'ArchiveManagerActivity'):
            self.assertIn(destination + '.class', source)
        self.assertLess(source.index('"Create animation"'), source.index('"File utilities"'))
        self.assertIn('back.setFocusable(true)', source)
        self.assertIn('help.setFocusable(true)', source)

    def test_photo_and_video_tools_do_not_require_horizontal_discovery(self):
        ui = self.read('StudioUi')
        self.assertIn('static void addToolChoice', ui)
        self.assertIn('grid.getChildCount() - 1', ui)
        self.assertIn('new LinearLayout.LayoutParams(0, -2, 1f)', ui)
        for name in ('PhotoStudioActivity', 'VideoStudioActivity'):
            source = self.read(name)
            self.assertIn('toolRow.setOrientation(LinearLayout.VERTICAL)', source)
            self.assertIn('StudioUi.addToolChoice(this, row, item)', source)
            self.assertNotIn('toolRail.addView(toolRow)', source)

    def test_photo_empty_state_opens_picker_and_preserves_history(self):
        photo = self.read('PhotoStudioActivity')
        self.assertIn('placeholder.setOnClickListener(v -> pickImage())', photo)
        self.assertIn('Choose a photo, pick a tool, then save a copy.', photo)
        picker = photo.split('private void pickImage()', 1)[1].split('private void loadImage', 1)[0]
        self.assertIn('if (busy)', picker)
        for token in ('undoEdit()', 'redoEdit()', 'saveCopy()', 'setEditingControlsEnabled'):
            self.assertIn(token, photo)

    def test_video_empty_state_and_plain_trim_labels(self):
        video = self.read('VideoStudioActivity')
        self.assertIn('previewPrompt.setOnClickListener(v -> pickVideo())', video)
        self.assertIn('"Set start"', video)
        self.assertIn('"Set end"', video)
        self.assertIn('Choose a video, trim the ends, then export a copy.', video)
        for token in ('requestOutput()', 'pickProject()', 'setEditorBusy(boolean locked)'):
            self.assertIn(token, video)

    def test_panels_are_accessible_and_expose_selection(self):
        for name in ('PhotoStudioActivity', 'VideoStudioActivity'):
            source = self.read(name)
            self.assertIn('close.setMinHeight(StudioUi.dp(this, 48))', source)
            self.assertIn('close.setFocusable(true)', source)
            self.assertIn('close.setContentDescription("Close " + title)', source)
            self.assertIn('entry.getValue().setSelected(selected)', source)
            self.assertIn('ViewCompat.setStateDescription', source)

    def test_animation_separates_tools_and_keeps_simple_layer_access(self):
        animation = self.read('AnimationStudioActivity')
        for title in ('Add to your scene', 'Drawing tools', 'Motion presets', 'Project tools'):
            self.assertIn('"' + title + '"', animation)
        self.assertIn('addToolButton(projectTools, "Layers", this::manageLayers)', animation)
        self.assertNotIn('if (advancedMode) addToolButton(tools, "Layers"', animation)
        self.assertIn('Add something, choose a motion, then preview.', animation)
        for token in ('this::addDrawingFrame', 'this::chooseBrush', 'this::addKeyframeAtPlayhead',
                      'this::manageAudioTracks', 'this::chooseExportFormat', 'scheduleAutosave()'):
            self.assertIn(token, animation)
        self.assertLess(animation.index('StudioUi.add(root, quickActions'),
                        animation.index('StudioUi.add(root, toolGroups'))


if __name__ == '__main__':
    unittest.main()
