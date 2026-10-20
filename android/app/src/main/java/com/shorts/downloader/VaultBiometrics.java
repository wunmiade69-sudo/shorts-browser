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

/** Requires a live biometric for EVERY use of the Android Keystore wrapping key.
 * Fingerprints are never read/stored by Shorts Browser. Password fallback remains mandatory. */
@SuppressWarnings("deprecation")
public final class VaultBiometrics {
    private static final String ALIAS = "shorts_private_vault_fingerprint_v1";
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

    public static boolean available(Activity activity) {
        return availabilityIssue(activity) == null;
    }

    /** Device-specific Keystore errors vary. Surface the failing phase, never keys or stack traces. */
    public static String failureExplanation(String phase, Throwable failure) {
        String reason = failure == null ? "Unknown Android error" : failure.getClass().getSimpleName();
        if (failure instanceof android.security.keystore.KeyPermanentlyInvalidatedException) {
            return "Android invalidated the old fingerprint key, possibly after fingerprints or the screen lock changed. "
                    + "Unlock with PIN, then set up fingerprint again. Your encrypted files are safe.";
        }
        if (failure instanceof android.security.keystore.UserNotAuthenticatedException) {
            return "Android did not authorize the fingerprint key. Check your screen lock and enrolled fingerprint, "
                    + "then try again. PIN still works.";
        }
        return phase + " failed (" + reason + "). "
                + "Android may not support this cryptographic fingerprint key, or it may have been invalidated. "
                + "Try setting up fingerprint again after unlocking with PIN. Your PIN and recovery password still work.";
    }

    public static Cipher prepare(boolean encrypt, byte[] iv) throws Exception {
        SecretKey key = getOrCreateKey();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        try {
            if (encrypt) cipher.init(Cipher.ENCRYPT_MODE, key);
            else {
                if (iv == null || iv.length != 12) throw new GeneralSecurityException("Invalid fingerprint data");
                cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
            }
        } catch (java.security.InvalidKeyException invalidated) {
            // Enrolling a new fingerprint invalidates the previous Keystore key.
            // Only re-create it while ENABLING with a password-unlocked master.
            // Never silently replace a key during biometric unlock.
            if (!encrypt) throw invalidated;
            deleteKey();
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
        }
        return cipher;
    }

    private static SecretKey getOrCreateKey() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(ALIAS)) return (SecretKey) store.getKey(ALIAS, null);
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        KeyGenParameterSpec.Builder builder = new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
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

    public static void deleteKey() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(ALIAS)) store.deleteEntry(ALIAS);
    }

    public static void prompt(Activity activity, Cipher cipher, Result result) {
        if (Build.VERSION.SDK_INT >= 28) {
            android.hardware.biometrics.BiometricPrompt prompt =
                    new android.hardware.biometrics.BiometricPrompt.Builder(activity)
                            .setTitle("Unlock Private Vault")
                            .setSubtitle("Confirm your fingerprint")
                            .setNegativeButton("Use PIN", activity.getMainExecutor(),
                                    (dialog, which) -> result.cancelledOrFailed("Fingerprint cancelled"))
                            .build();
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
                            result.cancelledOrFailed("Android fingerprint prompt failed (code " + code
                                    + "). " + error + ". Use your PIN, or check Android fingerprint settings.");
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
                        result.cancelledOrFailed("Fingerprint unavailable. Use PIN.");
                    }
                }, new Handler(Looper.getMainLooper()));
    }
}
