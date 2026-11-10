"""v9.5.12 preview integration and privacy/safety contracts.

These are source and syntax regression checks; an Android SDK build and device
screenshots are still required to verify actual codec/SAF behaviour.
"""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "android/app/src/main/java/com/shorts/downloader"


class MediaPreviewTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.cache = (SRC / "MediaPreviewCache.java").read_text()
        cls.library = (SRC / "LibraryActivity.java").read_text()
        cls.music = (SRC / "MusicPlayerActivity.java").read_text()

    def test_video_frame_extraction_is_real_and_background_only(self):
        for text in ("MediaMetadataRetriever", "getScaledFrameAtTime", "getFrameAtTime",
                     '"video".equals(kind)', "WORKERS.execute("):
            self.assertIn(text, self.cache)
        self.assertIn("Executors.newFixedThreadPool(2)", self.cache)

    def test_embedded_music_artwork_is_used_not_generic_logo(self):
        self.assertIn("retriever.getEmbeddedPicture()", self.cache)
        self.assertIn("BitmapFactory.decodeByteArray", self.cache)
        self.assertIn('MediaPreviewCache.bind(this, art, row.uri, kind, row.revision', self.library)
        self.assertIn('MediaPreviewCache.bind(this, miniCover, Uri.parse(coverUri), "audio"', self.library)
        self.assertIn('MediaPreviewCache.bind(this, coverImage, Uri.parse(uriText), "audio"', self.music)

    def test_pdf_previews_have_safe_unsupported_fallback(self):
        for text in ("PdfRenderer", "renderer.openPage(0)", "page.render(preview",
                     "if (renderer.getPageCount() < 1)", "return null;"):
            self.assertIn(text, self.cache)
        self.assertIn("Bitmap.Config.ARGB_8888", self.cache)
        self.assertIn("ImageView.ScaleType.FIT_CENTER", self.cache)

    def test_folder_pdf_previews_require_selected_location(self):
        self.assertIn('previewType = file.isDirectory()', self.library)
        self.assertIn('addPreviewAction(file.getUri(), previewType', self.library)
        self.assertIn('addRecentDocuments();', self.library)
        self.assertIn('takePersistableUriPermission(uri', self.library)
        self.assertIn('if (retainedReadAccess) rememberPdf(uri, name)', self.library)
        self.assertIn('if (!"content".equalsIgnoreCase(uri.getScheme())) continue', self.library)

    def test_download_previews_are_completed_only(self):
        self.assertIn('if (state == DownloadManager.STATUS_SUCCESSFUL && !row.previewRequested)', self.library)
        self.assertIn('manager.getUriForDownloadedFile(row.item.id)', self.library)
        self.assertIn('MediaPreviewCache.bind(this, row.icon, savedUri, fileKind.mime', self.library)
        self.assertNotIn('new File(item.url)', self.library)

    def test_real_bitmaps_are_not_tinted_and_stale_rebinds_are_ignored(self):
        self.assertIn('view.setImageTintList(null)', self.cache)
        self.assertIn('key.equals(current.getTag())', self.cache)
        self.assertIn('WeakReference<ImageView>', self.cache)
        self.assertIn('fallback(view, fallbackResource)', self.cache)

    def test_cache_is_app_private_bounded_hashed_and_never_downloads_originals(self):
        for text in ('context.getApplicationContext()', 'getCacheDir()',
                     'MessageDigest.getInstance("SHA-256")',
                     'MAX_DISK_BYTES = 24L * 1024L * 1024L',
                     'MAX_CACHE_MEMORY_KB = 8 * 1024',
                     'MAX_DISK_FILES = 180', 'trimDisk(directory)'):
            self.assertIn(text, self.cache)
        for danger in ('HttpURLConnection', 'HttpsURLConnection', 'DownloadManager.Request',
                       'MediaStore.Files.getContentUri("external")'):
            self.assertNotIn(danger, self.cache)

    def test_decode_limits_and_failure_paths(self):
        self.assertIn('art.length > 5_000_000', self.cache)
        self.assertIn('inSampleSize = sampleSize(', self.cache)
        self.assertIn('catch (Exception | OutOfMemoryError ignored)', self.cache)
        self.assertIn('Math.min(THUMB_EDGE / (float) width', self.cache)

    def test_media_modified_time_invalidation(self):
        self.assertIn('MediaStore.MediaColumns.DATE_MODIFIED', self.library)
        self.assertIn('size ^ (modified << 1)', self.library)
        self.assertIn('file.lastModified() << 1', self.library)

    def test_video_player_loading_poster(self):
        player = (SRC / 'VideoPlayerActivity.java').read_text()
        for required in ('videoPoster = new ImageView(this)',
                         'MediaPreviewCache.bind(this, videoPoster, current, "video"',
                         'MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START',
                         'videoPoster.setVisibility(View.GONE)',
                         'posterParams.topMargin = videoParams.topMargin'):
            self.assertIn(required, player)

    def test_epub_cover_is_extracted_without_unzipping_files(self):
        for required in ('ZipInputStream', 'entry.getName().toLowerCase(', 'name.contains("cover")',
                         'out.size() > 3_000_000', '"epub".equals(kind)', 'return epubCover(context, uri)'):
            self.assertIn(required, self.cache)
        self.assertNotIn('ZipFile(', self.cache)
        self.assertIn('lowerName.endsWith(".epub")', self.library)
        kind = (SRC / 'DownloadFileType.java').read_text()
        self.assertIn('BOOK · EPUB', kind)
        self.assertIn('application/epub+zip', kind)

    def test_release_version_and_nodejs_free(self):
        gradle = (ROOT / 'android/app/build.gradle').read_text()
        html = (ROOT / 'android/app/src/main/assets/browser.html').read_text()
        self.assertIn('versionCode 79', gradle)
        self.assertIn('versionName "9.5.54"', gradle)
        self.assertIn('browser.js?v=9.5.54', html)
        self.assertIn('browser.css?v=9.5.54', html)
        self.assertFalse((ROOT / 'package.json').exists())

    def test_java_syntax_all_sources(self):
        with tempfile.TemporaryDirectory() as temp:
            subprocess.run(['javac', '-d', temp, str(ROOT / 'tests/java/JavaSyntaxAudit.java')],
                           check=True, capture_output=True, text=True)
            result = subprocess.run(['java', '-cp', temp, 'JavaSyntaxAudit', str(SRC)],
                                    check=True, capture_output=True, text=True)
            self.assertIn('errors: 0', result.stdout)
            self.assertIn(f'{len(list(SRC.glob("*.java")))} files', result.stdout)


if __name__ == '__main__':
    unittest.main()
