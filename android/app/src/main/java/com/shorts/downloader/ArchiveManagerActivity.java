package com.shorts.downloader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.documentfile.provider.DocumentFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Local ZIP viewer/extractor with bounded extraction and traversal protections. */
public final class ArchiveManagerActivity extends Activity {
    private static final int PICK_ZIP = 710;
    private static final int PICK_FOLDER = 711;
    private static final int MAX_ENTRIES = 1000;
    private static final long MAX_ARCHIVE_BYTES = 250L * 1024 * 1024;
    private static final long MAX_EXTRACTED_BYTES = 300L * 1024 * 1024;
    private static final long MAX_SINGLE_FILE_BYTES = 120L * 1024 * 1024;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ArrayList<EntryInfo> entries = new ArrayList<>();
    private LinearLayout content;
    private LinearLayout entryList;
    private TextView status;
    private TextView chosenName;
    private File cachedZip;
    private Uri archiveUri;
    private Uri destinationTree;
    private Uri extractedApkUri;
    private String pendingMode = "all";
    private boolean busy;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(StudioUi.BG);
        getWindow().setNavigationBarColor(StudioUi.BG);
        content = StudioUi.root(this);
        TextView back = StudioUi.text(this, "‹   Media Studio", 14, StudioUi.GOLD, true);
        back.setPadding(0, 0, 0, StudioUi.dp(this, 8));
        back.setOnClickListener(v -> finish());
        content.addView(back);
        StudioUi.add(content, StudioUi.heading(this, "ZIP & APK tools"), this, 2);
        StudioUi.add(content, StudioUi.paragraph(this,
                "Open an archive to inspect its files. Extraction is limited to a folder you choose. APKs are never installed automatically."), this, 12);

        LinearLayout selectCard = StudioUi.card(this);
        chosenName = StudioUi.text(this, "No ZIP selected", 15, StudioUi.TEXT, true);
        StudioUi.add(selectCard, chosenName, this, 8);
        StudioUi.add(selectCard, StudioUi.paragraph(this,
                "ZIP archives only. Other formats are left untouched. Large or suspicious archives may be refused to protect your storage."), this, 4);
        StudioUi.add(selectCard, StudioUi.button(this, "Choose ZIP file", true), this, 0);
        View selectButton = selectCard.getChildAt(selectCard.getChildCount() - 1);
        selectButton.setOnClickListener(v -> pickZip());
        StudioUi.add(content, selectCard, this, 12);

        status = StudioUi.text(this, "Choose a ZIP to see its contents.", 12, StudioUi.MUTED, false);
        status.setPadding(StudioUi.dp(this, 2), StudioUi.dp(this, 6), StudioUi.dp(this, 2), StudioUi.dp(this, 10));
        content.addView(status);
        LinearLayout actions = StudioUi.row(this);
        android.widget.Button extractAll = StudioUi.button(this, "Extract all", true);
        extractAll.setOnClickListener(v -> requestFolder("all"));
        android.widget.Button extractApk = StudioUi.button(this, "Extract APK", false);
        extractApk.setEnabled(false);
        extractApk.setOnClickListener(v -> requestFolder("apk"));
        StudioUi.equalWeight(actions, extractAll, this, 8);
        StudioUi.equalWeight(actions, extractApk, this, 0);
        StudioUi.add(content, actions, this, 10);

        android.widget.Button install = StudioUi.button(this, "Install extracted APK", false);
        install.setVisibility(View.GONE);
        install.setOnClickListener(v -> ApkInstaller.install(this, extractedApkUri));
        StudioUi.add(content, install, this, 10);
        installButton = install;

        entryList = new LinearLayout(this);
        entryList.setOrientation(LinearLayout.VERTICAL);
        StudioUi.add(content, entryList, this, 10);
        setContentView(StudioUi.scroll(this, content));
        for (int i = 1; i < content.getChildCount(); i++) StudioUi.animateIn(this, content.getChildAt(i), i * 28);

        Uri incoming = getIntent() == null ? null : getIntent().getData();
        if (incoming != null) readArchive(incoming);
    }

    private View installButton;

    private void pickZip() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(intent, PICK_ZIP); }
        catch (Exception e) {
            intent.setType("*/*");
            try { startActivityForResult(intent, PICK_ZIP); }
            catch (Exception ignored) { toast("Android's file picker is unavailable."); }
        }
    }

    private void readArchive(Uri uri) {
        if (busy) return;
        if (cachedZip != null && cachedZip.exists()) cachedZip.delete();
        cachedZip = null;
        busy = true;
        archiveUri = uri;
        extractedApkUri = null;
        installButton.setVisibility(View.GONE);
        chosenName.setText(queryName(uri));
        status.setText("Checking archive…");
        entryList.removeAllViews();
        worker.execute(() -> {
            File temp = null;
            ArrayList<EntryInfo> found = new ArrayList<>();
            String error = null;
            try {
                temp = new File(getCacheDir(), "shorts_archive_" + System.currentTimeMillis() + ".zip");
                long copied = 0;
                try (InputStream in = getContentResolver().openInputStream(uri);
                     FileOutputStream out = new FileOutputStream(temp)) {
                    if (in == null) throw new IllegalStateException("Can't read this file.");
                    byte[] buf = new byte[32 * 1024]; int n;
                    while ((n = in.read(buf)) >= 0) {
                        copied += n;
                        if (copied > MAX_ARCHIVE_BYTES) throw new IllegalArgumentException("This ZIP is larger than 250 MB. Choose a smaller archive.");
                        out.write(buf, 0, n);
                    }
                }
                try (ZipFile zip = new ZipFile(temp)) {
                    Enumeration<? extends ZipEntry> enumeration = zip.entries();
                    long declaredTotal = 0; int count = 0;
                    while (enumeration.hasMoreElements()) {
                        ZipEntry z = enumeration.nextElement();
                        if (++count > MAX_ENTRIES) throw new IllegalArgumentException("This ZIP contains too many entries (limit 1,000).");
                        if (!safeEntryName(z.getName())) continue;
                        long size = Math.max(0, z.getSize());
                        if (size > MAX_SINGLE_FILE_BYTES) throw new IllegalArgumentException("An archive item is too large to extract safely.");
                        declaredTotal += size;
                        if (declaredTotal > MAX_EXTRACTED_BYTES) throw new IllegalArgumentException("The uncompressed archive is larger than 300 MB.");
                        found.add(new EntryInfo(z.getName(), size, z.isDirectory()));
                    }
                }
            } catch (Exception e) {
                error = readableError(e);
                if (temp != null) temp.delete();
                temp = null;
            }
            final File result = temp;
            final String issue = error;
            runOnUiThread(() -> {
                busy = false;
                cachedZip = result;
                entries.clear(); entries.addAll(found);
                if (issue != null) { status.setText("Couldn't open this ZIP: " + issue); toast("Couldn't read ZIP archive."); return; }
                status.setText(found.size() + " safe item(s) found. Choose Extract all or Extract APK.");
                if (found.isEmpty()) status.setText("No safe files were found in this archive.");
                int shown = 0;
                for (EntryInfo item : found) {
                    if (shown++ >= 120) {
                        StudioUi.add(entryList, StudioUi.paragraph(this, "Showing first 120 items. All valid items can still be extracted."), this, 4);
                        break;
                    }
                    LinearLayout card = StudioUi.card(this);
                    StudioUi.add(card, StudioUi.text(this, (item.directory ? "▰  " : item.name.toLowerCase(Locale.ROOT).endsWith(".apk") ? "▣  " : "▤  ") + item.name,
                            12, StudioUi.TEXT, false), this, 3);
                    StudioUi.add(card, StudioUi.text(this, item.directory ? "Folder" : humanBytes(item.size), 10, StudioUi.MUTED, false), this, 0);
                    StudioUi.add(entryList, card, this, 6);
                    StudioUi.animateIn(this, card, Math.min(200, shown * 7));
                }
                boolean hasApk = false;
                for (EntryInfo e : found) if (!e.directory && e.name.toLowerCase(Locale.ROOT).endsWith(".apk")) { hasApk = true; break; }
                for (int i = 0; i < ((LinearLayout) actionsParent()).getChildCount(); i++) {
                    View v = ((LinearLayout) actionsParent()).getChildAt(i);
                    if (v instanceof android.widget.Button && "Extract APK".contentEquals(((android.widget.Button) v).getText())) v.setEnabled(hasApk);
                }
            });
        });
    }

    private View actionsParent() {
        // The actions row is child 4: back, heading, paragraph, select card, status, action row.
        return content.getChildAt(5);
    }

    private void requestFolder(String mode) {
        if (busy) { toast("Please wait for the archive check to finish."); return; }
        if (cachedZip == null || entries.isEmpty()) { toast("Choose a valid ZIP first."); return; }
        boolean hasApk = false;
        for (EntryInfo e : entries) if (!e.directory && e.name.toLowerCase(Locale.ROOT).endsWith(".apk")) hasApk = true;
        if ("apk".equals(mode) && !hasApk) { toast("This ZIP doesn't contain an APK."); return; }
        pendingMode = mode;
        Intent folder = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        folder.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(folder, PICK_FOLDER); }
        catch (Exception e) { toast("Android's folder picker is unavailable."); }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == PICK_ZIP) readArchive(uri);
        else if (requestCode == PICK_FOLDER) {
            destinationTree = uri;
            try { getContentResolver().takePersistableUriPermission(uri,
                    data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION)); }
            catch (Exception ignored) { }
            extract(pendingMode);
        }
    }

    private void extract(String mode) {
        if (cachedZip == null || destinationTree == null) return;
        busy = true;
        status.setText("Extracting safely… keep Shorts Browser open.");
        installButton.setEnabled(false);
        worker.execute(() -> {
            String error = null; Uri apkFound = null; long written = 0; int processed = 0;
            try (ZipFile zip = new ZipFile(cachedZip)) {
                DocumentFile root = DocumentFile.fromTreeUri(this, destinationTree);
                if (root == null || !root.canWrite()) throw new IllegalStateException("The selected folder is not writable.");
                Enumeration<? extends ZipEntry> enumeration = zip.entries();
                while (enumeration.hasMoreElements()) {
                    ZipEntry entry = enumeration.nextElement();
                    if (!safeEntryName(entry.getName())) continue;
                    boolean isApk = entry.getName().toLowerCase(Locale.ROOT).endsWith(".apk") && !entry.isDirectory();
                    if ("apk".equals(mode) && !isApk) continue;
                    if (++processed > MAX_ENTRIES) throw new IllegalArgumentException("Archive item limit reached.");
                    String path = entry.getName().replace('\\', '/');
                    if (entry.isDirectory() && path.endsWith("/")) path = path.substring(0, path.length() - 1);
                    String[] parts = path.split("/");
                    DocumentFile parent = root;
                    for (int i = 0; i < parts.length - 1; i++) {
                        if (parts[i].isEmpty()) continue;
                        DocumentFile child = parent.findFile(parts[i]);
                        if (child == null || !child.isDirectory()) child = parent.createDirectory(parts[i]);
                        if (child == null) throw new IllegalStateException("Could not create archive folder.");
                        parent = child;
                    }
                    if (entry.isDirectory()) {
                        if (!parts[parts.length - 1].isEmpty() && parent.findFile(parts[parts.length - 1]) == null) {
                            DocumentFile made = parent.createDirectory(parts[parts.length - 1]);
                            if (made == null) throw new IllegalStateException("Could not create archive folder.");
                        }
                        continue;
                    }
                    long expected = Math.max(0, entry.getSize());
                    if (expected > MAX_SINGLE_FILE_BYTES) throw new IllegalArgumentException("An archive item is too large to extract.");
                    String baseName = parts[parts.length - 1];
                    String finalName = uniqueName(parent, baseName);
                    String mime = isApk ? "application/vnd.android.package-archive" :
                            android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension(finalName));
                    if (mime == null) mime = "application/octet-stream";
                    DocumentFile target = parent.createFile(mime, finalName);
                    if (target == null) throw new IllegalStateException("Could not create " + finalName);
                    try (InputStream in = zip.getInputStream(entry); OutputStream out = getContentResolver().openOutputStream(target.getUri(), "w")) {
                        if (out == null) throw new IllegalStateException("Could not write extracted file.");
                        byte[] buf = new byte[32 * 1024]; int n; long local = 0;
                        while ((n = in.read(buf)) >= 0) {
                            local += n; written += n;
                            if (local > MAX_SINGLE_FILE_BYTES || written > MAX_EXTRACTED_BYTES)
                                throw new IllegalArgumentException("Extraction limit reached; remaining files were stopped.");
                            out.write(buf, 0, n);
                        }
                    }
                    if (isApk && apkFound == null) apkFound = target.getUri();
                }
            } catch (Exception e) { error = readableError(e); }
            final String issue = error; final Uri extracted = apkFound; final long bytes = written;
            runOnUiThread(() -> {
                busy = false; installButton.setEnabled(true);
                if (extracted != null) { extractedApkUri = extracted; installButton.setVisibility(View.VISIBLE); }
                if (issue != null) status.setText("Extraction stopped: " + issue + "\nWritten so far: " + humanBytes(bytes));
                else status.setText("Done. Extracted " + humanBytes(bytes) + " into the folder you selected." +
                        (extracted != null ? " An APK is ready; tap Install extracted APK when you're ready." : ""));
                if (issue == null) toast("Extraction completed."); else toast("Extraction ended with a warning.");
            });
        });
    }

    private boolean safeEntryName(String name) {
        if (name == null || name.isEmpty() || name.indexOf('\0') >= 0) return false;
        String normal = name.replace('\\', '/');
        if (normal.startsWith("/") || normal.startsWith("../") || normal.equals("..")) return false;
        String[] pieces = normal.split("/");
        for (String p : pieces) if (p.equals("..") || p.equals(".")) return false;
        return !(pieces.length > 0 && pieces[0].matches("^[A-Za-z]:.*"));
    }

    private String uniqueName(DocumentFile parent, String filename) {
        if (parent.findFile(filename) == null) return filename;
        int dot = filename.lastIndexOf('.');
        String stem = dot > 0 ? filename.substring(0, dot) : filename;
        String suffix = dot > 0 ? filename.substring(dot) : "";
        for (int i = 2; i < 1000; i++) {
            String candidate = stem + " (" + i + ")" + suffix;
            if (parent.findFile(candidate) == null) return candidate;
        }
        return System.currentTimeMillis() + "_" + filename;
    }

    private String queryName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int index = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return c.getString(index);
            }
        } catch (Exception ignored) { }
        return "Selected archive";
    }

    private String readableError(Exception e) {
        String m = e.getMessage();
        if (m == null || m.trim().isEmpty()) return "The file may be damaged or not a ZIP archive.";
        return m.length() > 180 ? m.substring(0, 180) : m;
    }

    private String extension(String filename) {
        int dot = filename.lastIndexOf('.');
        return dot > -1 && dot < filename.length() - 1 ? filename.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
    }

    private String humanBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.ROOT, "%.1f KB", bytes / 1024d);
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024d * 1024d));
    }

    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        if (cachedZip != null && cachedZip.exists()) cachedZip.delete();
        super.onDestroy();
    }

    private static final class EntryInfo {
        final String name; final long size; final boolean directory;
        EntryInfo(String name, long size, boolean directory) { this.name = name; this.size = size; this.directory = directory; }
    }
}
