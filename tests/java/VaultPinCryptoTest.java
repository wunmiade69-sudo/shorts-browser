package com.shorts.downloader;

import java.security.GeneralSecurityException;
import java.util.Arrays;

public final class VaultPinCryptoTest {
    public static void main(String[] args) throws Exception {
        if (VaultPinCrypto.valid("1234567".toCharArray())) throw new AssertionError("short PIN accepted");
        if (VaultPinCrypto.valid("abcdef12".toCharArray())) throw new AssertionError("letters accepted");
        if (VaultPinCrypto.valid("12345678".toCharArray()) || VaultPinCrypto.valid("00000000".toCharArray()))
            throw new AssertionError("trivial PIN accepted");
        if (!VaultPinCrypto.valid("84361927".toCharArray())) throw new AssertionError("valid PIN rejected");
        byte[] key = VaultCrypto.randomMasterKey();
        char[] pin = "84361927".toCharArray();
        byte[] wrapped = VaultPinCrypto.wrap(key,pin);
        byte[] recovered = VaultPinCrypto.unwrap(wrapped,pin);
        if (!Arrays.equals(key,recovered)) throw new AssertionError("PIN recovery mismatch");
        Arrays.fill(recovered,(byte)0);
        try {
            VaultPinCrypto.unwrap(wrapped,"84361928".toCharArray());
            throw new AssertionError("Incorrect PIN succeeded");
        } catch (GeneralSecurityException expected) { }
        wrapped[wrapped.length-1] ^= 0x40;
        try {
            VaultPinCrypto.unwrap(wrapped,pin);
            throw new AssertionError("Tampered PIN key succeeded");
        } catch (GeneralSecurityException expected) { }
        Arrays.fill(key,(byte)0); Arrays.fill(pin,'\0');
        System.out.println("PIN cryptography checks passed");
    }
}
