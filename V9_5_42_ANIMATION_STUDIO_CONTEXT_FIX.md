# v9.5.42 Animation Studio Context Initialization Fix

## Crash fixed

`AnimationStudioActivity` previously initialized `AnimationProjectStore` in an Activity field initializer using `this`. Android constructs an Activity before attaching its base Context, so the store constructor could call `getApplicationContext()` while the Activity had no attached Context. This caused launch to crash with a `NullPointerException`.

## Change

- The store field is now declared without constructing it.
- `AnimationProjectStore` is initialized in `onCreate()` immediately after `super.onCreate(state)`, using `getApplicationContext()`.
- App version is now `9.5.42` / version code `67`.

## Validation boundary

This change addresses the specific stack trace. A source-level syntax audit is not a substitute for a successful Android Gradle build or launch test on an Android device. After installing the rebuilt APK, open Animation Studio and verify that its home screen appears and that creating, saving, reopening, and deleting a project work.
