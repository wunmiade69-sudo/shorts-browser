package com.shorts.downloader;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.documentfile.provider.DocumentFile;

import java.util.ArrayList;
import java.util.Locale;

/** Local-first media and document library. Uses MediaStore and the Android file picker,
 * not broad all-files access permission. */
public class LibraryActivity extends Activity {
    private static final String PREFS = "shorts_browser";
    private static final String KEY_TREE = "library_tree_uri";
    private static final String KEY_PDFS = "recent_pdf_previews";
    private static final int PICK_FILE = 101;
    private static final int PICK_PDF = 102;
    private static final int PICK_BOOK = 103;
    private static final int PICK_TREE = 104;
    private static final int REQ_MEDIA = 105;
    private static final int REQ_LEGACY_STORAGE = 106;

    private final int bg = Color.rgb(15, 17, 21);
    private final int card = Color.rgb(23, 27, 34);
    private final int card2 = Color.rgb(34, 40, 51);
    private final int line = Color.rgb(48, 54, 68);
    private final int ink = Color.rgb(245, 247, 250);
    private final int muted = Color.rgb(167, 176, 188);
    private final int gold = Color.rgb(212, 168, 79);
    private LinearLayout root;
    private LinearLayout content;
    private HorizontalScrollView libraryTabs;
    private String section = "all";
    private DocumentFile currentFolder;
    private final ArrayList<DocumentFile> folderStack = new ArrayList<>();
    private EditText fileSearch;
    private ImageButton searchButton;
    private LinearLayout searchRow;
    private boolean searchVisible;
    private LinearLayout miniPlayer;
    private TextView miniTitle;
    private android.widget.ImageView miniCover;
    private String miniCoverUri = "";
    private TextView miniToggle;
    private TextView screenTitle;
    private TextView screenSubtitle;
    private TextView openFileButton;
    private String downloadsFilter = "all";
    private TextView downloadsEmptyMessage;
    private final ArrayList<DownloadCardState> downloadCards = new ArrayList<>();
    private boolean downloadTickerEnabled;
    private final Runnable downloadTicker = new Runnable() {
        @Override public void run() {
            if (!downloadTickerEnabled) return;
            if ("downloads".equals(section)) refreshDownloadCards();
            miniHandler.postDelayed(this, 1500);
        }
    };
    private boolean miniRunning;
    private final Handler miniHandler = new Handler(Looper.getMainLooper());
    private final Runnable miniTicker = new Runnable() {
        @Override public void run() {
            if (!miniRunning) return;
            refreshMiniPlayer();
            miniHandler.postDelayed(this, 1000);
        }
    };
    private int pendingPicker = PICK_FILE;
    private final ArrayList<MediaRow> visibleMusic = new ArrayList<>();
    private final ArrayList<MediaRow> visibleVideos = new ArrayList<>();
    private final ArrayList<TextView> sectionTabs = new ArrayList<>();
    private final ArrayList<String> sectionKeys = new ArrayList<>();

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        section = getIntent().getStringExtra("section");
        if (section == null || section.trim().isEmpty()) section = "all";
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        buildShell();
        render();
        if ("videos".equals(section) || "music".equals(section)) requestMediaPermission("videos".equals(section) ? "video" : "audio");
    }

    private void buildShell() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);
        root.setPadding(dp(16), dp(10), dp(16), dp(10));
        setContentView(root);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, dp(4), 0, dp(12));
        TextView back = text("‹", 30, ink, true);
        back.setGravity(Gravity.CENTER);
        header.addView(back, new LinearLayout.LayoutParams(dp(42), dp(42)));
        back.setOnClickListener(v -> handleBack());
        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("Your library", 20, ink, true);
        screenTitle = title;
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView subtitle = text("Files saved on this phone", 11, muted, false);
        screenSubtitle = subtitle;
        subtitle.setSingleLine(true);
        subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleBox.addView(title); titleBox.addView(subtitle);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleParams.setMargins(dp(5), 0, 0, 0); header.addView(titleBox, titleParams);
        TextView open = text("Open file", 12, ink, true);
        open.setGravity(Gravity.CENTER);
        open.setPadding(dp(10), 0, dp(10), 0);
        open.setBackground(round(card2, line, 11));
        // Search is an icon in the top bar instead of a permanent tall input.
        searchButton = new ImageButton(this);
        searchButton.setImageResource(R.drawable.ic_nav_search);
        searchButton.setColorFilter(gold);
        searchButton.setBackground(round(card2, line, 11));
        searchButton.setPadding(dp(10), dp(10), dp(10), dp(10));
        searchButton.setContentDescription("Search files");
        searchButton.setOnClickListener(v -> toggleFileSearch());
        LinearLayout.LayoutParams searchButtonLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        searchButtonLp.rightMargin = dp(8);
        header.addView(searchButton, searchButtonLp);
        header.addView(open, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)));
        open.setOnClickListener(v -> {
            if ("downloads".equals(section)) { section = "all"; downloadsFilter = "all"; render(); }
            else pickAnyFile();
        });
        openFileButton = open;
        root.addView(header);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        tabs.setPadding(0, 0, 0, dp(10));
        String[][] items = {{"all", "All"}, {"videos", "Videos"}, {"music", "Music"}, {"documents", "PDFs & books"}, {"cleaner", "Cleaner"}};
        for (String[] item : items) {
            TextView tab = text(item[1], 11, section.equals(item[0]) ? Color.rgb(23, 27, 34) : muted, section.equals(item[0]));
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(dp(11), dp(10), dp(11), dp(10));
            tab.setBackground(round(section.equals(item[0]) ? gold : card2, section.equals(item[0]) ? gold : line, 12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38));
            lp.setMargins(0, 0, dp(6), 0);
            tabs.addView(tab, lp);
            sectionTabs.add(tab); sectionKeys.add(item[0]);
            tab.setOnClickListener(v -> { v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); section = item[0]; currentFolder = null; folderStack.clear(); render(); updateSectionTabs(); });
        }
        HorizontalScrollView tabScroll = new HorizontalScrollView(this);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabScroll.setFillViewport(false);
        tabScroll.addView(tabs);
        libraryTabs = tabScroll;
        root.addView(tabScroll, new LinearLayout.LayoutParams(-1, dp(49)));

        fileSearch = new EditText(this);
        fileSearch.setSingleLine(true);
        fileSearch.setTextSize(13);
        fileSearch.setTextColor(ink);
        fileSearch.setHintTextColor(muted);
        fileSearch.setHint("Search filenames");
        fileSearch.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        fileSearch.setPadding(dp(13), 0, dp(13), 0);
        fileSearch.setBackground(round(card2, line, 13));
        searchRow = new LinearLayout(this);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.addView(fileSearch, new LinearLayout.LayoutParams(0, dp(42), 1f));
        TextView clearSearch = text("×", 25, ink, true);
        clearSearch.setGravity(Gravity.CENTER);
        clearSearch.setContentDescription("Clear and close search");
        clearSearch.setOnClickListener(v -> closeFileSearch());
        searchRow.addView(clearSearch, new LinearLayout.LayoutParams(dp(44), dp(44)));
        searchRow.setVisibility(View.GONE);
        root.addView(searchRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        fileSearch.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { renderItemsOnly(); }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(12), 0, dp(20));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        miniPlayer = new LinearLayout(this);
        miniPlayer.setGravity(Gravity.CENTER_VERTICAL);
        miniPlayer.setPadding(dp(11), dp(8), dp(11), dp(8));
        miniPlayer.setBackground(round(card2, line, 14));
        miniCover = previewView(40);
        miniPlayer.addView(miniCover, new LinearLayout.LayoutParams(dp(40), dp(40)));
        miniTitle = text("Music", 13, ink, true);
        miniTitle.setSingleLine(true);
        miniTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        miniTitle.setOnClickListener(v -> openCurrentMusic());
        LinearLayout.LayoutParams miniTitleParams = new LinearLayout.LayoutParams(0, dp(40), 1f);
        miniTitleParams.leftMargin = dp(9);
        miniPlayer.addView(miniTitle, miniTitleParams);
        TextView miniPrevious = text("|‹", 21, ink, true);
        miniPrevious.setGravity(Gravity.CENTER);
        miniPrevious.setContentDescription("Previous track");
        miniPrevious.setOnClickListener(v -> sendMiniAction(MusicPlaybackService.ACTION_PREVIOUS));
        miniPlayer.addView(miniPrevious, new LinearLayout.LayoutParams(dp(42), dp(46)));
        miniToggle = text("▶", 22, gold, true);
        miniToggle.setGravity(Gravity.CENTER);
        miniToggle.setContentDescription("Play or pause music");
        miniToggle.setOnClickListener(v -> sendMiniAction(MusicPlaybackService.ACTION_TOGGLE));
        miniPlayer.addView(miniToggle, new LinearLayout.LayoutParams(dp(46), dp(46)));
        TextView miniNext = text("›|", 22, ink, true);
        miniNext.setGravity(Gravity.CENTER);
        miniNext.setContentDescription("Next track");
        miniNext.setOnClickListener(v -> sendMiniAction(MusicPlaybackService.ACTION_NEXT));
        miniPlayer.addView(miniNext, new LinearLayout.LayoutParams(dp(46), dp(46)));
        TextView miniClose = text("×", 25, ink, true);
        miniClose.setGravity(Gravity.CENTER);
        miniClose.setContentDescription("Stop music and close mini-player");
        miniClose.setOnClickListener(v -> stopMiniPlayback());
        miniPlayer.addView(miniClose, new LinearLayout.LayoutParams(dp(46), dp(46)));
        miniPlayer.setVisibility(View.GONE);
        root.addView(miniPlayer, new LinearLayout.LayoutParams(-1, dp(62)));
    }

    @Override protected void onResume() {
        super.onResume();
        miniRunning = true;
        miniHandler.removeCallbacks(miniTicker);
        miniHandler.post(miniTicker);
        downloadTickerEnabled = true;
        miniHandler.removeCallbacks(downloadTicker);
        miniHandler.post(downloadTicker);
    }
    @Override protected void onPause() {
        miniRunning = false;
        miniHandler.removeCallbacks(miniTicker);
        downloadTickerEnabled = false;
        miniHandler.removeCallbacks(downloadTicker);
        super.onPause();
    }
    private void refreshMiniPlayer() {
        if (miniPlayer == null) return;
        MusicPlaybackService.Snapshot state = MusicPlaybackService.snapshot();
        boolean active = state != null && !state.titles.isEmpty();
        miniPlayer.setVisibility(active && !"downloads".equals(section) ? View.VISIBLE : View.GONE);
        if (!active) return;
        int index = Math.max(0, Math.min(state.index, state.titles.size() - 1));
        miniTitle.setText(state.titles.get(index));
        if (index < state.uris.size()) {
            String coverUri = state.uris.get(index);
            if (!coverUri.equals(miniCoverUri)) {
                miniCoverUri = coverUri;
                MediaPreviewCache.bind(this, miniCover, Uri.parse(coverUri), "audio", 0, R.drawable.ic_file_audio);
            }
        }
        miniToggle.setText(state.playing ? "Ⅱ" : "▶");
        miniToggle.setContentDescription(state.playing ? "Pause music" : "Play music");
    }
    private void sendMiniAction(String action) {
        try {
            startService(new Intent(this, MusicPlaybackService.class).setAction(action));
            refreshMiniPlayer();
        } catch (Exception ignored) { toast("Music player is unavailable."); }
    }
    private void stopMiniPlayback() {
        // Stop the actual playback service; hiding the card alone would leave audio playing.
        stopService(new Intent(this, MusicPlaybackService.class));
        miniPlayer.setVisibility(View.GONE);
        miniCoverUri = "";
        miniHandler.postDelayed(this::refreshMiniPlayer, 250);
    }

    private void openCurrentMusic() {
        MusicPlaybackService.Snapshot state = MusicPlaybackService.snapshot();
        if (state == null) return;
        startActivity(new Intent(this, MusicPlayerActivity.class));
    }

    private boolean searchAvailable() {
        return !("documents".equals(section) || "cleaner".equals(section)) || currentFolder != null;
    }

    private void toggleFileSearch() {
        if (searchVisible) { closeFileSearch(); return; }
        if (!searchAvailable()) return;
        searchVisible = true;
        searchRow.setVisibility(View.VISIBLE);
        searchButton.setContentDescription("Close file search");
        fileSearch.requestFocus();
        android.view.inputmethod.InputMethodManager keyboard =
                (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.showSoftInput(fileSearch, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
    }

    private void closeFileSearch() {
        if (fileSearch == null) return;
        searchVisible = false;
        fileSearch.setText("");
        fileSearch.clearFocus();
        searchRow.setVisibility(View.GONE);
        if (searchButton != null) searchButton.setContentDescription("Search files");
        android.view.inputmethod.InputMethodManager keyboard =
                (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(fileSearch.getWindowToken(), 0);
    }

    private void updateSectionTabs() {
        for (int i = 0; i < sectionTabs.size(); i++) {
            boolean active = section.equals(sectionKeys.get(i));
            TextView tab = sectionTabs.get(i);
            tab.setTextColor(active ? Color.rgb(23, 27, 34) : muted);
            tab.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
            tab.setBackground(round(active ? gold : card2, active ? gold : line, 12));
            tab.setSelected(active);
        }
    }

    private void render() {
        updateSectionTabs();
        if (screenTitle != null) screenTitle.setText("downloads".equals(section) ? "Downloads" : "Your library");
        if (screenSubtitle != null) screenSubtitle.setText("downloads".equals(section) ? "Files saved with Shorts Browser" : "Files saved on this phone");
        if (libraryTabs != null) libraryTabs.setVisibility("downloads".equals(section) ? View.GONE : View.VISIBLE);
        if (searchButton != null) searchButton.setVisibility("downloads".equals(section) ? View.GONE : View.VISIBLE);
        if (openFileButton != null) {
            openFileButton.setVisibility(View.VISIBLE);
            openFileButton.setText("downloads".equals(section) ? "Library" : "Open file");
            openFileButton.setContentDescription("downloads".equals(section) ? "Back to media library" : "Choose a file on this phone");
        }
        refreshMiniPlayer();
        downloadCards.clear();
        downloadsEmptyMessage = null;
        if (fileSearch != null) {
            if (!searchAvailable()) closeFileSearch();
            else if (fileSearch.getText().length() > 0) fileSearch.setText("");
            if (searchButton != null) searchButton.setVisibility(searchAvailable() ? View.VISIBLE : View.GONE);
        }
        content.removeAllViews();
        if (currentFolder != null) {
            renderFolder(currentFolder);
            return;
        }
        switch (section) {
            case "videos": renderMedia(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "video"); break;
            case "music": renderMedia(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "audio"); break;
            case "documents": renderDocuments(); break;
            case "downloads": renderDownloads(); break;
            case "cleaner": renderCleaner(); break;
            default: renderAll(); break;
        }
    }

    private void renderItemsOnly() {
        if (content == null) return;
        downloadCards.clear();
        downloadsEmptyMessage = null;
        // Replace the existing list before filtering. Otherwise each keystroke appends
        // another copy of the same cards, creating duplicate rows and actions.
        content.removeAllViews();
        if (currentFolder != null) renderFolder(currentFolder);
        else if ("videos".equals(section)) renderMedia(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "video");
        else if ("music".equals(section)) renderMedia(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "audio");
        else if ("downloads".equals(section)) renderDownloads();
        else if ("cleaner".equals(section)) renderCleaner();
        else if ("documents".equals(section)) renderDocuments();
        else renderAll();
    }

    private void renderAll() {
        String search = fileSearch == null ? "" : fileSearch.getText().toString().trim();
        if (search.isEmpty() && hasMediaPermission("video")) {
            ArrayList<PlaybackHistory.Item> recent = PlaybackHistory.list(this);
            if (!recent.isEmpty()) {
                addSmallNote("Continue watching");
                for (int i = 0; i < Math.min(3, recent.size()); i++) {
                    PlaybackHistory.Item item = recent.get(i);
                    addPreviewAction(item.uri, "video", item.position, item.name,
                            formatDuration(item.position) + " of " + formatDuration(item.duration), () -> {
                        Intent player = new Intent(this, VideoPlayerActivity.class);
                        player.setData(item.uri);
                        player.putExtra("displayName", item.name);
                        player.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(player);
                    });
                }
            }
        }
        if (!search.isEmpty()) {
            addHero("Files matching “" + search + "”", "Search covers media you have allowed Shorts Browser to read. For PDFs and books, choose the folder that contains them.");
            int found = 0;
            if (hasMediaPermission("video")) {
                ArrayList<MediaRow> videos = queryMedia(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "video", search);
                for (MediaRow row : videos) { addMediaRow(row, "video"); found++; }
            }
            if (hasMediaPermission("audio")) {
                ArrayList<MediaRow> audio = queryMedia(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "audio", search);
                visibleMusic.clear(); visibleMusic.addAll(audio);
                for (MediaRow row : audio) { addMediaRow(row, "audio"); found++; }
            }
            if (found == 0) addSmallNote("No matching media was found. Open a folder or use Open any file to find a document.");
            addSecondary("Browse folders", this::pickFolder);
            return;
        }
        addHero("Your files", "Browse local media, documents, and protected files in one place.");
        addAction("♢", "Private Vault", "Encrypted files · password and fingerprint",
                () -> startActivity(new Intent(this, VaultActivity.class)));
        addPrimary("Browse a folder", this::pickFolder);
        boolean hasRecentMedia = false;
        if (hasMediaPermission("video")) {
            ArrayList<MediaRow> videos = queryMedia(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "video", "");
            if (!videos.isEmpty()) {
                addSmallNote("Recently added videos");
                for (int i = 0; i < Math.min(3, videos.size()); i++) addMediaRow(videos.get(i), "video");
                hasRecentMedia = true;
            }
        }
        if (hasMediaPermission("audio")) {
            ArrayList<MediaRow> audio = queryMedia(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "audio", "");
            visibleMusic.clear(); visibleMusic.addAll(audio);
            if (!audio.isEmpty()) {
                addSmallNote("Recently added music");
                for (int i = 0; i < Math.min(3, audio.size()); i++) addMediaRow(audio.get(i), "audio");
                hasRecentMedia = true;
            }
        }
        if (!hasRecentMedia) addSmallNote("No recent media yet. Use the tabs or choose a folder.");
    }

    private void renderDocuments() {
        addHero("Read and open documents", "Choose a PDF or book on your phone. EPUB and plain-text novels open in the built-in reader.");
        addAction("PDF", "Open a PDF", "Study notes, manuals and documents", this::pickPdf);
        addAction("Aa", "Read a novel or ebook", "EPUB and TXT books", this::pickBook);
        addRecentDocuments();
        showSelectedFolderHint();
        addSmallNote("Word documents, spreadsheets and file types without a built-in viewer can open in another compatible app if one is installed.");
    }

    private void renderCleaner() {
        addHero("Storage Cleaner", "One place to review duplicate videos, music, ZIP archives, files and potential junk. Nothing is deleted automatically.");
        addPrimary("Open Storage Cleaner", () -> startActivity(new Intent(this, StorageCleanerActivity.class)));
        addSmallNote("Duplicates are verified by file content. Files can only be reviewed where Android grants access. Removal always requires confirmation.");
    }

    /** This screen is app download history only, never a scan of general phone media. */
    private void renderDownloads() {
        addHero("Your downloads", "Only files saved through Shorts Browser appear here. Open a completed file directly below.");
        if (DownloadPolicy.lowSpace(this)) addSmallNote("Storage is low. Free some space before saving large files.");
        LinearLayout filters = new LinearLayout(this);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        String[] filterNames = {"All", "Active", "Completed", "Failed"};
        for (String name : filterNames) {
            final String key = name.toLowerCase(Locale.ROOT);
            TextView chip = text(name, 11, downloadsFilter.equals(key) ? bg : ink, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(6), 0, dp(6), 0);
            chip.setBackground(round(downloadsFilter.equals(key) ? gold : card2,
                    downloadsFilter.equals(key) ? gold : line, 12));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(39), 1f);
            params.setMargins(0, 0, dp(4), 0);
            filters.addView(chip, params);
            chip.setOnClickListener(v -> { downloadsFilter = key; render(); });
        }
        content.addView(filters);
        LinearLayout tools = new LinearLayout(this);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        TextView hint = text("New downloads appear automatically", 11, muted, false);
        tools.addView(hint, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView refresh = text("↻  Refresh", 12, gold, true);
        refresh.setGravity(Gravity.CENTER);
        refresh.setContentDescription("Refresh download status");
        refresh.setBackground(round(card2, line, 11));
        refresh.setOnClickListener(v -> { v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); renderItemsOnly(); });
        tools.addView(refresh, new LinearLayout.LayoutParams(dp(97), dp(38)));
        LinearLayout.LayoutParams toolsParams = new LinearLayout.LayoutParams(-1, dp(51));
        toolsParams.setMargins(0, dp(4), 0, dp(5));
        content.addView(tools, toolsParams);
        ArrayList<DownloadStore.Item> saved = DownloadStore.list(this);
        String search = fileSearch == null ? "" : fileSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        if (saved.isEmpty()) {
            addSmallNote("No downloads yet. Open a website and tap its download button, or use Download from link.");
            return;
        }
        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        for (DownloadStore.Item item : saved) {
            if (!search.isEmpty() && !item.title.toLowerCase(Locale.ROOT).contains(search)) continue;
            addTrackedDownload(manager, item);
        }
        downloadsEmptyMessage = text("No downloads match this filter.", 12, muted, false);
        downloadsEmptyMessage.setPadding(dp(6), dp(12), dp(6), dp(12));
        content.addView(downloadsEmptyMessage);
        refreshDownloadCards();
        addSmallNote("Only Shorts Browser downloads appear here. Other phone videos, music, PDFs and ZIPs remain in their library tabs.");
    }

    private static final class DownloadCardState {
        final DownloadStore.Item item;
        final LinearLayout card;
        final TextView stateLabel, amountLabel, percentLabel, speedLabel;
        final android.widget.ImageView icon;
        final android.widget.ProgressBar bar;
        final TextView openButton, kindLabel;
        DownloadFileType.Kind detectedKind;
        boolean previewRequested;
        int state = -1;
        String detail = "Checking download";
        long bytes = 0;
        long lastBytes = -1;
        long lastSampleTime = 0;
        DownloadCardState(DownloadStore.Item item, LinearLayout card, android.widget.ImageView icon, TextView stateLabel,
                          TextView amountLabel, TextView percentLabel, TextView speedLabel,
                          android.widget.ProgressBar bar, TextView openButton, TextView kindLabel) {
            this.item = item; this.card = card; this.icon = icon; this.stateLabel = stateLabel;
            this.amountLabel = amountLabel; this.percentLabel = percentLabel;
            this.speedLabel = speedLabel; this.bar = bar; this.openButton = openButton; this.kindLabel = kindLabel;
        }
    }

    private void addTrackedDownload(DownloadManager manager, DownloadStore.Item item) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(13), dp(13), dp(13), dp(13));
        tile.setBackground(round(card, line, 16));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.ImageView fileIcon = previewView(56);
        fileIcon.setImageResource(R.drawable.ic_nav_download);
        head.addView(fileIcon, new LinearLayout.LayoutParams(dp(56), dp(56)));
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(item.title, 13, ink, true);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        labels.addView(name);
        TextView stateLabel = text("Checking download", 11, muted, false);
        labels.addView(stateLabel);
        TextView kindLabel = text("FILE · Checking type", 10, gold, true);
        kindLabel.setPadding(0, dp(4), 0, 0);
        labels.addView(kindLabel);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(0, -2, 1f);
        labelParams.setMargins(dp(10), 0, dp(6), 0);
        head.addView(labels, labelParams);
        TextView percent = text("", 12, gold, true);
        head.addView(percent);
        tile.addView(head);
        android.widget.ProgressBar bar = new android.widget.ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(gold));
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(line));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, dp(7));
        barParams.setMargins(0, dp(13), 0, dp(6));
        tile.addView(bar, barParams);
        LinearLayout bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        TextView amount = text("0 B / Checking size", 12, ink, true);
        bottom.addView(amount, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView speed = text("", 11, muted, false);
        bottom.addView(speed);
        tile.addView(bottom);
        // A real visible action, not a hidden "tap card" menu.
        TextView open = text("Open file  ↗", 12, bg, true);
        open.setGravity(Gravity.CENTER);
        open.setBackground(round(gold, gold, 12));
        LinearLayout.LayoutParams openParams = new LinearLayout.LayoutParams(-1, dp(40));
        openParams.topMargin = dp(11);
        tile.addView(open, openParams);
        open.setVisibility(View.GONE);
        DownloadCardState model = new DownloadCardState(item, tile, fileIcon, stateLabel, amount, percent, speed, bar, open, kindLabel);
        open.setContentDescription("Open downloaded file " + item.title);
        open.setOnClickListener(v -> openCompletedDownload(manager, item));
        downloadCards.add(model);
        tile.setContentDescription(item.title + ". Download status and options.");
        tile.setClickable(true);
        tile.setFocusable(true);
        tile.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            showDownloadActions(manager, item, model.state, model.detail);
        });
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
        rowParams.setMargins(0, 0, 0, dp(9));
        content.addView(tile, rowParams);
    }

    /** Batch-query tracked IDs and update existing widgets without resetting scrolling or search. */
    private void refreshDownloadCards() {
        if (!"downloads".equals(section) || downloadCards.isEmpty()) return;
        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        if (manager == null) return;
        long[] ids = new long[downloadCards.size()];
        java.util.HashMap<Long, DownloadCardState> rows = new java.util.HashMap<>();
        for (int i = 0; i < downloadCards.size(); i++) {
            DownloadCardState row = downloadCards.get(i);
            ids[i] = row.item.id;
            rows.put(row.item.id, row);
            row.state = -1;
        }
        long now = android.os.SystemClock.elapsedRealtime();
        DownloadManager.Query query = new DownloadManager.Query().setFilterById(ids);
        try (Cursor cursor = manager.query(query)) {
            if (cursor != null) {
                int idCol = cursor.getColumnIndex(DownloadManager.COLUMN_ID);
                int stateCol = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS);
                int downloadedCol = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR);
                int totalCol = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES);
                int reasonCol = cursor.getColumnIndex(DownloadManager.COLUMN_REASON);
                while (cursor.moveToNext()) {
                    if (idCol < 0) break;
                    DownloadCardState row = rows.get(cursor.getLong(idCol));
                    if (row == null) continue;
                    int state = stateCol < 0 ? -1 : cursor.getInt(stateCol);
                    long bytes = downloadedCol < 0 ? 0L : Math.max(0L, cursor.getLong(downloadedCol));
                    long total = totalCol < 0 ? -1L : cursor.getLong(totalCol);
                    int reason = reasonCol < 0 ? 0 : cursor.getInt(reasonCol);
                    updateDownloadCard(row, state, bytes, total, reason, now);
                }
            }
        } catch (Exception ignored) { /* Entry may have been removed by Android. */ }
        for (DownloadCardState row : downloadCards) {
            if (row.state == -1) updateDownloadCard(row, -1, 0L, -1L, 0, now);
        }
        if (downloadsEmptyMessage != null) {
            boolean anyVisible = false;
            for (DownloadCardState row : downloadCards) {
                if (row.card.getVisibility() == View.VISIBLE) { anyVisible = true; break; }
            }
            downloadsEmptyMessage.setVisibility(anyVisible ? View.GONE : View.VISIBLE);
        }
    }

    private void updateDownloadCard(DownloadCardState row, int state, long bytes, long total, int reason, long now) {
        String detail;
        if (state == DownloadManager.STATUS_SUCCESSFUL) detail = "Completed · Ready to open";
        else if (state == DownloadManager.STATUS_FAILED) detail = downloadFailureReason(reason);
        else if (state == DownloadManager.STATUS_RUNNING) detail = "Downloading";
        else if (state == DownloadManager.STATUS_PAUSED) detail = pausedDownloadReason(reason);
        else if (state == DownloadManager.STATUS_PENDING) detail = "Waiting to start";
        else detail = "Not found · download may have been removed";
        int progress = DownloadProgress.percent(bytes, total);
        if (state == DownloadManager.STATUS_SUCCESSFUL) progress = 100;
        row.state = state;
        row.detail = detail;
        row.stateLabel.setText(detail);
        row.openButton.setVisibility(state == DownloadManager.STATUS_SUCCESSFUL ? View.VISIBLE : View.GONE);
        if (state == DownloadManager.STATUS_SUCCESSFUL && row.detectedKind == null) {
            row.detectedKind = detectDownloadedType(row.item);
        }
        DownloadFileType.Kind fileKind = row.detectedKind != null ? row.detectedKind
                : DownloadFileType.fromMetadata(row.item.mime, row.item.title);
        row.kindLabel.setText(fileKind.label);
        int fallback = fileKind.mime.startsWith("video/") ? R.drawable.ic_file_video
                : fileKind.mime.startsWith("audio/") ? R.drawable.ic_file_audio
                : fileKind.mime.equals("application/pdf") || fileKind.mime.equals("application/epub+zip")
                    ? R.drawable.ic_file_document
                : R.drawable.ic_nav_download;
        if (state == DownloadManager.STATUS_SUCCESSFUL && !row.previewRequested) {
            row.previewRequested = true;
            try {
                DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                Uri savedUri = manager == null ? null : manager.getUriForDownloadedFile(row.item.id);
                MediaPreviewCache.bind(this, row.icon, savedUri, fileKind.mime,
                        total > 0 ? total : bytes, fallback);
            } catch (Exception ignored) { row.icon.setImageResource(fallback); }
        } else if (!row.previewRequested) {
            row.icon.setImageResource(fallback);
        }
        row.amountLabel.setText(DownloadProgress.amount(bytes, total));
        // The preview loader clears tint when real media artwork is available.
        if (!row.previewRequested) row.icon.setImageTintList(android.content.res.ColorStateList.valueOf(
                state == DownloadManager.STATUS_FAILED ? Color.rgb(216, 92, 92) : gold));
        row.percentLabel.setText(progress < 0 ? "" : progress + "%");
        row.bar.setVisibility(state == DownloadManager.STATUS_RUNNING || state == DownloadManager.STATUS_PAUSED
                || state == DownloadManager.STATUS_PENDING || state == DownloadManager.STATUS_SUCCESSFUL
                ? View.VISIBLE : View.GONE);
        row.bar.setIndeterminate(progress < 0 && state != DownloadManager.STATUS_SUCCESSFUL);
        if (progress >= 0) row.bar.setProgress(progress);
        String speed = "";
        if (state == DownloadManager.STATUS_RUNNING && row.lastSampleTime > 0 && now > row.lastSampleTime
                && bytes >= row.lastBytes) {
            long bytesPerSecond = DownloadProgress.bytesPerSecond(row.lastBytes, bytes, now - row.lastSampleTime);
            if (bytesPerSecond > 0) speed = DownloadProgress.readableBytes(bytesPerSecond) + "/s";
        }
        row.speedLabel.setText(speed);
        row.lastSampleTime = now;
        row.lastBytes = bytes;
        boolean visible = downloadsFilter.equals("all")
                || downloadsFilter.equals("active") && (state == DownloadManager.STATUS_RUNNING
                        || state == DownloadManager.STATUS_PAUSED || state == DownloadManager.STATUS_PENDING)
                || downloadsFilter.equals("completed") && state == DownloadManager.STATUS_SUCCESSFUL
                || downloadsFilter.equals("failed") && (state == DownloadManager.STATUS_FAILED || state == -1);
        row.card.setVisibility(visible ? View.VISIBLE : View.GONE);
        row.card.setContentDescription(row.item.title + ". " + detail + ". " + row.amountLabel.getText()
                + ". Tap for download actions.");
    }

    private DownloadFileType.Kind detectDownloadedType(DownloadStore.Item item) {
        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        if (manager == null) return DownloadFileType.fromMetadata(item.mime, item.title);
        try {
            Uri file = manager.getUriForDownloadedFile(item.id);
            if (file == null) return DownloadFileType.fromMetadata(item.mime, item.title);
            byte[] header = new byte[80];
            int count;
            try (java.io.InputStream stream = getContentResolver().openInputStream(file)) {
                count = stream == null ? -1 : stream.read(header);
            }
            return DownloadFileType.classify(manager.getMimeTypeForDownloadedFile(item.id),
                    item.title, header, count);
        } catch (Exception ignored) {
            return DownloadFileType.fromMetadata(item.mime, item.title);
        }
    }

    private void openCompletedDownload(DownloadManager manager, DownloadStore.Item item) {
        if (manager == null) { toast("Android download service is unavailable."); return; }
        try {
            Uri saved = manager.getUriForDownloadedFile(item.id);
            if (saved == null) { toast("The downloaded file is missing. Check the Downloads folder."); return; }
            DownloadFileType.Kind kind = detectDownloadedType(item);
            if ("text/html".equals(kind.mime) && item.title.toLowerCase(Locale.ROOT).endsWith(".bin")) {
                new AlertDialog.Builder(this).setTitle("This is a webpage, not a video")
                        .setMessage("The server returned an HTML page instead of a downloadable media file. You can view it, but saving it again will not produce a playable video.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("View file", (d, w) -> openDocumentUri(saved, item.title, kind.mime))
                        .show();
                return;
            }
            if ("application/octet-stream".equals(kind.mime)) {
                Intent generic = new Intent(Intent.ACTION_VIEW);
                generic.setDataAndType(saved, "*/*");
                generic.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if (generic.resolveActivity(getPackageManager()) == null) {
                    toast("The file type is unknown. Try a different direct link or a compatible file app."); return;
                }
                startActivity(Intent.createChooser(generic, "Open downloaded file"));
                return;
            }
            openDocumentUri(saved, item.title, kind.mime);
        } catch (Exception e) { toast("Could not open this download. It may be incomplete or unsupported."); }
    }

    /** Actions are intentionally separate: hiding a history entry must never delete a file. */
    private void showDownloadActions(DownloadManager manager, DownloadStore.Item item, int state, String detail) {
        final boolean completed = state == DownloadManager.STATUS_SUCCESSFUL;
        final boolean active = state == DownloadManager.STATUS_RUNNING
                || state == DownloadManager.STATUS_PAUSED || state == DownloadManager.STATUS_PENDING;
        ArrayList<String> choices = new ArrayList<>();
        if (completed) choices.add("Open file");
        if (state == DownloadManager.STATUS_FAILED && !item.url.isEmpty()) choices.add("Retry download");
        if (active) choices.add("Cancel download");
        choices.add("Remove from list");
        if (completed) choices.add("Delete downloaded file");
        choices.add("Close");
        new AlertDialog.Builder(this).setTitle(item.title).setMessage(detail)
                .setItems(choices.toArray(new String[0]), (dialog, which) -> {
                    String selectedAction = choices.get(which);
                    switch (selectedAction) {
                        case "Open file": {
                            if (manager == null) return;
                            openCompletedDownload(manager, item);
                            break;
                        }
                        case "Retry download":
                            retryDownload(item);
                            break;
                        case "Remove from list":
                            new AlertDialog.Builder(this).setTitle("Remove download?")
                                    .setMessage("Remove this entry from Shorts Browser? The downloaded file and any ongoing Android transfer will not be affected.")
                                    .setNegativeButton("Keep", null)
                                    .setPositiveButton("Remove entry", (d, w) -> {
                                        // Only forget this row; Android keeps the underlying transfer or file.
                                        DownloadStore.remove(this, item.id);
                                        render();
                                    }).show();
                            break;
                        case "Cancel download":
                            new AlertDialog.Builder(this).setTitle("Cancel download?")
                                    .setMessage("Stop this transfer and discard any incomplete file?")
                                    .setNegativeButton("Keep downloading", null)
                                    .setPositiveButton("Cancel download", (d, w) -> {
                                        if (manager == null) { toast("Download service unavailable."); return; }
                                        try {
                                            manager.remove(item.id);
                                            DownloadStore.remove(this, item.id);
                                            render();
                                        } catch (Exception ex) { toast("Could not cancel this download."); }
                                    }).show();
                            break;
                        case "Delete downloaded file":
                            new AlertDialog.Builder(this).setTitle("Delete saved file?")
                                    .setMessage("This permanently deletes the downloaded file from your phone. It may not be recoverable.")
                                    .setNegativeButton("Keep file", null)
                                    .setPositiveButton("Delete file", (d, w) -> {
                                        if (manager == null) { toast("Download service unavailable."); return; }
                                        try {
                                            if (manager.remove(item.id) > 0) {
                                                DownloadStore.remove(this, item.id);
                                                render();
                                            } else toast("This file couldn't be deleted. Check your Downloads folder.");
                                        } catch (Exception ex) { toast("Could not delete this file."); }
                                    }).show();
                            break;
                        default: break;
                    }
                }).show();
    }

    private void retryDownload(DownloadStore.Item item) {
        Uri url;
        try { url = Uri.parse(item.url); }
        catch (Exception e) { toast("Download link is no longer valid."); return; }
        String scheme = url.getScheme();
        if (url.getHost() == null || !("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))) {
            toast("Only website download links can be retried."); return;
        }
        try {
            DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (manager == null) throw new IllegalStateException("Download service unavailable");
            DownloadManager.Request request = new DownloadManager.Request(url);
            String safeName = android.webkit.URLUtil.guessFileName(item.url, null,
                    item.mime.isEmpty() ? null : item.mime);
            String original = safeName.replace('/', '_').replace('\\', '_').replace('\r', '_').replace('\n', '_').replace('\t', '_');
            int dot = original.lastIndexOf('.');
            String tag = "_retry_" + System.currentTimeMillis();
            String unique = dot > 0 ? original.substring(0, dot) + tag + original.substring(dot) : original + tag;
            request.setTitle(item.title);
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE);
            request.setAllowedOverMetered(!DownloadPolicy.wifiOnly(this));
            if (DownloadPolicy.wifiOnly(this)) request.setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI);
            if (DownloadPolicy.lowSpace(this)) toast("Storage is running low. Review space before retrying.");
            if (!item.mime.isEmpty()) request.setMimeType(item.mime);
            if (!item.userAgent.isEmpty()) request.addRequestHeader("User-Agent", item.userAgent);
            String cookies = android.webkit.CookieManager.getInstance().getCookie(item.url);
            if (cookies != null && !cookies.isEmpty()) request.addRequestHeader("Cookie", cookies);
            if (!item.referer.isEmpty()) request.addRequestHeader("Referer", item.referer);
            request.setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, unique);
            long id = manager.enqueue(request);
            DownloadStore.add(this, id, item.title, item.url, item.userAgent, item.mime, item.referer);
            DownloadStore.remove(this, item.id);
            toast("Download restarted. The website must still allow access.");
            render();
        } catch (Exception ex) { toast("Retry failed. The link may have expired."); }
    }

    private String pausedDownloadReason(int reason) {
        if (reason == DownloadManager.PAUSED_QUEUED_FOR_WIFI) return "Waiting for Wi-Fi";
        if (reason == DownloadManager.PAUSED_WAITING_FOR_NETWORK) return "Waiting for connection";
        if (reason == DownloadManager.PAUSED_WAITING_TO_RETRY) return "Waiting to retry · Android will try again";
        return "Paused by Android";
    }

    private String downloadFailureReason(int reason) {
        if (reason == DownloadManager.ERROR_HTTP_DATA_ERROR) return "Failed · network or server error";
        if (reason == DownloadManager.ERROR_INSUFFICIENT_SPACE) return "Failed · not enough storage space";
        if (reason == DownloadManager.ERROR_CANNOT_RESUME) return "Failed · server cannot resume transfer";
        if (reason == DownloadManager.ERROR_FILE_ALREADY_EXISTS) return "Failed · a file with this name already exists";
        if (reason == DownloadManager.ERROR_FILE_ERROR || reason == DownloadManager.ERROR_DEVICE_NOT_FOUND)
            return "Failed · couldn't save file";
        if (reason == 401 || reason == 403) return "Failed · website requires permission or sign-in (HTTP " + reason + ")";
        if (reason == 404 || reason == 410) return "Failed · download link no longer exists (HTTP " + reason + ")";
        if (reason == 429) return "Failed · website requested fewer downloads (HTTP 429)";
        if (reason >= 500 && reason <= 599) return "Failed · website server is unavailable (HTTP " + reason + ")";
        if (reason >= 400 && reason <= 499) return "Failed · website returned HTTP " + reason;
        return "Download failed · check connection or file link";
    }

    private void renderMedia(Uri collection, String kind) {
        if (!hasMediaPermission(kind)) {
            addHero("Allow media access", "To list videos or music already on your phone, grant access to that media type. You can still choose a single file without granting library access.");
            addPrimary("Allow " + ("video".equals(kind) ? "video" : "music") + " access", () -> requestMediaPermission(kind));
            return;
        }
        String search = fileSearch == null ? "" : fileSearch.getText().toString().trim();
        if ("audio".equals(kind) && search.isEmpty()) {
            addMusicShortcut("Favourites", MusicCollections.favorites(this));
            addMusicShortcut("Recently played", MusicCollections.recent(this));
            ArrayList<MusicCollections.Playlist> lists = MusicCollections.playlists(this);
            for (MusicCollections.Playlist list : lists) {
                addAction("♫", list.name, list.tracks.size() + " songs · saved playlist", () -> openSavedMusic(list.tracks));
            }
        }
        ArrayList<MediaRow> rows = queryMedia(collection, kind, search);
        if ("audio".equals(kind)) { visibleMusic.clear(); visibleMusic.addAll(rows); }
        if ("video".equals(kind)) { visibleVideos.clear(); visibleVideos.addAll(rows); }
        int shown = 0;
        for (MediaRow row : rows) { addMediaRow(row, kind); shown++; }
        if (shown == 0) addSmallNote(search.isEmpty() ? "No matching files were found. Try Browse a folder or Open a file." : "No files match that name.");
        if (rows.size() >= 200) addSmallNote("Showing up to 200 files. Use search or browse a folder to find older items.");
        addSecondary("Browse another folder", this::pickFolder);
    }

    private void addMusicShortcut(String label, ArrayList<MusicCollections.Track> tracks) {
        if (tracks.isEmpty()) return;
        addAction("♫", label, tracks.size() + " tracks", () -> openSavedMusic(tracks));
    }

    private void openSavedMusic(ArrayList<MusicCollections.Track> tracks) {
        if (tracks.isEmpty()) return;
        ArrayList<String> uris = new ArrayList<>(), titles = new ArrayList<>();
        for (MusicCollections.Track track : tracks) {
            uris.add(track.uri); titles.add(track.title);
        }
        Intent intent = new Intent(this, MusicPlayerActivity.class);
        intent.setData(Uri.parse(uris.get(0)));
        intent.putExtra("displayName", titles.get(0));
        intent.putExtra("queueIndex", 0);
        intent.putStringArrayListExtra("queueUris", uris);
        intent.putStringArrayListExtra("queueNames", titles);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(intent);
    }

    private ArrayList<MediaRow> queryMedia(Uri collection, String kind, String nameFilter) {
        ArrayList<MediaRow> rows = new ArrayList<>();
        String[] projection = {MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE};
        if ("video".equals(kind)) projection = new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE, MediaStore.Video.VideoColumns.DURATION, MediaStore.MediaColumns.DATE_MODIFIED};
        else projection = new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE, MediaStore.Audio.AudioColumns.DURATION, MediaStore.MediaColumns.DATE_MODIFIED};
        String normalizedFilter = nameFilter == null ? "" : nameFilter.trim();
        String selection = normalizedFilter.isEmpty() ? null : MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?";
        String[] selectionArgs = normalizedFilter.isEmpty() ? null : new String[]{"%" + normalizedFilter + "%"};
        try (Cursor cursor = getContentResolver().query(collection, projection, selection, selectionArgs, MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
            if (cursor == null) return rows;
            int idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID);
            int nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME);
            int sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE);
            int durCol = cursor.getColumnIndex("duration");
            int modifiedCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED);
            while (cursor.moveToNext() && rows.size() < 200) {
                long id = cursor.getLong(idCol);
                String name = cursor.getString(nameCol);
                Uri itemUri = Uri.withAppendedPath(collection, String.valueOf(id));
                long size = sizeCol >= 0 ? cursor.getLong(sizeCol) : 0;
                long duration = durCol >= 0 ? cursor.getLong(durCol) : 0;
                long modified = modifiedCol >= 0 ? cursor.getLong(modifiedCol) : 0;
                rows.add(new MediaRow(itemUri, name == null ? "Untitled file" : name, size, duration, kind,
                        size ^ (modified << 1)));
            }
        } catch (SecurityException e) { toast("Android hasn't granted access to these files."); }
        catch (Exception e) { toast("Couldn't read the media library."); }
        return rows;
    }

    private void addMediaRow(MediaRow row, String kind) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL); item.setGravity(Gravity.CENTER_VERTICAL); item.setPadding(dp(12), dp(10), dp(10), dp(10));
        item.setBackground(round(card, line, 14));
        android.widget.ImageView art = previewView(64);
        item.addView(art, new LinearLayout.LayoutParams(dp(64), dp(64)));
        MediaPreviewCache.bind(this, art, row.uri, kind, row.revision,
                "video".equals(kind) ? R.drawable.ic_file_video : R.drawable.ic_file_audio);
        LinearLayout detail = new LinearLayout(this); detail.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(row.name, 13, ink, true); name.setMaxLines(2); name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        String meta = formatSize(row.size) + (row.duration > 0 ? " · " + formatDuration(row.duration) : "");
        detail.addView(name); detail.addView(text(meta, 10, muted, false));
        LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        detailParams.setMargins(dp(11), 0, dp(8), 0); item.addView(detail, detailParams);
        item.addView(text("›", 24, muted, false));
        item.setOnClickListener(v -> {
            if ("audio".equals(kind)) openMusicWithQueue(row, visibleMusic);
            else if ("video".equals(kind)) openVideoWithQueue(row, visibleVideos);
            else openDocumentUri(row.uri, row.name, "video/*");
        });
        LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        itemLp.setMargins(0, 0, 0, dp(8)); content.addView(item, itemLp);
    }

    private void openMusicWithQueue(MediaRow selected, ArrayList<MediaRow> queue) {
        Intent intent = new Intent(this, MusicPlayerActivity.class);
        intent.setData(selected.uri);
        intent.putExtra("displayName", selected.name);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        ArrayList<String> uris = new ArrayList<>();
        ArrayList<String> names = new ArrayList<>();
        int index = -1;
        for (MediaRow row : queue) {
            if (uris.size() >= 120) break;
            if (row.uri.equals(selected.uri)) index = uris.size();
            uris.add(row.uri.toString()); names.add(row.name);
        }
        if (index >= 0) {
            intent.putStringArrayListExtra("queueUris", uris);
            intent.putStringArrayListExtra("queueNames", names);
            intent.putExtra("queueIndex", index);
        }
        startActivity(intent);
    }

    private void openVideoWithQueue(MediaRow selected, ArrayList<MediaRow> queue) {
        Intent intent = new Intent(this, VideoPlayerActivity.class);
        intent.setData(selected.uri);
        intent.putExtra("displayName", selected.name);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        ArrayList<String> uris = new ArrayList<>();
        ArrayList<String> names = new ArrayList<>();
        int index = -1;
        for (MediaRow row : queue) {
            if (uris.size() >= 120) break;
            if (row.uri.equals(selected.uri)) index = uris.size();
            uris.add(row.uri.toString()); names.add(row.name);
        }
        if (index >= 0) {
            intent.putStringArrayListExtra("queueUris", uris);
            intent.putStringArrayListExtra("queueNames", names);
            intent.putExtra("queueIndex", index);
        }
        startActivity(intent);
    }

    private void renderFolder(DocumentFile folder) {
        String folderName;
        DocumentFile[] files;
        try {
            folderName = folder.getName();
            files = folder.listFiles();
        } catch (SecurityException e) {
            currentFolder = null;
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().remove(KEY_TREE).apply();
            addHero("Folder access expired", "Android no longer allows access to this folder. Choose it again to continue browsing.");
            addPrimary("Choose folder again", this::pickFolder);
            return;
        } catch (Exception e) {
            addSmallNote("This folder couldn't be opened. Choose it again or open a file directly.");
            addPrimary("Choose another folder", this::pickFolder);
            return;
        }
        addHero(folderName == null ? "Files" : folderName, "Browse folders and open supported files. Use the folder picker to change the library location.");
        addSecondary("Choose another folder", this::pickFolder);
        if (files == null || files.length == 0) { addSmallNote("This folder is empty or Android no longer allows access. Choose the folder again if needed."); return; }
        java.util.Arrays.sort(files, (a,b) -> {
            if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
            String an = a.getName() == null ? "" : a.getName();
            String bn = b.getName() == null ? "" : b.getName();
            return an.compareToIgnoreCase(bn);
        });
        // Audio files from the selected folder also form a playable Next/Previous queue.
        ArrayList<MediaRow> folderMusic = new ArrayList<>();
        for (DocumentFile candidate : files) {
            if (candidate.isFile()) {
                String filename = candidate.getName() == null ? "" : candidate.getName();
                String mime = candidate.getType() == null ? "" : candidate.getType();
                if (isAudio(filename.toLowerCase(Locale.ROOT), mime.toLowerCase(Locale.ROOT))) {
                    folderMusic.add(new MediaRow(candidate.getUri(), filename, candidate.length(), 0, "audio"));
                }
            }
        }
        String search = fileSearch == null ? "" : fileSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        int shown = 0;
        for (DocumentFile file : files) {
            String name = file.getName() == null ? "Unnamed" : file.getName();
            if (!search.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(search)) continue;
            if (shown >= 200) { addSmallNote("Showing the first 200 items in this folder. Use search or open a folder to narrow the list."); break; }
            String icon = file.isDirectory() ? "▣" : iconFor(name);
            Runnable openSelected = () -> {
                if (file.isDirectory()) { folderStack.add(currentFolder); currentFolder = file; render(); }
                else if (isAudio(name.toLowerCase(Locale.ROOT), file.getType() == null ? "" : file.getType().toLowerCase(Locale.ROOT)))
                    openMusicWithQueue(new MediaRow(file.getUri(), name, file.length(), 0, "audio"), folderMusic);
                else openDocumentUri(file.getUri(), name, file.getType());
            };
            String type = file.getType() == null ? "" : file.getType().toLowerCase(Locale.ROOT);
            String lowerName = name.toLowerCase(Locale.ROOT);
            String previewType = file.isDirectory() ? "" : isVideo(lowerName, type) ? "video"
                    : isAudio(lowerName, type) ? "audio"
                    : (type.equals("application/pdf") || lowerName.endsWith(".pdf")) ? "pdf"
                    : (type.equals("application/epub+zip") || lowerName.endsWith(".epub")) ? "epub" : "";
            if (!previewType.isEmpty()) {
                addPreviewAction(file.getUri(), previewType, file.length() ^ (file.lastModified() << 1), name,
                        formatSize(file.length()), openSelected);
            } else addAction(icon, name, file.isDirectory() ? "Folder" : formatSize(file.length()), openSelected);
            shown++;
        }
        if (shown == 0) addSmallNote(search.isEmpty() ? "No files are available here." : "No files match that name.");
    }

    private void showSelectedFolderHint() {
        DocumentFile folder = getSavedFolder();
        if (folder != null) {
            String name = folder.getName() == null ? "Selected folder" : folder.getName();
            addAction("▣", name, "Browse this selected folder", () -> { currentFolder = folder; folderStack.clear(); render(); });
        }
    }

    private DocumentFile getSavedFolder() { return getSavedFolder(KEY_TREE); }
    private DocumentFile getSavedFolder(String key) {
        String saved = getSharedPreferences(PREFS, MODE_PRIVATE).getString(key, "");
        if (saved == null || saved.isEmpty()) return null;
        try { return DocumentFile.fromTreeUri(this, Uri.parse(saved)); }
        catch (Exception ignored) { return null; }
    }

    private void pickFolder() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(intent, PICK_TREE); }
        catch (Exception e) { toast("Android's folder picker isn't available on this device."); }
    }
    private void pickAnyFile() { pickDocument("*/*", PICK_FILE); }
    private void pickPdf() { pickDocument("application/pdf", PICK_PDF); }
    private void pickBook() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/epub+zip", "text/plain", "text/html", "application/pdf"});
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        launchPicker(intent, PICK_BOOK);
    }
    private void pickDocument(String type, int requestCode) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType(type);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        launchPicker(intent, requestCode);
    }
    private void launchPicker(Intent intent, int requestCode) {
        try { startActivityForResult(intent, requestCode); }
        catch (Exception e) { toast("Android's file picker isn't available on this device."); }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == PICK_TREE) {
            boolean persisted = false;
            try {
                int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                int readFlags = flags & Intent.FLAG_GRANT_READ_URI_PERMISSION;
                if (readFlags != 0) getContentResolver().takePersistableUriPermission(uri, readFlags);
                persisted = readFlags != 0;
            } catch (Exception ignored) { /* Some document providers grant access only for this session. */ }
            SharedPreferences.Editor editor = getSharedPreferences(PREFS, MODE_PRIVATE).edit();
            if (persisted) editor.putString(KEY_TREE, uri.toString()); else editor.remove(KEY_TREE);
            editor.apply();
            try {
                currentFolder = DocumentFile.fromTreeUri(this, uri);
                folderStack.clear(); section = "all"; render();
                toast(persisted ? "Folder added to your library." : "Folder opened for this session.");
            } catch (Exception e) {
                currentFolder = null;
                toast("This folder couldn't be opened. Choose another folder.");
            }
            return;
        }
        boolean retainedReadAccess = false;
        try {
            int flags = data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION;
            if (flags != 0) {
                getContentResolver().takePersistableUriPermission(uri, flags);
                retainedReadAccess = true;
            }
        } catch (Exception ignored) { /* Some providers don't offer persistent grants. */ }
        String name = getDisplayName(uri);
        String fileType = getContentResolver().getType(uri);
        if ((requestCode == PICK_PDF || requestCode == PICK_BOOK || requestCode == PICK_FILE)
                && ("application/pdf".equalsIgnoreCase(fileType)
                    || name.toLowerCase(Locale.ROOT).endsWith(".pdf"))) {
            if (retainedReadAccess) rememberPdf(uri, name);
        }
        openDocumentUri(uri, name, fileType);
    }

    private void openDocumentUri(Uri uri, String name, String mimeType) {
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        String type = mimeType == null ? "" : mimeType.toLowerCase(Locale.ROOT);
        Intent intent;
        if (lower.endsWith(".pdf") || type.equals("application/pdf")) {
            intent = new Intent(this, PdfViewerActivity.class);
            intent.setData(uri); intent.putExtra("displayName", name);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); startActivity(intent); return;
        }
        if (lower.endsWith(".epub") || lower.endsWith(".txt") || lower.endsWith(".md") || lower.endsWith(".html") || lower.endsWith(".htm")
                || type.equals("text/plain") || type.equals("application/epub+zip") || type.equals("text/html")) {
            intent = new Intent(this, BookReaderActivity.class);
            intent.setData(uri); intent.putExtra("displayName", name);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); startActivity(intent); return;
        }
        if (isVideo(lower, type)) {
            intent = new Intent(this, VideoPlayerActivity.class); intent.setData(uri);
            intent.putExtra("displayName", name); intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); startActivity(intent); return;
        }
        if (isAudio(lower, type)) {
            intent = new Intent(this, MusicPlayerActivity.class); intent.setData(uri);
            intent.putExtra("displayName", name); intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); startActivity(intent); return;
        }
        Intent external = new Intent(Intent.ACTION_VIEW);
        external.setDataAndType(uri, type.isEmpty() ? "*/*" : type);
        external.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(external); }
        catch (Exception e) { toast("No app is installed to open this file type."); }
    }

    private boolean isVideo(String name, String mime) {
        return mime.startsWith("video/") || name.matches(".*\\.(mp4|m4v|mkv|webm|mov|avi|3gp|ts|mpeg|mpg)$");
    }
    private boolean isAudio(String name, String mime) {
        return mime.startsWith("audio/") || name.matches(".*\\.(mp3|m4a|aac|ogg|opus|wav|flac|mid|midi|amr)$");
    }
    private String iconFor(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".pdf")) return "PDF";
        if (n.endsWith(".epub") || n.endsWith(".txt") || n.endsWith(".md")) return "Aa";
        if (isVideo(n, "")) return "▶";
        if (isAudio(n, "")) return "♫";
        return "▤";
    }
    private String getDisplayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        } catch (Exception ignored) {}
        String last = uri.getLastPathSegment(); return last == null ? "Selected file" : last;
    }

    private boolean hasMediaPermission(String kind) {
        if (Build.VERSION.SDK_INT >= 33) {
            String permission = "video".equals(kind) ? Manifest.permission.READ_MEDIA_VIDEO : Manifest.permission.READ_MEDIA_AUDIO;
            if (checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) return true;
            return "video".equals(kind) && Build.VERSION.SDK_INT >= 34
                    && checkSelfPermission("android.permission.READ_MEDIA_VISUAL_USER_SELECTED") == PackageManager.PERMISSION_GRANTED;
        }
        if (Build.VERSION.SDK_INT >= 23) return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        return true;
    }
    private void requestMediaPermission(String kind) {
        if (Build.VERSION.SDK_INT >= 33) {
            ArrayList<String> permissions = new ArrayList<>();
            String specific = "video".equals(kind) ? Manifest.permission.READ_MEDIA_VIDEO : Manifest.permission.READ_MEDIA_AUDIO;
            if (checkSelfPermission(specific) != PackageManager.PERMISSION_GRANTED) permissions.add(specific);
            if ("video".equals(kind) && Build.VERSION.SDK_INT >= 34
                    && checkSelfPermission("android.permission.READ_MEDIA_VISUAL_USER_SELECTED") != PackageManager.PERMISSION_GRANTED) {
                permissions.add("android.permission.READ_MEDIA_VISUAL_USER_SELECTED");
            }
            if (!permissions.isEmpty()) requestPermissions(permissions.toArray(new String[0]), REQ_MEDIA);
        } else if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, REQ_LEGACY_STORAGE);
        }
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_MEDIA || requestCode == REQ_LEGACY_STORAGE) render();
    }

    private void addHero(String title, String description) {
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); panel.setPadding(dp(15), dp(16), dp(15), dp(16)); panel.setBackground(round(card, line, 17));
        panel.addView(text(title, 17, ink, true)); TextView desc = text(description, 12, muted, false); desc.setPadding(0, dp(7), 0, 0); panel.addView(desc);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); lp.setMargins(0, 0, 0, dp(12)); content.addView(panel, lp);
    }
    /** Remember only user-selected PDFs with durable SAF read grants; never scan private files. */
    private void rememberPdf(Uri uri, String title) {
        try {
            org.json.JSONArray saved = new org.json.JSONArray(
                    getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_PDFS, "[]"));
            org.json.JSONArray next = new org.json.JSONArray();
            org.json.JSONObject current = new org.json.JSONObject();
            current.put("uri", uri.toString());
            current.put("name", title);
            next.put(current);
            for (int i = 0; i < saved.length() && next.length() < 8; i++) {
                org.json.JSONObject doc = saved.optJSONObject(i);
                if (doc != null && !uri.toString().equals(doc.optString("uri"))) next.put(doc);
            }
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_PDFS, next.toString()).apply();
        } catch (Exception ignored) { }
    }

    private void addRecentDocuments() {
        try {
            org.json.JSONArray docs = new org.json.JSONArray(
                    getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_PDFS, "[]"));
            if (docs.length() == 0) return;
            addSmallNote("Recently opened PDFs");
            for (int i = 0; i < Math.min(8, docs.length()); i++) {
                org.json.JSONObject doc = docs.optJSONObject(i);
                if (doc == null) continue;
                Uri uri = Uri.parse(doc.optString("uri", ""));
                if (!"content".equalsIgnoreCase(uri.getScheme())) continue;
                String title = doc.optString("name", "Document.pdf");
                addPreviewAction(uri, "pdf", 0, title, "PDF · Tap to read",
                        () -> openDocumentUri(uri, title, "application/pdf"));
            }
        } catch (Exception ignored) { }
    }

    /** A 64dp thumbnail card; no UI-thread media decoding or generic logo in media rows. */
    private android.widget.ImageView previewView(int size) {
        android.widget.ImageView view = new android.widget.ImageView(this);
        view.setBackground(round(card2, line, 11));
        view.setClipToOutline(true);
        view.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        view.setImageTintList(android.content.res.ColorStateList.valueOf(gold));
        view.setPadding(dp(11), dp(11), dp(11), dp(11));
        view.setContentDescription("Media preview");
        return view;
    }

    private void addPreviewAction(Uri uri, String kind, long revision, String title,
                                  String subtitle, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(11), dp(9), dp(10), dp(9));
        row.setBackground(round(card, line, 14));
        android.widget.ImageView preview = previewView(64);
        row.addView(preview, new LinearLayout.LayoutParams(dp(64), dp(64)));
        int fallback = "video".equals(kind) ? R.drawable.ic_file_video : "audio".equals(kind)
                ? R.drawable.ic_file_audio : R.drawable.ic_file_document;
        MediaPreviewCache.bind(this, preview, uri, kind, revision, fallback);
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView heading = text(title, 12, ink, true);
        heading.setMaxLines(2);
        heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        labels.addView(heading);
        labels.addView(text(subtitle, 10, muted, false));
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(0, -2, 1f);
        labelParams.leftMargin = dp(11);
        labelParams.rightMargin = dp(8);
        row.addView(labels, labelParams);
        row.addView(text("›", 23, muted, false));
        row.setContentDescription(title + ". " + subtitle);
        row.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(8);
        content.addView(row, params);
    }

    private void addAction(String symbol, String title, String subtitle, Runnable action) {
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(dp(11), dp(10), dp(10), dp(10)); row.setBackground(round(card, line, 14));
        TextView icon = text(symbol, 17, Color.rgb(79, 163, 165), true); icon.setGravity(Gravity.CENTER); icon.setBackground(round(card2, line, 10)); row.addView(icon, new LinearLayout.LayoutParams(dp(41), dp(41)));
        LinearLayout details = new LinearLayout(this); details.setOrientation(LinearLayout.VERTICAL); details.addView(text(title, 12, ink, true)); TextView sub = text(subtitle, 10, muted, false); sub.setPadding(0, dp(4), 0, 0); details.addView(sub);
        LinearLayout.LayoutParams detailsLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f); detailsLp.setMargins(dp(11), 0, dp(8), 0); row.addView(details, detailsLp); row.addView(text("›", 23, muted, false));
        row.setOnClickListener(v -> action.run()); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); lp.setMargins(0, 0, 0, dp(8)); content.addView(row, lp);
    }
    private void addPrimary(String label, Runnable action) {
        TextView button = text(label, 13, Color.rgb(17, 20, 27), true); button.setGravity(Gravity.CENTER); button.setBackground(round(gold, gold, 12)); button.setPadding(dp(12), dp(12), dp(12), dp(12)); button.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(45)); lp.setMargins(0, 0, 0, dp(9)); content.addView(button, lp);
    }
    private void addSecondary(String label, Runnable action) {
        TextView button = text(label, 12, ink, true); button.setGravity(Gravity.CENTER); button.setBackground(round(card2, line, 12)); button.setPadding(dp(12), dp(11), dp(12), dp(11)); button.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); lp.setMargins(0, 0, 0, dp(9)); content.addView(button, lp);
    }
    private void addSmallNote(String label) {
        TextView note = text(label, 11, muted, false); note.setLineSpacing(dp(3), 1f); note.setPadding(dp(3), dp(8), dp(3), dp(12)); content.addView(note);
    }
    private TextView text(String value, float size, int color, boolean bold) {
        TextView v = new TextView(this); v.setText(value); v.setTextSize(size); v.setTextColor(color); if (bold) v.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return v;
    }
    private android.graphics.drawable.Drawable round(int color, int stroke, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); d.setStroke(dp(1), stroke); return d;
    }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show(); }
    private void handleBack() {
        if (!folderStack.isEmpty()) { currentFolder = folderStack.remove(folderStack.size() - 1); render(); return; }
        if (currentFolder != null && !"all".equals(section)) { currentFolder = null; render(); return; }
        finish();
    }
    @Override public void onBackPressed() { handleBack(); }

    private String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.getDefault(), "%.0f KB", bytes / 1024f);
        if (bytes < 1024L * 1024L * 1024L) return String.format(Locale.getDefault(), "%.1f MB", bytes / (1024f * 1024f));
        return String.format(Locale.getDefault(), "%.1f GB", bytes / (1024f * 1024f * 1024f));
    }
    private String formatDuration(long durationMs) {
        long total = durationMs / 1000; long hours = total / 3600; long mins = (total % 3600) / 60; long secs = total % 60;
        return hours > 0 ? String.format(Locale.getDefault(), "%d:%02d:%02d", hours, mins, secs) : String.format(Locale.getDefault(), "%d:%02d", mins, secs);
    }
    private static final class MediaRow {
        final Uri uri; final String name; final long size; final long duration; final String type;
        final long revision;
        MediaRow(Uri uri, String name, long size, long duration, String type) {
            this(uri, name, size, duration, type, size);
        }
        MediaRow(Uri uri, String name, long size, long duration, String type, long revision) {
            this.uri = uri; this.name = name; this.size = size; this.duration = duration;
            this.type = type; this.revision = revision;
        }
    }
}
