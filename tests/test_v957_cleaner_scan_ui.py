"""v9.5.10 Cleaner source regression checks; device SAF behaviour still needs APK testing."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / 'android/app/src/main/java/com/shorts/downloader'
CLEANER = (SRC / 'StorageCleanerActivity.java').read_text()

class Cleaner957Tests(unittest.TestCase):
    def test_zip_merges_downloads_with_user_selected_folder(self):
        self.assertIn('enumerateZipsFromGrantedSources(target)', CLEANER)
        self.assertIn('ArrayList<Entry> all = enumerateTrackedZips()', CLEANER)
        self.assertIn('enumerateFolderAndPickedFiles(chosenFolder, "ZIP copies")', CLEANER)
        self.assertIn('knownUris.add(item.key())', CLEANER)
        self.assertIn('ZIP in selected folder', CLEANER)

    def test_zip_by_mime_even_if_filename_is_not_zip(self):
        self.assertIn('"application/zip".equalsIgnoreCase(saved.mime)', CLEANER)
        self.assertIn('"application/x-zip-compressed".equalsIgnoreCase(saved.mime)', CLEANER)
        self.assertIn('if (!zipNamed && !zipMime) continue;', CLEANER)

    def test_zip_can_scan_downloads_without_folder(self):
        self.assertIn('"Show app ZIP downloads"', CLEANER)
        self.assertIn('"Scan a folder for more ZIPs"', CLEANER)
        self.assertIn('else if (folderUri != null || !pickedUris.isEmpty() || "ZIP copies".equals(mode)) startScan(folderUri);', CLEANER)

    def test_all_files_does_not_hide_unique_files(self):
        self.assertIn('default: return "All files";', CLEANER)
        self.assertIn('"Manual".equals(mode)', CLEANER)
        self.assertIn('matches = isDuplicateMode(startedMode) ? findDuplicates(entries) : entries', CLEANER)
        self.assertIn('"Browse all accessible files"', CLEANER)

    def test_duplicate_scan_makes_no_matches_understandable(self):
        self.assertIn('"This scan checked " + scannedCount + " files but found no identical copies.', CLEANER)
        self.assertIn('To see every accessible file, choose All files above.', CLEANER)

    def test_plaintext_review_replaced_with_bounded_structured_layout(self):
        self.assertIn('LinearLayout review = new LinearLayout(this)', CLEANER)
        self.assertIn('reviewMetric("FILES"', CLEANER)
        self.assertIn('reviewMetric("SELECTED SIZE"', CLEANER)
        self.assertIn('"SELECTED FILES"', CLEANER)
        self.assertIn('Math.min(30, chosen.size())', CLEANER)
        self.assertIn('.setView(review)', CLEANER)
        self.assertNotIn('preview.append("\\n• ")', CLEANER)

    def test_premium_result_rows_use_cached_thumbnail_when_accessible(self):
        self.assertIn('MediaPreviewCache.bind(this, preview, entry.uri, kind, entry.size, fallback)', CLEANER)
        self.assertIn('MAX_INLINE_PREVIEWS = 90', CLEANER)
        self.assertIn('item.setOnCheckedChangeListener', CLEANER)
        self.assertIn('read-only', CLEANER)

    def test_bulk_selection_keeps_a_duplicate_copy(self):
        self.assertIn('if (isDuplicateMode()) {', CLEANER)
        self.assertIn('"Select all extras"', CLEANER)
        self.assertIn('"Select files individually"', CLEANER)
        self.assertIn('Deselect at least one copy', CLEANER)

    def test_scoped_access_and_confirmation_remain(self):
        self.assertIn('Intent.ACTION_OPEN_DOCUMENT_TREE', CLEANER)
        self.assertIn('takePersistableUriPermission', CLEANER)
        self.assertIn('"Continue to Android" : "Delete selected"', CLEANER)
        self.assertIn('MediaStore.createTrashRequest', CLEANER)
        self.assertIn('!item.duplicateDigest.equals(contentDigest(item.uri))', CLEANER)
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE', CLEANER)

    def test_file_picker_allows_files_from_restricted_download_folders(self):
        self.assertIn('Intent.ACTION_OPEN_DOCUMENT', CLEANER)
        self.assertIn('Intent.EXTRA_ALLOW_MULTIPLE, true', CLEANER)
        self.assertIn('"Choose individual files to scan"', CLEANER)
        self.assertIn('PICK_FILES = 423', CLEANER)
        self.assertIn('getClipData()', CLEANER)
        self.assertIn('enumeratePickedFiles(selectedMode)', CLEANER)

    def test_individually_picked_files_are_deduplicated_with_folder(self):
        self.assertIn('known.add(item.key())', CLEANER)
        self.assertIn('if (known.add(item.key())) results.add(item);', CLEANER)
        self.assertIn('new ArrayList<>(pickedUris)', CLEANER)

    def test_file_picker_has_scoped_confirmation_guard(self):
        self.assertIn('final ArrayList<Uri> approvedPicked = new ArrayList<>(pickedUris)', CLEANER)
        self.assertIn('approvedPicked.contains(item.uri)', CLEANER)
        self.assertIn('!item.duplicateDigest.equals(contentDigest(item.uri))', CLEANER)

    def test_release_version(self):
        gradle = (ROOT / 'android/app/build.gradle').read_text()
        self.assertIn('versionName "9.5.10"', gradle)
        self.assertIn('versionCode 35', gradle)

if __name__ == '__main__': unittest.main()
