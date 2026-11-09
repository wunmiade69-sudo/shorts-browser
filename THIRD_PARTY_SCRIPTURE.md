# Reading Library text provenance and notices

## King James Version Bible (KJV)

- Original translation: Authorized King James Version, public domain in the United States. Note that Crown rights may apply in the United Kingdom.
- Repository used at build time: `aruljohn/Bible-kjv` — https://github.com/aruljohn/Bible-kjv (MIT license for repository files).
- `scripts/prepare_kjv.py` downloads exactly 66 JSON books, verifies 1,189 chapters and 31,102 verses, and saves them in `android/app/src/main/assets/scripture/kjv/` **before building any APK**. If a required file is missing or any check fails, GitHub Actions fails, instead of shipping a misleading incomplete offline Bible.
- To build the full-reader source locally, run `python scripts/prepare_kjv.py` with internet access first. The submitted source ZIP contains the canonical 66-book index but not the 66 source-text files until that command succeeds.

## Quran Arabic

- Source: `quran` LaTeX package Uthmani text (`qurantext-uthmani.def`, v2.3, 2024-09-07), by Seiied-Mohammad-Javad Razavian, copyright 2015–2024, distributed under the LaTeX Project Public License v1.3c or later. Source installed in TeX Live; converted into per-surah JSON assets. No separate English translation is included.
- Quran Arabic text in the reading files preserves text content verse by verse. Formatting macros for verse-number ornaments and the front-of-surah Basmala were removed from individual JSON strings; the independent Basmala is displayed in the reader where appropriate (except Surah 1, whose first verse is the Basmala, and Surah 9, which omits it). This is a formatting separation, not a rewrite of ayah wording.
- Source and metadata acknowledgment: Tanzil Project (https://tanzil.net) — Quran text origins and surah metadata. Tanzil's text license requires clear source attribution and forbids changing the verbatim Quran wording. See https://tanzil.net/docs/Text_License.
- All **114 surahs and 6,236 ayahs** are bundled as per-surah data files; `scripts/check_scripture_assets.py` validates those counts and every ayah's presence.
- Quran source package copyright/LPPL terms are acknowledged here and from the app's "Text sources & notices" section. The TeX Live original source license can be reviewed via https://ctan.org/pkg/quran and https://www.latex-project.org/lppl/.

## Local user content

Notes, bookmarks and reading preferences are saved in the application WebView's local storage. They are not synced or sent to an external service. Clearing the application's data deletes these entries. Keeping a backup outside the app is recommended for important notes.
