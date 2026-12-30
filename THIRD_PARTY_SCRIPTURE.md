# Reading Library text provenance and notices

## King James Version Bible (KJV)

- Original translation: Authorized King James Version, public domain in the United States. Note that Crown rights may apply in the United Kingdom.
- Repository used at build time: `aruljohn/Bible-kjv` — https://github.com/aruljohn/Bible-kjv (MIT license for repository files).
- All 66 KJV book JSON files are committed in `android/app/src/main/assets/scripture/kjv/` and bundled with the app: 1,189 chapters and 31,102 verses, plus the canonical 66-book index. The index carries `testament` and `section` metadata for ten shelves: Law, History, Poetry & Wisdom, Major Prophets, Minor Prophets, Gospels, Church History, Pauline Epistles, General Epistles and Prophecy.
- `scripts/prepare_kjv.py` can refresh the validated corpus from the upstream repository, and `scripts/check_scripture_assets.py --complete-kjv` verifies all 66 files, chapter counts and verse counts. GitHub Actions and the Gradle pre-build check fail if a required file is missing or counts do not match, instead of shipping an incomplete offline Bible.

## Hymns

- **English Hymns (50 bundled):** curated public-domain hymn texts and translations, with stanzas, refrains where applicable, themes, tunes, meters, topics, scripture references, source links and concise rights notes. Sources include Hymnary.org (https://hymnary.org), The Open Hymnal Project (https://openhymnal.org) and The Cyber Hymnal (https://nethymnal.org). Hymn Desk public-domain metadata (https://github.com/dexidiagi-cloud/hymn-desk) was used to cross-check texts and attribution. Public-domain status varies by country and hymnal edition; wording and tune arrangements vary between hymnals. Rights notes are provided for information and are not legal advice.
- **Yoruba Hymns (16 bundled):** public-domain Yoruba-language translations drawn from the Church Missionary Society *Iwe Orin Mimo* tradition (19th–early 20th century), normalised to modern Yoruba orthography and arranged by theme. They are historical hymn translations, not a reproduction of the modern Cherubim & Seraphim (C&S) hymnbook.
- **C&S Classics (11 bundled):** public-domain hymns historically sung in Cherubim & Seraphim worship (for example "Awake, My Soul, and with the Sun", "Abide with Me", "Lead, Kindly Light", "Pleasant Are Thy Courts Above"). These texts were sourced from independent public-domain archives (Hymnary.org, The Cyber Hymnal, The Open Hymnal Project), **not** copied from any C&S website or app. Each entry carries its original author, tune, meter and source link.
- **Copyrighted C&S material is not bundled:** the official C&S hymnbook (first published 1962) and its modern English/Yoruba translations and arrangements are copyrighted. Shorts Browser does not scrape, bulk-copy or redistribute protected C&S lyrics. The app links to official/authorised C&S source websites (https://cherubseraph.org/?page=hymns and https://www.cshymns.sogapps.com/hymnBook) so users can read the full hymnbook at its source.
- **Download and import:** users can download any bundled collection — or all 77 bundled hymns at once — as a Shorts Browser Hymn Pack JSON file to keep, back up or move to another phone. The same format lets users import authorised additional English, Yoruba or C&S hymns locally. Imported content stays on the user's device and is not distributed with the app. Import and export validate bounds and fields; users remain responsible for the rights to any text they import or share.

## Quran Arabic

- Source: `quran` LaTeX package Uthmani text (`qurantext-uthmani.def`, v2.3, 2024-09-07), by Seiied-Mohammad-Javad Razavian, copyright 2015–2024, distributed under the LaTeX Project Public License v1.3c or later. Source installed in TeX Live; converted into per-surah JSON assets. No separate English translation is included.
- Quran Arabic text in the reading files preserves text content verse by verse. Formatting macros for verse-number ornaments and the front-of-surah Basmala were removed from individual JSON strings; the independent Basmala is displayed in the reader where appropriate (except Surah 1, whose first verse is the Basmala, and Surah 9, which omits it). This is a formatting separation, not a rewrite of ayah wording.
- Source and metadata acknowledgment: Tanzil Project (https://tanzil.net) — Quran text origins and surah metadata. Tanzil's text license requires clear source attribution and forbids changing the verbatim Quran wording. See https://tanzil.net/docs/Text_License.
- All **114 surahs and 6,236 ayahs** are bundled as per-surah data files; `scripts/check_scripture_assets.py` validates those counts and every ayah's presence.
- Quran source package copyright/LPPL terms are acknowledged here and from the app's "Text sources & notices" section. The TeX Live original source license can be reviewed via https://ctan.org/pkg/quran and https://www.latex-project.org/lppl/.

## Local user content

Notes, bookmarks and reading preferences are saved in the application WebView's local storage. They are not synced or sent to an external service. Clearing the application's data deletes these entries. Keeping a backup outside the app is recommended for important notes.
