package com.shorts.downloader;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

/** Pure JVM checks for update checksum parsing and comparison. */
public class UpdateVerifierTest {
    private static void require(boolean ok, String label) { if (!ok) throw new AssertionError(label); }
    public static void main(String[] args) throws Exception {
        String abc = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        String actual = UpdateVerifier.sha256Hex(new ByteArrayInputStream("abc".getBytes(StandardCharsets.US_ASCII)));
        require(abc.equals(actual), "known SHA-256 vector");
        require(abc.equals(UpdateVerifier.normalizeDigest("sha256:" + abc.toUpperCase())), "GitHub digest form");
        require(UpdateVerifier.normalizeDigest("sha256:123").isEmpty(), "short digest rejected");
        require(UpdateVerifier.normalizeDigest(null).isEmpty(), "null digest rejected");
        require(abc.equals(UpdateVerifier.parseChecksumFile(abc + "  app.apk\n")), "checksum file parsed");
        require(UpdateVerifier.matches(abc, actual), "matching digests");
        String other = abc.substring(0, 63) + "0";
        require(!UpdateVerifier.matches(abc, other), "different digests rejected");
        require(!UpdateVerifier.matches("", actual), "empty expected rejected");
        System.out.println("Update verifier checks passed");
    }
}
