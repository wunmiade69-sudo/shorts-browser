# Shorts Browser 9.2.0 — What's changed

## Cleaner

The Cleaner has a **Select all extras** button for Videos, Music, Files and ZIPs. It selects only extra copies inside each matching group, leaving one copy unchecked. **Clear** resets the selection. The confirmation screen remains mandatory.

The ZIP view now lists completed ZIP downloads started through Shorts Browser without requiring a folder picker. To check other ZIPs, choose a folder using Android's system picker. On Android 11 and later, Android may prevent selecting restricted locations such as the Downloads folder root. The app requests no unrestricted storage permission. Files outside the selected locations cannot be shown or removed.

ZIPs owned by the app are removed with Android Download Manager after approval; folder-access files use Android's document provider. These deletions may be permanent. Back up anything important first.

## Music

Local playback is managed by an Android foreground media service, so it can continue after leaving the music screen. Controls are available from Android's music notification: previous, play/pause, next, stop. Playback also offers shuffle, repeat off/all/one, a queue list and a 15/30/60-minute sleep timer. Playback may stop if Android force-stops or terminates the app, permissions are revoked, or a file is no longer available.

## Browser and video

Bookmarks are now directly tappable cards. The browser menu has a consistent dark design. Previous, Next, Play/Pause and Rotate controls on local videos use vector icons. Video track switching works when a video queue was supplied from the Library. Brightness and volume continue to use gestures.

The download scan is deliberately limited to direct files exposed by a website. It cannot guarantee downloads from search results or protected streaming websites.

## Compatibility

Android 7.0+ (API 24); target SDK 34. Java and Gradle build only; no Node.js, npm or runtime server. User-selected folder access and permission behavior vary by Android version. Foreground media playback requires Android to allow the relevant playback notification and service. Signed APK updates require the same keystore as the installed release.

**Not yet verified:** compiling this version with the full Android SDK on GitHub and using it on physical phones/tablets. Run the GitHub Actions build before distributing an APK.
