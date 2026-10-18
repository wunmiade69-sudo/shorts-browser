# Shorts Browser 8.2.0 — compatibility and regression report

Date: 2026-10-18

## Verified locally

- 12 Python regression tests passed, including a mocked SDK installation against the new bootstrap script.
- 11 Java playback calculations passed via JDK compiler/runtime (seeking, clamping, overflow, swiping, timestamps).
- AndroidManifest.xml and Android launcher VectorDrawable XML parsed.
- Inline browser SVG parsed, HTML element IDs unique, JavaScript direct ID references checked.
- Browser stylesheet parsed without CSS syntax errors (local verifier).
- Bash SDK installer passed `bash -n` syntax test.
- No Node.js / npm packages or build commands are required by this project.

## Issues addressed

1. Previous CI failure: `sdkmanager: command not found` after removing Android setup action. Workflow now provisions Android command-line tools using a pinned installer, resolves SDK executable via its absolute path, and sets ANDROID_HOME / ANDROID_SDK_ROOT explicitly.
2. Replaced basic MediaController with native player controls for 10-second skip, timeline seek, sideways scrubbing, vertical volume and player brightness gestures, playback speed, rotation, and on-screen playback feedback.
3. Added lifecycle cleanup and pause when player loses foreground; file error handling explains unsupported encoding.
4. Rebranded the launcher XML and library navigation accents to consistent gold and black, updated browser release text, removed the inoperative quick-links Edit action.
5. Fixed application version and cache-key mismatch; bumped to 8.2.0 / Android versionCode 12.

## Not verified locally

- **Full Android APK compilation**: Android SDK and Gradle unavailable in this execution environment.
- **Runtime gestures, codec support, and device UI rendering**: require APK installation and testing on a real Android device.
- **Network provisioning from GitHub Actions**: must be confirmed by the next CI run.

This report is not a certification of production readiness or a claim that an APK was produced.

## Workflow validation hotfix

The Android build workflow now uses `github.workspace` (permitted in `jobs.build.env`) instead of `runner.temp` (not permitted in that context). The SDK installer runs after checkout and provisions command-line tools in `.android-sdk/`, ignored by Git. This addresses invalid workflow configuration runs for which GitHub provides no job log. Android APK compilation still requires GitHub Actions or an Android SDK enabled build machine.
