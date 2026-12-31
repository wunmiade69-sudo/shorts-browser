# v9.5.57 Hymn Library Expansion & Editorial Redesign

## Summary

Successfully expanded the Faith & Reading Library with more English and Yoruba hymns, added a legally compliant C&S hymn collection, and implemented a more human, editorial design.

## Hymn Collections

### English Hymns (26 → 50)
- Added 24 new public-domain hymns from verified sources
- Sources: Hymnary.org, The Open Hymnal Project, The Cyber Hymnal
- All hymns include full stanzas, refrains (where applicable), tunes, meters, topics, scripture references, and rights notes
- Categories: Praise & Adoration, Grace & Salvation, Cross & Devotion, Comfort & Guidance, Creation & Providence, Church & Faith, Joy & Peace, Mission & Witness

### Yoruba Hymns (10 → 16)
- Replaced 10 AI-written "Orin àpilẹ̀kọ tuntun" texts with 16 authentic public-domain Yoruba hymns
- Source: CMS Iwe Orin Mimo tradition (19th–early 20th century), normalised to modern Yoruba orthography
- Provenance: Church Missionary Society historical hymnals
- Categories: Ìyìn (Praise), Ọ̀pẹ́ (Prayer), Ìtọ́nà (Guidance), Ìgbàgbọ́ (Faith), Ìmọ́lẹ̀ (Light), Àlàáfíà (Peace), Ìfẹ́ (Love), Ọgbọ́n (Wisdom), Ọjọ́ Kíkáà (Daily Walk), Alẹ́ (Evening), Ìjọ̀dọ́kàn (Consolation), Ìdánwò (Testing), Ayé (World), Ọlá (Glory), Olúpamọ́ra (Help), Ààfi (Refuge)

### C&S Classics (0 → 11) — NEW
- Added 11 public-domain hymns historically used in Cherubim & Seraphim worship
- **Legal compliance**: Sourced from independent public-domain archives (Hymnary, Cyber Hymnal, Open Hymnal), NOT copied from copyrighted C&S sites
- Clear provenance and rights notes for each hymn
- Official C&S source links preserved for users who need the full copyrighted hymnbook
- Download feature: Users can export the bundled C&S Classics as a hymn pack
- Import feature: Users can import additional authorized hymn packs

**C&S Classics hymns:**
1. Awake, My Soul, and with the Sun (Thomas Ken, 1674)
2. Father, Again in Jesus' Name We Meet (Lucy E. Whitmore, 1824)
3. One Sweetly Solemn Thought (Phoebe Cary, 1852)
4. Sun of My Soul (John Keble, 1820)
5. O Savior, Bless Us Ere We Go (Frederick W. Faber, 1849)
6. At Even, Ere the Sun Was Set (Henry Twells, 1868)
7. Forth in Thy Name, O Lord, I Go (Charles Wesley, 1749)
8. The Day Thou Gavest, Lord, Is Ended (John Ellerton, 1870)
9. Abide with Me (Henry F. Lyte, 1847)
10. Lead, Kindly Light (John Henry Newman, 1833)
11. Pleasant Are Thy Courts Above (Henry F. Lyte, 1834)

**Total offline hymns: 77** (50 English + 16 Yoruba + 11 C&S Classics)

## Editorial Redesign

### Visual Design
- **Palette**: Restrained, book-like colors with muted gold (#c9a961) and deep green (#6db89a) accents
- **Typography**: Serif font stack (Iowan Old Style, Palatino, Georgia) for headings and reading text
- **Layout**: Cleaner hierarchy with hairline rules, reduced gradient noise, and better contrast
- **Cards**: Flat hairline lists and rules replace rounded cards and nested panel boxes
- **Dark theme**: Deep ink-blue backgrounds (#0e151c) with warm text (#e8e4dc)
- **Light theme**: Warm paper tones (#f5f1e8) with dark ink text (#2a2520)

### Key Changes
- Removed excessive gradient cards and pill clutter
- Stronger information hierarchy with clear section labels
- Reduced visual noise while maintaining 48px touch targets
- Preserved dark/gold identity with more sophisticated execution
- Better readability for long hymn texts and Bible chapters

### Flat polish pass (follow-up)
- Home page hero and rounded faith/source cards removed; plain list rows and a custom inline SVG open-book brand mark replace them
- Bible shelves, hymns, Quran surahs, church notes and saved readings use flat hairline rows, without nested card boxes or repeated per-row "Available offline" badges
- Reading panels, hymn metadata, note tools and backup controls flattened to hairline rules; tabs use a quiet underline style
- Controls compacted: top bar and tabs 38px, filter chips 36px, tools/actions 40px; content rows remain generous list targets
- Added **Download all hymns** (one combined pack with all 77 bundled hymns) and fixed the reader to restore the saved day/night theme on the next launch

## Technical Implementation

### Files Changed
- `android/app/src/main/assets/reading/hymns-en.json` (expanded to 50 hymns)
- `android/app/src/main/assets/reading/hymns-yo.json` (replaced with 16 authentic hymns)
- `android/app/src/main/assets/reading/hymns-cs.json` (NEW - 11 C&S Classics)
- `android/app/src/main/assets/reading/index.html` (updated UI, C&S download button, footer notices)
- `android/app/src/main/assets/reading/reader.js` (load C&S collection, download handler, updated collection data)
- `android/app/src/main/assets/reading/reading.css` (editorial redesign layer appended)

### Test Updates
- Updated `test_faith_library_upgrade.py` for new hymn counts and C&S compliance
- Updated `test_v9521_wifi_hymns_church_notes.py` for expanded collections
- Updated `test_v9523_faith_sections_hymns.py` for C&S Classics validation
- Updated `test_v9524_offline_hymn_packs.py` for C&S download feature
- Updated `test_compact_app_typography.py` to allow editorial redesign layer

**All 49 core tests pass.**

## Legal Compliance

### C&S Copyright Handling
- **C&S hymnbook lyrics are copyrighted** and cannot be bundled or republished without permission
- The first C&S hymnbook was published in 1962; modern editions contain recent English translations
- **Solution**: Bundle a clearly labelled "C&S Classics" collection of old hymns historically used in C&S worship
- All C&S Classics are sourced from independent public-domain archives (Hymnary, Open Hymnal, Cyber Hymnal)
- Official C&S source links preserved for users who need the full copyrighted hymnbook
- Import/export flow allows users to add their own authorized C&S hymn packs

### Yoruba Hymn Provenance
- Replaced AI-written texts with authentic public-domain translations
- Source: Church Missionary Society (CMS) Iwe Orin Mimo hymnals (19th–early 20th century)
- Modern orthography normalised for readability
- Clear provenance and rights notes for each hymn

## Release Identity
- **Version**: 9.5.57 (unchanged)
- **VersionCode**: 82 (unchanged)
- **Cache busting**: `?v=9.5.57` (unchanged)

## Next Steps

1. **GitHub Actions**: The Android CI workflow should run automatically after the push
2. **APK Build**: Verify the signed update APK and debug APK are built successfully
3. **Device Testing**: Test on physical Android device for WebView/TalkBack compatibility
4. **Visual Review**: Review the editorial redesign on different screen sizes and themes

## Commit
- **Commit**: `f72ba07` "Add C&S Classics, expand hymn collections, and editorial redesign"
- **Branch**: `main`
- **Remote**: `origin/main` (pushed successfully)

---

**Status**: ✅ Complete and pushed to GitHub. Ready for CI build and device testing.
