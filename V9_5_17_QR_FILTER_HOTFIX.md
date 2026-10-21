# Shorts Browser v9.5.17 — QR scanner filter hotfix (second patch)

## Failed GitHub build

The new GitHub Actions failure occurred at `NearbyTransferActivity.java:291` with:
`error: cannot find symbol: variable QR_CODE_TYPES, location: class IntentIntegrator`.

ZXing Android Embedded 4.3.0 includes `IntentIntegrator.QR_CODE` but not `IntentIntegrator.QR_CODE_TYPES`. Replaced:

```java
.setDesiredBarcodeFormats(IntentIntegrator.QR_CODE_TYPES)
```

with:

```java
.setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
```

This preserves the existing QR-only scanner configuration, QR parsing, and all app functionality. Added a source regression test for the supported constant. The previous import fix remains present. No package ID, signing configuration, or Android version was changed.

## Validation limits

Run Python tests and browser consistency checks locally; GitHub Actions must still validate an actual Android APK build. Successful compilation is not proof of successful cross-phone transfers. Keep installed app and vault data intact during testing.
