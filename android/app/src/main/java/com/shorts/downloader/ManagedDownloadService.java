package com.shorts.downloader;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Environment;
import android.os.IBinder;
import android.provider.MediaStore;
import android.webkit.CookieManager;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashSet;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ConcurrentHashMap;

/** User-initiated direct HTTP file transfers with verified HTTP Range resume. */
public final class ManagedDownloadService extends Service {
    static final String ACTION_START = "com.shorts.downloader.START_DOWNLOAD";
    static final String ACTION_PAUSE = "com.shorts.downloader.PAUSE_DOWNLOAD";
    static final String ACTION_RESUME = "com.shorts.downloader.RESUME_DOWNLOAD";
    static final String ACTION_CANCEL = "com.shorts.downloader.CANCEL_DOWNLOAD";
    static final String ACTION_RESTART = "com.shorts.downloader.RESTART_DOWNLOAD";
    private static final String EXTRA_ID = "id";
    private static final String CHANNEL_ID = "shorts_file_transfers";
    private static final int NOTIFICATION_ID = 44002;
    private final ExecutorService queue = Executors.newSingleThreadExecutor();
    private static final HashSet<Long> liveJobs = new HashSet<>();
    static synchronized boolean isLive(long id) { return liveJobs.contains(id); }
    private final HashSet<Long> waiting = new HashSet<>();
    private final ConcurrentHashMap<Long, HttpURLConnection> activeConnections = new ConcurrentHashMap<>();
    private final java.util.Set<Long> pauseInterruptions = ConcurrentHashMap.newKeySet();

    static boolean enqueue(Context ctx, String title, String url, String agent, String mime, String referer) {
        Uri parsed = Uri.parse(url);
        if (!isHttp(parsed) || isPlaylist(parsed)) return false;
        long id = ManagedDownloadStore.create(ctx, safeName(title), url, agent == null ? "" : agent,
                mime == null ? "" : mime, referer == null ? "" : referer);
        if (id < 0) return false;
        control(ctx, ACTION_START, id);
        return true;
    }
    static void control(Context ctx, String action, long id) {
        Intent intent = new Intent(ctx, ManagedDownloadService.class);
        intent.setAction(action);
        intent.putExtra(EXTRA_ID, id);
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(intent);
        else ctx.startService(intent);
    }
    static boolean isHttp(Uri uri) {
        return uri != null && uri.getHost() != null && ("https".equalsIgnoreCase(uri.getScheme())
                || "http".equalsIgnoreCase(uri.getScheme()));
    }
    static boolean isPlaylist(Uri uri) {
        String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
        return path.endsWith(".m3u8") || path.endsWith(".mpd");
    }
    static String safeName(String raw) {
        if (raw == null) return "Download";
        String name = raw.replaceAll("[\\\\/\\r\\n\\t:]", "_").trim();
        if (name.isEmpty() || name.equals(".") || name.equals("..")) name = "Download";
        return name.length() <= 160 ? name : name.substring(0, 160);
    }
    @Override public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "File downloads",
                    NotificationManager.IMPORTANCE_LOW);
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(channel);
        }
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(NOTIFICATION_ID, notification("File downloads", "Preparing transfer"));
        if (intent == null) { stopIfIdle(); return START_NOT_STICKY; }
        long id = intent.getLongExtra(EXTRA_ID, -1);
        ManagedDownloadStore.Item record = ManagedDownloadStore.find(this, id);
        if (record == null) { stopIfIdle(); return START_NOT_STICKY; }
        String action = intent.getAction();
        if (ACTION_PAUSE.equals(action)) {
            if ("running".equals(record.state) || "queued".equals(record.state)) {
                ManagedDownloadStore.update(this, id, "paused", -1, -2, null, null, null, "Paused by you");
                pauseInterruptions.add(id);
                HttpURLConnection active = activeConnections.get(id);
                if (active != null) active.disconnect();
            }
        } else if (ACTION_CANCEL.equals(action)) {
            ManagedDownloadStore.update(this, id, "canceled", -1, -2, null, null, null, "Canceled");
            HttpURLConnection active = activeConnections.get(id);
            if (active != null) active.disconnect();
            synchronized (waiting) {
                if (!waiting.contains(id)) {
                    deletePartial(id);
                    ManagedDownloadStore.remove(this, id);
                }
            }
        } else if (ACTION_RESTART.equals(action)) {
            if (!"completed".equals(record.state)) {
                synchronized (waiting) {
                    // Never delete a partial file while its worker may still have it open.
                    if (!waiting.contains(id)) {
                        deletePartial(id);
                        ManagedDownloadStore.update(this, id, "queued", 0, -1, "", "", "", "Restarting from the beginning");
                        schedule(id);
                    }
                }
            }
        } else if (ACTION_START.equals(action) || ACTION_RESUME.equals(action)) {
            if (!"completed".equals(record.state)) {
                ManagedDownloadStore.update(this, id, "queued", -1, -2, null, null, null, "Waiting to start");
                schedule(id);
            }
        }
        stopIfIdle();
        return START_NOT_STICKY;
    }
    private void schedule(long id) {
        synchronized (waiting) {
            if (!waiting.add(id)) return;
            synchronized (ManagedDownloadService.class) { liveJobs.add(id); }
            try {
                queue.execute(() -> {
                    try { transfer(id); }
                    finally {
                        boolean interruptedByPause = pauseInterruptions.remove(id);
                        synchronized (waiting) { waiting.remove(id); }
                        synchronized (ManagedDownloadService.class) { liveJobs.remove(id); }
                        ManagedDownloadStore.Item latest = ManagedDownloadStore.find(this, id);
                        // Resume may arrive before the disconnected worker exits. Requeue it once
                        // the old worker releases the partial file rather than racing two writers.
                        if (interruptedByPause && latest != null && "queued".equals(latest.state)) schedule(id);
                        stopIfIdle();
                    }
                });
            } catch (java.util.concurrent.RejectedExecutionException rejected) {
                waiting.remove(id);
                synchronized (ManagedDownloadService.class) { liveJobs.remove(id); }
                ManagedDownloadStore.update(this, id, "failed", -1, -2, null, null, null,
                        "Download service stopped — tap Retry");
            }
        }
    }
    private void stopIfIdle() {
        synchronized (waiting) {
            if (!waiting.isEmpty()) return;
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }
    private Notification notification(String title, String detail) {
        Intent open = new Intent(this, LibraryActivity.class).putExtra("section", "downloads");
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent click = PendingIntent.getActivity(this, 0, open, flags);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID) : new Notification.Builder(this);
        return builder.setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title).setContentText(detail)
                .setOngoing(true).setContentIntent(click).build();
    }
    private File partial(long id) {
        File folder = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (folder == null) folder = getFilesDir();
        if (!folder.exists()) folder.mkdirs();
        return new File(folder, "shorts_" + id + ".part");
    }
    private void deletePartial(long id) { File file = partial(id); if (file.exists()) file.delete(); }
    private void transfer(long id) { transferFile(id); }
    private void transferFile(long id) {
        ManagedDownloadStore.Item item = ManagedDownloadStore.find(this, id);
        if (item == null) return;
        if ("canceled".equals(item.state)) { deletePartial(id); ManagedDownloadStore.remove(this, id); return; }
        if (!"queued".equals(item.state)) return;
        File temp = partial(id);
        long offset = temp.exists() ? temp.length() : 0;
        String resumeValidator = offset > 0 ? ResumeRange.validator(item.etag, item.modified) : "";
        HttpURLConnection connection = null;
        try {
            // Without a stable entity validator, appending a Range response could splice two
            // different versions of a file. Restart safely rather than risk a corrupted result.
            if (offset > 0 && resumeValidator.isEmpty()) {
                if (temp.exists() && !temp.delete()) throw new IOException("Couldn't safely restart the partial file");
                offset = 0;
                ManagedDownloadStore.update(this, id, "queued", 0, -1, "", "", null,
                        "Previous file version can't be verified — restarting safely");
            }
            if (DownloadPolicy.lowSpace(this)) throw new IOException("Storage is low");
            if (DownloadPolicy.wifiOnly(this)) {
                ConnectivityManager network = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
                NetworkCapabilities cap = network == null ? null : network.getNetworkCapabilities(network.getActiveNetwork());
                if (cap == null || !cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    ManagedDownloadStore.update(this, id, "paused", -1, -2, null, null, null, "Waiting for Wi-Fi — tap Resume when connected");
                    return;
                }
            }
            URL url = new URL(item.url);
            int code = 0;
            for (int redirect=0; redirect<=5; redirect++) {
                Uri destination = Uri.parse(url.toString());
                if (!isHttp(destination) || isPlaylist(destination)) throw new IOException("Unsupported file URL");
                connection = (HttpURLConnection) url.openConnection();
                activeConnections.put(id, connection);
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(30000);
                if (!item.agent.isEmpty()) connection.setRequestProperty("User-Agent", item.agent);
                if (!item.referer.isEmpty() && isHttp(Uri.parse(item.referer)))
                    connection.setRequestProperty("Referer", item.referer);
                try {
                    String cookie = CookieManager.getInstance().getCookie(url.toString());
                    if (cookie != null && !cookie.isEmpty()) connection.setRequestProperty("Cookie", cookie);
                } catch (Exception ignored) { }
                if (offset > 0) {
                    connection.setRequestProperty("Range", "bytes=" + offset + "-");
                    connection.setRequestProperty("If-Range", resumeValidator);
                }
                code = connection.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String next = connection.getHeaderField("Location");
                    if (next == null) throw new IOException("Website redirect is invalid");
                    URL redirected = new URL(url, next);
                    activeConnections.remove(id, connection);
                    connection.disconnect(); connection = null;
                    url = redirected;
                    continue;
                }
                break;
            }
            if (connection == null || (code != 200 && code != 206))
                throw new IOException("Website returned HTTP " + code);
            String contentRange = connection.getHeaderField("Content-Range");
            if (code == 206) {
                if (!ResumeRange.matches(offset, code, contentRange)
                        || !ResumeRange.isCompleteOpenEnded(offset, code, contentRange))
                    throw new IOException("Server returned an incomplete resume range. Use Restart from beginning.");
                if (!ResumeRange.validatorMatches(resumeValidator, connection.getHeaderField("ETag"),
                        connection.getHeaderField("Last-Modified")))
                    throw new IOException("The remote file changed. Use Restart from beginning.");
            } else if (offset > 0) {
                // A server that ignores Range must never append a full response to partial bytes.
                offset = 0;
                ManagedDownloadStore.update(this, id, "running", 0, -1, "", "", null,
                        "Server doesn't support resume — restarting file");
            }
            String responseMime = connection.getContentType();
            if (responseMime != null && responseMime.toLowerCase(Locale.ROOT).startsWith("text/html")
                    && item.title.toLowerCase(Locale.ROOT).matches(".*\\.(mp4|m4v|webm|mov|mp3|m4a)$"))
                throw new IOException("Website returned a webpage instead of a media file");
            long length = connection.getContentLengthLong();
            long total = code == 206 ? ResumeRange.totalSize(contentRange) : length;
            if (code == 206 && length >= 0 && total >= 0 && length != total - offset)
                throw new IOException("Server sent an incomplete file range. Use Restart from beginning.");
            String etag = connection.getHeaderField("ETag");
            String modified = connection.getHeaderField("Last-Modified");
            if (code == 206) {
                if (etag == null) etag = item.etag;
                if (modified == null) modified = item.modified;
            }
            ManagedDownloadStore.update(this, id, "running", offset, total,
                    etag == null ? "" : etag, modified == null ? "" : modified, null, "Downloading");
            ManagedDownloadStore.Item beforeRead = ManagedDownloadStore.find(this, id);
            if (beforeRead == null || "paused".equals(beforeRead.state) || "canceled".equals(beforeRead.state)) return;
            byte[] chunk = new byte[64 * 1024]; long bytes = offset;
            long lastSync = System.currentTimeMillis();
            try (InputStream input = connection.getInputStream(); FileOutputStream output = new FileOutputStream(temp, offset > 0)) {
                int read;
                while ((read = input.read(chunk)) >= 0) {
                    ManagedDownloadStore.Item current = ManagedDownloadStore.find(this, id);
                    if (current == null || "canceled".equals(current.state)) return;
                    if ("paused".equals(current.state)) return;
                    if (read == 0) continue;
                    output.write(chunk, 0, read); bytes += read;
                    long now = System.currentTimeMillis();
                    if (now - lastSync >= 850) {
                        ManagedDownloadStore.update(this, id, "running", bytes, total, null, null, null, "Downloading");
                        lastSync = now;
                    }
                }
                output.flush();
            }
            ManagedDownloadStore.Item current = ManagedDownloadStore.find(this, id);
            if (current == null || "canceled".equals(current.state) || "paused".equals(current.state)) return;
            if (total >= 0 && bytes != total) throw new IOException("Transfer ended before file was complete");
            try (FileInputStream file = new FileInputStream(temp)) {
                byte[] header = new byte[80];
                int count = file.read(header);
                DownloadFileType.Kind actual = DownloadFileType.classify(responseMime, item.title, header, count);
                if ("text/html".equals(actual.mime) && (item.mime.startsWith("video/") || item.mime.startsWith("audio/")
                        || item.title.toLowerCase(Locale.ROOT).matches(".*\\.(mp4|m4v|webm|mov|mkv|mp3|m4a)$")))
                    throw new IOException("Website returned an HTML page, not a downloadable media file");
            }
            Uri finished = publish(temp, item, responseMime);
            ManagedDownloadStore.update(this, id, "completed", bytes, bytes, null, null, finished.toString(), "Ready to open");
            updateNotification("Download complete", item.title, false);
        } catch (Exception e) {
            ManagedDownloadStore.Item current = ManagedDownloadStore.find(this, id);
            if (current != null && !"paused".equals(current.state) && !"canceled".equals(current.state)
                    && !pauseInterruptions.contains(id))
                ManagedDownloadStore.update(this, id, "failed", temp.exists() ? temp.length() : 0,
                        -2, null, null, null, e.getMessage() == null ? "Download interrupted" : e.getMessage());
        } finally {
            if (connection != null) {
                activeConnections.remove(id, connection);
                connection.disconnect();
            }
            ManagedDownloadStore.Item latest = ManagedDownloadStore.find(this, id);
            if (latest != null && "canceled".equals(latest.state)) {
                deletePartial(id);
                ManagedDownloadStore.remove(this, id);
            }
        }
    }
    private Uri publish(File temp, ManagedDownloadStore.Item record, String responseMime) throws IOException {
        if (Build.VERSION.SDK_INT < 29) {
            File complete = new File(temp.getParentFile(), "shorts_" + record.id + "_" + safeName(record.title));
            if (!temp.renameTo(complete)) throw new IOException("Couldn't finish file");
            return FileProvider.getUriForFile(this, getPackageName() + ".downloads", complete);
        }
        String mime = record.mime.isEmpty() ? responseMime : record.mime;
        if (mime == null || mime.isEmpty()) mime = "application/octet-stream";
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, safeName(record.title));
        values.put(MediaStore.MediaColumns.MIME_TYPE, mime.split(";")[0]);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Shorts Browser");
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new IOException("Couldn't save file to Downloads");
        try (InputStream input = new FileInputStream(temp);
             OutputStream out = getContentResolver().openOutputStream(uri, "w")) {
            if (out == null) throw new IOException("Storage provider didn't open file");
            byte[] bytes = new byte[64 * 1024]; int n;
            while ((n=input.read(bytes)) >= 0) if (n > 0) out.write(bytes, 0, n);
            out.flush();
            ContentValues done = new ContentValues(); done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            if (getContentResolver().update(uri, done, null, null) < 1) throw new IOException("Couldn't publish file");
            temp.delete();
            return uri;
        } catch (Exception e) {
            try { getContentResolver().delete(uri, null, null); } catch (Exception ignored) { }
            if (e instanceof IOException) throw (IOException) e;
            throw new IOException("Couldn't save the completed download", e);
        }
    }
    static boolean removeCompleted(Context context, ManagedDownloadStore.Item item) {
        if (!"completed".equals(item.state) || item.fileUri() == null) return false;
        try {
            if (Build.VERSION.SDK_INT >= 29) return context.getContentResolver().delete(item.fileUri(), null, null) > 0;
            File folder = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            if (folder == null) folder = context.getFilesDir();
            File file = new File(folder, "shorts_" + item.id + "_" + safeName(item.title));
            return file.delete();
        } catch (Exception e) { return false; }
    }
    private void updateNotification(String title, String body, boolean ongoing) {
        Notification n = notification(title, body);
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(NOTIFICATION_ID, n);
    }

    /** Preserve any outstanding partial transfers as paused records during service shutdown. */
    private void pauseOutstandingJobs(String reason) {
        java.util.ArrayList<Long> activeIds = new java.util.ArrayList<>();
        synchronized (waiting) {
            activeIds.addAll(waiting);
            waiting.clear();
        }
        for (Long id : activeIds) {
            if (id == null) continue;
            ManagedDownloadStore.Item item = ManagedDownloadStore.find(this, id);
            if (item == null || !("running".equals(item.state) || "queued".equals(item.state))) continue;
            File part = partial(id);
            long savedBytes = part.exists() ? Math.max(item.bytes, part.length()) : item.bytes;
            ManagedDownloadStore.update(this, id, "paused", savedBytes, item.total,
                    null, null, null, reason);
            pauseInterruptions.add(id);
            HttpURLConnection active = activeConnections.get(id);
            if (active != null) active.disconnect();
        }
        synchronized (ManagedDownloadService.class) { liveJobs.removeAll(activeIds); }
    }

    /**
     * Android 15+ limits dataSync foreground services to six hours per 24-hour
     * period. Preserve partial files and turn active/queued jobs into resumable
     * paused records before stopping immediately, as required by the platform.
     */
    @Override public void onTimeout(int startId, int fgsType) {
        pauseOutstandingJobs("Paused automatically — Android background transfer limit reached. Tap Resume.");
        queue.shutdownNow();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override public void onDestroy() {
        pauseOutstandingJobs("Transfer interrupted — saved data is available. Tap Resume.");
        for (HttpURLConnection active : activeConnections.values()) active.disconnect();
        activeConnections.clear();
        queue.shutdownNow();
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
