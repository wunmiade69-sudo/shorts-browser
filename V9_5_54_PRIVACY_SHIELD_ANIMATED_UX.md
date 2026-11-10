# Shorts Browser v9.5.54 — Privacy Shield & Animated UX

## Privacy changes
- On-device domain filter blocks selected known advertising/analytics endpoints only when the request is a third-party subresource.
- Main-frame navigations are never blocked by the domain filter. Requests fail open if the first-party host is unknown.
- The list is compiled into the APK; no browsing URLs are uploaded to a filter server.
- Existing third-party-cookie blocking remains enabled by default. Tracker filtering can be toggled in Settings.
- Private Browser uses the same domain filter and fails closed on SSL certificate errors.
- Normal and private WebViews cancel invalid SSL certificate requests. Android WebView Safe Browsing remains enabled on Android 8.0+ and uses its standard warning interstitial.

## UX changes
- Added a privacy shield dashboard card with an animated orbit/shield treatment, active/paused state, local blocked-request counter and custom switch.
- Added staggered settings-card entry motion and touch feedback for primary launcher/settings controls.
- Animations respect Android/browser reduced-motion accessibility preference.
- Labels and descriptions remain visible for accessibility; this is not a text-only layout.

## Validation caveats
- A domain list can occasionally affect embedded tools or analytics-dependent site features. The first-party-aware matcher and visible toggle reduce that risk but do not guarantee compatibility with every website.
- This is a source release. Android Gradle packaging and physical-device browsing tests are still required.
