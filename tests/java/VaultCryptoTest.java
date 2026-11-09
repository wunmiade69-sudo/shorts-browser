package com.shorts.downloader;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.security.GeneralSecurityException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Real JVM crypto regressions: password protection, encryption, AAD, tamper checks and streaming. */
public class VaultCryptoTest {
    private static void require(boolean ok, String label) { if(!ok) throw new AssertionError(label); }
    private static boolean denied(byte[] encoded, byte[] master, byte[] aad) {
        try { VaultCrypto.decrypt(encoded, master, aad); return false; }
        catch (GeneralSecurityException expected) { return true; }
    }
    public static void main(String[] args) throws Exception {
        char[] password = "long-random-private-passphrase".toCharArray();
        byte[] master = VaultCrypto.randomMasterKey();
        byte[] wrapped = VaultCrypto.wrapMaster(master,password);
        require(Arrays.equals(master,VaultCrypto.unwrapMaster(wrapped,password)), "correct password unlocks");
        try {
            VaultCrypto.unwrapMaster(wrapped,"incorrect-passphrase!!".toCharArray());
            throw new AssertionError("wrong password accepted");
        } catch (GeneralSecurityException expected) { }
        byte[] tamperedWrap = wrapped.clone(); tamperedWrap[tamperedWrap.length - 1] ^= 1;
        try { VaultCrypto.unwrapMaster(tamperedWrap,password); throw new AssertionError("key tampering accepted"); }
        catch (GeneralSecurityException expected) { }
        try { VaultCrypto.wrapMaster(master,"short".toCharArray()); throw new AssertionError("short password accepted"); }
        catch (GeneralSecurityException expected) { }
        byte[] first = "Private music notes and images".getBytes(StandardCharsets.UTF_8);
        byte[] aad = "file-id-one".getBytes(StandardCharsets.UTF_8);
        byte[] ciphertext = VaultCrypto.encrypt(first,master,aad);
        require(Arrays.equals(first,VaultCrypto.decrypt(ciphertext,master,aad)),"encrypted round trip");
        byte[] second = VaultCrypto.encrypt(first,master,aad);
        require(!Arrays.equals(ciphertext,second),"random IV prevents repeated ciphertext");
        require(denied(ciphertext,master,"file-id-two".getBytes(StandardCharsets.UTF_8)),"AAD swap rejected");
        ciphertext[ciphertext.length-1] ^= 1;
        require(denied(ciphertext,master,aad),"tampered content rejected");
        byte[] large = new byte[3_000_000];
        java.util.Random random=new java.util.Random(42); random.nextBytes(large);
        ByteArrayOutputStream encrypted = new ByteArrayOutputStream();
        VaultCrypto.encryptStream(new ByteArrayInputStream(large),encrypted,master,aad);
        byte[] encodedLarge = encrypted.toByteArray();
        require(encodedLarge.length==VaultCrypto.encodedLength(large.length),"encoded file size");
        ByteArrayOutputStream plaintext = new ByteArrayOutputStream();
        VaultCrypto.decryptStream(new ByteArrayInputStream(encodedLarge),plaintext,master,aad);
        require(Arrays.equals(large,plaintext.toByteArray()),"large streaming round trip");
        byte[] shortened = Arrays.copyOf(encodedLarge,encodedLarge.length-20);
        try {
            VaultCrypto.decryptStream(new ByteArrayInputStream(shortened),new ByteArrayOutputStream(),master,aad);
            throw new AssertionError("truncated file accepted");
        } catch (java.io.IOException | GeneralSecurityException expected) { }
        byte[] extra = Arrays.copyOf(encodedLarge,encodedLarge.length+1);
        try {
            VaultCrypto.decryptStream(new ByteArrayInputStream(extra),new ByteArrayOutputStream(),master,aad);
            throw new AssertionError("appended bytes accepted");
        } catch (java.io.IOException | GeneralSecurityException expected) { }
        // New wraps use the SVK3 (PBKDF2-SHA256) record where the JVM supports it.
        require(wrapped[3]=='3' || wrapped[3]=='2', "known wrap record version");
        // A legacy SVK2 (PBKDF2-SHA1, 260k) record must still unlock.
        byte[] legacySalt = new byte[16]; new java.util.Random(7).nextBytes(legacySalt);
        javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(password,legacySalt,260_000,256);
        byte[] legacyKey = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
        byte[] legacyMagic = {'S','V','K','2'};
        byte[] legacyBody = VaultCrypto.encrypt(master,legacyKey,legacyMagic);
        byte[] legacy = new byte[4+16+legacyBody.length];
        System.arraycopy(legacyMagic,0,legacy,0,4);
        System.arraycopy(legacySalt,0,legacy,4,16);
        System.arraycopy(legacyBody,0,legacy,20,legacyBody.length);
        require(Arrays.equals(master,VaultCrypto.unwrapMaster(legacy,password)), "legacy SVK2 record still unlocks");
        require(VaultCrypto.needsUpgrade(legacy) == (wrapped[3]=='3'), "legacy record flagged for upgrade when SHA-256 is available");
        require(!VaultCrypto.needsUpgrade(wrapped), "current record needs no upgrade");
        Arrays.fill(master,(byte)0);
        Arrays.fill(password,'\0');
        System.out.println("Vault cryptography checks passed");
    }
}
