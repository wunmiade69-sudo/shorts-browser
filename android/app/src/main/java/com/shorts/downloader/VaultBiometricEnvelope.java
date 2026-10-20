package com.shorts.downloader;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Integrity check for a device-authenticated 32-byte CBC-wrapped vault key.
 * AES/CBC/NoPadding avoids provider-specific GCM CryptoObject finalization errors.
 * The master key is randomly generated and never derived from a PIN or fingerprint.
 * A catalogue authenticated with AES-GCM is validated separately after unwrapping.
 */
public final class VaultBiometricEnvelope {
    private static final byte[] DOMAIN = "ShortsVault biometric CBC record v2"
            .getBytes(StandardCharsets.UTF_8);
    private VaultBiometricEnvelope() { }

    public static byte[] integrityTag(byte[] master, byte[] iv, byte[] ciphertext)
            throws GeneralSecurityException {
        if (master == null || master.length != 32 || iv == null || iv.length != 16
                || ciphertext == null || ciphertext.length != 32)
            throw new GeneralSecurityException("Invalid fingerprint record");
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(master, "HmacSHA256"));
        mac.update(DOMAIN);
        mac.update(iv);
        return mac.doFinal(ciphertext);
    }

    public static boolean validIntegrityTag(byte[] master, byte[] iv, byte[] ciphertext, byte[] tag)
            throws GeneralSecurityException {
        if (tag == null || tag.length != 32) return false;
        return MessageDigest.isEqual(integrityTag(master, iv, ciphertext), tag);
    }
}
