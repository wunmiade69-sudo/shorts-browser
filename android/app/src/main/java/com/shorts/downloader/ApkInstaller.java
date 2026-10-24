package com.shorts.downloader;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

/** Opens Android's own package installer; it never installs an APK silently. */
final class ApkInstaller {
    static void install(Activity activity, Uri apkUri) {
        if (apkUri == null) {
            Toast.makeText(activity, "APK file is unavailable.", Toast.LENGTH_LONG).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(activity, "Allow Shorts Browser to install apps, then tap Install APK again.", Toast.LENGTH_LONG).show();
            try {
                Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + activity.getPackageName()));
                activity.startActivity(settings);
            } catch (Exception ignored) {
                Toast.makeText(activity, "Open Android Settings and allow installs for Shorts Browser.", Toast.LENGTH_LONG).show();
            }
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(apkUri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(Intent.createChooser(intent, "Install APK with Android"));
        } catch (Exception e) {
            Toast.makeText(activity, "Android could not open this APK. It may be incomplete, incompatible, or unsigned.", Toast.LENGTH_LONG).show();
        }
    }
    private ApkInstaller() {}
}
