"""New media/download control regression checks. Requires no Android SDK or Node.js."""
import unittest
import subprocess
import tempfile
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
SRC=ROOT/'android/app/src/main/java/com/shorts/downloader'

class ManagedDownloadsTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.lib=(SRC/'LibraryActivity.java').read_text()
        cls.service=(SRC/'ManagedDownloadService.java').read_text()
        cls.store=(SRC/'ManagedDownloadStore.java').read_text()
        cls.main=(SRC/'MainActivity.java').read_text()
        cls.manifest=(ROOT/'android/app/src/main/AndroidManifest.xml').read_text()
    def test_file_actions_are_real(self):
        for label in ('"Share"','"Rename"','"Compress to ZIP"','"File info"','"Delete"'):
            self.assertIn(label, self.lib)
        self.assertIn('MediaStore.createDeleteRequest', self.lib)
        self.assertIn('MediaStore.createWriteRequest', self.lib)
        self.assertIn('getContentResolver().update(', self.lib)
        self.assertIn('ZipOutputStream', self.lib)
        self.assertIn('ACTION_SEND_MULTIPLE', self.lib)
        self.assertIn('"File deleted"', self.lib)
    def test_bulk_delete_is_confirmed_and_scoped(self):
        self.assertIn('selectAllVisibleDownloads()', self.lib)
        self.assertIn('confirmDeleteSelectedDownloads()', self.lib)
        self.assertIn('"Delete " + count', self.lib)
        self.assertIn('getContentResolver().delete(', self.service)
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE', self.manifest)
    def test_range_resume_and_no_drm_extraction(self):
        self.assertIn('"Range", "bytes=" + offset', self.service)
        self.assertIn('If-Range', self.service)
        self.assertIn('ResumeRange.matches', self.service)
        self.assertIn('"paused"', self.store)
        self.assertIn('"canceled"', self.store)
        self.assertIn('"Videos", "Music", "Files"', self.main)
        self.assertNotIn('yt-dlp', self.main)
        self.assertNotIn('ffmpeg', self.main.lower())
    def test_background_service_has_protected_storage_and_permissions(self):
        self.assertIn('android:foregroundServiceType="dataSync"', self.manifest)
        self.assertIn('android.permission.FOREGROUND_SERVICE_DATA_SYNC', self.manifest)
        self.assertIn('androidx.core.content.FileProvider', self.manifest)
        self.assertIn('android:exported="false"', self.manifest)
    def test_http_content_range_validation(self):
        java = SRC/'ResumeRange.java'
        runner='''package com.shorts.downloader;
public class CheckRange {
public static void main(String[] args) {
 if(!ResumeRange.matches(0,200,null)) throw new AssertionError("fresh transfer");
 if(!ResumeRange.matches(1024,206,"bytes 1024-2047/4096")) throw new AssertionError("valid range");
 if(ResumeRange.matches(1024,206,"bytes 0-1023/4096")) throw new AssertionError("wrong offset");
 if(ResumeRange.matches(1024,206,"bytes 1024-999/4096")) throw new AssertionError("reversed range");
 if(ResumeRange.matches(1024,206,"bytes 1024-2048/2000")) throw new AssertionError("bad total");
 if(ResumeRange.matches(1024,200,null)) throw new AssertionError("server ignored Range");
 if(ResumeRange.matches(1024,206,"garbage")) throw new AssertionError("malformed header");
}
}'''
        with tempfile.TemporaryDirectory() as folder:
            folder=Path(folder)
            (folder/'CheckRange.java').write_text(runner)
            subprocess.run(['javac','-d',str(folder),str(java),str(folder/'CheckRange.java')],check=True,capture_output=True)
            subprocess.run(['java','-cp',str(folder),'com.shorts.downloader.CheckRange'],check=True,capture_output=True)

if __name__ == '__main__': unittest.main()
