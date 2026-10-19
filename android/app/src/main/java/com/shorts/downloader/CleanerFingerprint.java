package com.shorts.downloader;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/** Small platform-independent content checks used by the opt-in storage cleaner. */
final class CleanerFingerprint {
    private CleanerFingerprint() {}

    static boolean isPotentialJunkName(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".tmp") || lower.endsWith(".bak") || lower.endsWith(".old")
                || lower.endsWith(".log") || lower.endsWith(".cache");
    }

    static String sha256(InputStream input) throws IOException {
        if (input == null) throw new IOException("File is not readable");
        MessageDigest hash;
        try { hash = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
        byte[] buffer = new byte[64 * 1024];
        int length;
        while ((length = input.read(buffer)) != -1) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("Scan cancelled");
            hash.update(buffer, 0, length);
        }
        StringBuilder output = new StringBuilder(64);
        for (byte b : hash.digest()) output.append(String.format(Locale.US, "%02x", b & 0xff));
        return output.toString();
    }
}
