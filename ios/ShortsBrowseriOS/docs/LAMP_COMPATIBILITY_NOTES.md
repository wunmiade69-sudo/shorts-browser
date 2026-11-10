# LAMP Compatibility Notes

## Public endpoints found

- Candidate LAMP student login: https://lamp.wususoft.net/student/
- Candidate registration page: https://lamp.wususoft.net/student/signUp.php
- Public page lists “LAMP — Advancing Digital Learning and Academic Integrity” and WUSUsoft support details.

This evidence does not establish that the portal is officially operated by LASU or that it is the exact LAMP used by the requesting user. LASU's official public site currently labels a separate service “LAM — Online Assignment Manager.” Confirm the target before using real student credentials.

## Compatibility approach

- Preserve the portal's server-side login and business logic.
- Load only the confirmed HTTPS portal in Learning Mode.
- Use WKWebView for web content; don't claim that iOS WKWebView is Chrome/Chromium.
- Request camera/microphone from the portal's media-capture request only, with host allowlisting.
- Use Core Location bridge on demand for navigator.geolocation on the configured portal host.
- Allow normal audio output and iOS speaker/headphone routing.
- Keep PDFs in WebKit where supported; save attachment downloads in app Documents and preview with PDFKit.
- Route Google OAuth out of embedded WKWebView. Coordinate a supported iOS-native OAuth callback with the portal operator.

## Known integration gates

1. Identify all media/camera hosts actually used by LAMP. Do not broadly allow all subdomains or third-party origins without review.
2. Confirm whether face verification uses `getUserMedia`, file input/camera capture, a native SDK, or an Android Intent. These require different handling.
3. Confirm whether class audio uses standard WebRTC/getUserMedia, HLS playback, WebSocket signaling, or a native Android service.
4. Confirm location use: browser geolocation vs app-native location vs server IP checks.
5. Confirm PDF viewing/signing implementation and allowed document export behavior.
6. Confirm Google authentication type and redirect/callback requirements.

The current source implements the native iOS foundation and narrow permission plumbing; it does not claim these end-to-end flows have been validated against a live class or a physical iPhone.
