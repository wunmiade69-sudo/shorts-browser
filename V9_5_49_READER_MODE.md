# Shorts Browser v9.5.49 — On-device Reader Mode

## What changed
- Adds Reader mode to the existing browser menu for regular HTTP/HTTPS pages.
- Extracts headings, paragraphs, lists and quotations locally in the active WebView. No article text is uploaded or sent to a reading service.
- Shows a clean reading overlay with adjustable text size, light/dark theme, estimated reading time and source hostname.
- Uses a Shadow DOM overlay so the source page DOM is not replaced; closing the overlay returns to the existing page.
- Android Back closes Reader mode first, then resumes the browser's normal back navigation.
- Navigating to a new page automatically clears the temporary Reader-mode state.

## Compatibility and safety
- No new Android permissions, dependencies, network endpoints, native activities, database migrations or storage formats.
- Existing package ID remains `com.shorts.downloader`; version code 74 / version name 9.5.49.
- Reader mode is opt-in and intended for text-heavy articles. Some pages may not expose enough readable text and will show an unavailable message.
- The page remains loaded beneath the temporary overlay; Reader mode is a presentation feature, not an offline-save feature.

## Existing systems preserved
The existing tab manager, tab session restoration, bookmarks, history, private browsing, managed downloads and local search suggestions are retained.
