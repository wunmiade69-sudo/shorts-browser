package com.shorts.downloader;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** On-device PIN layer. Always sealed a second time with a non-exportable Android Keystore key. */
public final class VaultPinCrypto {
    private VaultPinCrypto() { }
    private static final byte[] AAD = "shorts-private-vault-pin-v1".getBytes(java.nio.charset.StandardCharsets.UTF_8);
    private static final int ROUNDS = 320_000;

    public static boolean valid(char[] pin) {
        if (pin == null || pin.length != 8) return false;
        for (char digit : pin) if (digit < '0' || digit > '9') return false;
        boolean same = true, ascending = true, descending = true;
        for (int i = 1; i < pin.length; i++) {
            if (pin[i] != pin[0]) same = false;
            if (pin[i] != (char) ('0' + (pin[i-1]-'0'+1)%10)) ascending = false;
            if (pin[i] != (char) ('0' + (pin[i-1]-'0'+9)%10)) descending = false;
        }
        // Reject repeated/sequential PINs even though an eight-digit PIN remains weaker than a password.
        return !same && !ascending && !descending;
    }

    private static final byte[] PATTERN_AAD = "shorts-private-vault-pattern-v1".getBytes(java.nio.charset.StandardCharsets.UTF_8);

    /** A pattern is 6 to 9 distinct grid nodes, each written as the digit '0'..'8'. */
    public static boolean validPattern(char[] pattern) {
        if (pattern == null || pattern.length < 6 || pattern.length > 9) return false;
        boolean[] seen = new boolean[9];
        for (char node : pattern) {
            if (node < '0' || node > '8' || seen[node - '0']) return false;
            seen[node - '0'] = true;
        }
        return true;
    }

    public static byte[] wrapPattern(byte[] master, char[] pattern) throws GeneralSecurityException {
        if (!validPattern(pattern)) throw new GeneralSecurityException("Pattern must connect 6 to 9 dots");
        return wrapWith(master, pattern, PATTERN_AAD);
    }

    public static byte[] unwrapPattern(byte[] record, char[] pattern) throws GeneralSecurityException {
        if (!validPattern(pattern)) throw new GeneralSecurityException("Invalid pattern or protected key");
        return unwrapWith(record, pattern, PATTERN_AAD);
    }

    public static byte[] wrap(byte[] master, char[] pin) throws GeneralSecurityException {
        if (!valid(pin)) throw new GeneralSecurityException("PIN must have exactly eight digits");
        return wrapWith(master, pin, AAD);
    }

    private static byte[] wrapWith(byte[] master, char[] pin, byte[] aad) throws GeneralSecurityException {
        byte[] salt = new byte[16]; new SecureRandom().nextBytes(salt);
        byte[] derived = derive(pin, salt);
        try {
            byte[] encrypted = VaultCrypto.encrypt(master, derived, aad);
            byte[] result = new byte[1 + salt.length + encrypted.length];
            result[0] = 1;
            System.arraycopy(salt, 0, result, 1, 16);
            System.arraycopy(encrypted, 0, result, 17, encrypted.length);
            return result;
        } finally { Arrays.fill(derived, (byte) 0); Arrays.fill(salt, (byte) 0); }
    }

    public static byte[] unwrap(byte[] record, char[] pin) throws GeneralSecurityException {
        if (!valid(pin)) throw new GeneralSecurityException("Invalid PIN or protected key");
        return unwrapWith(record, pin, AAD);
    }

    private static byte[] unwrapWith(byte[] record, char[] pin, byte[] aad) throws GeneralSecurityException {
        if (record == null || record.length < 40 || record.length > 200 || record[0] != 1)
            throw new GeneralSecurityException("Invalid PIN or protected key");
        byte[] salt = Arrays.copyOfRange(record, 1, 17);
        byte[] derived = derive(pin, salt);
        try {
            byte[] master = VaultCrypto.decrypt(Arrays.copyOfRange(record, 17, record.length), derived, aad);
            if (master.length != 32) throw new GeneralSecurityException("Incorrect protected key");
            return master;
        } finally { Arrays.fill(derived, (byte) 0); Arrays.fill(salt, (byte) 0); }
    }

    private static byte[] derive(char[] pin, byte[] salt) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(pin, salt, ROUNDS, 256);
        try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded(); }
        finally { spec.clearPassword(); }
    }
}
