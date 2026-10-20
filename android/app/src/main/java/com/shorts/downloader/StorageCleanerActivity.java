package com.shorts.downloader;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.animation.ValueAnimator;
import android.view.HapticFeedbackConstants;
import android.widget.ProgressBar;
import android.graphics.drawable.RippleDrawable;
import android.widget.GridLayout;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.documentfile.provider.DocumentFile;

import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Explicit, scoped storage cleaning. No all-files access, root, background deletion,
 * or device-wide cache deletion. Files are only considered inside granted locations.
 */
public final class StorageCleanerActivity extends Activity {
    private static final int BG = Color.rgb(15, 17, 21);
    private static final int SURFACE = Color.rgb(23, 27, 34);
    private static final int OUTLINE = Color.rgb(48, 54, 68);
    private static final int TEXT = Color.rgb(240, 243, 249);
    private static final int MUTED = Color.rgb(167, 176, 188);
    private static final int GOLD = Color.rgb(212, 168, 79);
    private static final int PICK_FOLDER = 420;
    private static final int PERMISSION_MEDIA = 421;
    private static final int CONFIRM_TRASH = 422;
    private static final int MAX_ITEMS = 600;
    private static final int MAX_FOLDER_DEPTH = 6;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ArrayList<Entry> visible = new ArrayList<>();
    private final Set<String> selected = new HashSet<>();
    private final String[] choices = {"Video copies", "Music copies", "File copies", "ZIP copies", "Junk review", "Manual", "Large files"};
    private String mode = "Video copies";
    private volatile Uri folderUri;
    private int scanGeneration;
    private boolean scanning;
    private boolean destroyed;
    private LinearLayout content;
    private TextView status;
    private TextView summary;
    private TextView action;
    private final ArrayList<CheckBox> resultChecks = new ArrayList<>();
    private boolean syncingChecks;
    private GridLayout chips;
    private ProgressBar scanProgress;
    private int scannedCount;

    static final class Entry {
        final Uri uri;
        final String title;
        final long size;
        final boolean mediaStore;
        final boolean writable;
        long downloadId = -1;
        String note = "";
        String duplicateGroup;
        String duplicateDigest; // Content fingerprint from the scan, checked again before deletion.

        Entry(Uri uri, String title, long size, boolean mediaStore, boolean writable) {
            this.uri = uri;
            this.title = title;
            this.size = size;
            this.mediaStore = mediaStore;
            this.writable = writable;
        }
        String key() { return uri.toString(); }
    }

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            String previous = savedInstanceState.getString("cleaner_mode");
            if (previous != null) for (String option : choices) if (option.equals(previous)) { mode = option; break; }
        }
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        String savedTree = getPreferences(MODE_PRIVATE).getString("cleaner_folder", null);
        if (savedTree != null) {
            try {
                Uri remembered = Uri.parse(savedTree);
                for (android.content.UriPermission permission : getContentResolver().getPersistedUriPermissions()) {
                    if (permission.getUri().equals(remembered) && permission.isReadPermission()) {
                        folderUri = remembered;
                        break;
                    }
                }
            } catch (Exception ignored) { /* Folder can be picked again. */ }
        }
        buildUi();
        renderIntro();
    }

    private void buildUi() {
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setPadding(dp(15), dp(8), dp(15), dp(12));
        screen.setBackgroundColor(BG);
        setContentView(screen);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = text("‹", 30, TEXT, true);
        back.setContentDescription("Back to library");
        back.setGravity(Gravity.CENTER);
        back.setOnClickListener(v -> { feedback(v); finish(); });
        top.addView(back, new LinearLayout.LayoutParams(dp(46), dp(50)));
        LinearLayout heads = new LinearLayout(this);
        heads.setOrientation(LinearLayout.VERTICAL);
        heads.addView(text("Storage Cleaner", 20, TEXT, true));
        heads.addView(text("Find extra copies. Keep what matters.", 11, MUTED, false));
        top.addView(heads, new LinearLayout.LayoutParams(0, -2, 1f));
        screen.addView(top, new LinearLayout.LayoutParams(-1, dp(68)));
        // Storage overview uses filesystem totals only; it never needs broad storage access.
        TextView storage = text(storageOverview(), 12, TEXT, false);
        storage.setPadding(dp(14), dp(12), dp(14), dp(12));
        storage.setBackground(shape(SURFACE, 14));
        LinearLayout.LayoutParams storageLp = new LinearLayout.LayoutParams(-1, -2);
        storageLp.bottomMargin = dp(11);
        screen.addView(storage, storageLp);

        // Two or three compact columns, sized in dp for narrow and large displays.
        chips = new GridLayout(this);
        int usableDp = Math.round(getResources().getDisplayMetrics().widthPixels /
                getResources().getDisplayMetrics().density);
        chips.setColumnCount(usableDp >= 600 ? 3 : 2);
        screen.addView(chips, new LinearLayout.LayoutParams(-1, -2));
        rebuildChips();

        LinearLayout scanRow = new LinearLayout(this);
        scanRow.setGravity(Gravity.CENTER_VERTICAL);
        status = text("", 13, MUTED, false);
        status.setPadding(dp(4), dp(11), dp(4), dp(11));
        scanRow.addView(status, new LinearLayout.LayoutParams(0, -2, 1f));
        scanProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
        scanProgress.setIndeterminateTintList(ColorStateList.valueOf(GOLD));
        scanProgress.setVisibility(View.GONE);
        scanRow.addView(scanProgress, new LinearLayout.LayoutParams(dp(34), dp(34)));
        screen.addView(scanRow, new LinearLayout.LayoutParams(-1, dp(51)));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(4), 0, dp(14));
        scroll.addView(content);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout dock = new LinearLayout(this);
        dock.setOrientation(LinearLayout.VERTICAL);
        dock.setPadding(dp(10), dp(9), dp(10), dp(6));
        dock.setBackground(shape(SURFACE, 17));
        summary = text("Nothing selected", 12, MUTED, false);
        summary.setGravity(Gravity.CENTER_VERTICAL);
        dock.addView(summary, new LinearLayout.LayoutParams(-1, dp(31)));
        action = text("Select files to review", 15, Color.rgb(17, 20, 26), true);
        action.setGravity(Gravity.CENTER);
        action.setBackground(touchBackground(GOLD, 14));
        action.setMinHeight(dp(48));
        action.setOnClickListener(v -> { feedback(v); confirmSelection(); });
        dock.addView(action, new LinearLayout.LayoutParams(-1, dp(50)));
        screen.addView(dock, new LinearLayout.LayoutParams(-1, -2));
        updateSelectionBar();
    }

    private String storageOverview() {
        try {
            java.io.File folder = getExternalFilesDir(null);
            if (folder == null) return "Storage overview unavailable";
            android.os.StatFs stats = new android.os.StatFs(folder.getAbsolutePath());
            long total = stats.getTotalBytes();
            long free = stats.getAvailableBytes();
            long used = Math.max(0, total - free);
            return "Device storage   " + humanBytes(used) + " used  ·  " + humanBytes(free) + " free";
        } catch (Exception ignored) { return "Storage overview unavailable"; }
    }

    private String modeLabel(String name) {
        switch (name) {
            case "Video copies": return "Videos";
            case "Music copies": return "Music";
            case "File copies": return "Files";
            case "ZIP copies": return "ZIPs";
            case "Junk review": return "Temp files";
            case "Large files": return "Large files";
            default: return "Choose files";
        }
    }

    private void rebuildChips() {
        chips.removeAllViews();
        int columns = chips.getColumnCount();
        int widthPx = getResources().getDisplayMetrics().widthPixels - dp(30);
        int width = Math.max(dp(105), widthPx / columns - dp(6));
        for (String name : choices) {
            boolean active = name.equals(mode);
            TextView chip = text(modeLabel(name), 13, active ? BG : TEXT, active);
            chip.setGravity(Gravity.CENTER);
            chip.setMinHeight(dp(48));
            chip.setContentDescription(modeLabel(name) + (active ? ", selected" : ", show files"));
            chip.setBackground(touchBackground(active ? GOLD : SURFACE, 14));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = width;
            lp.height = dp(48);
            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
            chips.addView(chip, lp);
            chip.setOnClickListener(v -> { feedback(v); changeMode(name); });
        }
    }

    private void changeMode(String next) {
        scanGeneration++;
        mode = next;
        selected.clear();
        visible.clear();
        scannedCount = 0;
        scanning = false;
        scanProgress.setVisibility(View.GONE);
        rebuildChips();
        if ("ZIP copies".equals(mode) || (!isMediaMode() && folderUri != null)) startScan(folderUri);
        else renderIntro();
        animateContent();
    }

    private void renderIntro() {
        content.removeAllViews();
        boolean media = isMediaMode();
        status.setText(modeLabel(mode) + " · ready");
        String heading;
        String description;
        if ("Video copies".equals(mode)) {
            heading = "Find duplicate videos";
            description = "Check the videos you've allowed Shorts Browser to access.";
        } else if ("Music copies".equals(mode)) {
            heading = "Find duplicate music";
            description = "Find songs that are identical, even if they have different names.";
        } else if ("File copies".equals(mode)) {
            heading = "Find duplicate files";
            description = "Choose a folder and look for extra copies.";
        } else if ("ZIP copies".equals(mode)) {
            heading = "ZIP files";
            description = "ZIPs saved in Shorts Browser appear automatically. To find other ZIPs, choose a folder that Android allows access to.";
        } else if ("Junk review".equals(mode)) {
            heading = "Temporary files";
            description = "Find .tmp, .bak, .old and .log files. Review them before you delete anything.";
        } else if ("Large files".equals(mode)) {
            heading = "Review large files";
            description = "Choose a folder. Files larger than 50 MB appear first, sorted by size.";
        } else {
            heading = "Choose files to remove";
            description = "Pick a folder, select files, then confirm.";
        }
        content.addView(panel(heading, description));
        TextView start = button(media ? "Scan " + modeLabel(mode).toLowerCase(Locale.ROOT) :
                (folderUri == null ? "Choose folder" : "Scan selected folder"));
        start.setOnClickListener(v -> {
            feedback(v);
            if (media) checkMediaAccessAndScan();
            else if (folderUri != null) startScan(folderUri);
            else chooseFolder();
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(50));
        params.setMargins(0, dp(14), 0, dp(8));
        content.addView(start, params);
        if (!media && folderUri != null) {
            TextView change = button("Change folder");
            change.setOnClickListener(v -> { feedback(v); chooseFolder(); });
            content.addView(change, new LinearLayout.LayoutParams(-1, dp(46)));
        }
        updateSelectionBar();
    }

    private boolean isMediaMode() { return "Video copies".equals(mode) || "Music copies".equals(mode); }
    private boolean isDuplicateMode() { return mode.endsWith("copies"); }

    private void checkMediaAccessAndScan() {
        String required;
        if (Build.VERSION.SDK_INT >= 33) {
            required = "Video copies".equals(mode) ? Manifest.permission.READ_MEDIA_VIDEO : Manifest.permission.READ_MEDIA_AUDIO;
        } else {
            required = Manifest.permission.READ_EXTERNAL_STORAGE;
        }
        if (checkSelfPermission(required) != PackageManager.PERMISSION_GRANTED) {
            if (Build.VERSION.SDK_INT >= 34 && "Video copies".equals(mode)) {
                requestPermissions(new String[]{required, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED}, PERMISSION_MEDIA);
            } else requestPermissions(new String[]{required}, PERMISSION_MEDIA);
            return;
        }
        startScan(null);
    }

    private void chooseFolder() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION |
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(intent, PICK_FOLDER); }
        catch (Exception ex) { toast("No folder picker is available on this device."); }
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != PERMISSION_MEDIA) return;
        boolean granted = false;
        for (int result : results) if (result == PackageManager.PERMISSION_GRANTED) granted = true;
        if (granted) startScan(null);
        else toast("Permission denied. Only files you allow can be scanned.");
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == PICK_FOLDER) {
            if (result != RESULT_OK || data == null || data.getData() == null) return;
            folderUri = data.getData();
            try {
                int permitted = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                getContentResolver().takePersistableUriPermission(folderUri, permitted);
                getPreferences(MODE_PRIVATE).edit().putString("cleaner_folder", folderUri.toString()).apply();
            } catch (RuntimeException ignored) { /* The live picker grant may still work. */ }
            startScan(folderUri);
        } else if (code == CONFIRM_TRASH) {
            selected.clear();
            if (result == RESULT_OK) toast("Selected media moved to Android Trash.");
            else toast("No media moved to Trash.");
            startScan(null);
        }
    }

    private void startScan(Uri tree) {
        final boolean media = isMediaMode();
        final Uri target = media ? null : (tree != null ? tree : folderUri);
        if (!media && target == null && !"ZIP copies".equals(mode)) { chooseFolder(); return; }
        final String startedMode = mode;
        final int generation = ++scanGeneration;
        scanning = true;
        selected.clear();
        visible.clear();
        scannedCount = 0;
        content.removeAllViews();
        status.setText("Scanning " + modeLabel(startedMode).toLowerCase(Locale.ROOT) + "…");
        scanProgress.setVisibility(View.VISIBLE);
        content.addView(panel("Checking your files", "This may take a moment. Nothing is being removed."));
        animateContent();
        updateSelectionBar();

        worker.execute(() -> {
            ArrayList<Entry> entries;
            try {
                entries = media ? enumerateMedia(startedMode) :
                        target == null && "ZIP copies".equals(startedMode) ? enumerateTrackedZips() : enumerateTree(target, startedMode);
                int count = entries.size();
                ArrayList<Entry> matches;
                if ("ZIP copies".equals(startedMode)) {
                    // Display all ZIP files; annotate matching groups without hiding unique ZIPs.
                    findDuplicates(entries);
                    matches = entries;
                } else if ("Large files".equals(startedMode)) {
                    entries.removeIf(entry -> entry.size < 50L * 1024L * 1024L);
                    entries.sort((a, b) -> Long.compare(b.size, a.size));
                    matches = entries;
                } else matches = isDuplicateMode(startedMode) ? findDuplicates(entries) : entries;
                main.post(() -> {
                    if (destroyed || generation != scanGeneration) return;
                    scanning = false;
                    scanProgress.setVisibility(View.GONE);
                    visible.clear();
                    visible.addAll(matches);
                    scannedCount = count;
                    renderResults();
                });
            } catch (Exception e) {
                main.post(() -> {
                    if (destroyed || generation != scanGeneration) return;
                    scanning = false;
                    scanProgress.setVisibility(View.GONE);
                    content.removeAllViews();
                    status.setText("Scan could not finish");
                    content.addView(panel("Unable to read these files", "Choose a smaller folder or check storage permissions and try again."));
                    updateSelectionBar();
                    animateContent();
                });
            }
        });
    }

    private static boolean isDuplicateMode(String selectedMode) { return selectedMode.endsWith("copies"); }

    private ArrayList<Entry> enumerateMedia(String selectedMode) {
        Uri collection = "Video copies".equals(selectedMode) ?
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        ArrayList<Entry> result = new ArrayList<>();
        String[] projection = {MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE};
        try (Cursor cursor = getContentResolver().query(collection, projection, null, null,
                MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
            if (cursor == null) return result;
            int idIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID);
            int nameIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME);
            int sizeIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE);
            while (cursor.moveToNext() && result.size() < MAX_ITEMS) {
                long size = cursor.getLong(sizeIndex);
                if (size <= 0) continue;
                Uri item = Uri.withAppendedPath(collection, String.valueOf(cursor.getLong(idIndex)));
                result.add(new Entry(item, cursor.getString(nameIndex), size, true, true));
            }
        } catch (SecurityException ignored) { /* Android may grant only a subset. */ }
        return result;
    }

    private ArrayList<Entry> enumerateTrackedZips() {
        ArrayList<Entry> zips = new ArrayList<>();
        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        if (manager == null) return zips;
        for (DownloadStore.Item saved : DownloadStore.list(this)) {
            if (zips.size() >= MAX_ITEMS) break;
            if (!saved.title.toLowerCase(Locale.ROOT).endsWith(".zip")) continue;
            try (Cursor cursor = manager.query(new DownloadManager.Query().setFilterById(saved.id))) {
                if (cursor == null || !cursor.moveToFirst()) continue;
                int status = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS);
                if (status < 0 || cursor.getInt(status) != DownloadManager.STATUS_SUCCESSFUL) continue;
                Uri uri = manager.getUriForDownloadedFile(saved.id);
                if (uri == null) continue;
                int sizeIndex = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES);
                long size = sizeIndex < 0 ? 0 : Math.max(0, cursor.getLong(sizeIndex));
                Entry entry = new Entry(uri, saved.title, size, false, true);
                entry.downloadId = saved.id;
                entry.note = "Downloaded with Shorts Browser";
                zips.add(entry);
            } catch (Exception ignored) { /* A download can be removed outside this app. */ }
        }
        return zips;
    }

    private static final class FolderNode {
        final DocumentFile folder;
        final int depth;
        FolderNode(DocumentFile folder, int depth) { this.folder = folder; this.depth = depth; }
    }

    private ArrayList<Entry> enumerateTree(Uri tree, String selectedMode) {
        ArrayList<Entry> result = new ArrayList<>();
        DocumentFile root = DocumentFile.fromTreeUri(this, tree);
        if (root == null || !root.isDirectory()) return result;
        ArrayDeque<FolderNode> pending = new ArrayDeque<>();
        pending.add(new FolderNode(root, 0));
        while (!pending.isEmpty() && result.size() < MAX_ITEMS && !Thread.currentThread().isInterrupted()) {
            FolderNode current = pending.removeFirst();
            DocumentFile[] children;
            try { children = current.folder.listFiles(); }
            catch (Exception ignored) { continue; }
            for (DocumentFile file : children) {
                if (file.isDirectory()) {
                    if (current.depth < MAX_FOLDER_DEPTH) pending.addLast(new FolderNode(file, current.depth + 1));
                    continue;
                }
                if (!file.isFile()) continue;
                String name = file.getName();
                if (name == null) continue;
                String lower = name.toLowerCase(Locale.ROOT);
                if ("ZIP copies".equals(selectedMode) && !lower.endsWith(".zip")) continue;
                if ("Junk review".equals(selectedMode) && !CleanerFingerprint.isPotentialJunkName(lower)) continue;
                long size = file.length();
                if (size <= 0 && isDuplicateMode(selectedMode)) continue;
                Entry candidate = new Entry(file.getUri(), name, Math.max(0, size), false, file.canWrite());
                if ("Junk review".equals(selectedMode)) candidate.note = "Check before removing";
                else if ("Manual".equals(selectedMode)) candidate.note = "File in selected folder";
                result.add(candidate);
                if (result.size() >= MAX_ITEMS || Thread.currentThread().isInterrupted()) break;
            }
        }
        return result;
    }

    private ArrayList<Entry> findDuplicates(ArrayList<Entry> entries) {
        Map<Long, ArrayList<Entry>> sameSize = new LinkedHashMap<>();
        for (Entry entry : entries) sameSize.computeIfAbsent(entry.size, key -> new ArrayList<>()).add(entry);
        ArrayList<Entry> result = new ArrayList<>();
        for (ArrayList<Entry> group : sameSize.values()) {
            if (Thread.currentThread().isInterrupted()) break;
            if (group.size() < 2) continue;
            Map<String, ArrayList<Entry>> sameBytes = new LinkedHashMap<>();
            for (Entry item : group) {
                if (Thread.currentThread().isInterrupted()) break;
                String digest = contentDigest(item.uri);
                if (digest != null) {
                    item.duplicateDigest = digest;
                    sameBytes.computeIfAbsent(digest, key -> new ArrayList<>()).add(item);
                }
            }
            for (ArrayList<Entry> duplicateGroup : sameBytes.values()) {
                if (duplicateGroup.size() < 2) continue;
                for (int i = 0; i < duplicateGroup.size(); i++) {
                    Entry item = duplicateGroup.get(i);
                    item.duplicateGroup = item.size + ":" + sameBytesKey(duplicateGroup.get(0).uri);
                    item.note = i == 0 ? "One copy to consider keeping · exact match" : "Identical copy " + (i + 1);
                    result.add(item);
                }
            }
        }
        return result;
    }

    private static String sameBytesKey(Uri first) { return first.toString(); }

    private String contentDigest(Uri uri) {
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            return CleanerFingerprint.sha256(input);
        } catch (Exception ignored) { return null; }
    }

    private void renderResults() {
        content.removeAllViews();
        selected.clear();
        resultChecks.clear();
        status.setText(scannedCount + " checked · " + visible.size() +
                ("ZIP copies".equals(mode) ? " ZIP files" : isDuplicateMode() ? " matching copies" : " files"));
        if (visible.isEmpty()) {
            content.addView(panel("No files found", "ZIPs downloaded in this app appear automatically. For other files, choose a folder you can access."));
        } else {
            content.addView(panel("Review files", isDuplicateMode() ?
                    "Extra copies can be selected together. One file per matching group stays unselected." :
                    "Select only the files you want to remove."));
            LinearLayout bulk = new LinearLayout(this);
            bulk.setGravity(Gravity.CENTER_VERTICAL);
            TextView selectAll = button(isDuplicateMode() ? "Select all extras" : "Select all");
            selectAll.setContentDescription("Select files for review");
            selectAll.setOnClickListener(v -> { feedback(v); selectExtraCopies(); });
            bulk.addView(selectAll, new LinearLayout.LayoutParams(0, dp(48), 1));
            TextView clear = button("Clear");
            clear.setBackground(touchBackground(SURFACE, 14));
            clear.setTextColor(TEXT);
            clear.setOnClickListener(v -> { feedback(v); selected.clear(); syncChecks(); });
            LinearLayout.LayoutParams clearParams = new LinearLayout.LayoutParams(0, dp(48), .45f);
            clearParams.leftMargin = dp(9);
            bulk.addView(clear, clearParams);
            LinearLayout.LayoutParams bulkParams = new LinearLayout.LayoutParams(-1, dp(48));
            bulkParams.topMargin = dp(12);
            content.addView(bulk, bulkParams);
            for (Entry entry : visible) addResult(entry);
        }
        TextView rescan = button(isMediaMode() ? "Scan again" : "Change folder");
        rescan.setOnClickListener(v -> {
            feedback(v);
            if (isMediaMode()) checkMediaAccessAndScan(); else chooseFolder();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(47));
        lp.topMargin = dp(12);
        content.addView(rescan, lp);
        updateSelectionBar();
        animateContent();
    }

    private void addResult(Entry entry) {
        CheckBox item = new CheckBox(this);
        item.setText(entry.title + "\n" + humanBytes(entry.size) + " · " + entry.note);
        item.setTextSize(13);
        item.setTextColor(TEXT);
        item.setMaxLines(4);
        item.setEllipsize(TextUtils.TruncateAt.END);
        item.setPadding(dp(11), dp(10), dp(11), dp(10));
        item.setButtonTintList(ColorStateList.valueOf(GOLD));
        item.setBackground(touchBackground(SURFACE, 14));
        item.setEnabled(entry.writable);
        if (!entry.writable) item.setAlpha(.50f);
        item.setOnCheckedChangeListener((button, checked) -> {
            if (syncingChecks) return;
            feedback(button);
            if (checked) selected.add(entry.key()); else selected.remove(entry.key());
            updateSelectionBar();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(7), 0, 0);
        content.addView(item, lp);
        resultChecks.add(item);
    }

    private void selectExtraCopies() {
        selected.clear();
        Set<String> keep = new HashSet<>();
        for (Entry entry : visible) {
            if (!entry.writable) continue;
            if (isDuplicateMode()) {
                // On ZIPs, unique files are never chosen by a bulk duplicate cleanup.
                if (entry.duplicateGroup == null || !keep.add(entry.duplicateGroup)) {
                    if (entry.duplicateGroup != null) selected.add(entry.key());
                }
            } else selected.add(entry.key());
        }
        syncChecks();
    }

    private void syncChecks() {
        syncingChecks = true;
        for (int i = 0; i < resultChecks.size() && i < visible.size(); i++) {
            CheckBox check = resultChecks.get(i);
            boolean expected = selected.contains(visible.get(i).key());
            if (check.isChecked() != expected) check.setChecked(expected);
        }
        syncingChecks = false;
        updateSelectionBar();
    }

    private void updateSelectionBar() {
        if (summary == null || action == null) return;
        long size = 0;
        for (Entry entry : visible) if (selected.contains(entry.key())) size += entry.size;
        summary.setText(selected.size() + " selected  ·  " + humanBytes(size));
        action.setEnabled(!scanning && !selected.isEmpty());
        action.setAlpha(action.isEnabled() ? 1f : .4f);
        action.setText(selected.isEmpty() ? "Select files" : "Review " + selected.size() + " selected");
    }

    private void confirmSelection() {
        if (scanning || selected.isEmpty()) return;
        ArrayList<Entry> chosen = new ArrayList<>();
        for (Entry entry : visible) if (selected.contains(entry.key())) chosen.add(entry);
        if (chosen.isEmpty()) return;
        if (isDuplicateMode()) {
            Map<String, Integer> all = new HashMap<>();
            Map<String, Integer> picking = new HashMap<>();
            for (Entry entry : visible) {
                if (entry.duplicateGroup == null) continue;
                all.put(entry.duplicateGroup, all.getOrDefault(entry.duplicateGroup, 0) + 1);
            }
            for (Entry entry : chosen) {
                if (entry.duplicateGroup == null) continue;
                picking.put(entry.duplicateGroup, picking.getOrDefault(entry.duplicateGroup, 0) + 1);
            }
            for (Map.Entry<String, Integer> group : picking.entrySet()) {
                if (group.getValue() >= all.getOrDefault(group.getKey(), 0)) {
                    new AlertDialog.Builder(this).setTitle("Keep one copy")
                            .setMessage("You've selected every file in a duplicate group. Deselect at least one copy so you don't lose all versions of that file.")
                            .setPositiveButton("OK", null).show();
                    return;
                }
            }
        }
        long bytes = 0;
        for (Entry item : chosen) bytes += item.size;
        String operation = isMediaMode() && Build.VERSION.SDK_INT >= 30 ?
                "move to Android Trash" : "permanently delete";
        StringBuilder preview = new StringBuilder();
        for (int i = 0; i < Math.min(4, chosen.size()); i++) {
            preview.append("\n• ").append(chosen.get(i).title);
        }
        if (chosen.size() > 4) preview.append("\n… and ").append(chosen.size() - 4).append(" more");
        if (isMediaMode() && Build.VERSION.SDK_INT < 30) {
            new AlertDialog.Builder(this).setTitle("Use Android's file manager")
                    .setMessage("Media deletion from this screen needs Android 11 or newer. Older Android versions can use their Files app to remove selected media.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Review " + chosen.size() + " selected file(s)")
                .setMessage("Selected size: " + humanBytes(bytes) + "\nAction: " + operation + "\n" + preview + "\n\n" +
                        (isMediaMode() ? "Android will ask before moving media to Trash. To restore later, use your phone's Files or Gallery Trash where supported." :
                                "Folder files may be removed permanently. There may be no Undo. Keep backups of anything important."))
                .setNegativeButton("Cancel", null)
                .setPositiveButton(isMediaMode() ? "Continue to Android" : "Delete selected", (d, w) -> {
                    if (isMediaMode()) requestMediaTrash(chosen);
                    else deleteChosenFolderFiles(chosen);
                }).show();
    }

    private void requestMediaTrash(List<Entry> chosen) {
        ArrayList<Uri> uris = new ArrayList<>();
        for (Entry item : chosen) if (item.mediaStore) uris.add(item.uri);
        if (uris.isEmpty()) return;
        try {
            PendingIntent pending = MediaStore.createTrashRequest(getContentResolver(), uris, true);
            startIntentSenderForResult(pending.getIntentSender(), CONFIRM_TRASH, null, 0, 0, 0);
        } catch (Exception ex) { toast("Android could not open the Trash confirmation."); }
    }

    private void deleteChosenFolderFiles(List<Entry> chosen) {
        final int generation = ++scanGeneration;
        final Uri approvedFolder = folderUri;
        scanning = true;
        status.setText("Deleting approved files…");
        updateSelectionBar();
        worker.execute(() -> {
            int deleted = 0;
            int changed = 0;
            for (Entry item : chosen) {
                if (Thread.currentThread().isInterrupted()) break;
                if (item.mediaStore || !item.writable) continue;
                try {
                    if (item.downloadId >= 0) {
                        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                        if (manager != null && manager.remove(item.downloadId) > 0) {
                            DownloadStore.remove(this, item.downloadId);
                            deleted++;
                        }
                    } else {
                        // The approved folder and scanned file must still match before deletion.
                        if (approvedFolder == null || !approvedFolder.equals(folderUri)) { changed++; continue; }
                        DocumentFile current = DocumentFile.fromSingleUri(this, item.uri);
                        if (current == null || !current.exists() || !current.isFile() || !current.canWrite()) {
                            changed++; continue;
                        }
                        long actualSize = current.length();
                        if (actualSize > 0 && actualSize != item.size) { changed++; continue; }
                        if (item.duplicateDigest != null
                                && !item.duplicateDigest.equals(contentDigest(item.uri))) {
                            changed++; continue;
                        }
                        if (android.provider.DocumentsContract.deleteDocument(getContentResolver(), item.uri)) deleted++;
                    }
                } catch (Exception ignored) { /* Unsupported or revoked document provider. */ }
            }
            final int done = deleted;
            final int skipped = changed;
            main.post(() -> {
                if (destroyed || generation != scanGeneration) return;
                scanning = false;
                selected.clear();
                toast(done + " of " + chosen.size() + " selected files removed."
                        + (skipped > 0 ? " " + skipped + " changed or inaccessible files were kept." : ""));
                startScan(folderUri);
            });
        });
    }

    private TextView button(String name) {
        TextView v = text(name, 14, BG, true);
        v.setGravity(Gravity.CENTER);
        v.setBackground(touchBackground(GOLD, 14));
        v.setMinHeight(dp(48));
        return v;
    }

    private LinearLayout panel(String title, String description) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(17), dp(16), dp(17), dp(16));
        GradientDrawable card = shape(SURFACE, 16);
        card.setStroke(dp(1), OUTLINE);
        box.setBackground(card);
        TextView heading = text(title, 17, TEXT, true);
        box.addView(heading);
        TextView line = text(description, 12, MUTED, false);
        line.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(7);
        box.addView(line, p);
        return box;
    }

    private TextView text(String name, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(name);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private android.graphics.drawable.Drawable touchBackground(int color, int radius) {
        GradientDrawable base = shape(color, radius);
        base.setStroke(dp(1), color == GOLD ? GOLD : OUTLINE);
        return new RippleDrawable(ColorStateList.valueOf(Color.argb(68, 255, 255, 255)), base, null);
    }

    private void feedback(View view) {
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    private void animateContent() {
        if (content == null || (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled())) return;
        content.animate().cancel();
        content.setAlpha(0f);
        content.setTranslationY(dp(9));
        content.animate().alpha(1f).translationY(0f).setDuration(190).start();
    }

    private int dp(int pixels) { return Math.round(getResources().getDisplayMetrics().density * pixels); }

    private static String humanBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        String[] suffix = {"KB", "MB", "GB", "TB"};
        double amount = bytes;
        int i = -1;
        do { amount /= 1024; i++; } while (amount >= 1024 && i < suffix.length - 1);
        return String.format(Locale.US, "%.1f %s", amount, suffix[i]);
    }

    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString("cleaner_mode", mode);
        super.onSaveInstanceState(state);
    }

    @Override protected void onDestroy() {
        destroyed = true;
        scanGeneration++;
        worker.shutdownNow();
        super.onDestroy();
    }
}
