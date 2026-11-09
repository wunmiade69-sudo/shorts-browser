package com.shorts.downloader;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.LinearLayout;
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
public final class ArchiveManagerActivity extends EdgeToEdgeActivity {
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
    private LinearLayout actionsRow;
    private android.widget.Button extractAllButton;
    private android.widget.Button extractApkButton;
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
        StudioUi.add(content, StudioUi.backLink(this, "Media Studio", this::finish), this, 14);
        StudioUi.add(content, StudioUi.hero(this, "FILE MANAGEMENT", "ZIP & APK tools",
                "Inspect archive contents before extracting. Choose the destination yourself; APK installation always requires your confirmation."), this, 14);

        StudioUi.add(content, StudioUi.section(this, "Select an archive", "ZIP files only. The source archive is not modified."), this, 9);
        LinearLayout selectCard = StudioUi.card(this);
        LinearLayout fileRow = StudioUi.row(this);
        TextView zipIcon = StudioUi.iconTile(this, "▤", Color.rgb(183, 196, 245), Color.rgb(38, 47, 72));
        fileRow.addView(zipIcon, new LinearLayout.LayoutParams(StudioUi.dp(this, 48), StudioUi.dp(this, 48)));
        LinearLayout fileCopy = new LinearLayout(this);
        fileCopy.setOrientation(LinearLayout.VERTICAL);
        fileCopy.setPadding(StudioUi.dp(this, 12), 0, 0, 0);
        chosenName = StudioUi.text(this, "No ZIP selected", 15, StudioUi.TEXT, true);
        chosenName.setMaxLines(2);
        chosenName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        StudioUi.add(fileCopy, chosenName, this, 3);
        StudioUi.add(fileCopy, StudioUi.text(this, "ZIP ARCHIVE", 10, StudioUi.MUTED, true), this, 0);
        fileRow.addView(fileCopy, new LinearLayout.LayoutParams(0, -2, 1f));
        selectCard.addView(fileRow);
        StudioUi.add(selectCard, StudioUi.paragraph(this,
                "Archives above 250 MB, very large files or suspicious paths may be refused to protect your phone."), this, 9);
        android.widget.Button chooseZip = StudioUi.button(this, "Choose ZIP file", true);
        chooseZip.setOnClickListener(v -> pickZip());
        selectCard.addView(chooseZip, new LinearLayout.LayoutParams(-1, -2));
        StudioUi.add(content, selectCard, this, 12);

        status = StudioUi.status(this, "Choose a ZIP to inspect its contents.");
        StudioUi.add(content, status, this, 12);

        actionsRow = StudioUi.row(this);
        extractAllButton = StudioUi.button(this, "Extract all", true);
        extractAllButton.setEnabled(false); extractAllButton.setAlpha(.48f);
        extractAllButton.setOnClickListener(v -> requestFolder("all"));
        extractApkButton = StudioUi.button(this, "Extract APK", false);
        extractApkButton.setEnabled(false); extractApkButton.setAlpha(.48f);
        extractApkButton.setOnClickListener(v -> requestFolder("apk"));
        StudioUi.equalWeight(actionsRow, extractAllButton, this, 8);
        StudioUi.equalWeight(actionsRow, extractApkButton, this, 0);
        StudioUi.add(content, actionsRow, this, 10);

        android.widget.Button install = StudioUi.button(this, "Install extracted APK", false);
        install.setVisibility(View.GONE);
        install.setOnClickListener(v -> ApkInstaller.install(this, extractedApkUri));
        StudioUi.add(content, install, this, 12);
        installButton = install;

        entryList = new LinearLayout(this);
        entryList.setOrientation(LinearLayout.VERTICAL);
        StudioUi.add(content, entryList, this, 10);
        setContentView(StudioUi.scroll(this, content));
        for (int i = 1; i < content.getChildCount(); i++) StudioUi.animateIn(this, content.getChildAt(i), Math.min(150, i * 20));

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
        extractAllButton.setEnabled(false); extractAllButton.setAlpha(.48f);
        extractApkButton.setEnabled(false); extractApkButton.setAlpha(.48f);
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
                status.setText(found.size() + " safe item(s) found. Choose an extraction option below.");
                extractAllButton.setEnabled(!found.isEmpty()); extractAllButton.setAlpha(found.isEmpty() ? .48f : 1f);
                if (found.isEmpty()) status.setText("No safe files were found in this archive.");
                StudioUi.add(entryList, StudioUi.section(ArchiveManagerActivity.this, "Archive contents", "Showing up to 120 entries. Unsafe paths are ignored."), ArchiveManagerActivity.this, 8);
                int shown = 0;
                for (EntryInfo item : found) {
                    if (shown++ >= 120) {
                        StudioUi.add(entryList, StudioUi.paragraph(this, "Showing first 120 items. All valid items can still be extracted."), this, 4);
                        break;
                    }
                    LinearLayout card = StudioUi.card(this);
                    LinearLayout itemRow = StudioUi.row(this);
                    boolean apkItem = !item.directory && item.name.toLowerCase(Locale.ROOT).endsWith(".apk");
                    TextView itemIcon = StudioUi.iconTile(this, item.directory ? "▰" : apkItem ? "APK" : "▤",
                            apkItem ? StudioUi.GOLD : StudioUi.GREEN,
                            apkItem ? Color.rgb(55, 49, 36) : Color.rgb(25, 55, 50));
                    itemRow.addView(itemIcon, new LinearLayout.LayoutParams(StudioUi.dp(this, 42), StudioUi.dp(this, 42)));
                    LinearLayout itemCopy = new LinearLayout(this);
                    itemCopy.setOrientation(LinearLayout.VERTICAL);
                    itemCopy.setPadding(StudioUi.dp(this, 11), 0, 0, 0);
                    TextView name = StudioUi.text(this, item.name, 13, StudioUi.TEXT, true);
                    name.setMaxLines(3);
                    name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    StudioUi.add(itemCopy, name, this, 3);
                    StudioUi.add(itemCopy, StudioUi.text(this, item.directory ? "FOLDER" : humanBytes(item.size), 10, StudioUi.MUTED, true), this, 0);
                    itemRow.addView(itemCopy, new LinearLayout.LayoutParams(0, -2, 1f));
                    card.addView(itemRow);
                    StudioUi.add(entryList, card, this, 7);
                    if (shown <= 12) StudioUi.animateIn(this, card, Math.min(100, shown * 6));
                }
                boolean hasApk = false;
                for (EntryInfo e : found) if (!e.directory && e.name.toLowerCase(Locale.ROOT).endsWith(".apk")) { hasApk = true; break; }
                extractApkButton.setEnabled(hasApk);
                extractApkButton.setAlpha(hasApk ? 1f : .48f);
            });
        });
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
