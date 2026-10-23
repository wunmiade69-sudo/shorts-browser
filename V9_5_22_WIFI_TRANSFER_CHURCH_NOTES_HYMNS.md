# v9.5.22 — Wi-Fi Transfer, Church Notes and Hymn Sections

## Send and receive

The old custom QR pairing screen is no longer the primary transfer route. The receiving phone starts a local TCP receiver and shows an IP address, port and one-time six-digit code. The sender selects files and can paste the receiver's copied connection details into the sender fields. The receiver sees a file list and must approve the batch before files are saved. The transfer streams in bounded 32 KB blocks and updates the progress display in larger increments to avoid overloading low-memory phones.

Both phones must share the same Wi-Fi network, or the sender must join the receiving phone's personal hotspot. Android's native sharing chooser remains available as a fallback. The feature still requires testing on real phones and against Android's Wi-Fi/hotspot behavior; source tests do not prove device-to-device interoperability.

**Security:** the custom local Wi-Fi transfer is not encrypted in transit. The short code and receiver approval are not encryption. Use trusted networks only and accept files only from people you know.

## Church notes

Each note can include date, time, church/fellowship, location, service or meeting type, speaker/leader, Bible passage, theme, tags and full notes. The date defaults to the current local date. Search checks note text and metadata. Export/import supports notes, reading notes and bookmarks, but exported backup files are not encrypted.

## Separate faith sections

- KJV Bible — 66-book index, Genesis to Revelation; the complete KJV corpus is fetched and validated during GitHub Actions, not fully bundled in the source ZIP.
- English Hymns — a distinct English-language collection of classic hymn selections.
- Yoruba Hymns — a separate Yoruba collection with original texts; these are not represented as translations of modern copyrighted hymns.
- Quran — a separate section with Arabic text for 114 surahs / 6,236 ayahs; no English translation is included in this edition.

The Reading Library uses subtle transitions and respects reduced-motion settings. It keeps the existing single-page reader structure and local notes storage.

## Validation status

The source regression suite, JS syntax checks, browser consistency checks and Java syntax audit can be run from Termux as described in `TERMUX_V9522_RELEASE_GUIDE.md`. Actual Gradle APK compilation and a two-device file-transfer test must be confirmed by GitHub Actions and physical devices.
