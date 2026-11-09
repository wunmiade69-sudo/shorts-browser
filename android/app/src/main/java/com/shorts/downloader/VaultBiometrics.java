package com.shorts.downloader;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.Context;
import android.hardware.fingerprint.FingerprintManager;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.security.GeneralSecurityException;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Each new vault unlock requires a strong biometric prompt. Keystore keys
 * limit subsequent crypto operations. No fingerprint data is stored in the app. */
@SuppressWarnings("deprecation")
public final class VaultBiometrics {
    private static final String ALIAS = "shorts_private_vault_fingerprint_v1";
    // Some Android Keystore providers cannot finalize a GCM operation passed via CryptoObject.
    // v2 uses an authenticated fingerprint-bound 32-byte CBC operation plus a separate keyed integrity tag.
    // Existing v1 GCM wrappers continue to unlock with their original Keystore key.
    private static final String COMPAT_ALIAS = "shorts_private_vault_fingerprint_v2";
    // Android 11+: authenticate with BIOMETRIC_STRONG before using a short-lived
    // Keystore-authorized key. Some devices fail to finish cipher CryptoObjects.
    private static final String TIMED_ALIAS = "shorts_private_vault_fingerprint_v3";
    // v4 "basic fingerprint": an ordinary Keystore key that is NOT bound to the fingerprint.
    // The fingerprint prompt gates its use inside the app only. Offered only as an explicit,
    // clearly labelled fallback for phones whose Keystore cannot do fingerprint-bound keys.
    private static final String CONVENIENCE_ALIAS = "shorts_private_vault_fingerprint_v4";

    public interface Result {
        void approved(Cipher authenticatedCipher);
        void cancelledOrFailed(String explanation);
    }
    private VaultBiometrics() { }

    /** Returns a user-actionable reason, or null when cryptographic fingerprint is supported. */
    public static String availabilityIssue(Activity activity) {
        try {
            KeyguardManager guard = (KeyguardManager) activity.getSystemService(Context.KEYGUARD_SERVICE);
            if (guard == null || !guard.isDeviceSecure())
                return "Set a secure screen lock (PIN, pattern, or password) in Android Settings.";
            FingerprintManager fingerprints = (FingerprintManager) activity.getSystemService(Context.FINGERPRINT_SERVICE);
            if (fingerprints == null || !fingerprints.isHardwareDetected())
                return "No compatible fingerprint sensor was found on this phone.";
            if (!fingerprints.hasEnrolledFingerprints())
                return "Enroll a fingerprint in Android Settings first.";
            // Modern Android requires CLASS_3/BIOMETRIC_STRONG to authorize Keystore CryptoObjects.
            // Merely having an enrolled weak biometric is not enough for vault encryption.
            if (Build.VERSION.SDK_INT >= 30) {
                android.hardware.biometrics.BiometricManager manager =
                        (android.hardware.biometrics.BiometricManager) activity.getSystemService(Context.BIOMETRIC_SERVICE);
                if (manager == null || manager.canAuthenticate(
                        android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG)
                        != android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS)
                    return "This device cannot currently use a strong fingerprint for encrypted vault unlocking. Try Android Settings or use your vault PIN.";
            }
            return null;
        } catch (Exception failure) {
            return "Fingerprint setup is not available on this Android device. Your PIN still works.";
        }
    }

    /** Basic fingerprint needs only a secure lock screen and an enrolled fingerprint (Android 9+). */
    public static boolean convenienceSupported(Activity activity) {
        if (Build.VERSION.SDK_INT < 28) return false;
        try {
            KeyguardManager guard = (KeyguardManager) activity.getSystemService(Context.KEYGUARD_SERVICE);
            if (guard == null || !guard.isDeviceSecure()) return false;
            FingerprintManager fingerprints = (FingerprintManager) activity.getSystemService(Context.FINGERPRINT_SERVICE);
            return fingerprints != null && fingerprints.isHardwareDetected() && fingerprints.hasEnrolledFingerprints();
        } catch (Exception failure) {
            return false;
        }
    }

    /** AES-GCM with a plain Keystore key (no user-authentication binding). */
    public static Cipher prepareConvenience(boolean encrypt, byte[] iv) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey key;
        if (store.containsAlias(CONVENIENCE_ALIAS)) key = (SecretKey) store.getKey(CONVENIENCE_ALIAS, null);
        else if (encrypt) {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(CONVENIENCE_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build());
            key = generator.generateKey();
        } else throw new GeneralSecurityException("Basic fingerprint key unavailable. Set it up again with your PIN.");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        if (encrypt) cipher.init(Cipher.ENCRYPT_MODE, key);
        else {
            if (iv == null || iv.length != 12) throw new GeneralSecurityException("Invalid fingerprint data");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
        }
        return cipher;
    }

    /** Fingerprint prompt with no CryptoObject; strong or weak biometrics are accepted. */
    public static void promptGate(Activity activity, Result result) {
        if (Build.VERSION.SDK_INT < 28) {
            result.cancelledOrFailed("Basic fingerprint needs Android 9 or newer.");
            return;
        }
        try {
            android.hardware.biometrics.BiometricPrompt.Builder builder =
                    new android.hardware.biometrics.BiometricPrompt.Builder(activity)
                            .setTitle("Private Vault")
                            .setSubtitle("Confirm your fingerprint")
                            .setNegativeButton("Use PIN", activity.getMainExecutor(),
                                    (dialog, which) -> result.cancelledOrFailed("Fingerprint cancelled"));
            if (Build.VERSION.SDK_INT >= 30) {
                builder.setAllowedAuthenticators(
                        android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
                                | android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK);
            }
            builder.build().authenticate(new CancellationSignal(), activity.getMainExecutor(),
                    new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                        private boolean finished;
                        @Override public void onAuthenticationSucceeded(
                                android.hardware.biometrics.BiometricPrompt.AuthenticationResult auth) {
                            if (finished) return;
                            finished = true;
                            result.approved(null);
                        }
                        @Override public void onAuthenticationError(int code, CharSequence error) {
                            if (finished) return;
                            finished = true;
                            result.cancelledOrFailed("Fingerprint wasn't confirmed. Use PIN or try again.");
                        }
                    });
        } catch (Exception e) {
            result.cancelledOrFailed(failureExplanation("Fingerprint prompt", e));
        }
    }

    public static boolean available(Activity activity) {
        return availabilityIssue(activity) == null;
    }

    /** Cheap check that the saved wrapper still has its Keystore alias. It deliberately does
     * NOT start a Cipher: an unfinished Keystore operation holds a limited operation slot and
     * on some phones makes a later real operation fail. A key invalidated by a new fingerprint
     * is detected when unlocking (see {@link #isInvalidated}) and is then repaired. */
    public static boolean storedKeyUsable(byte[][] record) {
        if (record == null || record.length < 2 || record[0] == null) return false;
        final String alias = aliasFor(record.length);
        try {
            KeyStore store = KeyStore.getInstance("AndroidKeyStore");
            store.load(null);
            return store.containsAlias(alias) && store.getKey(alias, null) != null;
        } catch (Exception unavailable) {
            return false;
        }
    }

    /** 2 parts = SVB1 (GCM), 3 = SVB2 (CBC), 4 = SVB3 (timed), 5 = SVB4 (basic fingerprint). */
    private static String aliasFor(int parts) {
        if (parts == 5) return CONVENIENCE_ALIAS;
        if (parts == 4) return TIMED_ALIAS;
        if (parts == 3) return COMPAT_ALIAS;
        return ALIAS;
    }

    public static boolean isInvalidated(Throwable failure) {
        for (Throwable t = failure; t != null; t = t.getCause())
            if (t instanceof android.security.keystore.KeyPermanentlyInvalidatedException) return true;
        return false;
    }

    /** Full technical detail for the on-screen error, so a real device failure can be diagnosed. */
    public static String technicalDetail(Throwable failure) {
        StringBuilder out = new StringBuilder();
        out.append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" · Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")");
        int depth = 0;
        for (Throwable t = failure; t != null && depth < 4; t = t.getCause(), depth++) {
            out.append(depth == 0 ? "\nError: " : "\nCaused by: ").append(t.getClass().getSimpleName());
            String message = t.getMessage();
            if (message != null && !message.isEmpty()) out.append(" — ").append(safeErrorText(message));
        }
        return out.toString();
    }

    /** A safe, on-device diagnostic. It never reads or exports biometric templates. */
    public static String diagnosticSummary(Activity activity, boolean vaultFingerprintEnabled) {
        StringBuilder summary = new StringBuilder();
        summary.append("Android: ").append(Build.VERSION.RELEASE == null ? "unknown" : Build.VERSION.RELEASE)
                .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        try {
            KeyguardManager guard = (KeyguardManager) activity.getSystemService(Context.KEYGUARD_SERVICE);
            summary.append("Screen lock: ")
                    .append(guard != null && guard.isDeviceSecure() ? "set" : "not set").append("\n");
            FingerprintManager fingerprints = (FingerprintManager) activity.getSystemService(Context.FINGERPRINT_SERVICE);
            boolean hardware = fingerprints != null && fingerprints.isHardwareDetected();
            boolean enrolled = hardware && fingerprints.hasEnrolledFingerprints();
            summary.append("Fingerprint sensor: ").append(hardware ? "detected" : "not detected").append("\n");
            summary.append("Phone fingerprint enrolled: ").append(enrolled ? "yes" : "no").append("\n");
            summary.append("Vault fingerprint setup: ").append(vaultFingerprintEnabled ? "saved" : "not set up").append("\n");
            String issue = availabilityIssue(activity);
            summary.append("Compatibility: ").append(issue == null
                    ? "basic checks passed; test enrollment and unlock next."
                    : issue);
            if (Build.VERSION.SDK_INT <= 27) {
                summary.append("\n\nThis phone uses Android's older fingerprint/Keystore path. If the sensor and enrollment checks pass but cryptographic setup still fails, the handset's Keystore firmware may be incompatible. Keep using the vault PIN; do not reset the vault.");
            }
        } catch (Exception error) {
            summary.append("\nUnable to read fingerprint status. Keep using your vault PIN.");
        }
        return summary.toString();
    }

    /** User-facing failures should not show secrets or raw exception messages. */
    public static String failureExplanation(String phase, Throwable failure) {
        if (failure instanceof android.security.keystore.KeyPermanentlyInvalidatedException)
            return "Your fingerprint settings changed. Unlock with your PIN and set up fingerprint again.";
        if (failure instanceof android.security.keystore.UserNotAuthenticatedException)
            return "Android didn't confirm your fingerprint. Try again or use your PIN.";
        if (failure instanceof javax.crypto.IllegalBlockSizeException)
            return "Your phone couldn't finish fingerprint setup. Try again or use your PIN.";
        if (phase.contains("Decrypting"))
            return "Fingerprint couldn't unlock the vault. Try again or use your PIN.";
        if (phase.contains("Preparing") || phase.contains("Creating"))
            return "Fingerprint isn't available right now. Check your phone's fingerprint settings or use PIN.";
        return "Fingerprint couldn't be enabled on this phone. Your PIN and private files are still safe.";
    }

    public static Cipher prepare(boolean encrypt, byte[] iv) throws Exception {
        return prepare(encrypt, iv, false);
    }

    public static Cipher prepare(boolean encrypt, byte[] iv, boolean compatible) throws Exception {
        SecretKey key = getOrCreateKey(compatible);
        Cipher cipher = Cipher.getInstance(compatible ? "AES/CBC/NoPadding" : "AES/GCM/NoPadding");
        try {
            if (encrypt) cipher.init(Cipher.ENCRYPT_MODE, key);
            else {
                if (iv == null || iv.length != (compatible ? 16 : 12))
                    throw new GeneralSecurityException("Invalid fingerprint data");
                if (compatible) cipher.init(Cipher.DECRYPT_MODE, key, new javax.crypto.spec.IvParameterSpec(iv));
                else cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
            }
        } catch (java.security.InvalidKeyException invalidated) {
            // Enrolling a new fingerprint invalidates the previous Keystore key.
            // Only re-create it while ENABLING with a password-unlocked master.
            // Never silently replace a key during biometric unlock.
            if (!encrypt) throw invalidated;
            deleteKey(compatible);
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(compatible));
        }
        return cipher;
    }

    private static SecretKey getOrCreateKey(boolean compatible) throws Exception {
        String alias = compatible ? COMPAT_ALIAS : ALIAS;
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(alias)) return (SecretKey) store.getKey(alias, null);
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        KeyGenParameterSpec.Builder builder = new KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(compatible ? KeyProperties.BLOCK_MODE_CBC : KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setUserAuthenticationRequired(true)
                .setInvalidatedByBiometricEnrollment(true);
        if (Build.VERSION.SDK_INT >= 30) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG);
        } else {
            builder.setUserAuthenticationValidityDurationSeconds(-1);
        }
        generator.init(builder.build());
        return generator.generateKey();
    }

    /** Android 11+ only. The key is usable for 15 seconds AFTER a strong biometric.
     * This is not an unprotected password or a software-only fingerprint check.
     * Legacy SVB1 and SVB2 entries retain their original keys for migration. */
    public static Cipher prepareAfterStrongFingerprint(boolean encrypt, byte[] iv) throws Exception {
        if (Build.VERSION.SDK_INT < 30) throw new GeneralSecurityException("Android 11 required");
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey key;
        if (store.containsAlias(TIMED_ALIAS)) {
            key = (SecretKey) store.getKey(TIMED_ALIAS, null);
        } else if (encrypt) {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(TIMED_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setUserAuthenticationRequired(true)
                    .setUserAuthenticationParameters(15, KeyProperties.AUTH_BIOMETRIC_STRONG)
                    .build();
            generator.init(spec);
            key = generator.generateKey();
        } else {
            throw new GeneralSecurityException("Fingerprint key unavailable. Set up fingerprint again with PIN.");
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        if (encrypt) cipher.init(Cipher.ENCRYPT_MODE, key);
        else {
            if (iv == null || iv.length != 12) throw new GeneralSecurityException("Invalid fingerprint data");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
        }
        return cipher;
    }

    /** Strong biometric prompt WITHOUT a cipher CryptoObject for devices whose
     * Android provider fails during CryptoObject cipher.doFinal(). */
    public static void promptStrongFingerprint(Activity activity, Result result) {
        if (Build.VERSION.SDK_INT < 30) {
            result.cancelledOrFailed("Strong fingerprint unlock is unavailable on this Android version.");
            return;
        }
        try {
            android.hardware.biometrics.BiometricPrompt prompt =
                    new android.hardware.biometrics.BiometricPrompt.Builder(activity)
                    .setTitle("Private Vault")
                    .setSubtitle("Confirm your fingerprint")
                    .setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG)
                    .setNegativeButton("Use PIN", activity.getMainExecutor(),
                            (dialog, which) -> result.cancelledOrFailed("Fingerprint cancelled"))
                    .build();
            prompt.authenticate(new CancellationSignal(), activity.getMainExecutor(),
                    new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                        private boolean finished;
                        @Override public void onAuthenticationSucceeded(
                                android.hardware.biometrics.BiometricPrompt.AuthenticationResult auth) {
                            if (finished) return;
                            finished = true;
                            result.approved(null); // Caller MUST use the authorized Keystore key.
                        }
                        @Override public void onAuthenticationError(int code, CharSequence error) {
                            if (finished) return;
                            finished = true;
                            result.cancelledOrFailed("Fingerprint wasn't confirmed. Use PIN or try again.");
                        }
                    });
        } catch (Exception e) {
            result.cancelledOrFailed(failureExplanation("Fingerprint prompt", e));
        }
    }

    public static void deleteKey() throws Exception {
        deleteKey(false);
        deleteKey(true);
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(TIMED_ALIAS)) store.deleteEntry(TIMED_ALIAS);
        if (store.containsAlias(CONVENIENCE_ALIAS)) store.deleteEntry(CONVENIENCE_ALIAS);
    }

    private static void deleteKey(boolean compatible) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        String alias = compatible ? COMPAT_ALIAS : ALIAS;
        if (store.containsAlias(alias)) store.deleteEntry(alias);
    }

    public static byte[] integrityTag(byte[] master, byte[] iv, byte[] ciphertext)
            throws GeneralSecurityException {
        return VaultBiometricEnvelope.integrityTag(master, iv, ciphertext);
    }

    public static boolean validIntegrityTag(byte[] master, byte[] iv, byte[] ciphertext, byte[] tag)
            throws GeneralSecurityException {
        return VaultBiometricEnvelope.validIntegrityTag(master, iv, ciphertext, tag);
    }

    private static String safeErrorText(CharSequence error) {
        if (error == null) return "No detail provided";
        String value = error.toString().replace('\n', ' ').replace('\r', ' ').trim();
        if (value.length() > 100) value = value.substring(0, 100);
        return value.isEmpty() ? "No detail provided" : value;
    }

    public static void prompt(Activity activity, Cipher cipher, Result result) {
        if (Build.VERSION.SDK_INT >= 28) {
            android.hardware.biometrics.BiometricPrompt.Builder builder =
                    new android.hardware.biometrics.BiometricPrompt.Builder(activity)
                            .setTitle("Unlock Private Vault")
                            .setSubtitle("Confirm your fingerprint")
                            .setNegativeButton("Use PIN", activity.getMainExecutor(),
                                    (dialog, which) -> result.cancelledOrFailed("Fingerprint cancelled"));
            if (Build.VERSION.SDK_INT >= 30) {
                builder.setAllowedAuthenticators(
                        android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG);
            }
            android.hardware.biometrics.BiometricPrompt prompt = builder.build();
            CancellationSignal signal = new CancellationSignal();
            try {
                prompt.authenticate(new android.hardware.biometrics.BiometricPrompt.CryptoObject(cipher),
                        signal, activity.getMainExecutor(),
                        new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                        private boolean complete;
                        @Override public void onAuthenticationSucceeded(
                                android.hardware.biometrics.BiometricPrompt.AuthenticationResult auth) {
                            if (complete) return;
                            complete = true;
                            android.hardware.biometrics.BiometricPrompt.CryptoObject object = auth.getCryptoObject();
                            if (object == null || object.getCipher() == null) result.cancelledOrFailed("Fingerprint key unavailable");
                            else result.approved(object.getCipher());
                        }
                        @Override public void onAuthenticationError(int code, CharSequence error) {
                            if (complete) return;
                            complete = true;
                            result.cancelledOrFailed("Android fingerprint error " + code + ": "
                                    + safeErrorText(error) + ". Try again or use your PIN.");
                        }
                    });
            } catch (Exception problem) {
                result.cancelledOrFailed(failureExplanation("Fingerprint prompt", problem));
            }
            return;
        }
        // API 24-27: framework fingerprint cryptographic challenge (not a fake fingerprint unlock).
        FingerprintManager manager = (FingerprintManager) activity.getSystemService(Context.FINGERPRINT_SERVICE);
        if (manager == null) { result.cancelledOrFailed("Fingerprint sensor not available"); return; }
        CancellationSignal signal = new CancellationSignal();
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Unlock Private Vault")
                .setMessage("Touch your fingerprint sensor to continue.")
                .setNegativeButton("Use PIN", (d, w) -> signal.cancel()).create();
        final boolean[] finished = {false};
        dialog.setOnCancelListener(d -> {
            signal.cancel();
            if (!finished[0]) { finished[0] = true; result.cancelledOrFailed("Fingerprint cancelled"); }
        });
        dialog.setOnDismissListener(d -> {
            if (!finished[0]) { finished[0] = true; signal.cancel(); result.cancelledOrFailed("Fingerprint cancelled"); }
        });
        dialog.show();
        manager.authenticate(new FingerprintManager.CryptoObject(cipher), signal, 0,
                new FingerprintManager.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(FingerprintManager.AuthenticationResult auth) {
                        if (finished[0]) return;
                        finished[0] = true;
                        dialog.dismiss();
                        if (auth.getCryptoObject() == null || auth.getCryptoObject().getCipher() == null)
                            result.cancelledOrFailed("Fingerprint key unavailable");
                        else result.approved(auth.getCryptoObject().getCipher());
                    }
                    @Override public void onAuthenticationError(int code, CharSequence error) {
                        if (finished[0]) return;
                        finished[0] = true;
                        dialog.dismiss();
                        result.cancelledOrFailed("Android fingerprint error " + code + ": "
                                + safeErrorText(error) + ". Use PIN or try again.");
                    }
                }, new Handler(Looper.getMainLooper()));
    }
}
