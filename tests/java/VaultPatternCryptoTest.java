package com.shorts.downloader;
import java.security.SecureRandom;
import java.util.Arrays;
public final class VaultPatternCryptoTest {
    static void check(boolean ok, String m){ if(!ok) throw new AssertionError(m); }
    public static void main(String[] a) throws Exception {
        byte[] master = new byte[32]; new SecureRandom().nextBytes(master);
        char[] p = "01258".toCharArray(); // 5 nodes -> too short
        check(!VaultPinCrypto.validPattern(p), "5 dots rejected");
        check(!VaultPinCrypto.validPattern("012345679".toCharArray()), "digit 9 rejected");
        check(!VaultPinCrypto.validPattern("011234".toCharArray()), "repeat rejected");
        check(!VaultPinCrypto.validPattern(null), "null rejected");
        char[] good = "036784".toCharArray();
        check(VaultPinCrypto.validPattern(good), "valid pattern");
        byte[] rec = VaultPinCrypto.wrapPattern(master, good);
        check(Arrays.equals(master, VaultPinCrypto.unwrapPattern(rec, good)), "round trip");
        boolean failed=false;
        try { VaultPinCrypto.unwrapPattern(rec, "036785".toCharArray()); } catch (Exception e){ failed=true; }
        check(failed, "wrong pattern rejected");
        failed=false;
        try { VaultPinCrypto.unwrap(rec, "12345679".toCharArray()); } catch (Exception e){ failed=true; }
        check(failed, "pattern record cannot be opened as PIN");
        byte[] pinRec = VaultPinCrypto.wrap(master, "13572468".toCharArray());
        check(Arrays.equals(master, VaultPinCrypto.unwrap(pinRec, "13572468".toCharArray())), "PIN still works");
        System.out.println("pattern crypto OK");
    }
}
