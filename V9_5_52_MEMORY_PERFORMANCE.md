# Shorts Browser v9.5.52 — Memory & Performance

## Changes

- Active browser tabs keep an important WebView renderer; inactive tabs are eligible for renderer reclamation on Android 8+. The v9.5.51 renderer recovery path restores a tab when selected after renderer loss.
- Switching tabs pauses the previous WebView and resumes the selected one.
- Backgrounding the app pauses all browser-tab WebViews; returning resumes only the selected tab. Per-view lifecycle calls are used instead of the process-global timer switch so the separate Bible and Games WebViews are not disrupted.
- Android memory-trim callbacks release expendable tab preview bitmaps while preserving tab URLs and live browsing state.
- Tab preview images now use compact RGB_565 bitmaps with a smaller maximum footprint.
- Private browsing uses the same renderer priority policy but keeps its existing close-and-clean behavior if its renderer exits.

## Compatibility and safety

- No new Android permissions, network endpoints, databases, or dependencies.
- Website cache, cookies, bookmarks, history, downloads, tab URLs, and private-session cleanup behavior are not intentionally changed.
- No WebView cache is cleared by memory callbacks.

## Validation

Run:

```bash
node --check android/app/src/main/assets/browser.js
python -m unittest tests.test_v9552_memory_management -v
python scripts/check_browser_only.py
```

A full Android Gradle build and real-device low-memory testing are still required before release.
