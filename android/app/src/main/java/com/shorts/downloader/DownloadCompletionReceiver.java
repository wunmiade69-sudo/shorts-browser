package com.shorts.downloader;

import android.Manifest;
import android.app.DownloadManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Build;

/** App-branded completion alert for a verified download started by Shorts Browser. */
public final class DownloadCompletionReceiver extends BroadcastReceiver {
    private static final String CHANNEL = "shorts_completed_downloads_v1";
    private static final int NOTIFICATION_ID = 8722;

    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null || !DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent.getAction())) return;
        long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L);
        if (id < 0L) return;
        DownloadStore.Item item = DownloadStore.find(context, id);
        if (item == null) return; // Never notify about downloads from other apps.
        DownloadManager downloads = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);
        if (downloads == null) return;
        try (Cursor cursor = downloads.query(new DownloadManager.Query().setFilterById(id))) {
            if (cursor == null || !cursor.moveToFirst()) return;
            int statusColumn = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS);
            if (statusColumn < 0 || cursor.getInt(statusColumn) != DownloadManager.STATUS_SUCCESSFUL) return;
            if (downloads.getUriForDownloadedFile(id) == null) return;
        } catch (Exception e) { return; }
        // If notification permission was declined, completed files are still available in Downloads.
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager notifications = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (notifications == null || !notifications.areNotificationsEnabled()) return;
        if (!DownloadStore.markCompletionNotified(context, id)) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Completed downloads",
                    NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("File download completion alerts from Shorts Browser");
            notifications.createNotificationChannel(channel);
        }
        Intent open = new Intent(context, DownloadOpenActivity.class)
                .putExtra(DownloadOpenActivity.EXTRA_DOWNLOAD_ID, id);
        PendingIntent tap = PendingIntent.getActivity(context, (int) (id & 0x7fffffff), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(context, CHANNEL) : new Notification.Builder(context);
        Notification notification = builder.setSmallIcon(R.drawable.ic_nav_download)
                .setContentTitle("Download complete")
                .setContentText(item.title)
                .setStyle(new Notification.BigTextStyle().bigText(item.title + " · Tap to open"))
                .setContentIntent(tap)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .build();
        try { notifications.notify("shorts_download_" + id, NOTIFICATION_ID, notification); }
        catch (Exception ignored) { /* The file remains available from Library → Downloads. */ }
    }
}
