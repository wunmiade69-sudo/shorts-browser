"""v9.5.50 download recovery and safe HTTP Range regression tests."""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'android/app/src/main/java/com/shorts/downloader'


class DownloadReliabilityV9550(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.service = (JAVA / 'ManagedDownloadService.java').read_text()
        cls.store = (JAVA / 'ManagedDownloadStore.java').read_text()
        cls.library = (JAVA / 'LibraryActivity.java').read_text()
        cls.range_java = JAVA / 'ResumeRange.java'
        cls.manifest = (ROOT / 'android/app/src/main/AndroidManifest.xml').read_text()
        cls.gradle = (ROOT / 'android/app/build.gradle').read_text()

    def test_resume_requires_stable_validator_and_never_guesses_offset(self):
        self.assertIn('ResumeRange.validator(item.etag, item.modified)', self.service)
        self.assertIn('if (offset > 0 && resumeValidator.isEmpty())', self.service)
        self.assertIn("Couldn't safely restart the partial file", self.service)
        self.assertIn('setRequestProperty("If-Range", resumeValidator)', self.service)
        self.assertIn('The remote file changed', self.service)

    def test_open_ended_range_must_reach_final_entity_byte(self):
        self.assertIn('ResumeRange.isCompleteOpenEnded(offset, code, contentRange)', self.service)
        self.assertIn('ResumeRange.totalSize(contentRange)', self.service)
        self.assertIn('length != total - offset', self.service)
        self.assertIn('Server returned an incomplete resume range', self.service)

    def test_server_ignoring_range_overwrites_instead_of_appending(self):
        self.assertIn('} else if (offset > 0) {', self.service)
        self.assertIn('offset = 0;', self.service)
        self.assertIn('new FileOutputStream(temp, offset > 0)', self.service)

    def test_queued_jobs_are_live_and_orphaned_jobs_recover_as_paused(self):
        schedule = self.service[self.service.index('private void schedule('):self.service.index('private void stopIfIdle(')]
        self.assertIn('liveJobs.add(id)', schedule)
        self.assertIn('queue.execute(', schedule)
        self.assertIn('liveJobs.remove(id)', schedule)
        self.assertIn('"running".equals(entry.state) || "queued".equals(entry.state)', self.library)
        self.assertIn('!ManagedDownloadService.isLive(entry.id)', self.library)
        self.assertIn('pauseOutstandingJobs("Transfer interrupted', self.service)

    def test_failed_retry_and_confirmed_restart_are_distinct_actions(self):
        self.assertIn('"failed".equals(item.state) ? "Retry" : "Resume"', self.library)
        self.assertIn('"Restart from beginning"', self.library)
        self.assertIn('ACTION_RESTART', self.service)
        self.assertIn('activeConnections.get(id)', self.service)
        self.assertIn('if (active != null) active.disconnect();', self.service)
        self.assertIn('pauseInterruptions.contains(id)', self.service)
        self.assertIn('interruptedByPause && latest != null && "queued".equals(latest.state)', self.service)
        self.assertIn('confirmRestartManaged(item)', self.library)
        self.assertIn('This discards the incomplete part', self.library)

    def test_package_and_permissions_unchanged(self):
        self.assertIn('applicationId "com.shorts.downloader"', self.gradle)
        self.assertIn('versionCode 82', self.gradle)
        self.assertIn('versionName "9.5.57"', self.gradle)
        self.assertNotIn('MANAGE_EXTERNAL_STORAGE', self.manifest)
        self.assertNotIn('android.permission.READ_CONTACTS', self.manifest)

    def test_range_helpers_run_on_plain_jvm(self):
        runner = '''package com.shorts.downloader;
public final class ResumeRangeCheck {
  private static void yes(boolean v, String m) { if (!v) throw new AssertionError(m); }
  private static void no(boolean v, String m) { if (v) throw new AssertionError(m); }
  public static void main(String[] args) {
    yes(ResumeRange.matches(1024, 206, "bytes 1024-2047/4096"), "legacy valid partial range syntax");
    yes(ResumeRange.isCompleteOpenEnded(1024, 206, "bytes 1024-4095/4096"), "complete range");
    no(ResumeRange.isCompleteOpenEnded(1024, 206, "bytes 1024-2047/4096"), "truncated range");
    no(ResumeRange.isCompleteOpenEnded(1024, 206, "bytes 0-4095/4096"), "wrong start");
    no(ResumeRange.isCompleteOpenEnded(1024, 206, "bytes 1024-4095/*"), "unknown total");
    no(ResumeRange.isCompleteOpenEnded(1024, 200, null), "200 is not a resumed range");
    no(ResumeRange.isCompleteOpenEnded(1024, 206, "garbage"), "malformed range");
    yes(ResumeRange.totalSize("bytes 128-255/256") == 256, "total parsing");
    yes("\\\"strong\\\"".equals(ResumeRange.validator("\\\"strong\\\"", "date")), "strong ETag preferred");
    yes("date".equals(ResumeRange.validator("W/\\\"weak\\\"", "date")), "weak ETag rejected");
    yes(ResumeRange.validator("W/\\\"weak\\\"", "").isEmpty(), "no stable validator");
    yes(ResumeRange.validatorMatches("\\\"tag\\\"", "\\\"tag\\\"", null), "same validator");
    no(ResumeRange.validatorMatches("\\\"old\\\"", "\\\"new\\\"", null), "changed validator");
    yes(ResumeRange.validatorMatches("\\\"tag\\\"", null, null), "omitted response validator");
    System.out.println("PASS: 14 HTTP Range and validator cases");
  }
}'''
        with tempfile.TemporaryDirectory() as folder:
            folder = Path(folder)
            check = folder / 'ResumeRangeCheck.java'
            check.write_text(runner)
            subprocess.run(['javac', '-d', str(folder), str(self.range_java), str(check)],
                           check=True, capture_output=True, text=True)
            result = subprocess.run(['java', '-cp', str(folder), 'com.shorts.downloader.ResumeRangeCheck'],
                                    check=True, capture_output=True, text=True)
        self.assertIn('14 HTTP Range', result.stdout)


if __name__ == '__main__':
    unittest.main()
