"""v9.5.23 checks for real local Wi-Fi transfer, bilingual hymns and church notes."""
import json
import unittest
from pathlib import Path
from html.parser import HTMLParser

ROOT=Path(__file__).resolve().parents[1]
ASSETS=ROOT/'android/app/src/main/assets'
JAVA=ROOT/'android/app/src/main/java/com/shorts/downloader'

class IdCollector(HTMLParser):
    def __init__(self): super().__init__(); self.ids=set(); self.tabs=[]
    def handle_starttag(self,tag,attrs):
        values=dict(attrs)
        if values.get('id'): self.ids.add(values['id'])
        if tag=='button' and values.get('data-tab'): self.tabs.append(values['data-tab'])

class V9521Features(unittest.TestCase):
    def test_active_send_is_real_local_wifi_not_chooser_only(self):
        java=(JAVA/'SystemShareActivity.java').read_text()
        for feature in ('ServerSocket','Socket','DataInputStream','DataOutputStream',
                        'startReceiverWithPermission','showConnectionDialog','awaitUserApproval',
                        'copyExactly','createDestination','MediaStore.Downloads.EXTERNAL_CONTENT_URI',
                        'FLAG_KEEP_SCREEN_ON','MAX_FILES = 30','BAD_CODE','CODE_OK','ACCEPT','DONE'):
            self.assertIn(feature,java)
        self.assertIn('Intent.createChooser(send, "Share files with")',java)
        self.assertIn('available as a fallback',java.lower())
        self.assertIn('Settings.ACTION_WIFI_SETTINGS',java)
        self.assertIn('Paste receiver details',java)
        self.assertIn('not encrypted in transit',java)
        self.assertIn('String.format(Locale.US, "%06d"',java)

    def test_copy_paste_connection_details_and_security_notice(self):
        java=(JAVA/'SystemShareActivity.java').read_text()
        for token in ('String details = "Shorts Browser Wi-Fi transfer\\nAddress: "',
                      'private void pasteConnectionDetails(EditText address, EditText port, EditText code)',
                      'Matcher ip = Pattern.compile', 'Matcher portMatch = Pattern.compile',
                      'Matcher codeMatch = Pattern.compile', 'not encrypted in transit'):
            self.assertIn(token,java)

    def test_wifi_transfer_streams_files_in_bounded_memory(self):
        java=(JAVA/'SystemShareActivity.java').read_text()
        self.assertIn('BUFFER_SIZE = 32 * 1024',java)
        self.assertIn('copyExactly(InputStream input, OutputStream output, long expected',java)
        self.assertIn('copied - lastReported >= 1024L * 1024L',java)
        self.assertIn('setSoTimeout(120000)',java)
        self.assertIn('safeName(',java)
        self.assertIn('target.discard()',java)

    def test_reading_sections_have_english_and_yoruba_hymns_separate(self):
        page=(ASSETS/'reading/index.html').read_text()
        parser=IdCollector();parser.feed(page)
        self.assertTrue({'bible','hymns-cs','hymns-en','hymns-yo','quran','notes','saved'} <= set(parser.tabs))
        self.assertIn('English Hymns',page)
        self.assertIn('Yoruba Hymns',page)
        js=(ASSETS/'reading/reader.js').read_text()
        for word in ("'hymns-en'","'hymns-yo'","e|","y|","readingName(key)","noteScripture"):
            self.assertIn(word,js)

    def test_hymn_collections_validate_and_have_real_stanzas(self):
        expected=[('hymns-en.json','English',50),('hymns-yo.json','Yoruba',16),('hymns-cs.json','English',11)]
        for filename,language,count in expected:
            data=json.loads((ASSETS/'reading'/filename).read_text(encoding='utf-8'))
            self.assertEqual(language,data['language'])
            self.assertGreaterEqual(len(data['hymns']),count)
            for hymn in data['hymns']:
                self.assertGreaterEqual(len(hymn['stanzas']),2)
                self.assertTrue(all(stanza.strip() for stanza in hymn['stanzas']))
                self.assertTrue(hymn['title'])
        yoruba=json.loads((ASSETS/'reading/hymns-yo.json').read_text(encoding='utf-8'))
        self.assertTrue(all('Public-domain Yoruba translation' in h['rights'] for h in yoruba['hymns']))


    def test_v9523_separate_christian_and_muslim_sections(self):
        page=(ASSETS/'reading/index.html').read_text()
        parser=IdCollector();parser.feed(page)
        self.assertTrue({'faithHome','faithBar','openChristian','openMuslim','faithBack','csHymns'} <= parser.ids)
        self.assertIn('Christian Section',page)
        self.assertIn('Muslim Section',page)
        self.assertIn('https://cherubseraph.org/?page=hymns',page)
        self.assertIn('https://www.cshymns.sogapps.com/hymnBook',page)
        code=(ASSETS/'reading/reader.js').read_text()
        for part in ("'hymns-cs'", "function showFaithHome()", "function openFaith(group,target)", "b.dataset.faith===faithGroup"):
            self.assertIn(part,code)

    def test_church_notes_capture_date_place_and_service_context(self):
        page=(ASSETS/'reading/index.html').read_text()
        parser=IdCollector();parser.feed(page)
        fields={'noteTitle','noteDate','noteTime','noteChurch','noteLocation','noteService',
                'noteSpeaker','noteScripture','noteTopic','noteTags','noteBody'}
        self.assertTrue(fields<=parser.ids)
        js=(ASSETS/'reading/reader.js').read_text()
        for field in ('date:$(\'noteDate\').value','time:$(\'noteTime\').value',
                      'church:$(\'noteChurch\').value','location:$(\'noteLocation\').value',
                      'service:$(\'noteService\').value','speaker:$(\'noteSpeaker\').value',
                      'scripture:$(\'noteScripture\').value','topic:$(\'noteTopic\').value',
                      'tags:$(\'noteTags\').value','function noteSummary(entry)'):
            self.assertIn(field,js)
        self.assertIn('entry.date',js)
        self.assertIn('note.updated>notes[i].updated',js)

    def test_release_version_and_guide_are_updated(self):
        gradle=(ROOT/'android/app/build.gradle').read_text()
        html=(ASSETS/'browser.html').read_text()
        guide=(ASSETS/'browser.js').read_text()
        self.assertIn('versionCode 82',gradle)
        self.assertIn('versionName "9.5.57"',gradle)
        self.assertIn('Version 9.5.57',html)
        self.assertIn('local Wi-Fi',guide)
        self.assertIn('hymnbooks are in their own sections',guide)
        self.assertIn('church, location, service, speaker, Bible passage',guide)

if __name__=='__main__': unittest.main()
