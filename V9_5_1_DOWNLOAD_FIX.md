# Shorts Browser v9.5.1 — Direct download reliability

This patch keeps the v9.5 UI and Node.js-free Android Java build.

## Changes

- Finds additional user-visible download anchors, including `/download` style links without file extensions when they are explicitly marked as downloads.
- Reads standard video/audio page metadata and nested same-origin iframe DOM links. Cross-origin frames, protected media and traffic interception are not accessed.
- Preserves `download` filename hints and MIME hints where the webpage supplies them.
- Provides **Download from link** in the browser menu and a paste-link option if the page has no recognised file links. Only HTTP(S) requests are accepted; `.m3u8` and `.mpd` playlists are explicitly rejected.
- Only reports files actually enqueued with Android DownloadManager as queued; failures display an action-oriented message.
- Retains cookies from the browser, User-Agent, referring webpage, Wi-Fi only preference, retry/cancel controls, unique saved filenames and deletion safety.

## Important limits

Not all browser-playable videos are downloadable files. `blob:` players, segmented streams, DRM, sign-in tokens that expire, POST-only download forms and blocked server requests cannot be fixed by DOM scanning. Open the site's official download link when available. The website must authorise the transfer. This patch does not extract streams or bypass website protection.

## Testing

The source regressions and browser audit are offline checks. **A full Android APK compile and real-site/device verification are required** before calling the fix production ready. Test with a legitimate public MP4 file link and a user-provided downloadable file first; view the Library > Downloads status/reason if a request fails.

## Termux

```bash
cd ~/shorts-project/shorts_upgraded
unzip -o ~/storage/downloads/shorts_browser_v9_5_1_download_reliability.zip -d ~/shorts-project
python -m unittest discover -s tests -v
python scripts/check_browser_only.py
git add -A && git commit -m "Fix direct downloads v9.5.1" && git push origin main
```
