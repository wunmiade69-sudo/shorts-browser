package com.shorts.downloader;

/** JVM checks against real transfer math; no Android dependency. */
public final class DownloadProgressTest {
    private static void equal(Object actual, Object expected) {
        if (!actual.equals(expected)) throw new AssertionError("Expected " + expected + " but got " + actual);
    }
    public static void main(String[] args) {
        long mb = 1024L * 1024L;
        equal(DownloadProgress.amount(mb, 20 * mb), "1.0 MB / 20.0 MB");
        equal(DownloadProgress.amount(20 * mb, 20 * mb), "20.0 MB / 20.0 MB");
        equal(DownloadProgress.amount(0, -1), "0 B / Size unknown");
        equal(DownloadProgress.percent(mb, 20 * mb), 5);
        equal(DownloadProgress.percent(20 * mb, 20 * mb), 100);
        equal(DownloadProgress.percent(21 * mb, 20 * mb), 100);
        equal(DownloadProgress.percent(0, -1), -1);
        equal(DownloadProgress.percent(-1, 20 * mb), 0);
        equal(DownloadProgress.bytesPerSecond(mb, 2 * mb, 1000), mb);
        equal(DownloadProgress.bytesPerSecond(mb, 2 * mb, 2000), mb / 2);
        equal(DownloadProgress.bytesPerSecond(2 * mb, mb, 1000), 0L);
        equal(DownloadProgress.bytesPerSecond(mb, 2 * mb, 0), 0L);
        equal(DownloadProgress.percent(Long.MAX_VALUE, Long.MAX_VALUE), 100);
        System.out.println("DownloadProgress JVM assertions: 13 passed");
    }
}
