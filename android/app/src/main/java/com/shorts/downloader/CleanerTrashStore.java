package com.shorts.downloader;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.system.Os;
import android.provider.DocumentsContract;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.UUID;

/** Private, undoable archive for Storage Cleaner deletions outside Android MediaStore Trash.
 * Copies are retained until the user restores them or explicitly empties this Trash. */
final class CleanerTrashStore {
    private static final String INDEX = "index.json";
    private static final int MAX_RECORDS = 3000;
    private static final long MAX_INDEX_BYTES = 2L * 1024L * 1024L;
    private final File root;
    private final File objects;
    private final File index;

    static final class Record {
        final String id;
        final String name;
        final String mime;
        final long size;
        final String treeUri;
        final String parentDocumentId;
        final boolean directory;

        Record(String id, String name, String mime, long size, String treeUri,
               String parentDocumentId, boolean directory) {
            this.id = id;
            this.name = name;
            this.mime = mime;
            this.size = Math.max(0L, size);
            this.treeUri = treeUri;
            this.parentDocumentId = parentDocumentId;
            this.directory = directory;
        }
    }

    private CleanerTrashStore(Context context) throws IOException {
        // Undo copies must remain private to the app and must not be included in device backup.
        root = new File(context.getNoBackupFilesDir(), "storage-cleaner-trash");
        objects = new File(root, "objects");
        index = new File(root, INDEX);
        if (!objects.isDirectory() && !objects.mkdirs()) throw new IOException("Trash storage is unavailable");
    }

    static ArrayList<Record> list(Context context) throws IOException {
        return new CleanerTrashStore(context).readRecords();
    }

    static Record archive(Context context, String name, String mime, long size,
                          Uri treeUri, String parentDocumentId, boolean directory,
                          InputStream content) throws IOException {
        CleanerTrashStore store = new CleanerTrashStore(context);
        String id = UUID.randomUUID().toString();
        String safeName = (name == null || name.trim().isEmpty()) ? "Recovered file" : name;
        if (safeName.length() > 240) safeName = safeName.substring(0, 240);
        String safeMime = (mime == null || mime.trim().isEmpty()) ? "application/octet-stream" : mime;
        if (safeMime.length() > 160) safeMime = "application/octet-stream";
        File destination = store.objectFile(id);
        boolean stored = false;
        long storedSize = 0L;
        try {
            if (!directory) {
                if (content == null) throw new IOException("File content could not be read; original kept");
                StatFs stats = new StatFs(context.getNoBackupFilesDir().getAbsolutePath());
                long available = stats.getAvailableBytes();
                long reserve = Math.max(1024L * 1024L, Math.min(32L * 1024L * 1024L, size / 100L));
                if (size > 0 && (size > Long.MAX_VALUE - reserve || size + reserve > available))
                    throw new IOException("Not enough free space to keep an undo copy; original kept");
                File temp = new File(store.objects, id + ".part");
                try (FileOutputStream output = new FileOutputStream(temp)) {
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = content.read(buffer)) != -1) {
                        if (Thread.currentThread().isInterrupted()) throw new IOException("Operation cancelled; original kept");
                        if (Long.MAX_VALUE - storedSize < read) throw new IOException("File is too large for an undo copy; original kept");
                        output.write(buffer, 0, read);
                        storedSize += read;
                        StatFs current = new StatFs(context.getNoBackupFilesDir().getAbsolutePath());
                        if (current.getAvailableBytes() < 64L * 1024L)
                            throw new IOException("Device storage is nearly full; original kept");
                    }
                    output.getFD().sync();
                } catch (Exception error) {
                    temp.delete();
                    if (error instanceof IOException) throw (IOException) error;
                    throw new IOException("Unable to create an undo copy; original kept", error);
                }
                if (!temp.renameTo(destination)) {
                    temp.delete();
                    throw new IOException("Unable to save an undo copy; original kept");
                }
            }
            stored = true;
            // Record the bytes actually retained; provider metadata can be missing or stale.
            Record record = new Record(id, safeName, safeMime, directory ? 0L : storedSize,
                    treeUri == null ? null : treeUri.toString(), parentDocumentId, directory);
            ArrayList<Record> rows = store.readRecords();
            if (rows.size() >= MAX_RECORDS) throw new IOException("Trash has reached its 3,000-item limit. Restore or empty items before removing more files.");
            rows.add(0, record);
            store.writeRecords(rows);
            return record;
        } catch (IOException error) {
            if (stored && destination.exists()) destination.delete();
            throw error;
        } finally {
            if (content != null) try { content.close(); } catch (Exception ignored) { }
        }
    }

    static String restore(Context context, Record record) throws Exception {
        CleanerTrashStore store = new CleanerTrashStore(context);
        File backup = store.objectFile(record.id);
        if (!record.directory && !backup.isFile()) throw new IOException("Trash copy is missing; nothing was restored");

        if (record.treeUri != null && record.parentDocumentId != null && !record.parentDocumentId.isEmpty()) {
            try {
                Uri rootTree = Uri.parse(record.treeUri);
                Uri parent = DocumentsContract.buildDocumentUriUsingTree(rootTree, record.parentDocumentId);
                String mime = record.directory ? DocumentsContract.Document.MIME_TYPE_DIR : record.mime;
                Uri destination = DocumentsContract.createDocument(context.getContentResolver(), parent, mime, record.name);
                if (destination != null) {
                    try {
                        if (!record.directory) copyFileToUri(context, backup, destination);
                        store.remove(record.id);
                        return "the original folder";
                    } catch (Exception error) {
                        try { DocumentsContract.deleteDocument(context.getContentResolver(), destination); } catch (Exception ignored) { }
                        throw error;
                    }
                }
            } catch (Exception cannotRestoreOriginal) {
                if (record.directory) throw new IOException("The original folder is not available. Keep this Trash item and grant that folder again.", cannotRestoreOriginal);
                // A provider can revoke a folder grant; keep recovery possible through Downloads below.
            }
        }
        if (record.directory) throw new IOException("This empty folder can only be restored to its original folder. Reopen that folder in Storage Cleaner and retry.");
        Uri outputUri = writeRestoredDownload(context, backup, record);
        if (outputUri == null) throw new IOException("Could not write the restored file");
        store.remove(record.id);
        return Build.VERSION.SDK_INT >= 29 ? "Downloads/Shorts Browser Restored" : "Shorts Browser app Downloads folder";
    }

    static boolean removePermanently(Context context, String id) throws IOException {
        CleanerTrashStore store = new CleanerTrashStore(context);
        ArrayList<Record> rows = store.readRecords();
        Record found = null;
        for (Record row : rows) if (row.id.equals(id)) { found = row; break; }
        if (found == null) return true;
        File object = store.objectFile(id);
        if (object.exists() && !object.delete()) return false;
        rows.remove(found);
        store.writeRecords(rows);
        return true;
    }

    static int empty(Context context) throws IOException {
        CleanerTrashStore store = new CleanerTrashStore(context);
        ArrayList<Record> rows = store.readRecords();
        int removed = 0;
        ArrayList<Record> kept = new ArrayList<>();
        for (Record row : rows) {
            File object = store.objectFile(row.id);
            if (!object.exists() || object.delete()) removed++;
            else kept.add(row);
        }
        store.writeRecords(kept);
        return removed;
    }

    /** Permanently removes Trash copies older than {@code maxAgeMillis}, judged by when the
     * copy was saved. Returns how many were removed. Items that cannot be deleted are kept. */
    static int purgeOlderThan(Context context, long maxAgeMillis) throws IOException {
        CleanerTrashStore store = new CleanerTrashStore(context);
        ArrayList<Record> rows = store.readRecords();
        long cutoff = System.currentTimeMillis() - maxAgeMillis;
        ArrayList<Record> kept = new ArrayList<>();
        int removed = 0;
        for (Record row : rows) {
            File object = store.objectFile(row.id);
            long saved = object.exists() ? object.lastModified() : 0L;
            boolean expired = object.exists() && saved > 0L && saved < cutoff;
            if (expired && object.delete()) removed++;
            else kept.add(row);
        }
        if (removed > 0) store.writeRecords(kept);
        return removed;
    }

    private File objectFile(String id) throws IOException {
        if (id == null || !id.matches("[a-fA-F0-9-]{36}")) throw new IOException("Invalid Trash item");
        return new File(objects, id + ".bin");
    }

    private ArrayList<Record> readRecords() throws IOException {
        ArrayList<Record> rows = new ArrayList<>();
        if (!index.isFile()) return rows;
        byte[] bytes;
        try (FileInputStream in = new FileInputStream(index)) {
            if (index.length() > MAX_INDEX_BYTES) throw new IOException("Trash index is too large");
            bytes = new byte[(int) index.length()];
            int done = 0;
            while (done < bytes.length) {
                int count = in.read(bytes, done, bytes.length - done);
                if (count < 0) throw new IOException("Trash index is incomplete");
                done += count;
            }
        }
        try {
            JSONArray array = new JSONArray(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
            if (array.length() > MAX_RECORDS) throw new IOException("Trash index exceeds its item safety limit");
            for (int i = 0; i < array.length(); i++) {
                JSONObject json = array.optJSONObject(i);
                if (json == null) continue;
                String id = json.optString("id", "");
                try { objectFile(id); } catch (IOException invalidId) { continue; }
                boolean directory = json.optBoolean("directory", false);
                if (!directory && !objectFile(id).isFile()) continue;
                rows.add(new Record(id, json.optString("name", "Recovered file"),
                        json.optString("mime", "application/octet-stream"), json.optLong("size", 0),
                        json.isNull("treeUri") ? null : json.optString("treeUri", null),
                        json.isNull("parentDocumentId") ? null : json.optString("parentDocumentId", null), directory));
            }
        } catch (Exception error) {
            throw new IOException("Trash index could not be read safely", error);
        }
        return rows;
    }

    private void writeRecords(ArrayList<Record> rows) throws IOException {
        if (rows.size() > MAX_RECORDS) throw new IOException("Trash has reached its 3,000-item safety limit");
        JSONArray array = new JSONArray();
        for (Record row : rows) {
            JSONObject json = new JSONObject();
            try {
                json.put("id", row.id);
                json.put("name", row.name);
                json.put("mime", row.mime);
                json.put("size", row.size);
                json.put("treeUri", row.treeUri == null ? JSONObject.NULL : row.treeUri);
                json.put("parentDocumentId", row.parentDocumentId == null ? JSONObject.NULL : row.parentDocumentId);
                json.put("directory", row.directory);
                array.put(json);
            } catch (Exception error) { throw new IOException("Unable to record Trash item", error); }
        }
        File temp = new File(root, INDEX + ".part");
        byte[] bytes = array.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (bytes.length > MAX_INDEX_BYTES) throw new IOException("Trash index would exceed its size safety limit");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write(bytes);
            out.getFD().sync();
        }
        try {
            // Atomic replacement preserves the previous manifest if writing the next one fails.
            Os.rename(temp.getAbsolutePath(), index.getAbsolutePath());
        } catch (Exception error) {
            temp.delete();
            throw new IOException("Unable to save Trash index", error);
        }
    }

    private void remove(String id) throws IOException {
        ArrayList<Record> rows = readRecords();
        Record found = null;
        for (Record row : rows) if (row.id.equals(id)) { found = row; break; }
        if (found != null) {
            rows.remove(found);
            // Persist the restored state first. Failure leaves the undo copy available.
            writeRecords(rows);
        }
        File object = objectFile(id);
        // The file has already been restored, so a rare inability to remove this redundant
        // private copy must not cause the freshly restored destination to be deleted.
        if (object.exists()) object.delete();
    }

    private static void copyFileToUri(Context context, File source, Uri destination) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        try (InputStream input = new FileInputStream(source); OutputStream output = resolver.openOutputStream(destination, "w")) {
            if (output == null) throw new IOException("Restore destination could not be opened");
            copy(input, output);
        }
    }

    private static Uri writeRestoredDownload(Context context, File source, Record record) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        if (Build.VERSION.SDK_INT >= 29) {
            String name = sanitizeName(record.name);
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, record.mime);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/Shorts Browser Restored");
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri destination = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (destination == null) throw new IOException("Downloads could not accept the restored file");
            boolean okay = false;
            try {
                copyFileToUri(context, source, destination);
                ContentValues ready = new ContentValues();
                ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
                resolver.update(destination, ready, null, null);
                okay = true;
                return destination;
            } finally {
                if (!okay) try { resolver.delete(destination, null, null); } catch (Exception ignored) { }
            }
        }
        File folder = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (folder == null) throw new IOException("App Downloads folder is unavailable");
        File restored = uniqueFile(folder, sanitizeName(record.name));
        try (InputStream input = new FileInputStream(source); FileOutputStream output = new FileOutputStream(restored)) {
            copy(input, output);
            output.getFD().sync();
            return Uri.fromFile(restored);
        } catch (IOException error) {
            restored.delete();
            throw error;
        }
    }

    private static File uniqueFile(File folder, String name) {
        File target = new File(folder, name);
        if (!target.exists()) return target;
        String ext = "";
        String base = name;
        int dot = name.lastIndexOf('.');
        if (dot > 0) { base = name.substring(0, dot); ext = name.substring(dot); }
        for (int i = 2; i < 10000; i++) {
            target = new File(folder, base + " (" + i + ")" + ext);
            if (!target.exists()) return target;
        }
        return new File(folder, UUID.randomUUID() + ext);
    }

    private static String sanitizeName(String name) {
        String safe = name == null ? "Recovered file" : name.replace('/', '_').replace('\\', '_').trim();
        if (safe.isEmpty() || ".".equals(safe) || "..".equals(safe)) safe = "Recovered file";
        return safe.length() > 200 ? safe.substring(safe.length() - 200) : safe;
    }

    private static void copy(InputStream input, OutputStream output) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("Restore cancelled");
            output.write(buffer, 0, count);
        }
        output.flush();
    }
}
