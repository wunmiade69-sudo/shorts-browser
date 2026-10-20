package com.shorts.downloader;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

/** Notification landing activity: opens only completed app-tracked files. */
public final class DownloadOpenActivity extends Activity {
    static final String EXTRA_DOWNLOAD_ID = "shorts_open_download_id";

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        long id = getIntent() == null ? -1L : getIntent().getLongExtra(EXTRA_DOWNLOAD_ID, -1L);
        DownloadStore.Item item = DownloadStore.find(this, id);
        if (item != null) {
            DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (manager != null) {
                try {
                    Uri uri = manager.getUriForDownloadedFile(id);
                    if (uri != null) {
                        String mime = manager.getMimeTypeForDownloadedFile(id);
                        if (mime == null || mime.isEmpty()) mime = item.mime.isEmpty() ? "*/*" : item.mime;
                        Intent open = new Intent(Intent.ACTION_VIEW);
                        open.setDataAndType(uri, mime);
                        open.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(open);
                        finish();
                        return;
                    }
                } catch (Exception ignored) { /* Show tracked download history if no compatible viewer. */ }
            }
        }
        Intent fallback = new Intent(this, LibraryActivity.class).putExtra("section", "downloads");
        startActivity(fallback);
        finish();
    }
}
