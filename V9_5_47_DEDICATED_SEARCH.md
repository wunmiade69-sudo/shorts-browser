# Shorts Browser v9.5.47 — dedicated search and cleaner home

## What changed

- The app opens to the existing branded home screen without the browser's back/home/forward, URL, download, tab and menu toolbar taking up the top of the screen.
- The native browser toolbar is shown for real websites, not for trusted in-app home, Settings or Search destinations.
- The home-page **Search the web** card opens a dedicated search page with its own back-to-home control and full-width search field.
- The search page shows up to 12 recent search terms, stored locally in the app's existing WebView storage. Users can repeat a search or clear that list.
- Search terms use the existing native search-engine selection and WebView browsing tabs. Search results open as regular browser pages with the existing browser toolbar.
- Android Back and the toolbar's website Back action return from results to the search screen; Back from the search screen returns home.
- The main app container has more usable width on phones and larger screens.
- The application ID and stored app data remain unchanged. Version is now 9.5.47 / versionCode 72.

## Safety and validation

This update changes the home/search presentation and navigation routing only. It does not replace the download manager, library, media players, editor activities, private vault, settings data, or search engine providers. Local recent search terms are stored separately from website visit history and are not sent to a server by this feature.

Run the project's Python regression suite and browser-only source checker. A full Android APK build and physical-device verification are still required before installing this as an update. The source archive still omits the 66 KJV book files; the existing Gradle guard and GitHub Actions preparation stage remain in effect.
