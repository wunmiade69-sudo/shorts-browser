"""v9.5.18 persistent two-way session and external social-link regression tests.
Source/JVM coverage; GitHub Gradle and real Android devices are still mandatory.
"""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT=Path(__file__).resolve().parents[1]
APP=ROOT/'android/app/src/main/java/com/shorts/downloader'
ACTIVITY=(APP/'NearbyTransferActivity.java').read_text()
SESSION=(APP/'TransferSession.java').read_text()
WIRE=(APP/'TransferWire.java').read_text()
BROWSER=(APP/'MainActivity.java').read_text()
PRIVATE=(APP/'PrivateBrowserActivity.java').read_text()

class PersistentTransferTests(unittest.TestCase):
    def test_session_survives_multiple_batches_and_honors_disconnect(self):
        for token in ('showConnectionAnimation','showConnectedDashboard','Connected to ',
                      'TransferSession established=new TransferSession(', 'showDisconnected',
                      'return approveRequest(new ArrayList<>(files))','showReceivedWhileConnected',
                      'showHistoryWhileConnected','TransferSession established=session;session=null;'):
            self.assertIn(token,ACTIVITY)
        for token in ('OFFER2','ACCEPT2','COMPLETE2','PING2','PONG2','DISCONNECT2',
                      'peer.setSoTimeout(90000)','sendBatch','incoming.onFileFrame',
                      'TransferWire.verifyHash','File.createTempFile'):
            self.assertIn(token,SESSION)
        self.assertIn('final Object inputLock',WIRE)
        self.assertIn('sendPair(byte[] first, byte[] second)',WIRE)

    def test_only_selected_files_and_receiver_approval(self):
        for category in ('Photos','Videos','Music','Files','Apps','Contacts'):
            self.assertIn('"'+category+'"',ACTIVITY)
        self.assertIn('Intent.ACTION_OPEN_DOCUMENT',ACTIVITY)
        self.assertIn('getContentResolver().openInputStream(sendingNow.get(index).uri)',ACTIVITY)
        self.assertNotIn('VaultStorage.',ACTIVITY)
        self.assertIn('listener.approve(peerName,files)',SESSION)
        self.assertIn('partial.delete()',SESSION)

    def test_telegram_and_intent_redirects_need_confirmation(self):
        for code in ('knownAppDomain(target)', 'offerExternalApp(target, source)',
                     'openSafeIntentRedirect(source, target)',
                     'Intent.parseUri(target.toString(),Intent.URI_INTENT_SCHEME)',
                     'Open in ', 'org.telegram.messenger', 'request.isForMainFrame()'):
            self.assertIn(code,BROWSER)
        self.assertIn('Opening another app leaves private browsing',PRIVATE)
        self.assertIn('new android.app.AlertDialog.Builder',PRIVATE)
        self.assertIn('"intent".equals(scheme)',BROWSER)

    def test_transfer_dialog_has_no_removed_screen_callback(self):
        # v9.5.18 removed the former one-shot progress screen. Keep the error
        # dialog informational; accepting it must not navigate or end a session.
        self.assertNotIn('showSendReady(', ACTIVITY)
        self.assertNotIn('"progress".equals(mode)', ACTIVITY)
        self.assertIn('.setPositiveButton("OK",null).show();', ACTIVITY)

    def test_jvm_multiple_and_simultaneous_batches(self):
        with tempfile.TemporaryDirectory() as folder:
            sources=[APP/'TransferWire.java',APP/'TransferSession.java',ROOT/'tests/java/TransferSessionTest.java']
            compiled=subprocess.run(['javac','-d',folder]+[str(p) for p in sources],capture_output=True,text=True)
            self.assertEqual(0,compiled.returncode,compiled.stderr)
            tested=subprocess.run(['java','-cp',folder,'TransferSessionTest'],capture_output=True,text=True,timeout=18)
            self.assertEqual(0,tested.returncode,tested.stderr)
            self.assertIn('PASS: 2-way persistent session',tested.stdout)

if __name__=='__main__':unittest.main()
