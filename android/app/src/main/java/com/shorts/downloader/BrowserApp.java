package com.shorts.downloader;

import android.app.Application;
import android.os.Build;
import android.webkit.WebView;

/** Keeps private WebView data separate from normal browser cookies on Android 9+. */
public final class BrowserApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        CrashReport.install(this);
        if (Build.VERSION.SDK_INT >= 28) {
            String process = Application.getProcessName();
            if (process != null && process.endsWith(":private")) {
                // Must happen before any WebView or CookieManager instance is created.
                WebView.setDataDirectorySuffix("private");
            }
        }
    }
}
