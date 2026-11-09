package com.shorts.downloader;

import android.content.Context;
import android.os.Environment;
import android.os.StatFs;

/** Preferences for new DownloadManager requests; existing transfers keep their original policy. */
final class DownloadPolicy {
    private static final String PREFS = "shorts_download_policy";
    private static final String WIFI_ONLY = "wifi_only";
    static boolean wifiOnly(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(WIFI_ONLY, false);
    }
    static void setWifiOnly(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(WIFI_ONLY, enabled).apply();
    }
    static boolean lowSpace(Context context) {
        try {
            java.io.File root = context.getExternalFilesDir(null);
            if (root == null) return false;
            StatFs stats = new StatFs(root.getAbsolutePath());
            return stats.getAvailableBytes() < 150L * 1024L * 1024L;
        } catch (Exception ignored) { return false; }
    }
    private DownloadPolicy() {}
}
