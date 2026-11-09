package com.shorts.downloader;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/** Pure-Java SHA-256 helpers used to verify a downloaded update APK before the installer opens. */
final class UpdateVerifier {
    private UpdateVerifier() { }

    /** Accepts "sha256:HEX" (GitHub asset digest) or bare 64-character hex. Returns lowercase hex or "". */
    static String normalizeDigest(String value) {
        if (value == null) return "";
        String v = value.trim().toLowerCase(Locale.ROOT);
        if (v.startsWith("sha256:")) v = v.substring(7);
        return v.matches("[0-9a-f]{64}") ? v : "";
    }

    /** First 64-hex token from a ".sha256" / "SHA256SUMS" style file body. Returns "" if none. */
    static String parseChecksumFile(String body) {
        if (body == null) return "";
        for (String token : body.split("\\s+")) {
            String hex = normalizeDigest(token);
            if (!hex.isEmpty()) return hex;
        }
        return "";
    }

    static String sha256Hex(InputStream in) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) digest.update(buffer, 0, read);
            byte[] out = digest.digest();
            StringBuilder hex = new StringBuilder(out.length * 2);
            for (byte b : out) hex.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 unavailable", e);
        }
    }

    /** Constant-time comparison of two normalized hex digests. */
    static boolean matches(String expectedHex, String actualHex) {
        String a = normalizeDigest(expectedHex), b = normalizeDigest(actualHex);
        if (a.isEmpty() || b.isEmpty()) return false;
        return MessageDigest.isEqual(a.getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                b.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    }
}
