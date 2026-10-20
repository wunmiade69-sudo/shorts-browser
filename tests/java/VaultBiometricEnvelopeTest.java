package com.shorts.downloader;

import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;

public final class VaultBiometricEnvelopeTest {
    static void check(boolean truth, String message) { if (!truth) throw new AssertionError(message); }
    public static void main(String[] args) throws Exception {
        SecureRandom rng = new SecureRandom();
        byte[] master = new byte[32]; rng.nextBytes(master);
        KeyGenerator keygen = KeyGenerator.getInstance("AES"); keygen.init(256);
        SecretKey key = keygen.generateKey();
        Cipher wrapping = Cipher.getInstance("AES/CBC/NoPadding");
        wrapping.init(Cipher.ENCRYPT_MODE, key);
        byte[] wrapped = wrapping.doFinal(master);
        byte[] iv = wrapping.getIV();
        check(wrapped.length == 32 && iv.length == 16, "fixed-size CBC wrapper");
        byte[] tag = VaultBiometricEnvelope.integrityTag(master, iv, wrapped);
        check(VaultBiometricEnvelope.validIntegrityTag(master, iv, wrapped, tag), "valid record accepted");
        Cipher unwrapping = Cipher.getInstance("AES/CBC/NoPadding");
        unwrapping.init(Cipher.DECRYPT_MODE, key, new IvParameterSpec(iv));
        byte[] recovered = unwrapping.doFinal(wrapped);
        check(Arrays.equals(master, recovered), "master key round trip");
        byte[] changedCipher = wrapped.clone(); changedCipher[4] ^= 0x40;
        byte[] changedIv = iv.clone(); changedIv[0] ^= 0x40;
        byte[] changedTag = tag.clone(); changedTag[0] ^= 0x40;
        byte[] otherKey = master.clone(); otherKey[0] ^= 1;
        check(!VaultBiometricEnvelope.validIntegrityTag(master, iv, changedCipher, tag), "cipher tamper rejected");
        check(!VaultBiometricEnvelope.validIntegrityTag(master, changedIv, wrapped, tag), "iv tamper rejected");
        check(!VaultBiometricEnvelope.validIntegrityTag(master, iv, wrapped, changedTag), "tag tamper rejected");
        check(!VaultBiometricEnvelope.validIntegrityTag(otherKey, iv, wrapped, tag), "wrong key rejected");
        check(!VaultBiometricEnvelope.validIntegrityTag(master, iv, wrapped, new byte[0]), "short tag rejected");
        System.out.println("Fingerprint envelope cryptography checks passed");
    }
}
