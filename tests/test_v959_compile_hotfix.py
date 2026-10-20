"""Guard the v9.5.10 restore-dialog lambda parameter shadowing regression."""
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
VAULT = ROOT / 'android/app/src/main/java/com/shorts/downloader/VaultActivity.java'

class VaultRestoreLambdaHotfixTest(unittest.TestCase):
    def test_restore_dialog_nested_lambda_has_distinct_parameter_names(self):
        source = VAULT.read_text(encoding='utf-8')
        start = source.index('private void askRestorePassword(Uri source)')
        end = source.index('private void runPendingFileAction()', start)
        restore = source[start:end]
        self.assertIn('.setPositiveButton("Restore encrypted files",(d,w)->{', restore)
        self.assertIn('.setPositiveButton("Set PIN",(dialog,which)->askSetPin())', restore)
        self.assertNotIn('.setPositiveButton("Set PIN",(d,w)->askSetPin())', restore)

if __name__ == '__main__':
    unittest.main()
