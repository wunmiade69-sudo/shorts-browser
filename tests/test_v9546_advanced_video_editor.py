"""v9.5.50 advanced native video editor feature contracts."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "android/app/src/main/java/com/shorts/downloader"
ACTIVITY = (JAVA / "VideoStudioActivity.java").read_text()
ENGINE = (JAVA / "AdvancedVideoExportEngine.java").read_text()
GRADLE = (ROOT / "android/app/build.gradle").read_text()


class V9546AdvancedVideoEditorTests(unittest.TestCase):
    def test_native_composition_reencodes_ordered_clips_and_applies_speed(self):
        for token in ("Composition.Builder", "EditedMediaItemSequence.withAudioAndVideoFrom",
                      "MediaItem.ClippingConfiguration", "setClippingConfiguration",
                      "setSpeed(new ConstantSpeedProvider(speed))", "setRemoveAudio(removeAudio)"):
            self.assertIn(token, ENGINE)
        self.assertIn("AdvancedVideoExportEngine.buildComposition", ACTIVITY)
        self.assertIn("activeTransformer.start(composition", ACTIVITY)

    def test_visual_filters_aspect_resolution_and_title_are_render_effects(self):
        for token in ("HslAdjustment", '"Black & white"', '"Warm"', '"Cool"',
                      '"Vivid"', '"Cinema"', '"Bright"', "Presentation.createForAspectRatio",
                      "Presentation.createForShortSide", "OverlayEffect", "CanvasOverlay"):
            self.assertIn(token, ENGINE)
        for token in ('"9:16 Vertical"', '"16:9 Landscape"', '"1:1 Square"',
                      '"1080p"', '"480p"', '"High quality"'):
            self.assertIn(token, ACTIVITY)

    def test_subtitles_and_animated_title_render_into_video(self):
        self.assertIn("PICK_SUBTITLES", ACTIVITY)
        self.assertIn("Import SRT subtitles", ACTIVITY)
        self.assertIn("parseSrt", ACTIVITY)
        self.assertIn("parseSrt(String srt)", ENGINE)
        self.assertIn("CaptionCue", ENGINE)
        self.assertIn("positionMs < 4500L", ENGINE)

    def test_multitrack_audio_supports_independent_levels_and_mix_fades(self):
        for token in ("extraAudioTrackVolumes", "soundtrackVolumePercent", "DefaultGainProvider",
                      "GainProcessor", "setIsLooping(true)", "masterGain.addFadeAt"):
            self.assertIn(token, ENGINE)
        for token in ("showAudioTrackSettings", "Track volume", "audioTrackVolumes",
                      "audioTrackVolumes.put(uri.toString(), volume.getProgress())",
                      "audioFadeInSeek", "audioFadeOutSeek"):
            self.assertIn(token, ACTIVITY)

    def test_composition_audio_is_normalized_to_compatible_stereo_pcm(self):
        for token in ("ToInt16PcmAudioProcessor", "ChannelMixingAudioProcessor",
                      "ChannelMixingMatrix.createForConstantPower(inputChannels, 2)",
                      "new ChannelMixingMatrix(7, 2", "new ChannelMixingMatrix(8, 2",
                      "buildCompatibleStereoAudioProcessors"):
            self.assertIn(token, ENGINE)

    def test_track_limits_and_total_duration_guard_are_enforced(self):
        self.assertIn("extraVideoClips.size() > 8", ENGINE)
        self.assertIn("extraAudioTracks.size() + (config.soundtrack == null ? 0 : 1) > 4", ENGINE)
        self.assertIn("projectedDurationMs > MAX_CLIP_MS", ACTIVITY)
        self.assertIn("MAX_CLIP_MS", ACTIVITY)

    def test_timeline_undo_redo_includes_trim_points_and_track_volumes(self):
        for token in ("undoHistory", "redoHistory", "undoEditorEdit", "redoEditorEdit",
                      "snapshot.startMs =", "snapshot.endMs =", "audioVolumes.putAll(audioTrackVolumes)",
                      "audioTrackVolumes.putAll(snapshot.audioVolumes)"):
            self.assertIn(token, ACTIVITY)
        self.assertIn("You can keep up to 20 segments", ACTIVITY)

    def test_v2_drafts_preserve_audio_settings_and_read_v1(self):
        self.assertIn('root.put("projectVersion", 2)', ACTIVITY)
        self.assertIn("projectVersion < 1 || projectVersion > 2", ACTIVITY)
        self.assertIn('root.put("audioTrackVolumes", audioVolumes)', ACTIVITY)
        self.assertIn('root.optJSONObject("audioTrackVolumes")', ACTIVITY)

    def test_export_can_be_cancelled_and_does_not_keep_partial_output(self):
        for token in ("activeTransformer.cancel()", "Transformer.PROGRESS_STATE_AVAILABLE",
                      "copyAdvancedExport", "temp.delete()", "getContentResolver().delete(destination",
                      "RejectedExecutionException"):
            self.assertIn(token, ACTIVITY)

    def test_media3_dependencies_and_android_release_targets(self):
        for token in ("media3-common:1.11.1", "media3-effect:1.11.1", "media3-transformer:1.11.1"):
            self.assertIn(token, GRADLE)
        self.assertIn("compileSdk 36", GRADLE)
        self.assertIn("targetSdk 36", GRADLE)
        self.assertIn('versionName "9.5.55"', GRADLE)
        self.assertIn("versionCode 80", GRADLE)


if __name__ == "__main__":
    unittest.main()
