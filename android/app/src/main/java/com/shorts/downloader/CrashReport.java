package com.shorts.downloader;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * Local-only crash/ANR diagnostics. Nothing is uploaded: the report is stored in the app's private
 * folder and shown on the next launch so the user can copy it.
 */
final class CrashReport {
    private static final String FILE = "last_crash.txt";
    private static final String PREFS = "crash_report";
    private static final String KEY_SEEN_EXIT = "seen_exit_timestamp";
    private static final int MAX_CHARS = 6000;

    /** Records uncaught exceptions, then lets Android handle the crash as normal. */
    static void install(final Context context) {
        final Context app = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                StringWriter trace = new StringWriter();
                error.printStackTrace(new PrintWriter(trace));
                String text = "CRASH on thread \"" + thread.getName() + "\"\n"
                        + "Time: " + new java.util.Date() + "\n"
                        + "Device: " + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE
                        + " (API " + Build.VERSION.SDK_INT + ")\n\n" + trace;
                if (text.length() > MAX_CHARS) text = text.substring(0, MAX_CHARS);
                try (FileOutputStream out = new FileOutputStream(new File(app.getFilesDir(), FILE))) {
                    out.write(text.getBytes(StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) { /* never hide the original crash */ }
            if (previous != null) previous.uncaughtException(thread, error);
        });
    }

    /** Returns text describing the previous crash/ANR/low-memory kill, or null when there is nothing new. */
    static String pending(Context context) {
        StringBuilder report = new StringBuilder();
        try {
            File file = new File(context.getFilesDir(), FILE);
            if (file.isFile() && file.length() > 0) {
                byte[] bytes = new byte[(int) Math.min(file.length(), MAX_CHARS)];
                try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
                    int read = in.read(bytes);
                    if (read > 0) report.append(new String(bytes, 0, read, StandardCharsets.UTF_8));
                }
            }
        } catch (Exception ignored) { }
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
                SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                long seen = prefs.getLong(KEY_SEEN_EXIT, 0L);
                List<ApplicationExitInfo> exits = manager.getHistoricalProcessExitReasons(context.getPackageName(), 0, 6);
                for (ApplicationExitInfo info : exits) {
                    if (info.getTimestamp() <= seen) continue;
                    int reason = info.getReason();
                    String name;
                    if (reason == ApplicationExitInfo.REASON_ANR) name = "ANR (app not responding)";
                    else if (reason == ApplicationExitInfo.REASON_LOW_MEMORY) name = "Killed for low memory";
                    else if (reason == ApplicationExitInfo.REASON_CRASH_NATIVE) name = "Native crash";
                    else if (reason == ApplicationExitInfo.REASON_INITIALIZATION_FAILURE) name = "Start-up failure";
                    else continue;
                    if (report.length() > 0) report.append("\n\n");
                    report.append(name).append(" · process ").append(info.getProcessName())
                            .append(" · ").append(new java.util.Date(info.getTimestamp()))
                            .append("\nImportance: ").append(info.getImportance())
                            .append(" · RSS ").append(info.getRss() / 1024).append(" MB\n")
                            .append(info.getDescription() == null ? "" : info.getDescription());
                    if (reason == ApplicationExitInfo.REASON_ANR) {
                        try (InputStream trace = info.getTraceInputStream()) {
                            if (trace != null) {
                                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                                byte[] buffer = new byte[4096]; int n;
                                while ((n = trace.read(buffer)) > 0 && bytes.size() < 9000) bytes.write(buffer, 0, n);
                                String text = bytes.toString("UTF-8");
                                // Keep the main-thread section, which names the blocking call.
                                int main = text.indexOf("\"main\"");
                                if (main >= 0) text = text.substring(main);
                                report.append("\n\n").append(text.length() > 3500 ? text.substring(0, 3500) : text);
                            }
                        } catch (Exception ignored) { }
                    }
                    break; // newest relevant exit only
                }
            } catch (Throwable ignored) { }
        }
        return report.length() == 0 ? null : report.toString();
    }

    /** Marks the current report as seen so it is not shown again. */
    static void clear(Context context) {
        try { new File(context.getFilesDir(), FILE).delete(); } catch (Exception ignored) { }
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
                List<ApplicationExitInfo> exits = manager.getHistoricalProcessExitReasons(context.getPackageName(), 0, 1);
                if (!exits.isEmpty()) context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                        .putLong(KEY_SEEN_EXIT, exits.get(0).getTimestamp()).apply();
            } catch (Throwable ignored) { }
        }
    }

    private CrashReport() {}
}
