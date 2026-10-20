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
        Arrays.fill(master,(byte)0);
        Arrays.fill(password,'\0');
        System.out.println("Vault cryptography checks passed");
    }
}
