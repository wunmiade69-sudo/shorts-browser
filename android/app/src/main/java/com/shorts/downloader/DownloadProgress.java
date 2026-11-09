package com.shorts.downloader;

import java.util.Locale;

/** Pure Java transfer formatting, independently testable without an Android SDK. */
final class DownloadProgress {
    private DownloadProgress() {}

    static int percent(long downloaded, long total) {
        if (total <= 0L) return -1; // Unknown total must not imply 0% or a fictional file size.
        return (int) Math.max(0, Math.min(100, (long) ((Math.max(0L, downloaded) / (double) total) * 100d)));
    }

    static String readableBytes(long count) {
        double value = Math.max(0L, count);
        if (value < 1024d) return (long) value + " B";
        if (value < 1024d * 1024d) return String.format(Locale.US, "%.1f KB", value / 1024d);
        if (value < 1024d * 1024d * 1024d) return String.format(Locale.US, "%.1f MB", value / (1024d * 1024d));
        return String.format(Locale.US, "%.2f GB", value / (1024d * 1024d * 1024d));
    }

    static String amount(long downloaded, long total) {
        return readableBytes(downloaded) + " / " + (total > 0L ? readableBytes(total) : "Size unknown");
    }

    static long bytesPerSecond(long previous, long current, long elapsedMillis) {
        if (previous < 0L || current < previous || elapsedMillis <= 0L) return 0L;
        return (long) Math.min(Long.MAX_VALUE, ((current - previous) / (double) elapsedMillis) * 1000d);
    }
}
