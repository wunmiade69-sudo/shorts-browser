package com.shorts.downloader;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

/** Notification landing activity: opens only completed app-tracked files. */
public final class DownloadOpenActivity extends EdgeToEdgeActivity {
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
                        DownloadFileType.Kind type;
                        byte[] header = new byte[80];
                        int count = -1;
                        try (java.io.InputStream stream = getContentResolver().openInputStream(uri)) {
                            if (stream != null) count = stream.read(header);
                        } catch (Exception ignored) { /* Use the declared MIME if header cannot be read. */ }
                        type = DownloadFileType.classify(mime == null ? item.mime : mime,
                                item.title, header, count);
                        if ("application/vnd.android.package-archive".equals(type.mime)) {
                            ApkInstaller.install(this, uri);
                            finish();
                            return;
                        }
                        if ("application/zip".equals(type.mime)) {
                            Intent archive = new Intent(this, ArchiveManagerActivity.class).setData(uri)
                                    .putExtra("displayName", item.title)
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            startActivity(archive);
                            finish();
                            return;
                        }
                        Intent open;
                        if (type.mime.startsWith("audio/")) open = new Intent(this, MusicPlayerActivity.class);
                        else if (type.mime.startsWith("video/")) open = new Intent(this, VideoPlayerActivity.class);
                        else if (type.mime.startsWith("image/")) {
                            // Photos can be opened normally; editing is always a deliberate Studio action.
                            open = new Intent(Intent.ACTION_VIEW);
                            open.setDataAndType(uri, type.mime);
                        } else if (type.mime.equals("application/pdf")) open = new Intent(this, PdfViewerActivity.class);
                        else {
                            open = new Intent(Intent.ACTION_VIEW);
                            open.setDataAndType(uri, type.mime.equals("application/octet-stream") ? "*/*" : type.mime);
                        }
                        if (open.getComponent() != null) open.setData(uri);
                        open.putExtra("displayName", item.title);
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
