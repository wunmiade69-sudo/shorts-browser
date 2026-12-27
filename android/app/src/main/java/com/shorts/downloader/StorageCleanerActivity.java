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
import android.widget.ImageView;
import android.graphics.drawable.RippleDrawable;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.content.ClipData;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.DocumentsContract;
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
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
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
import java.util.concurrent.Future;

/**
 * Explicit, scoped storage cleaning. No all-files access, root, background deletion,
 * or device-wide cache deletion. Files are only considered inside granted locations.
 */
public final class StorageCleanerActivity extends EdgeToEdgeActivity {
    private static final int BG = Color.rgb(15, 17, 21);
    private static final int SURFACE = Color.rgb(23, 27, 34);
    private static final int OUTLINE = Color.rgb(48, 54, 68);
    private static final int TEXT = Color.rgb(240, 243, 249);
    private static final int MUTED = Color.rgb(167, 176, 188);
    private static final int GOLD = Color.rgb(212, 168, 79);
    private static final int PICK_FOLDER = 420;
    private static final int PERMISSION_MEDIA = 421;
    private static final int CONFIRM_TRASH = 422;
    private static final int PICK_FILES = 423;
    private static final int MAX_ITEMS = 3000;
    private static final int MAX_FOLDER_DEPTH = 10;
    private static final int MAX_INLINE_PREVIEWS = 90;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ArrayList<Entry> visible = new ArrayList<>();
    private final Set<String> selected = new HashSet<>();
    private final String[] choices = {"Video copies", "Music copies", "File copies", "ZIP copies", "Junk review", "App cache", "Manual", "Large files", "Trash & undo"};
    private String mode = "ZIP copies";
    private volatile Uri folderUri;
    private final ArrayList<Uri> pickedUris = new ArrayList<>();
    private volatile int scanGeneration;
    private volatile boolean scanning;
    private volatile int liveScanCount;
    private volatile boolean itemLimitHit;
    private volatile boolean depthLimitHit;
    private Future<?> activeScanTask;
    private boolean destroyed;
    private LinearLayout content;
    private TextView status;
    private TextView modePicker;
    private TextView screenTitle;
    private TextView screenSubtitle;
    private TextView backButton;
    private TextView helpButton;
    private View storageOverviewView;
    private ProgressBar capacity;
    private TextView capacityLabel;
    private LinearLayout scanRowView;
    private LinearLayout bottomDock;
    private boolean showingHelp;
    private boolean helpWasScanning;
    private boolean helpWasResults;
    private boolean helpWasTrash;
    private boolean hasRenderedResults;
    private final Set<String> helpSelectedKeys = new HashSet<>();
    private TextView summary;
    private TextView action;
    private final ArrayList<CheckBox> resultChecks = new ArrayList<>();
    private boolean syncingChecks;
    private ProgressBar scanProgress;
    private volatile int scannedCount;

    private final Runnable scanTicker = new Runnable() {
        @Override public void run() {
            if (destroyed || !scanning) return;
            if (status != null) status.setText("Scanning " + modeLabel(mode).toLowerCase(Locale.ROOT)
                    + " · " + liveScanCount + " items checked");
            main.postDelayed(this, 350L);
        }
    };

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
        String mimeType = "application/octet-stream";
        Uri trashTreeUri;
        String trashParentDocumentId;
        boolean appCache;
        boolean directory;
        boolean sizeKnown = true;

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
        if ("ZIP copies".equals(mode)) startScan(folderUri);
        else if ("App cache".equals(mode)) startScan(folderUri);
        else if ("Trash & undo".equals(mode)) renderTrash();
        else renderIntro();
    }

    private void buildUi() {
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        int gutter = dp(Math.max(15, (getResources().getConfiguration().screenWidthDp - 760) / 2));
        screen.setPadding(gutter, dp(8), gutter, dp(12));
        screen.setBackgroundColor(BG);
        setContentView(screen);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        backButton = text("‹", 30, TEXT, true);
        backButton.setContentDescription("Back to library");
        backButton.setGravity(Gravity.CENTER);
        backButton.setOnClickListener(v -> {
            feedback(v);
            if (showingHelp) closeHelp(); else finish();
        });
        top.addView(backButton, new LinearLayout.LayoutParams(dp(46), dp(50)));
        LinearLayout heads = new LinearLayout(this);
        heads.setOrientation(LinearLayout.VERTICAL);
        screenTitle = text("Storage Cleaner", 20, TEXT, true);
        screenSubtitle = text("Find duplicates and free up space", 11, MUTED, false);
        heads.addView(screenTitle);
        heads.addView(screenSubtitle);
        top.addView(heads, new LinearLayout.LayoutParams(0, -2, 1f));
        helpButton = text("Help", 12, GOLD, true);
        helpButton.setGravity(Gravity.CENTER);
        helpButton.setPadding(dp(12), 0, dp(12), 0);
        helpButton.setBackground(touchBackground(SURFACE, 12));
        helpButton.setOnClickListener(v -> { feedback(v); if (showingHelp) closeHelp(); else openHelp(); });
        helpButton.setMinHeight(dp(48));
        top.addView(helpButton, new LinearLayout.LayoutParams(-2, -2));
        top.setMinimumHeight(dp(62));
        android.content.res.Configuration window = getResources().getConfiguration();
        boolean compact = window.screenHeightDp < 540 || window.fontScale > 1.25f;
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        LinearLayout header = compact ? body : screen;
        header.addView(top, new LinearLayout.LayoutParams(-1, -2));

        // Storage overview uses filesystem totals only; it never needs broad storage access.
        LinearLayout storage = new LinearLayout(this);
        storage.setOrientation(LinearLayout.VERTICAL);
        storage.setPadding(dp(4), dp(4), dp(4), dp(9));
        capacity = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        capacity.setMax(1000);
        capacity.setProgressTintList(ColorStateList.valueOf(GOLD));
        capacity.setProgressBackgroundTintList(ColorStateList.valueOf(SURFACE));
        capacityLabel = text(storageOverview(), 12, MUTED, false);
        storage.addView(capacityLabel);
        storage.addView(capacity, new LinearLayout.LayoutParams(-1, dp(12)));
        storage.setMinimumHeight(dp(48));
        storage.setFocusable(true);
        storage.setOnClickListener(v -> {
            capacityLabel.setText(storageOverview());
            new android.app.AlertDialog.Builder(this).setTitle("Storage usage")
                    .setMessage(capacityLabel.getText() + "\n\nDevice totals include files outside this app. Scan results only include accessible matches. Reviewing files does not delete them.")
                    .setPositiveButton("Done", null).show();
        });
        storageOverviewView = storage;
        header.addView(storage, new LinearLayout.LayoutParams(-1, -2));

        // A single compact selector replaces the crowded grid of nine mode chips.
        modePicker = text("", 13, TEXT, true);
        modePicker.setGravity(Gravity.CENTER_VERTICAL);
        modePicker.setPadding(dp(14), 0, dp(14), 0);
        modePicker.setMinHeight(dp(48));
        modePicker.setBackground(touchBackground(SURFACE, 13));
        header.addView(modePicker, new LinearLayout.LayoutParams(-1, -2));
        rebuildChips();

        scanRowView = new LinearLayout(this);
        scanRowView.setGravity(Gravity.CENTER_VERTICAL);
        status = text("", 12, MUTED, false);
        status.setPadding(dp(4), dp(7), dp(4), dp(7));
        scanRowView.addView(status, new LinearLayout.LayoutParams(0, -2, 1f));
        scanProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
        scanProgress.setIndeterminateTintList(ColorStateList.valueOf(GOLD));
        scanProgress.setVisibility(View.GONE);
        scanRowView.addView(scanProgress, new LinearLayout.LayoutParams(dp(30), dp(30)));
        scanRowView.setMinimumHeight(dp(40));
        header.addView(scanRowView, new LinearLayout.LayoutParams(-1, -2));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(4), 0, dp(14));
        body.addView(content, new LinearLayout.LayoutParams(-1, -2));
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        bottomDock = new LinearLayout(this);
        bottomDock.setOrientation(LinearLayout.VERTICAL);
        bottomDock.setPadding(dp(10), dp(9), dp(10), dp(6));
        bottomDock.setBackground(shape(SURFACE, 17));
        summary = text("Nothing selected", 12, MUTED, false);
        summary.setGravity(Gravity.CENTER_VERTICAL);
        summary.setMinHeight(dp(31));
        bottomDock.addView(summary, new LinearLayout.LayoutParams(-1, -2));
        action = text("Select files to review", 15, Color.rgb(17, 20, 26), true);
        action.setGravity(Gravity.CENTER);
        action.setBackground(touchBackground(GOLD, 14));
        action.setMinHeight(dp(48));
        action.setOnClickListener(v -> { feedback(v); confirmSelection(); });
        bottomDock.addView(action, new LinearLayout.LayoutParams(-1, -2));
        screen.addView(bottomDock, new LinearLayout.LayoutParams(-1, -2));
        updateSelectionBar();
    }

    private String storageOverview() {
        capacity.setVisibility(View.GONE);
        try {
            java.io.File folder = getExternalFilesDir(null);
            if (folder == null) return "Storage overview unavailable";
            android.os.StatFs stats = new android.os.StatFs(folder.getAbsolutePath());
            long total = stats.getTotalBytes();
            long free = stats.getAvailableBytes();
            long used = Math.max(0, total - free);
            if (total > 0) {
                capacity.setVisibility(View.VISIBLE);
                capacity.setProgress((int) Math.round(1000d * used / total));
                capacity.setContentDescription(Math.round(100d * used / total) + "% used. Tap for storage details.");
            }
            return "Device storage   " + humanBytes(used) + " used  ·  " + humanBytes(free) + " free";
        } catch (Exception ignored) { return "Storage overview unavailable"; }
    }

    private String modeLabel(String name) {
        switch (name) {
            case "Video copies": return "Videos";
            case "Music copies": return "Music";
            case "File copies": return "Duplicates";
            case "ZIP copies": return "ZIP duplicates";
            case "Junk review": return "Junk review";
            case "App cache": return "App cache";
            case "Trash & undo": return "Trash / Undo";
            case "Large files": return "Large files";
            default: return "All files";
        }
    }

    private void rebuildChips() {
        if (modePicker == null) return;
        modePicker.setText("Scan type  ·  " + modeLabel(mode) + "   ▾");
        modePicker.setContentDescription("Scan type: " + modeLabel(mode) + ". Tap to choose another type.");
        modePicker.setOnClickListener(v -> {
            if (showingHelp) return;
            feedback(v);
            String[] labels = new String[choices.length];
            for (int i = 0; i < choices.length; i++) labels[i] = modeLabel(choices[i]);
            new AlertDialog.Builder(this)
                    .setTitle("Choose what to scan")
                    .setItems(labels, (dialog, which) -> changeMode(choices[which]))
                    .setNegativeButton("Cancel", null)
                    .show();
        });
    }

    private void cancelActiveScan() {
        if (activeScanTask != null) {
            activeScanTask.cancel(true);
            activeScanTask = null;
        }
        main.removeCallbacks(scanTicker);
    }

    private void changeMode(String next) {
        cancelActiveScan();
        scanGeneration++;
        mode = next;
        selected.clear();
        visible.clear();
        scannedCount = 0;
        liveScanCount = 0;
        itemLimitHit = false;
        depthLimitHit = false;
        scanning = false;
        scanProgress.setVisibility(View.GONE);
        rebuildChips();
        if ("Trash & undo".equals(mode)) renderTrash();
        else if ("ZIP copies".equals(mode)) startScan(folderUri);
        else if ("App cache".equals(mode) || isMediaMode()) startScan(folderUri);
        else if (folderUri != null || !pickedUris.isEmpty() || "ZIP copies".equals(mode)) startScan(folderUri);
        else renderIntro();
        animateContent();
    }

    private void renderIntro() {
        hasRenderedResults = false;
        content.removeAllViews();
        boolean media = isMediaMode();
        status.setText(modeLabel(mode) + " · ready");
        String heading;
        if ("Video copies".equals(mode)) heading = "Find duplicate videos";
        else if ("Music copies".equals(mode)) heading = "Find duplicate music";
        else if ("File copies".equals(mode)) heading = "Find duplicate files";
        else if ("ZIP copies".equals(mode)) heading = "ZIP archives";
        else if ("Junk review".equals(mode)) heading = "Junk review";
        else if ("App cache".equals(mode)) heading = "Clear app cache";
        else if ("Trash & undo".equals(mode)) heading = "Trash & undo";
        else if ("Large files".equals(mode)) heading = "Review large files";
        else heading = "Browse all accessible files";
        // Keep the working screen compact; detailed explanations live in Storage Cleaner Help.
        content.addView(text(heading, 18, TEXT, true));
        TextView start = button(media ? "Scan " + modeLabel(mode).toLowerCase(Locale.ROOT) :
                ("ZIP copies".equals(mode) ? "Scan accessible ZIPs" :
                        ("App cache".equals(mode) ? "Scan app cache" :
                        folderUri == null ? "Choose folder" : "Scan selected folder")));
        start.setOnClickListener(v -> {
            feedback(v);
            if (media) checkMediaAccessAndScan();
            else if ("App cache".equals(mode) || folderUri != null || !pickedUris.isEmpty() || "ZIP copies".equals(mode)) startScan(folderUri);
            else chooseFolder();
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(50));
        params.setMargins(0, dp(14), 0, dp(8));
        content.addView(start, params);
        if (!media && folderUri != null) {
            TextView change = button("Choose another folder");
            change.setOnClickListener(v -> { feedback(v); chooseFolder(); });
            content.addView(change, new LinearLayout.LayoutParams(-1, dp(46)));
        }
        if ("ZIP copies".equals(mode)) addZipFolderShortcut();
        else if (!media && !isDuplicateMode()) addFilePickerShortcut();
        updateSelectionBar();
    }

    /** Open a focused in-app help page without leaving Storage Cleaner. */
    private void openHelp() {
        if (showingHelp) return;
        helpWasScanning = scanning;
        helpWasResults = hasRenderedResults;
        helpWasTrash = "Trash & undo".equals(mode);
        helpSelectedKeys.clear();
        helpSelectedKeys.addAll(selected);
        if (scanning) {
            scanGeneration++;
            cancelActiveScan();
            scanning = false;
            scanProgress.setVisibility(View.GONE);
        }
        showingHelp = true;
        screenTitle.setText("Storage Cleaner Help");
        screenSubtitle.setText("How scans, review and undo work");
        backButton.setContentDescription("Back to Storage Cleaner");
        helpButton.setText("Done");
        storageOverviewView.setVisibility(View.GONE);
        modePicker.setVisibility(View.GONE);
        scanRowView.setVisibility(View.GONE);
        bottomDock.setVisibility(View.GONE);
        content.removeAllViews();
        content.addView(panel("Choose a scan", "Use the scan type menu on the main page. Only files and folders Android lets the app access can be checked."));
        addHelpSection("Video and Music copies", "Find matching videos or songs in the media Android has allowed the app to access. Some media may require permission first.");
        addHelpSection("File copies", "Find byte-for-byte identical files inside a folder you grant. Matching files may have different names.");
        addHelpSection("ZIP duplicates", "This is the default scan and starts automatically when Storage Cleaner opens. It checks successful ZIP downloads made by Shorts Browser and any folder already granted. Use Include another folder to add ZIPs from elsewhere.");
        addHelpSection("Junk review", "Reviews likely temporary files, partial downloads, zero-byte files, leftover installers, logs, cache-like files and accessible empty folders. These are only candidates; check each item before removing it.");
        addHelpSection("App cache", "Reviews Shorts Browser's own cache only. Cache can usually be regenerated. Downloads, Private Vault files and personal documents are not included.");
        addHelpSection("Large files and All files", "Large files lists files over 50 MB. All files lets you browse accessible files even when they are not duplicates. Both need a folder or selected files.");
        addHelpSection("Trash & undo", "Items moved to Storage Cleaner Trash can be restored. In-app undo copies expire after 30 days and continue using device storage until restored or deleted. Media on Android 11 and newer may use Android's own Trash.");
        addHelpSection("Before removing anything", "Nothing is deleted automatically. Review the names and sizes, then confirm the action. Select duplicates keeps one matching copy unselected. Some locations cannot be changed by Android or may be read-only.");
        addHelpSection("Scan limits and privacy", "Folder scans stop at 3,000 items or 10 folder levels to keep the app responsive. Choose a smaller folder if a limit warning appears. Storage Cleaner does not request all-files access or root access.");
        animateContent();
    }

    private void addHelpSection(String title, String copy) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(9);
        content.addView(panel(title, copy), lp);
    }

    private void closeHelp() {
        if (!showingHelp) return;
        showingHelp = false;
        screenTitle.setText("Storage Cleaner");
        screenSubtitle.setText("Find duplicates and free up space");
        backButton.setContentDescription("Back to library");
        helpButton.setText("Help");
        storageOverviewView.setVisibility(View.VISIBLE);
        modePicker.setVisibility(View.VISIBLE);
        scanRowView.setVisibility(View.VISIBLE);
        bottomDock.setVisibility(View.VISIBLE);
        if (helpWasScanning) {
            if (isMediaMode()) checkMediaAccessAndScan();
            else startScan(folderUri);
        } else if (helpWasTrash) {
            renderTrash();
        } else if (helpWasResults) {
            renderResults();
            for (Entry entry : visible) {
                if (helpSelectedKeys.contains(entry.key())) selected.add(entry.key());
            }
            syncChecks();
            updateSelectionBar();
        } else {
            renderIntro();
        }
        helpSelectedKeys.clear();
        animateContent();
    }

    private boolean isMediaMode() { return "Video copies".equals(mode) || "Music copies".equals(mode); }
    private boolean isAppCacheMode() { return "App cache".equals(mode); }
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

    private void chooseIndividualFiles() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION |
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(intent, PICK_FILES); }
        catch (Exception ex) { toast("No file picker is available on this device."); }
    }

    private void addFilePickerShortcut() {
        TextView picked = button("Choose files");
        picked.setBackground(touchBackground(SURFACE, 13));
        picked.setTextColor(TEXT);
        picked.setOnClickListener(v -> { feedback(v); chooseIndividualFiles(); });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(47));
        params.topMargin = dp(8);
        content.addView(picked, params);
    }

    /** Optional one-time folder grant; scanning still finds files automatically inside it. */
    private void addZipFolderShortcut() {
        TextView folder = button(folderUri == null ? "Include another folder (optional)" : "Change scan folder");
        folder.setBackground(touchBackground(SURFACE, 13));
        folder.setTextColor(TEXT);
        folder.setContentDescription("Allow Storage Cleaner to scan a folder for ZIP duplicates; do not select individual ZIP files");
        folder.setOnClickListener(v -> { feedback(v); chooseFolder(); });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(47));
        params.topMargin = dp(8);
        content.addView(folder, params);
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
        } else if (code == PICK_FILES) {
            if (result != RESULT_OK || data == null) return;
            pickedUris.clear();
            HashSet<Uri> distinct = new HashSet<>();
            ClipData clips = data.getClipData();
            if (clips != null) {
                for (int i = 0; i < clips.getItemCount() && pickedUris.size() < MAX_ITEMS; i++) {
                    Uri uri = clips.getItemAt(i).getUri();
                    if (uri != null && distinct.add(uri)) pickedUris.add(uri);
                }
            }
            Uri single = data.getData();
            if (single != null && distinct.add(single) && pickedUris.size() < MAX_ITEMS) pickedUris.add(single);
            int grant = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            for (Uri uri : pickedUris) {
                try { getContentResolver().takePersistableUriPermission(uri, grant); }
                catch (Exception ignored) { /* Picker permission remains usable for this session. */ }
            }
            if (pickedUris.isEmpty()) toast("No files were selected.");
            else startScan(folderUri);
        } else if (code == CONFIRM_TRASH) {
            selected.clear();
            if (result == RESULT_OK) toast("Selected media moved to Android Trash.");
            else toast("No media moved to Trash.");
            startScan(null);
        }
    }

    private void startScan(Uri tree) {
        cancelActiveScan();
        final boolean media = isMediaMode();
        final boolean appCache = isAppCacheMode();
        final Uri target = (media || appCache) ? null : (tree != null ? tree : folderUri);
        if (!media && !appCache && target == null && pickedUris.isEmpty() && !"ZIP copies".equals(mode)) { chooseFolder(); return; }
        final String startedMode = mode;
        final int generation = ++scanGeneration;
        scanning = true;
        liveScanCount = 0;
        itemLimitHit = false;
        depthLimitHit = false;
        selected.clear();
        visible.clear();
        scannedCount = 0;
        content.removeAllViews();
        status.setText("Scanning " + modeLabel(startedMode).toLowerCase(Locale.ROOT) + "…");
        scanProgress.setVisibility(View.VISIBLE);
        content.addView(panel("Checking your files", "This may take a moment. Nothing is being removed."));
        animateContent();
        updateSelectionBar();
        main.postDelayed(scanTicker, 350L);

        activeScanTask = worker.submit(() -> {
            ArrayList<Entry> entries;
            try {
                // Merge ZIPs that the app downloaded with ZIPs in a folder explicitly
                // granted by Android; neither source hides the other.
                entries = media ? enumerateMedia(startedMode) : appCache ? enumerateAppCache()
                        : "ZIP copies".equals(startedMode) ? enumerateZipsFromGrantedSources(target)
                                : enumerateFolderAndPickedFiles(target, startedMode);
                int count = entries.size();
                ArrayList<Entry> matches;
                if ("ZIP copies".equals(startedMode)) {
                    // ZIP Cleaner is a duplicate finder, not a ZIP browser: show only
                    // byte-for-byte matches while scannedCount reports all archives checked.
                    matches = findDuplicates(entries);
                } else if ("Large files".equals(startedMode)) {
                    entries.removeIf(entry -> entry.size < 50L * 1024L * 1024L);
                    entries.sort((a, b) -> Long.compare(b.size, a.size));
                    matches = entries;
                } else matches = isDuplicateMode(startedMode) ? findDuplicates(entries) : entries;
                main.post(() -> {
                    if (destroyed || generation != scanGeneration) return;
                    scanning = false;
                    activeScanTask = null;
                    main.removeCallbacks(scanTicker);
                    scanProgress.setVisibility(View.GONE);
                    visible.clear();
                    visible.addAll(matches);
                    scannedCount = Math.max(count, liveScanCount);
                    renderResults();
                });
            } catch (Exception e) {
                main.post(() -> {
                    if (destroyed || generation != scanGeneration) return;
                    scanning = false;
                    activeScanTask = null;
                    main.removeCallbacks(scanTicker);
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
            while (cursor.moveToNext() && result.size() < MAX_ITEMS && !Thread.currentThread().isInterrupted()) {
                liveScanCount++;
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
        Set<Long> seenIds = new HashSet<>();
        Set<String> seenUris = new HashSet<>();

        // DownloadStore deliberately keeps a small recent-history index. Use it first
        // for older Android/provider compatibility, then query all completed downloads
        // initiated by this app so ZIP scans are not limited to the last 80 records.
        for (DownloadStore.Item saved : DownloadStore.list(this)) {
            if (zips.size() >= MAX_ITEMS || Thread.currentThread().isInterrupted()) break;
            liveScanCount++;
            boolean zipNamed = saved.title.toLowerCase(Locale.ROOT).endsWith(".zip");
            boolean zipMime = "application/zip".equalsIgnoreCase(saved.mime)
                    || "application/x-zip-compressed".equalsIgnoreCase(saved.mime);
            if (!zipNamed && !zipMime) continue;
            Entry entry = completedDownloadZip(manager, saved.id, saved.title, saved.mime);
            if (entry != null && seenUris.add(entry.key())) {
                seenIds.add(saved.id);
                zips.add(entry);
            }
        }

        try (Cursor cursor = manager.query(new DownloadManager.Query()
                .setFilterByStatus(DownloadManager.STATUS_SUCCESSFUL))) {
            if (cursor == null) return zips;
            int idIndex = cursor.getColumnIndex(DownloadManager.COLUMN_ID);
            int titleIndex = cursor.getColumnIndex(DownloadManager.COLUMN_TITLE);
            int mimeIndex = cursor.getColumnIndex(DownloadManager.COLUMN_MEDIA_TYPE);
            int sizeIndex = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES);
            if (idIndex < 0 || titleIndex < 0) return zips;
            while (cursor.moveToNext() && zips.size() < MAX_ITEMS) {
                if (Thread.currentThread().isInterrupted()) break;
                liveScanCount++;
                long id = cursor.getLong(idIndex);
                if (seenIds.contains(id)) continue;
                String title = cursor.getString(titleIndex);
                String mime = mimeIndex < 0 ? "" : cursor.getString(mimeIndex);
                if (title == null) title = "Download " + id;
                String lower = title.toLowerCase(Locale.ROOT);
                boolean zipNamed = lower.endsWith(".zip");
                boolean zipMime = "application/zip".equalsIgnoreCase(mime)
                        || "application/x-zip-compressed".equalsIgnoreCase(mime);
                if (!zipNamed && !zipMime) continue;
                Uri uri = manager.getUriForDownloadedFile(id);
                if (uri == null || !seenUris.add(uri.toString())) continue;
                long size = sizeIndex < 0 ? 0 : Math.max(0, cursor.getLong(sizeIndex));
                if (size <= 0) size = queryDownloadedSize(manager, id);
                Entry entry = new Entry(uri, title, size, false, true);
                entry.downloadId = id;
                entry.note = "Downloaded with Shorts Browser";
                zips.add(entry);
                seenIds.add(id);
            }
        } catch (Exception ignored) { /* Provider may hide some download records. */ }
        return zips;
    }

    private Entry completedDownloadZip(DownloadManager manager, long id, String title, String mime) {
        try (Cursor cursor = manager.query(new DownloadManager.Query().setFilterById(id))) {
            if (cursor == null || !cursor.moveToFirst()) return null;
            int status = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS);
            if (status < 0 || cursor.getInt(status) != DownloadManager.STATUS_SUCCESSFUL) return null;
            Uri uri = manager.getUriForDownloadedFile(id);
            if (uri == null) return null;
            long size = queryDownloadedSize(manager, id);
            Entry entry = new Entry(uri, title, size, false, true);
            entry.downloadId = id;
            entry.note = "Downloaded with Shorts Browser";
            return entry;
        } catch (Exception ignored) { return null; }
    }

    private long queryDownloadedSize(DownloadManager manager, long id) {
        try (Cursor cursor = manager.query(new DownloadManager.Query().setFilterById(id))) {
            if (cursor != null && cursor.moveToFirst()) {
                int sizeIndex = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES);
                if (sizeIndex >= 0) return Math.max(0, cursor.getLong(sizeIndex));
            }
        } catch (Exception ignored) { }
        return 0;
    }

    /** Read a user-selected set of individual documents without scanning device-wide storage. */
    private ArrayList<Entry> enumeratePickedFiles(String selectedMode) {
        ArrayList<Entry> results = new ArrayList<>();
        for (Uri uri : new ArrayList<>(pickedUris)) {
            if (results.size() >= MAX_ITEMS || Thread.currentThread().isInterrupted()) break;
            liveScanCount++;
            String title = null;
            long size = -1L;
            try (Cursor c = getContentResolver().query(uri,
                    new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    int nameCol = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    int sizeCol = c.getColumnIndex(OpenableColumns.SIZE);
                    if (nameCol >= 0) title = c.getString(nameCol);
                    if (sizeCol >= 0 && !c.isNull(sizeCol)) {
                        long reported = c.getLong(sizeCol);
                        size = reported < 0L ? -1L : reported;
                    }
                }
            } catch (Exception ignored) { continue; }
            if (title == null) continue;
            String lower = title.toLowerCase(Locale.ROOT);
            String mime = "";
            try { mime = getContentResolver().getType(uri); } catch (Exception ignored) {}
            if ("ZIP copies".equals(selectedMode) && !lower.endsWith(".zip")
                    && !"application/zip".equalsIgnoreCase(mime)
                    && !"application/x-zip-compressed".equalsIgnoreCase(mime)) continue;
            if ("Junk review".equals(selectedMode) && !(CleanerFingerprint.isPotentialJunkName(lower) || size == 0L)) continue;
            if (isDuplicateMode(selectedMode) && size <= 0) continue;
            DocumentFile file = DocumentFile.fromSingleUri(this, uri);
            boolean writable = file != null && file.canWrite();
            String sizeDigest = null;
            if (size < 0L) {
                // Some document providers omit SIZE. Fingerprint that item once so the
                // later delete can still verify it has not changed since review.
                sizeDigest = contentDigest(uri);
                if (sizeDigest == null) writable = false;
            }
            Entry entry = new Entry(uri, title, Math.max(0L, size), false, writable);
            entry.sizeKnown = size >= 0L;
            entry.duplicateDigest = sizeDigest;
            entry.mimeType = (mime == null || mime.isEmpty()) ? "application/octet-stream" : mime;
            entry.note = size < 0L ? (sizeDigest == null ? "Size unavailable · cannot verify safely" : "Size unavailable · content fingerprint checked") : "Individually selected file";
            results.add(entry);
            if (results.size() >= MAX_ITEMS) itemLimitHit = true;
        }
        return results;
    }

    private ArrayList<Entry> enumerateFolderAndPickedFiles(Uri chosenFolder, String selectedMode) {
        ArrayList<Entry> results = chosenFolder == null ? new ArrayList<>() : enumerateTree(chosenFolder, selectedMode);
        Set<String> known = new HashSet<>();
        for (Entry item : results) known.add(item.key());
        for (Entry item : enumeratePickedFiles(selectedMode)) {
            if (results.size() >= MAX_ITEMS) break;
            if (known.add(item.key())) results.add(item);
        }
        return results;
    }

    /** Include app downloads, accessible folder ZIPs, and individually picked ZIP files. */
    private ArrayList<Entry> enumerateZipsFromGrantedSources(Uri chosenFolder) {
        ArrayList<Entry> all = enumerateTrackedZips();
        Set<String> knownUris = new HashSet<>();
        for (Entry item : all) knownUris.add(item.key());
        ArrayList<Entry> userFiles = enumerateFolderAndPickedFiles(chosenFolder, "ZIP copies");
        for (Entry item : userFiles) {
            if (all.size() >= MAX_ITEMS) break;
            if (knownUris.add(item.key())) {
                if (item.note.isEmpty()) item.note = "ZIP in selected folder";
                all.add(item);
            }
        }
        return all;
    }

    private static final class ChildMeta {
        final String documentId;
        final String name;
        final String mime;
        final long size;
        final int flags;
        ChildMeta(String documentId, String name, String mime, long size, int flags) {
            this.documentId = documentId;
            this.name = name;
            this.mime = mime;
            this.size = size < 0L ? -1L : size;
            this.flags = flags;
        }
        boolean directory() { return DocumentsContract.Document.MIME_TYPE_DIR.equals(mime); }
    }

    private static final class FolderNode {
        final String documentId;
        final int depth;
        final ArrayList<ChildMeta> children;
        FolderNode(String documentId, int depth, ArrayList<ChildMeta> children) {
            this.documentId = documentId;
            this.depth = depth;
            this.children = children;
        }
    }

    /** Bulk-reads each SAF folder's child metadata in one provider query, rather than
     * performing name/size/writeability queries for every individual file. */
    private ArrayList<ChildMeta> queryChildren(Uri tree, String parentDocumentId) {
        ArrayList<ChildMeta> result = new ArrayList<>();
        Uri childrenUri;
        try { childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocumentId); }
        catch (Exception invalid) { return null; }
        String[] projection = {
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_FLAGS
        };
        try (Cursor cursor = getContentResolver().query(childrenUri, projection, null, null, null)) {
            if (cursor == null) return null;
            int idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID);
            int nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME);
            int mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE);
            int sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE);
            int flagsCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS);
            if (idCol < 0 || nameCol < 0 || mimeCol < 0) return null;
            while (cursor.moveToNext()) {
                if (Thread.currentThread().isInterrupted()) break;
                if (result.size() >= MAX_ITEMS) { itemLimitHit = true; break; }
                String id = cursor.getString(idCol);
                if (id == null || id.isEmpty()) continue;
                String name = cursor.getString(nameCol);
                String mime = cursor.getString(mimeCol);
                long size = sizeCol < 0 || cursor.isNull(sizeCol) ? -1L : cursor.getLong(sizeCol);
                int flags = flagsCol < 0 || cursor.isNull(flagsCol) ? -1 : cursor.getInt(flagsCol);
                result.add(new ChildMeta(id, name == null ? "Unnamed file" : name,
                        mime == null ? "application/octet-stream" : mime, size, flags));
            }
            return result;
        } catch (Exception unsupported) { return null; }
    }

    private ArrayList<Entry> enumerateTree(Uri tree, String selectedMode) {
        ArrayList<Entry> result = new ArrayList<>();
        String rootId;
        try { rootId = DocumentsContract.getTreeDocumentId(tree); }
        catch (Exception invalidTree) { return enumerateTreeLegacy(tree, selectedMode); }
        ArrayList<ChildMeta> rootChildren = queryChildren(tree, rootId);
        if (rootChildren == null) return enumerateTreeLegacy(tree, selectedMode);
        ArrayDeque<FolderNode> pending = new ArrayDeque<>();
        pending.add(new FolderNode(rootId, 0, rootChildren));
        boolean fallback = false;
        while (!pending.isEmpty() && result.size() < MAX_ITEMS && !Thread.currentThread().isInterrupted()) {
            FolderNode current = pending.removeFirst();
            for (ChildMeta child : current.children) {
                if (Thread.currentThread().isInterrupted()) break;
                liveScanCount++;
                if (liveScanCount > MAX_ITEMS) { itemLimitHit = true; break; }
                Uri childUri = DocumentsContract.buildDocumentUriUsingTree(tree, child.documentId);
                if (child.directory()) {
                    if (current.depth >= MAX_FOLDER_DEPTH) {
                        depthLimitHit = true;
                        continue;
                    }
                    ArrayList<ChildMeta> grandchildren = queryChildren(tree, child.documentId);
                    if (grandchildren == null) { fallback = true; break; }
                    int childDepth = current.depth + 1;
                    if ("Junk review".equals(selectedMode) && grandchildren.isEmpty()) {
                        Entry emptyFolder = new Entry(childUri, child.name, 0L, false,
                                child.flags < 0 || (child.flags & DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0);
                        emptyFolder.directory = true;
                        emptyFolder.mimeType = DocumentsContract.Document.MIME_TYPE_DIR;
                        emptyFolder.note = "Empty folder · review before removing";
                        emptyFolder.trashTreeUri = tree;
                        emptyFolder.trashParentDocumentId = current.documentId;
                        result.add(emptyFolder);
                    } else if (childDepth <= MAX_FOLDER_DEPTH) {
                        if (childDepth == MAX_FOLDER_DEPTH && !grandchildren.isEmpty()) {
                            // We still inspect this level's files but tell the user when deeper folders exist.
                            for (ChildMeta grandchild : grandchildren) if (grandchild.directory()) { depthLimitHit = true; break; }
                        }
                        pending.addLast(new FolderNode(child.documentId, childDepth, grandchildren));
                    } else depthLimitHit = true;
                    continue;
                }
                String name = child.name;
                String lower = name.toLowerCase(Locale.ROOT);
                boolean zipName = lower.endsWith(".zip") || "application/zip".equalsIgnoreCase(child.mime)
                        || "application/x-zip-compressed".equalsIgnoreCase(child.mime);
                if ("ZIP copies".equals(selectedMode) && !zipName) continue;
                if ("Junk review".equals(selectedMode) && !CleanerFingerprint.isPotentialJunk(name, child.size)) continue;
                if (isDuplicateMode(selectedMode) && child.size <= 0) continue;
                if ("Large files".equals(selectedMode) && child.size < 50L * 1024L * 1024L) continue;
                boolean writable = child.flags < 0 || (child.flags & DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0;
                String sizeDigest = null;
                if (child.size < 0L) {
                    // A provider's missing size is not proof of a zero-byte file. Hash the
                    // item so it can still be reviewed safely without guessing its size.
                    sizeDigest = contentDigest(childUri);
                    if (sizeDigest == null) writable = false;
                }
                Entry candidate = new Entry(childUri, name, Math.max(0L, child.size), false, writable);
                candidate.sizeKnown = child.size >= 0L;
                candidate.duplicateDigest = sizeDigest;
                candidate.mimeType = child.mime;
                candidate.trashTreeUri = tree;
                candidate.trashParentDocumentId = current.documentId;
                if (!candidate.sizeKnown) candidate.note = sizeDigest == null ? "Size unavailable · cannot verify safely" : "Size unavailable · content fingerprint checked";
                else if ("Junk review".equals(selectedMode)) candidate.note = child.size == 0L ? "Zero-byte file · review" : "Potential junk · review first";
                else if ("Manual".equals(selectedMode)) candidate.note = "File in selected folder";
                else if ("App cache".equals(selectedMode)) candidate.note = "App cache";
                result.add(candidate);
                if (result.size() >= MAX_ITEMS) { itemLimitHit = true; break; }
            }
            if (fallback || itemLimitHit) break;
        }
        if (fallback) {
            result.clear();
            itemLimitHit = false;
            depthLimitHit = false;
            return enumerateTreeLegacy(tree, selectedMode);
        }
        return result;
    }

    /** Read SIZE explicitly for providers that do not support bulk child metadata. */
    private long queryDocumentSize(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int sizeColumn = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) {
                    long size = cursor.getLong(sizeColumn);
                    return size >= 0L ? size : -1L;
                }
            }
        } catch (Exception ignored) { }
        return -1L;
    }

    /** Compatibility fallback for document providers that do not implement child cursors. */
    private ArrayList<Entry> enumerateTreeLegacy(Uri tree, String selectedMode) {
        ArrayList<Entry> result = new ArrayList<>();
        DocumentFile root = DocumentFile.fromTreeUri(this, tree);
        if (root == null || !root.isDirectory()) return result;
        ArrayDeque<LegacyFolderNode> pending = new ArrayDeque<>();
        pending.add(new LegacyFolderNode(root, 0, null));
        while (!pending.isEmpty() && result.size() < MAX_ITEMS && !Thread.currentThread().isInterrupted()) {
            LegacyFolderNode node = pending.removeFirst();
            DocumentFile[] children;
            try { children = node.folder.listFiles(); } catch (Exception ignored) { continue; }
            if (children == null) continue;
            String parentId = node.parentDocumentId;
            try { parentId = DocumentsContract.getDocumentId(node.folder.getUri()); } catch (Exception ignored) { }
            for (DocumentFile file : children) {
                if (Thread.currentThread().isInterrupted()) break;
                liveScanCount++;
                if (liveScanCount > MAX_ITEMS) { itemLimitHit = true; break; }
                String name = file.getName();
                if (name == null) continue;
                if (file.isDirectory()) {
                    if ("Junk review".equals(selectedMode)) {
                        DocumentFile[] grandchildren;
                        try { grandchildren = file.listFiles(); } catch (Exception ignored) { grandchildren = null; }
                        if (grandchildren != null && grandchildren.length == 0) {
                            Entry empty = new Entry(file.getUri(), name, 0, false, file.canWrite());
                            empty.directory = true;
                            empty.mimeType = DocumentsContract.Document.MIME_TYPE_DIR;
                            empty.note = "Empty folder · review before removing";
                            empty.trashTreeUri = tree;
                            empty.trashParentDocumentId = parentId;
                            result.add(empty);
                            continue;
                        }
                    }
                    if (node.depth < MAX_FOLDER_DEPTH) pending.addLast(new LegacyFolderNode(file, node.depth + 1, parentId));
                    else depthLimitHit = true;
                    continue;
                }
                String lower = name.toLowerCase(Locale.ROOT);
                String mime = file.getType();
                if ("ZIP copies".equals(selectedMode) && !lower.endsWith(".zip")
                        && !"application/zip".equalsIgnoreCase(mime)
                        && !"application/x-zip-compressed".equalsIgnoreCase(mime)) continue;
                long reportedSize = queryDocumentSize(file.getUri());
                boolean sizeKnown = reportedSize >= 0L;
                long size = Math.max(0L, reportedSize);
                if ("Junk review".equals(selectedMode) && !CleanerFingerprint.isPotentialJunk(name, reportedSize)) continue;
                if (isDuplicateMode(selectedMode) && size <= 0) continue;
                if ("Large files".equals(selectedMode) && size < 50L * 1024L * 1024L) continue;
                String sizeDigest = null;
                boolean writable = file.canWrite();
                if (!sizeKnown) {
                    sizeDigest = contentDigest(file.getUri());
                    if (sizeDigest == null) writable = false;
                }
                Entry candidate = new Entry(file.getUri(), name, size, false, writable);
                candidate.sizeKnown = sizeKnown;
                candidate.duplicateDigest = sizeDigest;
                candidate.mimeType = mime == null ? "application/octet-stream" : mime;
                candidate.trashTreeUri = tree;
                candidate.trashParentDocumentId = parentId;
                if (!sizeKnown) candidate.note = sizeDigest == null ? "Size unavailable · cannot verify safely" : "Size unavailable · content fingerprint checked";
                else if ("Junk review".equals(selectedMode)) candidate.note = size == 0 ? "Zero-byte file · review" : "Potential junk · review first";
                else if ("Manual".equals(selectedMode)) candidate.note = "File in selected folder";
                result.add(candidate);
                if (result.size() >= MAX_ITEMS) { itemLimitHit = true; break; }
            }
        }
        if (!pending.isEmpty()) itemLimitHit = true;
        return result;
    }

    private static final class LegacyFolderNode {
        final DocumentFile folder;
        final int depth;
        final String parentDocumentId;
        LegacyFolderNode(DocumentFile folder, int depth, String parentDocumentId) {
            this.folder = folder; this.depth = depth; this.parentDocumentId = parentDocumentId;
        }
    }

    private ArrayList<Entry> enumerateAppCache() {
        ArrayList<Entry> result = new ArrayList<>();
        addCacheFiles(getCacheDir(), getCacheDir(), result, 0);
        File external = getExternalCacheDir();
        if (external != null && !Thread.currentThread().isInterrupted()) addCacheFiles(external, external, result, 0);
        return result;
    }

    private void addCacheFiles(File root, File current, ArrayList<Entry> result, int depth) {
        if (current == null || result.size() >= MAX_ITEMS || Thread.currentThread().isInterrupted()) {
            if (result.size() >= MAX_ITEMS) itemLimitHit = true;
            return;
        }
        File[] children = current.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (Thread.currentThread().isInterrupted()) return;
            if (child.isDirectory()) {
                if (depth < MAX_FOLDER_DEPTH) addCacheFiles(root, child, result, depth + 1);
                else depthLimitHit = true;
            } else if (child.isFile()) {
                liveScanCount++;
                String relative;
                try { relative = root.toURI().relativize(child.toURI()).getPath(); }
                catch (Exception ignored) { relative = child.getName(); }
                Entry entry = new Entry(Uri.fromFile(child), relative == null ? child.getName() : relative,
                        Math.max(0L, child.length()), false, child.canWrite());
                entry.appCache = true;
                entry.mimeType = "application/octet-stream";
                entry.note = "App cache · safe to regenerate";
                result.add(entry);
                if (result.size() >= MAX_ITEMS) { itemLimitHit = true; return; }
            }
        }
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
        try (InputStream input = uri != null && "file".equalsIgnoreCase(uri.getScheme())
                ? new FileInputStream(new File(uri.getPath())) : getContentResolver().openInputStream(uri)) {
            return CleanerFingerprint.sha256(input);
        } catch (Exception ignored) { return null; }
    }

    private void addBreakdown() {
        Map<String, Long> totals = new LinkedHashMap<>();
        int unknown = 0;
        for (Entry entry : visible) {
            if (!entry.sizeKnown) { unknown++; continue; }
            String mime = entry.mimeType == null ? "" : entry.mimeType;
            String name = entry.title == null ? "" : entry.title.toLowerCase(java.util.Locale.ROOT);
            String kind = entry.appCache ? "Cache" : entry.directory ? "Folders"
                    : entry.mediaStore ? ("Video copies".equals(mode) ? "Video" : "Audio")
                    : mime.startsWith("image/") ? "Images" : mime.startsWith("video/") ? "Video"
                    : mime.startsWith("audio/") ? "Audio" : name.endsWith(".zip") ? "ZIP archives" : "Other";
            totals.put(kind, totals.getOrDefault(kind, 0L) + Math.max(0L, entry.size));
        }
        long total = 0;
        for (long bytes : totals.values()) total += bytes;
        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setVisibility(View.GONE);
        TextView toggle = button("Scan breakdown  ·  " + humanBytes(total) + "  ▾");
        toggle.setOnClickListener(v -> {
            boolean open = details.getVisibility() == View.VISIBLE;
            details.setVisibility(open ? View.GONE : View.VISIBLE);
            toggle.setText(toggle.getText().toString().replace(open ? '▴' : '▾', open ? '▾' : '▴'));
        });
        for (Map.Entry<String, Long> row : totals.entrySet()) {
            details.addView(text(row.getKey() + "  ·  " + humanBytes(row.getValue()), 13, TEXT, true));
            ProgressBar fraction = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            fraction.setProgressTintList(ColorStateList.valueOf(StudioUi.GREEN));
            fraction.setProgress((int) Math.round(row.getValue() * 100d / Math.max(1L, total)));
            details.addView(fraction, new LinearLayout.LayoutParams(-1, dp(16)));
        }
        if (unknown > 0) details.addView(text(unknown + " items with unknown size excluded", 12, MUTED, false));
        content.addView(toggle);
        content.addView(details);
    }

    private void renderResults() {
        capacityLabel.setText(storageOverview());
        hasRenderedResults = true;
        content.removeAllViews();
        selected.clear();
        resultChecks.clear();
        status.setText(scannedCount + " checked · " + visible.size() +
                (isDuplicateMode() ? " matching copies" : " files"));
        if (!visible.isEmpty()) addBreakdown();
        if (itemLimitHit || depthLimitHit) {
            StringBuilder warning = new StringBuilder("Some locations may not have been fully scanned.");
            if (itemLimitHit) warning.append(" The scan reached the ").append(MAX_ITEMS).append("-item safety limit.");
            if (depthLimitHit) warning.append(" Folders deeper than ").append(MAX_FOLDER_DEPTH).append(" levels were skipped.");
            content.addView(panel("Scan limits reached", warning.toString() + " Choose a smaller folder to review everything within it."));
        }
        if (visible.isEmpty()) {
            String heading;
            String help;
            if ("App cache".equals(mode)) {
                heading = "No app cache files found";
                help = "Shorts Browser's accessible cache folders are already empty.";
            } else if ("Junk review".equals(mode)) {
                heading = "No junk candidates found";
                help = "No matching temporary files, partial downloads, zero-byte files, installer packages or empty folders were found in this scan scope.";
            } else {
                heading = "No matching files";
                if ("File copies".equals(mode))
                    help = "This scan checked " + scannedCount + " files but found no identical copies. To see every accessible file, choose All files above.";
                else if ("ZIP copies".equals(mode))
                    help = "Checked " + scannedCount + " accessible ZIP archives and found no byte-for-byte duplicates. Shorts Browser downloads and any folder already granted are scanned automatically. To include downloads from another app, grant that folder once below.";
                else if ("Manual".equals(mode))
                    help = "No readable files were found in your selected folder or documents. Choose another folder or pick files directly.";
                else help = "No matching files were found here. Choose another folder or check the file-access permission.";
            }
            content.addView(panel(heading, help));
        } else {
            // Explanations about scope, candidate types and safe deletion live in Help.
            content.addView(text(isDuplicateMode() ? "Verified duplicate copies" :
                    (isAppCacheMode() ? "App cache files" : "Review files"), 16, TEXT, true));
            LinearLayout bulk = new LinearLayout(this);
            bulk.setGravity(Gravity.CENTER_VERTICAL);
            if (isDuplicateMode()) {
                TextView selectAll = button("Select duplicates");
                selectAll.setContentDescription("Select only extra copies, leaving one matching file");
                selectAll.setOnClickListener(v -> { feedback(v); selectExtraCopies(); });
                bulk.addView(selectAll, new LinearLayout.LayoutParams(0, dp(48), 1));
            } else if (isAppCacheMode()) {
                TextView selectAll = button("Select all cache");
                selectAll.setOnClickListener(v -> { feedback(v); selectAllCacheFiles(); });
                bulk.addView(selectAll, new LinearLayout.LayoutParams(0, dp(48), 1));
            } else {
                TextView hint = text("Select files individually", 12, MUTED, false);
                bulk.addView(hint, new LinearLayout.LayoutParams(0, dp(48), 1));
            }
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
        TextView rescan = button((isMediaMode() || "ZIP copies".equals(mode) || isAppCacheMode()) ? "Scan again" : "Scan another folder");
        rescan.setOnClickListener(v -> {
            feedback(v);
            if (isMediaMode()) checkMediaAccessAndScan();
            else if ("ZIP copies".equals(mode) || isAppCacheMode()) startScan(null);
            else chooseFolder();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(47));
        lp.topMargin = dp(12);
        content.addView(rescan, lp);
        if ("ZIP copies".equals(mode)) addZipFolderShortcut();
        else if (!isMediaMode() && !isDuplicateMode() && !isAppCacheMode()) addFilePickerShortcut();
        updateSelectionBar();
        animateContent();
    }

    private void selectAllCacheFiles() {
        selected.clear();
        for (Entry entry : visible) if (entry.appCache && entry.writable) selected.add(entry.key());
        syncChecks();
    }

    private void renderTrash() {
        hasRenderedResults = false;
        content.removeAllViews();
        selected.clear();
        resultChecks.clear();
        scanning = false;
        scanProgress.setVisibility(View.GONE);
        try {
            // Undo copies expire after 30 days so they cannot quietly use up storage forever.
            int expired = 0;
            try { expired = CleanerTrashStore.purgeOlderThan(this, 30L * 24L * 60L * 60L * 1000L); }
            catch (Exception ignored) { /* Listing below still works. */ }
            ArrayList<CleanerTrashStore.Record> records = CleanerTrashStore.list(this);
            long total = 0;
            for (CleanerTrashStore.Record record : records) total += record.size;
            status.setText(records.size() + " items in Trash · " + humanBytes(total)
                    + (expired > 0 ? " · " + expired + " expired item" + (expired == 1 ? "" : "s") + " removed" : ""));
            content.addView(text("Restore items or remove them permanently.", 12, MUTED, false));
            if (!records.isEmpty()) {
                TextView empty = button("Empty Trash permanently");
                empty.setBackground(touchBackground(SURFACE, 13));
                empty.setTextColor(Color.rgb(243, 162, 124));
                empty.setOnClickListener(v -> new AlertDialog.Builder(this)
                        .setTitle("Empty Storage Cleaner Trash?")
                        .setMessage("This permanently removes all retained undo copies. These files may not be recoverable after emptying. It cannot be undone.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Empty Trash", (dialog, which) -> emptyTrashAsync()).show());
                LinearLayout.LayoutParams emptyLp = new LinearLayout.LayoutParams(-1, dp(47));
                emptyLp.topMargin = dp(10);
                content.addView(empty, emptyLp);
            }
            if (records.isEmpty()) {
                content.addView(panel("Trash is empty", "Files you move to in-app Trash will appear here with a Restore option."));
            } else {
                for (CleanerTrashStore.Record record : records) addTrashRecord(record);
            }
        } catch (Exception error) {
            status.setText("Trash unavailable");
            content.addView(panel("Could not read Trash", "Your original files are not changed. Check free storage and reopen this page."));
        }
        updateSelectionBar();
        animateContent();
    }

    private void addTrashRecord(CleanerTrashStore.Record record) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        card.setBackground(shape(SURFACE, 12));
        TextView name = text(record.name, 13, TEXT, true);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        card.addView(name);
        card.addView(text((record.directory ? "Empty folder" : humanBytes(record.size)) + " · " + record.mime,
                10, MUTED, false));
        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        TextView restore = button("Restore");
        restore.setOnClickListener(v -> { feedback(v); restoreTrashAsync(record); });
        actions.addView(restore, new LinearLayout.LayoutParams(0, dp(42), 1f));
        TextView remove = button("Delete forever");
        remove.setBackground(touchBackground(SURFACE, 12));
        remove.setTextColor(Color.rgb(243, 162, 124));
        remove.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Delete this Trash item forever?")
                .setMessage("The retained copy will be permanently deleted.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete forever", (dialog, which) -> deleteTrashAsync(record)).show());
        LinearLayout.LayoutParams removeLp = new LinearLayout.LayoutParams(0, dp(42), 1f);
        removeLp.leftMargin = dp(8);
        actions.addView(remove, removeLp);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(-1, -2);
        actionsLp.topMargin = dp(9);
        card.addView(actions, actionsLp);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
        cardLp.topMargin = dp(7);
        content.addView(card, cardLp);
    }

    private void restoreTrashAsync(CleanerTrashStore.Record record) {
        if (scanning) return;
        int generation = ++scanGeneration;
        scanning = true;
        status.setText("Restoring " + record.name + "…");
        scanProgress.setVisibility(View.VISIBLE);
        activeScanTask = worker.submit(() -> {
            String destination = null;
            Exception failure = null;
            try { destination = CleanerTrashStore.restore(this, record); }
            catch (Exception error) { failure = error; }
            final String where = destination;
            final Exception problem = failure;
            main.post(() -> {
                if (destroyed || generation != scanGeneration) return;
                scanning = false;
                activeScanTask = null;
                scanProgress.setVisibility(View.GONE);
                if (problem == null) toast("Restored to " + where + ".");
                else toast(problem.getMessage() == null ? "Could not restore this Trash item." : problem.getMessage());
                renderTrash();
            });
        });
    }

    private void deleteTrashAsync(CleanerTrashStore.Record record) {
        if (scanning) return;
        int generation = ++scanGeneration;
        scanning = true;
        status.setText("Deleting Trash item…");
        scanProgress.setVisibility(View.VISIBLE);
        activeScanTask = worker.submit(() -> {
            boolean removed = false;
            Exception failure = null;
            try { removed = CleanerTrashStore.removePermanently(this, record.id); }
            catch (Exception error) { failure = error; }
            final boolean result = removed;
            final Exception problem = failure;
            main.post(() -> {
                if (destroyed || generation != scanGeneration) return;
                scanning = false;
                activeScanTask = null;
                scanProgress.setVisibility(View.GONE);
                toast(problem != null ? "Trash item could not be removed." : result ? "Trash item permanently removed." : "Trash item could not be removed.");
                renderTrash();
            });
        });
    }

    private void emptyTrashAsync() {
        if (scanning) return;
        int generation = ++scanGeneration;
        scanning = true;
        status.setText("Emptying Trash…");
        scanProgress.setVisibility(View.VISIBLE);
        activeScanTask = worker.submit(() -> {
            int count = 0;
            Exception failure = null;
            try { count = CleanerTrashStore.empty(this); } catch (Exception error) { failure = error; }
            final int removed = count;
            final Exception problem = failure;
            main.post(() -> {
                if (destroyed || generation != scanGeneration) return;
                scanning = false;
                activeScanTask = null;
                scanProgress.setVisibility(View.GONE);
                toast(problem == null ? removed + " Trash items permanently removed." : "Some Trash items could not be removed.");
                renderTrash();
            });
        });
    }

    private void addResult(Entry entry) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.HORIZONTAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(10), dp(7), dp(8), dp(7));
        tile.setBackground(touchBackground(SURFACE, 14));
        ImageView preview = new ImageView(this);
        preview.setBackground(shape(Color.rgb(34, 40, 51), 11));
        String kind = previewKind(entry.title);
        int fallback = "video".equals(kind) ? R.drawable.ic_file_video :
                "audio".equals(kind) ? R.drawable.ic_file_audio : R.drawable.ic_file_document;
        // Avoid generating hundreds of thumbnails in a large folder at once.
        if (resultChecks.size() < MAX_INLINE_PREVIEWS)
            MediaPreviewCache.bind(this, preview, entry.uri, kind, entry.size, fallback);
        else {
            preview.setImageResource(fallback);
            preview.setPadding(dp(12), dp(12), dp(12), dp(12));
            preview.setColorFilter(GOLD);
        }
        tile.addView(preview, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.VERTICAL);
        TextView filename = text(entry.title, 12, TEXT, true);
        filename.setMaxLines(2);
        filename.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        meta.addView(filename);
        String sub = humanBytes(entry.size) + (entry.note.isEmpty() ? "" : " · " + entry.note);
        TextView subLabel = text(sub, 10, MUTED, false);
        subLabel.setMaxLines(2);
        subLabel.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(-1, -2);
        subParams.topMargin = dp(4);
        meta.addView(subLabel, subParams);
        LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(0, -2, 1f);
        metaParams.leftMargin = dp(10);
        tile.addView(meta, metaParams);
        CheckBox item = new CheckBox(this);
        item.setText("");
        item.setContentDescription("Select " + entry.title + " for review");
        item.setButtonTintList(ColorStateList.valueOf(GOLD));
        item.setEnabled(entry.writable);
        item.setMinWidth(dp(48));
        item.setMinHeight(dp(48));
        tile.addView(item, new LinearLayout.LayoutParams(dp(48), dp(48)));
        if (!entry.writable) {
            tile.setAlpha(.55f);
            subLabel.setText(sub + " · read-only");
        }
        tile.setOnClickListener(v -> { if (item.isEnabled()) item.setChecked(!item.isChecked()); });
        item.setOnCheckedChangeListener((button, checked) -> {
            if (syncingChecks) return;
            feedback(button);
            if (checked) selected.add(entry.key()); else selected.remove(entry.key());
            updateSelectionBar();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(7), 0, 0);
        content.addView(tile, lp);
        resultChecks.add(item);
    }

    private static String previewKind(String title) {
        String name = title == null ? "" : title.toLowerCase(Locale.ROOT);
        if (name.matches(".*\\.(mp4|m4v|mov|mkv|webm|3gp|avi)$")) return "video";
        if (name.matches(".*\\.(mp3|m4a|aac|flac|wav|ogg|opus)$")) return "audio";
        if (name.endsWith(".pdf")) return "pdf";
        if (name.endsWith(".epub")) return "epub";
        return "file";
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
        summary.setText(selected.size() + " of " + visible.size() + " selected  ·  " + humanBytes(size));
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
                    new AlertDialog.Builder(this).setTitle("Keep one file")
                            .setMessage("Leave one file unchecked in each duplicate group.")
                            .setPositiveButton("OK", null).show();
                    return;
                }
            }
        }
        long bytes = 0;
        for (Entry item : chosen) bytes += item.size;
        final boolean useAndroidTrash = isMediaMode() && Build.VERSION.SDK_INT >= 30;
        if (isMediaMode() && Build.VERSION.SDK_INT < 30) {
            new AlertDialog.Builder(this).setTitle("Use Android's file manager")
                    .setMessage("Media deletion from this screen needs Android 11 or newer. Older Android versions can use their Files app to remove selected media.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        // Structured review screen: files and risk are separate, not one large message.
        LinearLayout review = new LinearLayout(this);
        review.setOrientation(LinearLayout.VERTICAL);
        review.setPadding(dp(20), dp(8), dp(20), dp(4));
        LinearLayout totals = new LinearLayout(this);
        totals.setGravity(Gravity.CENTER_VERTICAL);
        totals.addView(reviewMetric("FILES", String.valueOf(chosen.size())),
                new LinearLayout.LayoutParams(0, dp(78), 1f));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(dp(9), dp(1));
        totals.addView(new View(this), gap);
        totals.addView(reviewMetric("SELECTED SIZE", humanBytes(bytes)),
                new LinearLayout.LayoutParams(0, dp(78), 1f));
        review.addView(totals);

        TextView operationHeading = text("WHAT HAPPENS NEXT", 10, MUTED, true);
        LinearLayout.LayoutParams operationLp = new LinearLayout.LayoutParams(-1, -2);
        operationLp.topMargin = dp(15);
        review.addView(operationHeading, operationLp);
        boolean useInAppTrash = !isMediaMode() && !isAppCacheMode();
        TextView operationText = text(useAndroidTrash ? "Move to Android Trash" :
                        (useInAppTrash ? "Move to in-app Trash · undo available" : "Clear selected app cache"), 14,
                (useAndroidTrash || useInAppTrash) ? GOLD : Color.rgb(243, 162, 124), true);
        operationText.setPadding(dp(12), dp(11), dp(12), dp(11));
        operationText.setBackground(shape(SURFACE, 11));
        LinearLayout.LayoutParams operationBox = new LinearLayout.LayoutParams(-1, -2);
        operationBox.topMargin = dp(6);
        review.addView(operationText, operationBox);

        TextView filesHeading = text("SELECTED FILES", 10, MUTED, true);
        LinearLayout.LayoutParams headingLp = new LinearLayout.LayoutParams(-1, -2);
        headingLp.topMargin = dp(15);
        headingLp.bottomMargin = dp(4);
        review.addView(filesHeading, headingLp);
        ScrollView selectedScroll = new ScrollView(this);
        selectedScroll.setFillViewport(false);
        LinearLayout fileList = new LinearLayout(this);
        fileList.setOrientation(LinearLayout.VERTICAL);
        for (int fileIndex = 0; fileIndex < Math.min(30, chosen.size()); fileIndex++) {
            Entry file = chosen.get(fileIndex);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(11), dp(9), dp(11), dp(9));
            row.setBackground(shape(SURFACE, 10));
            TextView dot = text("•", 18, GOLD, true);
            row.addView(dot, new LinearLayout.LayoutParams(dp(19), -2));
            LinearLayout labels = new LinearLayout(this);
            labels.setOrientation(LinearLayout.VERTICAL);
            TextView title = text(file.title, 12, TEXT, true);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            labels.addView(title);
            labels.addView(text(humanBytes(file.size), 10, MUTED, false));
            row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout.LayoutParams fileLp = new LinearLayout.LayoutParams(-1, -2);
            fileLp.topMargin = dp(5);
            fileList.addView(row, fileLp);
        }
        if (chosen.size() > 30) {
            TextView more = text("+ " + (chosen.size() - 30) + " more selected files", 11, MUTED, true);
            more.setPadding(dp(10), dp(9), dp(10), dp(9));
            fileList.addView(more);
        }
        selectedScroll.addView(fileList);
        review.addView(selectedScroll, new LinearLayout.LayoutParams(-1, dp(165)));
        String warning = useAndroidTrash ?
                "Android will request approval. Where supported, recover items later from your Files or Gallery Trash." :
                (useInAppTrash ? "A recoverable copy is saved before the original is removed. This requires enough free space and Trash copies keep using storage until restored or emptied." :
                "Selected files are app-generated cache and will be permanently cleared. These files may not be recoverable. The app may recreate them later.");
        TextView note = text(warning, 11, MUTED, false);
        note.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(-1, -2);
        noteLp.topMargin = dp(12);
        noteLp.bottomMargin = dp(5);
        review.addView(note, noteLp);
        new AlertDialog.Builder(this).setTitle("Review " + chosen.size() + " files")
                .setView(review)
                .setNegativeButton("Cancel", null)
                .setPositiveButton(useAndroidTrash ? "Continue to Android" :
                        (useInAppTrash ? "Move to Trash" : "Clear cache"), (d, w) -> {
                    if (useAndroidTrash) requestMediaTrash(chosen);
                    else deleteChosenFolderFiles(chosen);
                }).show();
    }

    private LinearLayout reviewMetric(String label, String value) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setGravity(Gravity.CENTER_VERTICAL);
        block.setPadding(dp(13), dp(9), dp(12), dp(9));
        block.setBackground(shape(SURFACE, 12));
        block.addView(text(label, 9, MUTED, true));
        TextView figure = text(value, 19, GOLD, true);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
        fp.topMargin = dp(3);
        block.addView(figure, fp);
        return block;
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
        cancelActiveScan();
        final int generation = ++scanGeneration;
        final Uri approvedFolder = folderUri;
        final ArrayList<Uri> approvedPicked = new ArrayList<>(pickedUris);
        final boolean clearCache = isAppCacheMode();
        scanning = true;
        status.setText(clearCache ? "Clearing selected cache…" : "Saving undo copies and moving selected files to Trash…");
        scanProgress.setVisibility(View.VISIBLE);
        updateSelectionBar();
        activeScanTask = worker.submit(() -> {
            int movedToTrash = 0;
            int clearedCache = 0;
            int changed = 0;
            int failed = 0;
            for (Entry item : chosen) {
                if (Thread.currentThread().isInterrupted()) break;
                if (item.mediaStore || !item.writable) { failed++; continue; }
                CleanerTrashStore.Record backup = null;
                try {
                    if (item.appCache) {
                        File file = item.uri == null || item.uri.getPath() == null ? null : new File(item.uri.getPath());
                        if (!isInsideAppCache(file) || !file.isFile() || !file.canWrite()) { changed++; continue; }
                        if (file.length() != item.size) { changed++; continue; }
                        if (file.delete()) clearedCache++;
                        else failed++;
                        continue;
                    }
                    if (item.downloadId >= 0) {
                        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                        if (item.duplicateDigest != null && !item.duplicateDigest.equals(contentDigest(item.uri))) {
                            changed++; continue;
                        }
                        long currentSize = manager == null ? 0 : queryDownloadedSize(manager, item.downloadId);
                        if (item.size > 0 && currentSize > 0 && currentSize != item.size) { changed++; continue; }
                        if (manager == null) { failed++; continue; }
                        InputStream input = getContentResolver().openInputStream(item.uri);
                        backup = CleanerTrashStore.archive(this, item.title, item.mimeType, item.size,
                                null, null, false, input);
                        if (manager.remove(item.downloadId) > 0) {
                            DownloadStore.remove(this, item.downloadId);
                            movedToTrash++;
                        } else {
                            CleanerTrashStore.removePermanently(this, backup.id);
                            failed++;
                        }
                    } else {
                        if ((approvedFolder == null || !approvedFolder.equals(folderUri))
                                && !approvedPicked.contains(item.uri)) { changed++; continue; }
                        if (item.directory) {
                            if (item.trashTreeUri == null || item.trashParentDocumentId == null
                                    || !isDocumentFolderEmpty(item.trashTreeUri, item.uri)) { changed++; continue; }
                            backup = CleanerTrashStore.archive(this, item.title,
                                    DocumentsContract.Document.MIME_TYPE_DIR, 0L,
                                    item.trashTreeUri, item.trashParentDocumentId, true, null);
                            boolean deleted = DocumentsContract.deleteDocument(getContentResolver(), item.uri);
                            if (deleted) movedToTrash++;
                            else { CleanerTrashStore.removePermanently(this, backup.id); failed++; }
                        } else {
                            DocumentFile current = DocumentFile.fromSingleUri(this, item.uri);
                            if (current == null || !current.exists() || !current.isFile() || !current.canWrite()) {
                                changed++; continue;
                            }
                            long actualSize = current.length();
                            if (item.sizeKnown && actualSize != item.size) { changed++; continue; }
                            if ((!item.sizeKnown && item.duplicateDigest == null)
                                    || (item.duplicateDigest != null && !item.duplicateDigest.equals(contentDigest(item.uri)))) {
                                changed++; continue;
                            }
                            InputStream input = getContentResolver().openInputStream(item.uri);
                            backup = CleanerTrashStore.archive(this, item.title, item.mimeType, actualSize,
                                    item.trashTreeUri, item.trashParentDocumentId, false, input);
                            boolean deleted = DocumentsContract.deleteDocument(getContentResolver(), item.uri);
                            if (deleted) movedToTrash++;
                            else { CleanerTrashStore.removePermanently(this, backup.id); failed++; }
                        }
                    }
                } catch (Exception error) {
                    if (backup != null) {
                        try { CleanerTrashStore.removePermanently(this, backup.id); } catch (Exception ignored) { }
                    }
                    failed++;
                }
            }
            final int trashed = movedToTrash;
            final int cacheCleared = clearedCache;
            final int skipped = changed;
            final int errors = failed;
            main.post(() -> {
                if (destroyed || generation != scanGeneration) return;
                scanning = false;
                activeScanTask = null;
                scanProgress.setVisibility(View.GONE);
                selected.clear();
                String message = clearCache
                        ? cacheCleared + " cache files cleared."
                        : trashed + " files moved to in-app Trash.";
                if (skipped > 0) message += " " + skipped + " changed or inaccessible files were kept.";
                if (errors > 0) message += " " + errors + " files could not be moved.";
                toast(message);
                if (clearCache) startScan(null); else startScan(folderUri);
            });
        });
    }

    private boolean isInsideAppCache(File file) {
        if (file == null) return false;
        try {
            String target = file.getCanonicalPath();
            File internal = getCacheDir();
            if (internal != null) {
                String root = internal.getCanonicalPath();
                if (target.startsWith(root + File.separator)) return true;
            }
            File external = getExternalCacheDir();
            if (external != null) {
                String root = external.getCanonicalPath();
                if (target.startsWith(root + File.separator)) return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    private boolean isDocumentFolderEmpty(Uri tree, Uri documentUri) {
        try {
            String id = DocumentsContract.getDocumentId(documentUri);
            Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id);
            try (Cursor cursor = getContentResolver().query(childrenUri,
                    new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID}, null, null, null)) {
                return cursor != null && !cursor.moveToFirst();
            }
        } catch (Exception error) { return false; }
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
        main.removeCallbacks(scanTicker);
        if (activeScanTask != null) activeScanTask.cancel(true);
        worker.shutdownNow();
        super.onDestroy();
    }
}
