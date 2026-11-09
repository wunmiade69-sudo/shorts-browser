"""v9.5.39: pattern lock, fingerprint hardening, editor/cleaner/tab upgrades (source contracts)."""
from pathlib import Path
import unittest

JAVA = Path(__file__).resolve().parents[1] / "android/app/src/main/java/com/shorts/downloader"
def src(name): return (JAVA / name).read_text()

class PatternLockTests(unittest.TestCase):
    def test_pattern_has_separate_record_key_and_attempt_counter(self):
        pin = src("VaultPin.java")
        self.assertIn('"pattern.vkey"', pin)
        self.assertIn("shorts_vault_pattern_hardware_v1", pin)
        self.assertIn("vault_pattern_attempts", pin)
        self.assertNotIn("getSharedPreferences(pref,", pin)

    def test_pattern_crypto_validates_and_uses_domain_separated_aad(self):
        crypto = src("VaultPinCrypto.java")
        self.assertIn("validPattern", crypto)
        self.assertIn("shorts-private-vault-pattern-v1", crypto)
        self.assertIn("pattern.length < 6", crypto)

    def test_pattern_view_fills_skipped_dots(self):
        view = src("PatternLockView.java")
        self.assertIn("middle", view)
        self.assertIn("requestDisallowInterceptTouchEvent", view)

    def test_vault_offers_pattern_unlock_and_setup(self):
        vault = src("VaultActivity.java")
        for needle in ("askPattern", "askSetPattern", "Unlock with pattern", "Unlocking with pattern…",
                       "Remove pattern", "patternUnlock.unlock(pattern)"):
            self.assertIn(needle, vault)

class FingerprintHardeningTests(unittest.TestCase):
    def test_stored_key_check_does_not_start_cipher(self):
        bio = src("VaultBiometrics.java")
        start = bio.index("public static boolean storedKeyUsable")
        end = bio.index("private static String aliasFor")
        self.assertNotIn("cipher.init", bio[start:end])
        self.assertNotIn("Cipher.getInstance", bio[start:end])

    def test_real_error_detail_and_single_retry(self):
        vault, bio = src("VaultActivity.java"), src("VaultBiometrics.java")
        self.assertIn("technicalDetail", bio)
        self.assertIn("Throwable t = failure; t != null && depth < 4; t = t.getCause()", bio)
        self.assertIn("enableFingerprint(true)", vault)
        self.assertIn("if (!retried)", vault)

    def test_invalidated_key_is_cleaned_up_on_unlock(self):
        vault = src("VaultActivity.java")
        self.assertIn("VaultBiometrics.isInvalidated(e)", vault)
        self.assertIn("store.disableBiometric(); VaultBiometrics.deleteKey();", vault)

    def test_basic_fingerprint_is_opt_in_and_explained(self):
        vault, storage = src("VaultActivity.java"), src("VaultStorage.java")
        self.assertIn("less secure", vault)
        self.assertIn("offerBasicFingerprint", vault)
        self.assertIn("saveBiometricBasic", storage)
        self.assertIn("'4'", storage)
        # Standard enrolment must still be fingerprint-bound.
        self.assertIn(".setUserAuthenticationRequired(true)", src("VaultBiometrics.java"))

class EditorAndCleanerTests(unittest.TestCase):
    def test_video_export_fixes(self):
        video = src("VideoStudioActivity.java")
        engine = src("AdvancedVideoExportEngine.java")
        self.assertIn("exportCancelled", video)
        self.assertIn("activeTransformer.cancel()", video)
        self.assertIn("Transformer.PROGRESS_STATE_AVAILABLE", video)
        self.assertIn("copyAdvancedExport", video)
        self.assertIn("setEnsureFileStartsOnVideoFrameEnabled", engine)
        self.assertIn("setRemoveAudio", engine)
        self.assertIn("RejectedExecutionException", video)

    def test_photo_export_rerenders_from_original_file(self):
        photo = src("PhotoStudioActivity.java")
        self.assertIn("EXPORT_MAX_SIDE = 4096", photo)
        self.assertIn("full = transform(decoded", photo)
        self.assertIn("WEBP_LOSSY", photo)
        self.assertIn("catch (OutOfMemoryError | Exception tooLarge)", photo)

    def test_trash_expires_after_thirty_days(self):
        self.assertIn("purgeOlderThan", src("CleanerTrashStore.java"))
        self.assertIn("30L * 24L * 60L * 60L * 1000L", src("StorageCleanerActivity.java"))

    def test_tab_switcher_is_a_cached_two_column_grid(self):
        main = src("MainActivity.java")
        self.assertIn("rememberTabPreview", main)
        self.assertIn("tabPreviews", main)
        self.assertIn("i % 2 == 0", main)

if __name__ == "__main__":
    unittest.main()
