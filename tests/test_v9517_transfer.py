"""v9.5.17 native Wi-Fi/QR transfer source and JVM wire protocol tests.
Not a replacement for Gradle APK compilation or tests on two Android devices.
"""
from pathlib import Path
import subprocess
import tempfile
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / 'android/app/src/main'
ACTIVITY = (SRC / 'java/com/shorts/downloader/NearbyTransferActivity.java').read_text()
WIRE = (SRC / 'java/com/shorts/downloader/TransferWire.java').read_text()
MANIFEST = (SRC / 'AndroidManifest.xml').read_text()
GRADLE = (ROOT / 'android/app/build.gradle').read_text()


class NativeTransferTests(unittest.TestCase):
    def test_product_version_and_android_permissions(self):
        self.assertIn('versionCode 58', GRADLE)
        self.assertIn('versionName "9.5.33"', GRADLE)
        root=ET.fromstring(MANIFEST)
        android='{http://schemas.android.com/apk/res/android}'
        permissions={e.attrib.get(android+'name') for e in root.findall('uses-permission')}
        for permission in ('INTERNET','CHANGE_WIFI_STATE','ACCESS_WIFI_STATE',
                           'NEARBY_WIFI_DEVICES','ACCESS_FINE_LOCATION','CAMERA'):
            self.assertIn('android.permission.'+permission,permissions)
        self.assertNotIn('android.permission.MANAGE_EXTERNAL_STORAGE',permissions)
        self.assertIn('maxSdkVersion="32"',MANIFEST)

    def test_ui_has_actions_and_lifecycle_cleanup(self):
        for text in ('Send','Receive','Received files','Transfer history','How to connect',
                     'RadarView','showGuide','closeSession','onDestroy','onBackPressed'):
            self.assertIn(text,ACTIVITY)
        self.assertIn('ValueAnimator.areAnimatorsEnabled()',ACTIVITY)
        self.assertIn('Intent.ACTION_OPEN_DOCUMENT',ACTIVITY)
        self.assertIn('Intent.EXTRA_ALLOW_MULTIPLE,true',ACTIVITY)
        self.assertNotIn('VaultStorage.',ACTIVITY)
        self.assertIn('Intent.ACTION_SEND_MULTIPLE',ACTIVITY) # Android native sharing
        self.assertIn('getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)',ACTIVITY)

    def test_direct_wifi_camera_hotspot_pairing(self):
        for text in ('ServerSocket(0)','WifiNetworkSpecifier.Builder()',
                     'startLocalOnlyHotspot(', 'IntentIntegrator(this)', 'QRCodeWriter()',
                     'TransferWire.ticket(', 'TransferWire.parseTicket(',
                     'getSocketFactory().createSocket()', 'approveRequest(new ArrayList<>(files))',
                     'FileProvider.getUriForFile(', 'shorts-transfer-receiver'):
            self.assertIn(text,ACTIVITY)

    def test_crypto_and_bounded_file_stream(self):
        for text in ('AES/GCM/NoPadding','HmacSHA256',
                     'Cipher.DECRYPT_MODE','MessageDigest.isEqual',
                     'MAX_FILES = 100','CHUNK = 49152','MAX_BATCH_BYTES',
                     'getBytes(StandardCharsets.UTF_8)', 'isLanIpv4'):
            self.assertIn(text,WIRE)
        self.assertIn('MessageDigest.getInstance("SHA-256")', (SRC/'java/com/shorts/downloader/TransferSession.java').read_text())
        self.assertIn('TransferWire.verifyHash(', (SRC/'java/com/shorts/downloader/TransferSession.java').read_text())
        self.assertIn('partial.delete()', (SRC/'java/com/shorts/downloader/TransferSession.java').read_text())
        self.assertIn('partial.renameTo(output)', (SRC/'java/com/shorts/downloader/TransferSession.java').read_text())
        self.assertIn('peer.setSoTimeout(90000)', (SRC/'java/com/shorts/downloader/TransferSession.java').read_text())

    def test_jvm_wire_protocol(self):
        java=SRC/'java/com/shorts/downloader/TransferWire.java'
        test=ROOT/'tests/java/TransferWireTest.java'
        with tempfile.TemporaryDirectory() as output:
            c=subprocess.run(['javac','-d',output,str(java),str(test)],capture_output=True,text=True)
            self.assertEqual(0,c.returncode,c.stderr)
            r=subprocess.run(['java','-cp',output,'TransferWireTest'],capture_output=True,text=True)
            self.assertEqual(0,r.returncode,r.stderr)
            self.assertIn('PASS: TransferWire',r.stdout)


if __name__=='__main__': unittest.main()
