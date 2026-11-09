package com.shorts.downloader;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

public final class CleanerFingerprintTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    private static String digest(String value) throws Exception {
        return CleanerFingerprint.sha256(new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8)));
    }
    public static void main(String[] args) throws Exception {
        check(digest("identical data").equals(digest("identical data")), "Same bytes must match");
        check(!digest("alpha").equals(digest("bravo")), "Same-length different bytes must not match");
        check(digest("").length() == 64, "SHA256 must be a full 64-character digest");
        check(CleanerFingerprint.isPotentialJunkName("example.TMP"), "Temporary extension should be flagged");
        check(CleanerFingerprint.isPotentialJunkName("backup.bak"), "Backup extension should be flagged");
        check(CleanerFingerprint.isPotentialJunkName("cache.cache"), "Cache extension should be flagged");
        check(CleanerFingerprint.isPotentialJunkName("partial.crdownload"), "Partial download should be flagged");
        check(CleanerFingerprint.isPotentialJunkName("partial.part"), "Partial transfer should be flagged");
        check(CleanerFingerprint.isPotentialJunkName("installer.apk"), "Installer package should be a review candidate");
        check(CleanerFingerprint.isPotentialJunkName("thumbs.db"), "Thumbnail index should be a review candidate");
        check(CleanerFingerprint.isPotentialJunk("empty.dat", 0), "A known zero-byte file should be a candidate");
        check(!CleanerFingerprint.isPotentialJunk("unknown.dat", -1), "Unknown size must not be mistaken for zero bytes");
        check(!CleanerFingerprint.isPotentialJunkName("holiday.mp4"), "Video is not junk by default");
        check(!CleanerFingerprint.isPotentialJunkName("document.pdf"), "Document is not junk by default");
        check(!CleanerFingerprint.isPotentialJunkName(null), "Null name should be safe");
        System.out.println("PASS: cleaner fingerprint, collision-safe comparison and candidate rules (15 checks)");
    }
}
