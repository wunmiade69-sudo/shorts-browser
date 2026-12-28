package com.shorts.downloader;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.app.RecoverableSecurityException;
import android.content.ContentValues;
import android.content.IntentSender;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.widget.PopupMenu;
import android.widget.GridLayout;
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
import java.util.HashSet;
import java.util.Collections;
import java.util.Comparator;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Local-first media and document library. Uses MediaStore and the Android file picker,
 * not broad all-files access permission. */
public class LibraryActivity extends EdgeToEdgeActivity {
    private static final String PREFS = "shorts_browser";
    private static final String KEY_TREE = "library_tree_uri";
    private static final String KEY_PDFS = "recent_pdf_previews";
    private static final int PICK_FILE = 101;
    private static final int PICK_PDF = 102;
    private static final int PICK_BOOK = 103;
    private static final int PICK_TREE = 104;
    private static final int REQ_MEDIA = 105;
    private static final int REQ_LEGACY_STORAGE = 106;
    private static final int REQ_DELETE_MEDIA = 107;
    private static final int REQ_RENAME_MEDIA = 108;
    private static final int REQ_EXPORT_ZIP = 109;
    private static final int REQ_SAVE_COPY = 110;
    private static final int REQ_LEGACY_WRITE = 111;
    /** First page of local media rows; further rows load on demand to keep scrolling smooth. */
    private static final int MEDIA_PAGE = 40;

    private final int bg = Color.rgb(15, 17, 21);
    private final int card = Color.rgb(23, 27, 34);
    private final int card2 = Color.rgb(34, 40, 51);
    private final int line = Color.rgb(48, 54, 68);
    private final int ink = Color.rgb(245, 247, 250);
    private final int muted = Color.rgb(167, 176, 188);
    private final int gold = Color.rgb(212, 168, 79);
    private LinearLayout root;
    private LinearLayout content;
    private LinearLayout sectionToolbar;
    private ScrollView contentScroll;
    private HorizontalScrollView libraryTabs;
    private String section = "all";
    private int mediaLimit = MEDIA_PAGE;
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
    private TextView downloadSummary;
    private final ArrayList<DownloadCardState> downloadCards = new ArrayList<>();
    private final ArrayList<ManagedCardState> managedCards = new ArrayList<>();
    private boolean downloadTickerEnabled;
    private final Runnable downloadTicker = new Runnable() {
        @Override public void run() {
            if (!downloadTickerEnabled) return;
            if ("downloads".equals(section)) { refreshDownloadCards(); refreshManagedCards(); }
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
    private final HashSet<String> selectedMedia = new HashSet<>();
    private final HashSet<Long> selectedDownloads = new HashSet<>();
    private final ArrayList<MediaRow> displayedMedia = new ArrayList<>();
    private boolean selectingMedia = false;
    private boolean selectingDownloads = false;
    private boolean gridMedia = false;
    private String mediaSort = "Newest first";
    private MediaRow pendingRename;
    private String pendingNewName;
    private final ArrayList<Uri> pendingDeleteUris = new ArrayList<>();
    private final ArrayList<Uri> pendingZipUris = new ArrayList<>();
    private final ArrayList<String> pendingZipNames = new ArrayList<>();
    private Uri pendingCopyUri;
    private String pendingCopyName;
    private TextView libraryMenuButton;
    private TextView layoutButton;
    private final ArrayList<TextView> sectionTabs = new ArrayList<>();
    private final ArrayList<String> sectionKeys = new ArrayList<>();

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        section = getIntent().getStringExtra("section");
        if ("cleaner".equals(section)) {
            startActivity(new Intent(this, StorageCleanerActivity.class));
            finish();
            return;
        }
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
        TextView title = text("Library", 20, ink, true);
        screenTitle = title;
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView subtitle = text("Videos, music and documents", 11, muted, false);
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
        layoutButton = text("▦", 23, ink, true);
        layoutButton.setGravity(Gravity.CENTER);
        layoutButton.setContentDescription("Switch to grid view");
        layoutButton.setOnClickListener(v -> { gridMedia = !gridMedia; updateLayoutButton(); renderItemsOnly(); });
        header.addView(layoutButton, new LinearLayout.LayoutParams(dp(40), dp(40)));
        libraryMenuButton = text("⋮", 27, ink, true);
        libraryMenuButton.setGravity(Gravity.CENTER);
        libraryMenuButton.setContentDescription("Sort and select files");
        libraryMenuButton.setOnClickListener(v -> showLibraryMenu(libraryMenuButton));
        header.addView(libraryMenuButton, new LinearLayout.LayoutParams(dp(36), dp(40)));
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
        tabs.setPadding(0, 0, 0, dp(8));
        String[][] items = {{"all", "All"}, {"videos", "Videos"}, {"music", "Music"}, {"documents", "PDFs & books"}};
        for (String[] item : items) {
            TextView tab = text(item[1], 13, section.equals(item[0]) ? Color.rgb(23, 27, 34) : muted, section.equals(item[0]));
            tab.setSingleLine(true);
            tab.setMinHeight(dp(46));
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(dp(12), dp(9), dp(12), dp(9));
            tab.setBackground(round(section.equals(item[0]) ? gold : card2, section.equals(item[0]) ? gold : line, 12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, -2);
            lp.setMargins(0, 0, dp(6), 0);
            tabs.addView(tab, lp);
            sectionTabs.add(tab); sectionKeys.add(item[0]);
            tab.setOnClickListener(v -> { v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); openSection(item[0]); });
        }
        HorizontalScrollView tabScroll = new HorizontalScrollView(this);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabScroll.setFillViewport(false);
        tabScroll.addView(tabs);
        libraryTabs = tabScroll;
        root.addView(tabScroll, new LinearLayout.LayoutParams(-1, -2));

        fileSearch = new EditText(this);
        fileSearch.setSingleLine(true);
        fileSearch.setTextSize(15);
        fileSearch.setMinHeight(dp(48));
        fileSearch.setTextColor(ink);
        fileSearch.setHintTextColor(muted);
        fileSearch.setHint("Search filenames");
        fileSearch.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        fileSearch.setPadding(dp(13), 0, dp(13), 0);
        fileSearch.setBackground(round(card2, line, 13));
        searchRow = new LinearLayout(this);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.addView(fileSearch, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView clearSearch = text("×", 25, ink, true);
        clearSearch.setGravity(Gravity.CENTER);
        clearSearch.setContentDescription("Clear and close search");
        clearSearch.setOnClickListener(v -> closeFileSearch());
        searchRow.addView(clearSearch, new LinearLayout.LayoutParams(dp(48), dp(48)));
        searchRow.setVisibility(View.GONE);
        root.addView(searchRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, -2));
        fileSearch.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                mediaLimit = MEDIA_PAGE;
                renderItemsOnly();
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        // Sticky, section-specific controls (download filters, media sort/grid helpers).
        sectionToolbar = new LinearLayout(this);
        sectionToolbar.setOrientation(LinearLayout.VERTICAL);
        sectionToolbar.setVisibility(View.GONE);
        root.addView(sectionToolbar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(this);
        contentScroll = scroll;
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.setClipToPadding(false);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(10), 0, dp(20));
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
        for (ManagedDownloadStore.Item entry : ManagedDownloadStore.list(this)) {
            if (("running".equals(entry.state) || "queued".equals(entry.state))
                    && !ManagedDownloadService.isLive(entry.id))
                ManagedDownloadStore.update(this, entry.id, "paused", -1, -2, null, null, null,
                        "Transfer interrupted — saved data is available. Tap Resume to continue.");
        }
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
        return !"documents".equals(section) || currentFolder != null;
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
            tab.setContentDescription((active ? "Selected tab: " : "Show ") + tab.getText());
        }
    }

    private void openSection(String key) {
        section = key == null ? "all" : key;
        currentFolder = null;
        folderStack.clear();
        render();
    }

    private void updateLayoutButton() {
        if (layoutButton == null) return;
        layoutButton.setText(gridMedia ? "☰" : "▦");
        layoutButton.setContentDescription(gridMedia ? "Switch to list view" : "Switch to grid view");
    }

    private void clearSectionToolbar() {
        if (sectionToolbar == null) return;
        sectionToolbar.removeAllViews();
        sectionToolbar.setVisibility(View.GONE);
    }

    private void render() {
        mediaLimit = MEDIA_PAGE;
        updateSectionTabs();
        updateLayoutButton();
        if (screenTitle != null) screenTitle.setText("downloads".equals(section) ? "Downloads" :
                "videos".equals(section) ? "Videos" : "music".equals(section) ? "Music" : "Library");
        if (screenSubtitle != null) screenSubtitle.setText("downloads".equals(section) ? "Saved files" :
                "videos".equals(section) ? "Your video library" : "music".equals(section) ? "Your music library" : "Videos, music and documents");
        if (libraryTabs != null) libraryTabs.setVisibility("downloads".equals(section) ? View.GONE : View.VISIBLE);
        if (searchButton != null) searchButton.setVisibility(View.VISIBLE);
        if (libraryMenuButton != null) libraryMenuButton.setVisibility(isManagedSection() ? View.VISIBLE : View.GONE);
        if (layoutButton != null) layoutButton.setVisibility(isMediaSection() ? View.VISIBLE : View.GONE);
        if (openFileButton != null) {
            openFileButton.setVisibility(isMediaSection() ? View.GONE : View.VISIBLE);
            openFileButton.setText("downloads".equals(section) ? "Library" : "Open file");
            openFileButton.setContentDescription("downloads".equals(section) ? "Back to media library" : "Choose a file on this phone");
        }
        refreshMiniPlayer();
        downloadCards.clear(); managedCards.clear();
        downloadsEmptyMessage = null;
        if (fileSearch != null) {
            if (!searchAvailable()) closeFileSearch();
            else if (fileSearch.getText().length() > 0) fileSearch.setText("");
            if (searchButton != null) searchButton.setVisibility(searchAvailable() ? View.VISIBLE : View.GONE);
        }
        clearSectionToolbar();
        content.removeAllViews();
        if (currentFolder != null) {
            renderFolder(currentFolder);
            scrollContentToTop();
            return;
        }
        switch (section) {
            case "videos": renderMedia(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "video"); break;
            case "music": renderMedia(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "audio"); break;
            case "documents": renderDocuments(); break;
            case "downloads": renderDownloads(); break;
            default: renderAll(); break;
        }
        scrollContentToTop();
    }

    private void scrollContentToTop() {
        if (contentScroll == null) return;
        contentScroll.post(() -> contentScroll.scrollTo(0, 0));
    }

    private void renderItemsOnly() {
        if (content == null) return;
        // Preserve the reader's place when toggling selection, view mode or loading another page.
        final int savedScrollY = contentScroll == null ? 0 : contentScroll.getScrollY();
        downloadCards.clear(); managedCards.clear();
        downloadsEmptyMessage = null;
        clearSectionToolbar();
        // Replace the existing list before filtering. Otherwise each keystroke appends
        // another copy of the same cards, creating duplicate rows and actions.
        content.removeAllViews();
        if (currentFolder != null) renderFolder(currentFolder);
        else if ("videos".equals(section)) renderMedia(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "video");
        else if ("music".equals(section)) renderMedia(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "audio");
        else if ("downloads".equals(section)) renderDownloads();
        else if ("documents".equals(section)) renderDocuments();
        else renderAll();
        if (contentScroll != null) contentScroll.post(() -> contentScroll.scrollTo(0, savedScrollY));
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
        addHero("Your files", "Videos, music, books and documents.");
        addAction("♢", "Private Vault", "Encrypted files · password and fingerprint",
                () -> startActivity(new Intent(this, VaultActivity.class)));
        addPrimary("Browse a folder", this::pickFolder);
        boolean hasRecentMedia = false;
        if (hasMediaPermission("video")) {
            ArrayList<MediaRow> videos = queryMedia(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "video", "");
            if (!videos.isEmpty()) {
                addSectionLink("Recently added videos", "See all", () -> openSection("videos"));
                for (int i = 0; i < Math.min(3, videos.size()); i++) addMediaRow(videos.get(i), "video");
                hasRecentMedia = true;
            }
        }
        if (hasMediaPermission("audio")) {
            ArrayList<MediaRow> audio = queryMedia(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "audio", "");
            visibleMusic.clear(); visibleMusic.addAll(audio);
            if (!audio.isEmpty()) {
                addSectionLink("Recently added music", "See all", () -> openSection("music"));
                for (int i = 0; i < Math.min(3, audio.size()); i++) addMediaRow(audio.get(i), "audio");
                hasRecentMedia = true;
            }
        }
        if (!hasRecentMedia) addSmallNote("No recent media yet. Use the tabs or choose a folder.");
    }

    private void renderDocuments() {
        addHero("Books and PDFs", "Open a book or document.");
        addAction("PDF", "Open a PDF", "Study notes, manuals and documents", this::pickPdf);
        addAction("Aa", "Read a novel or ebook", "EPUB and TXT books", this::pickBook);
        addRecentDocuments();
        showSelectedFolderHint();
        addSmallNote("Word documents, spreadsheets and file types without a built-in viewer can open in another compatible app if one is installed.");
    }


    /** This screen is app download history only, never a scan of general phone media. */
    private void renderDownloads() {
        // Only Shorts Browser downloads are listed here, never unrelated phone files.
        // The toolbar already names this screen; avoid a second heading.
        if (DownloadPolicy.lowSpace(this)) addSmallNote("Storage is low. Free some space before saving large files.");
        if (selectingDownloads) renderDownloadSelectionBar();
        // Keep filters pinned above the scrolling list so they stay reachable with many files.
        LinearLayout filters = new LinearLayout(this);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        filters.setPadding(0, dp(2), 0, dp(8));
        String[] filterNames = {"All", "Active", "Completed", "Failed"};
        for (String name : filterNames) {
            final String key = name.toLowerCase(Locale.ROOT);
            TextView chip = text(name, 13, downloadsFilter.equals(key) ? bg : ink, true);
            chip.setSingleLine(true);
            chip.setMinHeight(dp(44));
            chip.setSelected(downloadsFilter.equals(key));
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(10), 0, dp(10), 0);
            chip.setContentDescription("Show " + key + " downloads");
            chip.setBackground(round(downloadsFilter.equals(key) ? gold : card2,
                    downloadsFilter.equals(key) ? gold : line, 12));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2, 1f);
            params.setMargins(0, 0, dp(5), 0);
            filters.addView(chip, params);
            chip.setOnClickListener(v -> { downloadsFilter = key; render(); });
        }
        HorizontalScrollView filterRail = new HorizontalScrollView(this);
        filterRail.setFillViewport(true);
        filterRail.setHorizontalScrollBarEnabled(false);
        filterRail.addView(filters);
        sectionToolbar.removeAllViews();
        sectionToolbar.addView(filterRail);
        sectionToolbar.setVisibility(View.VISIBLE);
        filterRail.post(() -> {
            for (int i = 0; i < filters.getChildCount(); i++) {
                View chip = filters.getChildAt(i);
                if (chip.isSelected()) filterRail.scrollTo(Math.max(0, chip.getRight() - filterRail.getWidth()), 0);
            }
        });
        LinearLayout tools = new LinearLayout(this);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        TextView hint = text("New downloads appear automatically", 12, muted, false);
        hint.setSingleLine(true);
        hint.setEllipsize(android.text.TextUtils.TruncateAt.END);
        downloadSummary = hint;
        tools.addView(hint, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView refresh = text("↻  Refresh", 12, gold, true);
        refresh.setGravity(Gravity.CENTER);
        refresh.setContentDescription("Refresh download status");
        refresh.setBackground(round(card2, line, 11));
        refresh.setOnClickListener(v -> { v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); renderItemsOnly(); });
        tools.addView(refresh, new LinearLayout.LayoutParams(dp(97), dp(48)));
        LinearLayout.LayoutParams toolsParams = new LinearLayout.LayoutParams(-1, -2);
        toolsParams.setMargins(0, dp(1), 0, dp(5));
        content.addView(tools, toolsParams);
        ArrayList<DownloadStore.Item> saved = DownloadStore.list(this);
        ArrayList<ManagedDownloadStore.Item> managed = ManagedDownloadStore.list(this);
        String search = fileSearch == null ? "" : fileSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        if (saved.isEmpty() && managed.isEmpty()) {
            addSmallNote("No downloads yet. Open a website and tap its download button, or use Download from link.");
            return;
        }
        for (ManagedDownloadStore.Item item : managed) {
            if (!search.isEmpty() && !item.title.toLowerCase(Locale.ROOT).contains(search)) continue;
            addManagedDownload(item);
        }
        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        for (DownloadStore.Item item : saved) {
            if (!search.isEmpty() && !item.title.toLowerCase(Locale.ROOT).contains(search)) continue;
            addTrackedDownload(manager, item);
        }
        downloadsEmptyMessage = text("No downloads match this filter.", 12, muted, false);
        downloadsEmptyMessage.setPadding(dp(6), dp(12), dp(6), dp(12));
        content.addView(downloadsEmptyMessage);
        refreshDownloadCards(); refreshManagedCards();
        // Library tabs also show files already on the phone.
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

    private static final class ManagedCardState {
        final long id;
        final LinearLayout card;
        final TextView stateText, percent, amount, action, kindLabel;
        final android.widget.ProgressBar bar;
        final android.widget.ImageView art;
        DownloadFileType.Kind detectedKind;
        String iconKey = "";
        ManagedCardState(long id, LinearLayout card, TextView stateText, TextView percent, TextView amount,
                         TextView action, TextView kindLabel, android.widget.ProgressBar bar,
                         android.widget.ImageView art) {
            this.id=id; this.card=card; this.stateText=stateText; this.percent=percent;
            this.amount=amount; this.action=action; this.kindLabel=kindLabel; this.bar=bar; this.art=art;
        }
    }
    private void addManagedDownload(ManagedDownloadStore.Item item) {
        DownloadFileType.Kind initialKind = DownloadFileType.fromMetadata(item.mime, item.title);
        LinearLayout cardView = new LinearLayout(this);
        cardView.setOrientation(LinearLayout.VERTICAL);
        cardView.setPadding(dp(12), dp(11), dp(12), dp(11));
        cardView.setBackground(round(card, line, 15));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.ImageView art = previewView(54);
        art.setImageResource(fileTypeIcon(initialKind));
        art.setContentDescription(initialKind.label + " file type");
        head.addView(art, new LinearLayout.LayoutParams(dp(54), dp(54)));
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView title = text(item.title, 13, ink, true);
        title.setMaxLines(2); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        labels.addView(title);
        TextView status = text(item.detail, 11, muted, false);
        status.setMaxLines(2); labels.addView(status);
        TextView kindLabel = text(initialKind.label, 10, gold, true);
        kindLabel.setSingleLine(true);
        kindLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        kindLabel.setPadding(0, dp(4), 0, 0);
        labels.addView(kindLabel);
        LinearLayout.LayoutParams labelsLp = new LinearLayout.LayoutParams(0, -2, 1f);
        labelsLp.setMargins(dp(11), 0, dp(6), 0);
        head.addView(labels, labelsLp);
        TextView more = text(selectingDownloads ? (selectedDownloads.contains(item.id) ? "☑" : "☐") : "⋮", 25, ink, true);
        more.setGravity(Gravity.CENTER);
        more.setContentDescription("Download options for " + item.title);
        head.addView(more, new LinearLayout.LayoutParams(dp(37), dp(45)));
        more.setOnClickListener(v -> {
            if (selectingDownloads) toggleManagedSelection(item);
            else showManagedActions(item.id, more);
        });
        cardView.addView(head);
        android.widget.ProgressBar bar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(gold));
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(line));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, dp(6));
        barLp.setMargins(0, dp(11), 0, dp(6));
        cardView.addView(bar, barLp);
        LinearLayout foot = new LinearLayout(this);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        TextView amount = text("", 11, muted, false);
        foot.addView(amount, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView percent = text("", 11, gold, true);
        foot.addView(percent);
        TextView action = text("", 12, gold, true);
        action.setSingleLine(true);
        action.setGravity(Gravity.CENTER);
        action.setBackground(round(card2, line, 10));
        LinearLayout.LayoutParams actionLp = new LinearLayout.LayoutParams(dp(86), dp(38));
        actionLp.leftMargin = dp(10); foot.addView(action, actionLp);
        cardView.addView(foot);
        action.setOnClickListener(v -> {
            ManagedDownloadStore.Item updated = ManagedDownloadStore.find(this, item.id);
            if (updated != null) onManagedQuickAction(updated);
        });
        cardView.setOnClickListener(v -> {
            if (selectingDownloads) toggleManagedSelection(item);
            else showManagedActions(item.id, more);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(9);
        content.addView(cardView, lp);
        managedCards.add(new ManagedCardState(item.id, cardView, status, percent, amount, action, kindLabel, bar, art));
    }
    private void toggleManagedSelection(ManagedDownloadStore.Item item) {
        selectingDownloads = true;
        if (!selectedDownloads.add(item.id)) selectedDownloads.remove(item.id);
        renderItemsOnly();
    }
    private void refreshManagedCards() {
        if (!"downloads".equals(section)) return;
        java.util.HashMap<Long, ManagedDownloadStore.Item> snapshot = new java.util.HashMap<>();
        for (ManagedDownloadStore.Item item : ManagedDownloadStore.list(this)) snapshot.put(item.id, item);
        for (ManagedCardState cardState : managedCards) {
            ManagedDownloadStore.Item item = snapshot.get(cardState.id);
            if (item == null) { cardState.card.setVisibility(View.GONE); continue; }
            boolean completed = "completed".equals(item.state);
            boolean failed = "failed".equals(item.state) || "canceled".equals(item.state);
            int statusColor = completed ? Color.rgb(66, 201, 139)
                    : "failed".equals(item.state) ? Color.rgb(216, 92, 92)
                    : "running".equals(item.state) ? gold : muted;
            String label = item.detail.isEmpty() ? item.state : item.detail;
            cardState.stateText.setText(label);
            cardState.stateText.setTextColor(statusColor);
            cardState.amount.setText(DownloadProgress.amount(item.bytes, item.total));
            int percent = DownloadProgress.percent(item.bytes, item.total);
            if (completed) percent = 100;
            cardState.percent.setText(percent < 0 ? "" : percent + "%");
            cardState.percent.setTextColor(statusColor);
            cardState.bar.setIndeterminate(percent < 0 && "running".equals(item.state));
            cardState.bar.setProgress(Math.max(0, percent));
            cardState.bar.setProgressTintList(android.content.res.ColorStateList.valueOf(
                    "failed".equals(item.state) ? Color.rgb(216, 92, 92) : gold));
            cardState.bar.setVisibility(completed ? View.GONE : View.VISIBLE);
            String action = completed ? "Open" :
                    "running".equals(item.state) || "queued".equals(item.state) ? "Pause" :
                    "failed".equals(item.state) ? "Retry" : "Resume";
            cardState.action.setText(action);
            cardState.action.setTextColor(completed ? bg : ink);
            cardState.action.setBackground(round(completed ? gold : card2, completed ? gold : line, 10));
            cardState.action.setContentDescription(action + " download " + item.title);
            // Detect the real file type from saved content once the transfer completes.
            DownloadFileType.Kind fileKind = cardState.detectedKind;
            if (fileKind == null) {
                fileKind = DownloadFileType.fromMetadata(item.mime, item.title);
                if (completed && !item.uri.isEmpty()) {
                    fileKind = classifySavedFile(item.fileUri(), item.mime, item.title);
                    cardState.detectedKind = fileKind;
                }
            }
            cardState.kindLabel.setText(fileKind.label);
            cardState.kindLabel.setTextColor(failed ? Color.rgb(216, 92, 92) : gold);
            int fallback = fileTypeIcon(fileKind);
            String previewKind = previewKind(fileKind);
            String uriText = item.uri;
            String iconKey = fileKind.category + "|" + item.state + "|" + uriText;
            if (!iconKey.equals(cardState.iconKey)) {
                cardState.iconKey = iconKey;
                cardState.art.setContentDescription(fileKind.label + " file type");
                if (completed && !uriText.isEmpty() && !previewKind.isEmpty()) {
                    try {
                        MediaPreviewCache.bind(this, cardState.art, item.fileUri(), previewKind, item.bytes, fallback);
                    } catch (Exception ignored) { styleFileIcon(cardState.art, fallback, item.state); }
                } else styleFileIcon(cardState.art, fallback, item.state);
            }
            if (selectingDownloads) {
                // Refresh selection marks without rebuilding cards and losing scroll position.
                if (cardState.card.getChildCount() > 0) {
                    View head = cardState.card.getChildAt(0);
                    if (head instanceof LinearLayout && ((LinearLayout) head).getChildCount() > 2) {
                        View options = ((LinearLayout) head).getChildAt(2);
                        if (options instanceof TextView) options.setContentDescription(
                                selectedDownloads.contains(item.id) ? "Selected download " + item.title
                                        : "Download options for " + item.title);
                    }
                }
            }
            boolean visible = "all".equals(downloadsFilter)
                    || "completed".equals(downloadsFilter) && completed
                    || "active".equals(downloadsFilter) && ("running".equals(item.state)
                         || "paused".equals(item.state) || "queued".equals(item.state))
                    || "failed".equals(downloadsFilter) && "failed".equals(item.state);
            cardState.card.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
        if (downloadsEmptyMessage != null) {
            int count = 0;
            for (ManagedCardState row : managedCards) if (row.card.getVisibility() == View.VISIBLE) count++;
            for (DownloadCardState row : downloadCards) if (row.card.getVisibility() == View.VISIBLE) count++;
            downloadsEmptyMessage.setVisibility(count > 0 ? View.GONE : View.VISIBLE);
            downloadSummary.setText(count + (count == 1 ? " download" : " downloads") + " · " + downloadsFilter);
        }
    }
    private void styleFileIcon(android.widget.ImageView view, int iconRes, String state) {
        boolean problem = "failed".equals(state) || "canceled".equals(state);
        view.setImageTintList(android.content.res.ColorStateList.valueOf(
                problem ? Color.rgb(216, 92, 92) : gold));
        view.setPadding(dp(12), dp(12), dp(12), dp(12));
        view.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        view.setImageResource(iconRes);
    }
    private String previewKind(DownloadFileType.Kind kind) {
        if (kind == null) return "";
        switch (kind.category) {
            case "video": return "video";
            case "audio": return "audio";
            case "pdf": return "pdf";
            case "book": return "epub";
            default: return "";
        }
    }
    private void onManagedQuickAction(ManagedDownloadStore.Item item) {
        if ("completed".equals(item.state)) {
            if (item.fileUri() == null) { toast("This file is no longer available."); return; }
            openDocumentUri(item.fileUri(), item.title, item.mime);
        } else if ("running".equals(item.state) || "queued".equals(item.state)) {
            ManagedDownloadService.control(this, ManagedDownloadService.ACTION_PAUSE, item.id);
            toast("Pausing download");
        } else {
            ManagedDownloadService.control(this, ManagedDownloadService.ACTION_RESUME, item.id);
            toast("failed".equals(item.state) ? "Retrying from saved data" : "Resuming download");
        }
    }
    private void showManagedActions(long id, View anchor) {
        ManagedDownloadStore.Item item = ManagedDownloadStore.find(this, id);
        if (item == null) { renderItemsOnly(); return; }
        PopupMenu menu = new PopupMenu(this, anchor);
        if ("completed".equals(item.state)) {
            for (String name : new String[]{"Open", "Share", "Rename", "Compress to ZIP", "Save copy as…", "File info", "Delete"})
                menu.getMenu().add(name);
        } else {
            if ("running".equals(item.state) || "queued".equals(item.state)) {
                menu.getMenu().add("Pause");
            } else {
                menu.getMenu().add("failed".equals(item.state) ? "Retry" : "Resume");
                menu.getMenu().add("Restart from beginning");
            }
            menu.getMenu().add("File info");
            menu.getMenu().add("Cancel download");
        }
        menu.setOnMenuItemClickListener(action -> {
            switch (action.getTitle().toString()) {
                case "Open": onManagedQuickAction(item); break;
                case "Pause": ManagedDownloadService.control(this, ManagedDownloadService.ACTION_PAUSE, id); break;
                case "Resume": case "Retry":
                    ManagedDownloadService.control(this, ManagedDownloadService.ACTION_RESUME, id); break;
                case "Restart from beginning": confirmRestartManaged(item); break;
                case "Share": shareFiles(new ArrayList<>(Collections.singletonList(item.fileUri())), "Share download"); break;
                case "Save copy as…": saveCopy(item.fileUri(), item.title); break;
                case "Compress to ZIP": startZip(Collections.singletonList(item.fileUri()), Collections.singletonList(item.title)); break;
                case "Rename": renameManaged(item); break;
                case "File info":
                    new AlertDialog.Builder(this).setTitle("File info")
                        .setMessage("Name: " + item.title + "\nSize: " + formatSize(item.bytes)
                                + "\nStatus: " + item.state + "\nType: " + item.mime
                                + "\nDetails: " + item.detail
                                + "\n" + (item.uri.isEmpty() ? "Not saved yet" : "Saved to Downloads"))
                        .setPositiveButton("Done", null).show(); break;
                case "Cancel download": confirmCancelManaged(item); break;
                case "Delete": confirmDeleteManaged(item); break;
            }
            return true;
        });
        menu.show();
    }
    private void confirmRestartManaged(ManagedDownloadStore.Item item) {
        new AlertDialog.Builder(this).setTitle("Restart download?")
            .setMessage("This discards the incomplete part and downloads the file again from the beginning.")
            .setNegativeButton("Keep partial file", null)
            .setPositiveButton("Restart", (d, w) -> {
                ManagedDownloadService.control(this, ManagedDownloadService.ACTION_RESTART, item.id);
                renderItemsOnly(); toast("Restarting download from the beginning");
            }).show();
    }
    private void confirmCancelManaged(ManagedDownloadStore.Item item) {
        new AlertDialog.Builder(this).setTitle("Cancel download?")
            .setMessage("Stop downloading and remove the incomplete file?")
            .setNegativeButton("Keep", null)
            .setPositiveButton("Cancel download", (d, w) -> {
                ManagedDownloadService.control(this, ManagedDownloadService.ACTION_CANCEL, item.id);
                renderItemsOnly(); toast("Download canceled");
            }).show();
    }
    private void confirmDeleteManaged(ManagedDownloadStore.Item item) {
        new AlertDialog.Builder(this).setTitle("Delete saved file?")
            .setMessage("This permanently deletes the file. This cannot be undone.")
            .setNegativeButton("Keep file", null)
            .setPositiveButton("Delete file", (d, w) -> {
                if (ManagedDownloadService.removeCompleted(this, item)) {
                    ManagedDownloadStore.remove(this, item.id);
                    renderItemsOnly(); toast("File deleted");
                } else toast("Couldn't delete this file. It may already be missing.");
            }).show();
    }
    private void renameManaged(ManagedDownloadStore.Item item) {
        EditText field = new EditText(this); field.setSingleLine(true); field.setText(item.title); field.selectAll();
        new AlertDialog.Builder(this).setTitle("Rename download").setView(field)
                .setNegativeButton("Cancel", null).setPositiveButton("Rename", (d, w) -> {
                    String proposed = field.getText().toString().trim();
                    if (proposed.isEmpty() || proposed.equals(".") || proposed.equals("..")
                            || proposed.contains("/") || proposed.contains("\\")) { toast("Enter a valid filename."); return; }
                    try {
                        String newUri = null;
                        if (Build.VERSION.SDK_INT >= 29) {
                            ContentValues update = new ContentValues();
                            update.put(MediaStore.MediaColumns.DISPLAY_NAME, proposed);
                            if (getContentResolver().update(item.fileUri(), update, null, null) < 1)
                                throw new java.io.IOException("Not updated");
                        } else {
                            java.io.File root = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                            if (root == null) root = getFilesDir();
                            java.io.File original = new java.io.File(root, "shorts_" + item.id + "_" + ManagedDownloadService.safeName(item.title));
                            java.io.File updated = new java.io.File(root, "shorts_" + item.id + "_" + ManagedDownloadService.safeName(proposed));
                            if (!original.renameTo(updated)) throw new java.io.IOException("Unable to rename");
                            newUri = androidx.core.content.FileProvider.getUriForFile(
                                    this, getPackageName() + ".downloads", updated).toString();
                        }
                        ManagedDownloadStore.rename(this, item.id, proposed, newUri);
                        renderItemsOnly(); toast("File renamed");
                    } catch (Exception e) { toast("Couldn't rename file. Check file access."); }
                }).show();
    }

    private void addTrackedDownload(DownloadManager manager, DownloadStore.Item item) {
        DownloadFileType.Kind initialKind = DownloadFileType.fromMetadata(item.mime, item.title);
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(13), dp(13), dp(13), dp(13));
        tile.setBackground(round(card, line, 16));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.ImageView fileIcon = previewView(56);
        fileIcon.setImageResource(fileTypeIcon(initialKind));
        fileIcon.setContentDescription(initialKind.label + " file type");
        head.addView(fileIcon, new LinearLayout.LayoutParams(dp(56), dp(56)));
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(item.title, 13, ink, true);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        labels.addView(name);
        TextView stateLabel = text("Checking download", 11, muted, false);
        labels.addView(stateLabel);
        TextView kindLabel = text(initialKind.label, 10, gold, true);
        kindLabel.setSingleLine(true);
        kindLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        kindLabel.setPadding(0, dp(4), 0, 0);
        labels.addView(kindLabel);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(0, -2, 1f);
        labelParams.setMargins(dp(10), 0, dp(6), 0);
        head.addView(labels, labelParams);
        TextView percent = text("", 12, gold, true);
        head.addView(percent);
        TextView options = text(selectingDownloads ? (selectedDownloads.contains(item.id) ? "☑" : "☐") : "⋮", 25, ink, true);
        options.setGravity(Gravity.CENTER);
        options.setContentDescription("Download options for " + item.title);
        head.addView(options, new LinearLayout.LayoutParams(dp(37), dp(43)));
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
        options.setOnClickListener(v -> {
            if (selectingDownloads) toggleDownloadSelection(item);
            else showDownloadActions(manager, item, model.state, model.detail);
        });
        tile.setContentDescription(item.title + ". Download status and options.");
        tile.setClickable(true);
        tile.setFocusable(true);
        tile.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            if (selectingDownloads) toggleDownloadSelection(item);
            else showDownloadActions(manager, item, model.state, model.detail);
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
            for (ManagedCardState row : managedCards)
                if (row.card.getVisibility() == View.VISIBLE) { anyVisible = true; break; }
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
        int statusColor = state == DownloadManager.STATUS_SUCCESSFUL ? Color.rgb(66, 201, 139)
                : state == DownloadManager.STATUS_FAILED || state == -1 ? Color.rgb(216, 92, 92)
                : state == DownloadManager.STATUS_RUNNING ? gold : muted;
        row.stateLabel.setTextColor(statusColor);
        row.percentLabel.setTextColor(statusColor == muted ? gold : statusColor);
        row.openButton.setVisibility(state == DownloadManager.STATUS_SUCCESSFUL ? View.VISIBLE : View.GONE);
        if (state == DownloadManager.STATUS_SUCCESSFUL && row.detectedKind == null) {
            row.detectedKind = detectDownloadedType(row.item);
        }
        DownloadFileType.Kind fileKind = row.detectedKind != null ? row.detectedKind
                : DownloadFileType.fromMetadata(row.item.mime, row.item.title);
        row.openButton.setText("application/vnd.android.package-archive".equals(fileKind.mime) ? "Install APK  ↗"
                : "application/zip".equals(fileKind.mime) ? "Open ZIP  ↗"
                : "application/epub+zip".equals(fileKind.mime) ? "Read book  ↗" : "Open file  ↗");
        row.kindLabel.setText(fileKind.label);
        row.kindLabel.setTextColor(state == DownloadManager.STATUS_FAILED ? Color.rgb(216, 92, 92) : gold);
        row.icon.setContentDescription(fileKind.label + " file type");
        int fallback = fileTypeIcon(fileKind);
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
        row.bar.setProgressTintList(android.content.res.ColorStateList.valueOf(
                state == DownloadManager.STATUS_FAILED ? Color.rgb(216, 92, 92)
                        : state == DownloadManager.STATUS_SUCCESSFUL ? Color.rgb(66, 201, 139) : gold));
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
            return classifySavedFile(file, manager.getMimeTypeForDownloadedFile(item.id), item.title);
        } catch (Exception ignored) {
            return DownloadFileType.fromMetadata(item.mime, item.title);
        }
    }

    private DownloadFileType.Kind classifySavedFile(Uri file, String mime, String title) {
        try {
            byte[] header = new byte[80];
            int count;
            try (InputStream stream = getContentResolver().openInputStream(file)) {
                count = stream == null ? -1 : stream.read(header);
            }
            return DownloadFileType.classify(mime, title, header, count);
        } catch (Exception ignored) {
            return DownloadFileType.fromMetadata(mime, title);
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
            if ("application/vnd.android.package-archive".equals(kind.mime)) {
                ApkInstaller.install(this, saved);
                return;
            }
            if ("application/zip".equals(kind.mime)) {
                Intent archive = new Intent(this, ArchiveManagerActivity.class).setData(saved)
                        .putExtra("displayName", item.title)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(archive);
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
        if (completed) {
            choices.add("Open file");
            choices.add("Share");
            choices.add("Save copy as…");
            choices.add("Compress to ZIP");
            choices.add("File info");
        }
        if (active) choices.add("Pause / resume details");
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
                        case "Share": {
                            Uri saved = manager == null ? null : manager.getUriForDownloadedFile(item.id);
                            if (saved == null) toast("This file is no longer available.");
                            else shareFiles(new ArrayList<>(Collections.singletonList(saved)), "Share download");
                            break;
                        }
                        case "Save copy as…": {
                            Uri saved = manager == null ? null : manager.getUriForDownloadedFile(item.id);
                            if (saved == null) toast("This file is no longer available.");
                            else saveCopy(saved, item.title);
                            break;
                        }
                        case "Compress to ZIP": {
                            Uri saved = manager == null ? null : manager.getUriForDownloadedFile(item.id);
                            if (saved == null) toast("This file is no longer available.");
                            else startZip(Collections.singletonList(saved), Collections.singletonList(item.title));
                            break;
                        }
                        case "File info": {
                            Uri saved = manager == null ? null : manager.getUriForDownloadedFile(item.id);
                            new AlertDialog.Builder(this).setTitle("File info")
                                .setMessage("Name: " + item.title + "\n" + detail
                                        + "\nType: " + detectDownloadedType(item).mime
                                        + "\n" + (saved == null ? "Missing file" : "Saved on this device"))
                                .setPositiveButton("Done", null).show();
                            break;
                        }
                        case "Pause / resume details":
                            new AlertDialog.Builder(this).setTitle("Download controls")
                                .setMessage("This transfer was started with Android's download service, which controls its own network pauses and automatic resumes. It doesn't allow apps to manually pause an existing transfer. New managed downloads offer manual pause and resume.")
                                .setPositiveButton("OK", null).show();
                            break;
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
                                            toast("Download canceled");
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
                                                toast("File deleted");
                                            } else toast("This file couldn't be deleted. Check your Downloads folder.");
                                        } catch (Exception ex) { toast("Could not delete this file."); }
                                    }).show();
                            break;
                        default: break;
                    }
                }).show();
    }

    private void selectAllVisibleDownloads() {
        String search = fileSearch == null ? "" : fileSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        for (ManagedDownloadStore.Item item : ManagedDownloadStore.list(this)) {
            if (!item.title.toLowerCase(Locale.ROOT).contains(search)) continue;
            if ("all".equals(downloadsFilter)
                    || "completed".equals(downloadsFilter) && "completed".equals(item.state)
                    || "active".equals(downloadsFilter) && ("running".equals(item.state)
                        || "queued".equals(item.state) || "paused".equals(item.state))
                    || "failed".equals(downloadsFilter) && "failed".equals(item.state))
                selectedDownloads.add(item.id);
        }
        ArrayList<DownloadStore.Item> legacy = DownloadStore.list(this);
        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        if (manager == null || legacy.isEmpty()) return;
        long[] ids = new long[legacy.size()];
        java.util.HashMap<Long, String> names = new java.util.HashMap<>();
        int j = 0;
        for (DownloadStore.Item item : legacy) { ids[j++] = item.id; names.put(item.id, item.title); }
        try (Cursor cursor = manager.query(new DownloadManager.Query().setFilterById(ids))) {
            if (cursor != null) {
                int idCol = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_ID);
                int statusCol = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS);
                while (cursor.moveToNext()) {
                    long id = cursor.getLong(idCol);
                    String title = names.remove(id);
                    if (title == null || !title.toLowerCase(Locale.ROOT).contains(search)) continue;
                    int status = cursor.getInt(statusCol);
                    if ("all".equals(downloadsFilter)
                            || "completed".equals(downloadsFilter) && status == DownloadManager.STATUS_SUCCESSFUL
                            || "active".equals(downloadsFilter) && (status == DownloadManager.STATUS_RUNNING
                                || status == DownloadManager.STATUS_PAUSED || status == DownloadManager.STATUS_PENDING)
                            || "failed".equals(downloadsFilter) && status == DownloadManager.STATUS_FAILED)
                        selectedDownloads.add(id);
                }
            }
        } catch (Exception ignored) { }
        if ("all".equals(downloadsFilter) || "failed".equals(downloadsFilter))
            for (long missing : names.keySet()) if (names.get(missing).toLowerCase(Locale.ROOT).contains(search))
                selectedDownloads.add(missing);
    }

    private void toggleDownloadSelection(DownloadStore.Item item) {
        selectingDownloads = true;
        if (!selectedDownloads.add(item.id)) selectedDownloads.remove(item.id);
        renderItemsOnly();
    }
    private void renderDownloadSelectionBar() {
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.addView(text(selectedDownloads.size() + " selected", 12, gold, true), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView delete = text("Delete", 12, Color.rgb(250, 137, 130), true);
        delete.setPadding(dp(8), dp(10), dp(8), dp(10));
        delete.setOnClickListener(v -> confirmDeleteSelectedDownloads());
        toolbar.addView(delete);
        TextView dismiss = text("Cancel", 12, muted, true);
        dismiss.setPadding(dp(8), dp(10), dp(4), dp(10));
        dismiss.setOnClickListener(v -> { selectedDownloads.clear(); selectingDownloads = false; renderItemsOnly(); });
        toolbar.addView(dismiss);
        content.addView(toolbar, new LinearLayout.LayoutParams(-1, dp(49)));
    }
    private void confirmDeleteSelectedDownloads() {
        if (selectedDownloads.isEmpty()) { toast("Choose downloads first."); return; }
        int count = selectedDownloads.size();
        new AlertDialog.Builder(this).setTitle("Delete " + count + (count == 1 ? " download?" : " downloads?"))
            .setMessage("Completed files will be deleted, and active transfers will be canceled. This can't be undone.")
            .setNegativeButton("Keep files", null)
            .setPositiveButton("Delete", (d, w) -> {
                DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                int removed = 0;
                int actualFilesDeleted = 0;
                for (long id : new HashSet<>(selectedDownloads)) {
                    ManagedDownloadStore.Item managed = ManagedDownloadStore.find(this, id);
                    if (managed != null) {
                        if ("completed".equals(managed.state)) {
                            if (ManagedDownloadService.removeCompleted(this, managed)) {
                                ManagedDownloadStore.remove(this, id); removed++; actualFilesDeleted++;
                            }
                        } else {
                            ManagedDownloadService.control(this, ManagedDownloadService.ACTION_CANCEL, id);
                            removed++;
                        }
                    } else if (manager != null) {
                        try { if (manager.remove(id) > 0) { DownloadStore.remove(this, id); removed++; actualFilesDeleted++; } }
                        catch (Exception ignored) { }
                    }
                }
                selectedDownloads.clear(); selectingDownloads = false;
                renderItemsOnly();
                toast(removed == 0 ? "Nothing removed. Check file access." :
                        actualFilesDeleted == 0 ? (removed == 1 ? "Download canceled" : removed + " downloads canceled") :
                        (actualFilesDeleted == 1 ? "File deleted" : actualFilesDeleted + " files deleted"));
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
        displayedMedia.clear(); displayedMedia.addAll(rows);
        selectedMedia.retainAll(mediaKeys(rows));
        if (selectingMedia) renderMediaSelectionBar();
        if ("audio".equals(kind)) { visibleMusic.clear(); visibleMusic.addAll(rows); }
        if ("video".equals(kind)) { visibleVideos.clear(); visibleVideos.addAll(rows); }
        int limit = Math.min(rows.size(), mediaLimit);
        addMediaToolbar(kind, rows, limit, search);
        int shown = 0;
        if (gridMedia) {
            int available = content.getWidth() > 0 ? content.getWidth() : dp(getResources().getConfiguration().screenWidthDp - 32);
            int columns = Math.max(1, Math.min(6, available / dp(136)));
            GridLayout grid = new GridLayout(this);
            grid.setColumnCount(columns);
            int width = available / columns;
            for (int i = 0; i < limit; i++) {
                addGridMediaRow(grid, rows.get(i), kind, width);
                shown++;
            }
            content.addView(grid);
        } else {
            String lastDay = "";
            for (int i = 0; i < limit; i++) {
                MediaRow row = rows.get(i);
                if (row.dateAdded > 0 && ("Newest first".equals(mediaSort) || "Oldest first".equals(mediaSort))) {
                    String day = new java.text.SimpleDateFormat("EEE, MMM d", Locale.getDefault())
                            .format(new java.util.Date(row.dateAdded * 1000L));
                    if (!day.equals(lastDay)) { addMediaDateHeading(day, row.dateAdded); lastDay = day; }
                }
                addMediaRow(row, kind); shown++;
            }
        }
        if (shown == 0) addSmallNote(search.isEmpty() ? "No matching files were found. Try Browse a folder or Open a file." : "No files match that name.");
        addLoadMore(shown, rows.size(), kind);
        if (rows.size() >= 200) addSmallNote("Showing up to 200 files. Use search or browse a folder to find older items.");
        addSecondary("Browse another folder", this::pickFolder);
    }

    private void addMediaToolbar(String kind, ArrayList<MediaRow> rows, int limit, String search) {
        boolean audio = "audio".equals(kind);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, 0, 0, dp(7));
        String noun = audio ? (rows.size() == 1 ? " track" : " tracks") : (rows.size() == 1 ? " video" : " videos");
        String count = search.isEmpty()
                ? rows.size() + noun + (limit < rows.size() ? " · " + limit + " shown" : "")
                : rows.size() + (rows.size() == 1 ? " result" : " results");
        TextView summary = text(count, 11, muted, false);
        summary.setSingleLine(true);
        summary.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bar.addView(summary, new LinearLayout.LayoutParams(0, -2, 1f));
        if (audio && !rows.isEmpty()) {
            TextView play = text("▶ Play all", 12, gold, true);
            play.setSingleLine(true);
            play.setGravity(Gravity.CENTER);
            play.setMinHeight(dp(44));
            play.setPadding(dp(11), 0, dp(11), 0);
            play.setBackground(round(card2, line, 10));
            play.setContentDescription("Play all " + rows.size() + " tracks");
            play.setOnClickListener(v -> {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                openMusicWithQueue(rows.get(0), rows);
            });
            LinearLayout.LayoutParams playLp = new LinearLayout.LayoutParams(-2, dp(44));
            playLp.leftMargin = dp(7);
            bar.addView(play, playLp);
        }
        String sortLabel = mediaSort.equals("Oldest first") ? "Oldest"
                : mediaSort.equals("Name A–Z") ? "A–Z"
                : mediaSort.equals("Largest first") ? "Size" : "Newest";
        TextView sort = text("Sort: " + sortLabel, 12, ink, true);
        sort.setSingleLine(true);
        sort.setGravity(Gravity.CENTER);
        sort.setMinHeight(dp(44));
        sort.setPadding(dp(11), 0, dp(11), 0);
        sort.setBackground(round(card2, line, 10));
        sort.setContentDescription("Sort files, currently " + mediaSort);
        sort.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            showSortDialog();
        });
        LinearLayout.LayoutParams sortLp = new LinearLayout.LayoutParams(-2, dp(44));
        sortLp.leftMargin = dp(7);
        bar.addView(sort, sortLp);
        sectionToolbar.removeAllViews();
        sectionToolbar.addView(bar);
        sectionToolbar.setVisibility(View.VISIBLE);
    }

    private void addLoadMore(int shown, int total, String kind) {
        if (shown == 0 || shown >= total) return;
        boolean audio = "audio".equals(kind);
        int remaining = total - shown;
        TextView more = text("Load " + Math.min(MEDIA_PAGE, remaining) + " more " + (audio ? "tracks" : "videos")
                + " · " + remaining + " left", 12, gold, true);
        more.setGravity(Gravity.CENTER);
        more.setMinHeight(dp(48));
        more.setBackground(round(card2, line, 12));
        more.setContentDescription("Load more " + (audio ? "tracks" : "videos") + ", " + remaining + " remaining");
        more.setOnClickListener(v -> {
            mediaLimit = Math.min(total, mediaLimit + MEDIA_PAGE);
            renderItemsOnly();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(48));
        lp.setMargins(0, dp(3), 0, dp(7));
        content.addView(more, lp);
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
        if ("video".equals(kind)) projection = new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE, MediaStore.Video.VideoColumns.DURATION, MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns.DATE_ADDED};
        else projection = new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE, MediaStore.Audio.AudioColumns.DURATION, MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns.DATE_ADDED};
        String normalizedFilter = nameFilter == null ? "" : nameFilter.trim();
        String selection = normalizedFilter.isEmpty() ? null : MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?";
        String[] selectionArgs = normalizedFilter.isEmpty() ? null : new String[]{"%" + normalizedFilter + "%"};
        String order = "Name A–Z".equals(mediaSort) ? MediaStore.MediaColumns.DISPLAY_NAME + " ASC"
                : "Largest first".equals(mediaSort) ? MediaStore.MediaColumns.SIZE + " DESC"
                : "Oldest first".equals(mediaSort) ? MediaStore.MediaColumns.DATE_ADDED + " ASC"
                : MediaStore.MediaColumns.DATE_ADDED + " DESC";
        try (Cursor cursor = getContentResolver().query(collection, projection, selection, selectionArgs, order)) {
            if (cursor == null) return rows;
            int idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID);
            int nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME);
            int sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE);
            int durCol = cursor.getColumnIndex("duration");
            int modifiedCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED);
            int addedCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED);
            while (cursor.moveToNext() && rows.size() < 200) {
                long id = cursor.getLong(idCol);
                String name = cursor.getString(nameCol);
                Uri itemUri = Uri.withAppendedPath(collection, String.valueOf(id));
                long size = sizeCol >= 0 ? cursor.getLong(sizeCol) : 0;
                long duration = durCol >= 0 ? cursor.getLong(durCol) : 0;
                long modified = modifiedCol >= 0 ? cursor.getLong(modifiedCol) : 0;
                long added = addedCol >= 0 ? cursor.getLong(addedCol) : 0;
                rows.add(new MediaRow(itemUri, name == null ? "Untitled file" : name, size, duration, kind,
                        size ^ (modified << 1), added));
            }
        } catch (SecurityException e) { toast("Android hasn't granted access to these files."); }
        catch (Exception e) { toast("Couldn't read the media library."); }
        return rows;
    }

    private void addMediaDateHeading(String day, long dateSeconds) {
        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setPadding(dp(12), 0, dp(8), 0);
        heading.setBackground(round(card2, line, 12));
        TextView title = text(day, 12, ink, true);
        title.setLetterSpacing(0.025f);
        title.setGravity(Gravity.CENTER_VERTICAL);
        heading.addView(title, new LinearLayout.LayoutParams(0, dp(40), 1f));
        // Date-group checkboxes should only appear after the user chooses Select
        // or Select all from the menu. The normal library is a clean browse view.
        if (selectingMedia) {
            java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("yyyyMMdd", Locale.ROOT);
            String groupDay = fmt.format(new java.util.Date(dateSeconds * 1000L));
            ArrayList<MediaRow> group = new ArrayList<>();
            for (MediaRow row : displayedMedia) {
                if (row.dateAdded > 0 && groupDay.equals(fmt.format(new java.util.Date(row.dateAdded * 1000L))))
                    group.add(row);
            }
            boolean allChosen = !group.isEmpty();
            for (MediaRow row : group) if (!selectedMedia.contains(row.uri.toString())) allChosen = false;
            TextView select = text(allChosen ? "☑" : "☐", 21, gold, true);
            select.setGravity(Gravity.CENTER);
            select.setContentDescription((allChosen ? "Deselect" : "Select") + " all files from " + day);
            select.setOnClickListener(v -> {
                boolean entireGroupChosen = true;
                for (MediaRow row : group) if (!selectedMedia.contains(row.uri.toString())) entireGroupChosen = false;
                for (MediaRow row : group) {
                    if (entireGroupChosen) selectedMedia.remove(row.uri.toString());
                    else selectedMedia.add(row.uri.toString());
                }
                renderItemsOnly();
            });
            heading.addView(select, new LinearLayout.LayoutParams(dp(42), dp(40)));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(42));
        lp.setMargins(0, dp(6), 0, dp(9));
        content.addView(heading, lp);
    }

    private void addMediaRow(MediaRow row, String kind) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(10), dp(9), dp(8), dp(9));
        item.setBackground(round(selectedMedia.contains(row.uri.toString()) ? card2 : card, line, 14));
        android.widget.ImageView art = previewView(66);
        item.addView(art, new LinearLayout.LayoutParams(dp(66), dp(66)));
        MediaPreviewCache.bind(this, art, row.uri, kind, row.revision,
                "video".equals(kind) ? R.drawable.ic_file_video : R.drawable.ic_file_audio);
        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(row.name, 13, ink, true);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        details.addView(name);
        details.addView(text(formatSize(row.size) + (row.duration > 0 ? " · " + formatDuration(row.duration) : ""), 10, muted, false));
        LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(0, -2, 1f);
        detailParams.setMargins(dp(12), 0, dp(5), 0);
        item.addView(details, detailParams);
        TextView options = text(selectingMedia ? (selectedMedia.contains(row.uri.toString()) ? "☑" : "☐") : "⋮", 24, ink, false);
        options.setGravity(Gravity.CENTER);
        options.setBackground(round(card2, line, 10));
        options.setContentDescription("File options for " + row.name);
        item.addView(options, new LinearLayout.LayoutParams(dp(38), dp(48)));
        options.setOnClickListener(v -> {
            if (selectingMedia) toggleMediaSelection(row);
            else showMediaActions(row, options);
        });
        item.setOnClickListener(v -> {
            if (selectingMedia) toggleMediaSelection(row);
            else openMediaRow(row, kind);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(7);
        content.addView(item, lp);
    }

    private void addGridMediaRow(GridLayout grid, MediaRow row, String kind, int width) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setPadding(dp(5), dp(5), dp(5), dp(7));
        cell.setBackground(round(selectedMedia.contains(row.uri.toString()) ? card2 : card, line, 12));
        android.widget.FrameLayout cover = new android.widget.FrameLayout(this);
        android.widget.ImageView art = previewView(width - dp(14));
        art.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        int side = Math.max(dp(72), width - dp(15));
        cover.addView(art, new android.widget.FrameLayout.LayoutParams(-1, "video".equals(kind) ? side * 9 / 16 : side));
        MediaPreviewCache.bind(this, art, row.uri, kind, row.revision,
                "video".equals(kind) ? R.drawable.ic_file_video : R.drawable.ic_file_audio);
        TextView options = text(selectingMedia ? (selectedMedia.contains(row.uri.toString()) ? "☑" : "☐") : "⋮", 23, ink, true);
        options.setGravity(Gravity.CENTER);
        options.setBackground(round(card2, line, 9));
        android.widget.FrameLayout.LayoutParams optionsLp = new android.widget.FrameLayout.LayoutParams(dp(35), dp(37), Gravity.TOP | Gravity.RIGHT);
        cover.addView(options, optionsLp);
        options.setContentDescription("File options for " + row.name);
        options.setOnClickListener(v -> { if (selectingMedia) toggleMediaSelection(row); else showMediaActions(row, options); });
        cell.addView(cover);
        TextView name = text(row.name, 11, ink, true);
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        cell.addView(name);
        cell.addView(text(formatSize(row.size), 10, muted, false));
        cell.setOnClickListener(v -> { if (selectingMedia) toggleMediaSelection(row); else openMediaRow(row, kind); });
        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = width - dp(5); params.height = -2;
        params.setMargins(dp(2), dp(2), dp(2), dp(6));
        grid.addView(cell, params);
    }

    private void openMediaRow(MediaRow row, String kind) {
        if ("audio".equals(kind)) openMusicWithQueue(row, visibleMusic);
        else if ("video".equals(kind)) openVideoWithQueue(row, visibleVideos);
    }

    private boolean isMediaSection() { return "music".equals(section) || "videos".equals(section); }
    private boolean isManagedSection() { return isMediaSection() || "downloads".equals(section); }
    private HashSet<String> mediaKeys(ArrayList<MediaRow> rows) {
        HashSet<String> keys = new HashSet<>();
        for (MediaRow row : rows) keys.add(row.uri.toString());
        return keys;
    }
    private void showLibraryMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        if (isMediaSection()) {
            menu.getMenu().add(gridMedia ? "List view" : "Grid view");
            menu.getMenu().add("Sort by");
            menu.getMenu().add("Select all");
            if (selectingMedia) menu.getMenu().add("Cancel selection");
        } else if ("downloads".equals(section)) {
            menu.getMenu().add("Select all");
            if (selectingDownloads) menu.getMenu().add("Cancel selection");
        }
        menu.setOnMenuItemClickListener(entry -> {
            String label = entry.getTitle().toString();
            switch (label) {
                case "List view": gridMedia = false; renderItemsOnly(); break;
                case "Grid view": gridMedia = true; renderItemsOnly(); break;
                case "Sort by": showSortDialog(); break;
                case "Select all":
                    if (isMediaSection()) {
                        selectingMedia = true;
                        selectedMedia.clear(); selectedMedia.addAll(mediaKeys(displayedMedia));
                    } else {
                        selectingDownloads = true;
                        selectedDownloads.clear();
                        selectAllVisibleDownloads();
                    }
                    renderItemsOnly(); break;
                case "Cancel selection":
                    selectingMedia = false; selectingDownloads = false;
                    selectedMedia.clear(); selectedDownloads.clear(); renderItemsOnly(); break;
            }
            return true;
        });
        menu.show();
    }
    private void showSortDialog() {
        String[] options = {"Newest first", "Oldest first", "Name A–Z", "Largest first"};
        new AlertDialog.Builder(this).setTitle("Sort by").setSingleChoiceItems(options,
                java.util.Arrays.asList(options).indexOf(mediaSort), (dialog, which) -> {
                    mediaSort = options[which]; mediaLimit = MEDIA_PAGE; dialog.dismiss();
                    renderItemsOnly(); scrollContentToTop();
                }).setNegativeButton("Cancel", null).show();
    }
    private void toggleMediaSelection(MediaRow row) {
        selectingMedia = true;
        String key = row.uri.toString();
        if (!selectedMedia.add(key)) selectedMedia.remove(key);
        renderItemsOnly();
    }
    private ArrayList<MediaRow> chosenMedia() {
        ArrayList<MediaRow> chosen = new ArrayList<>();
        for (MediaRow row : displayedMedia) if (selectedMedia.contains(row.uri.toString())) chosen.add(row);
        return chosen;
    }
    private void renderMediaSelectionBar() {
        LinearLayout tools = new LinearLayout(this);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        TextView counter = text(selectedMedia.size() + " selected", 12, gold, true);
        tools.addView(counter, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView share = text("Share", 12, ink, true);
        share.setPadding(dp(7), dp(12), dp(7), dp(12));
        share.setOnClickListener(v -> shareFiles(selectedMediaUris(), "Share files"));
        tools.addView(share);
        TextView delete = text("Delete", 12, Color.rgb(250, 137, 130), true);
        delete.setPadding(dp(7), dp(12), dp(7), dp(12));
        delete.setOnClickListener(v -> deleteSelectedMedia(chosenMedia()));
        tools.addView(delete);
        TextView cancel = text("Cancel", 12, muted, true);
        cancel.setPadding(dp(7), dp(12), dp(2), dp(12));
        cancel.setOnClickListener(v -> { selectingMedia = false; selectedMedia.clear(); renderItemsOnly(); });
        tools.addView(cancel);
        content.addView(tools, new LinearLayout.LayoutParams(-1, dp(50)));
    }
    private ArrayList<Uri> selectedMediaUris() {
        ArrayList<Uri> uris = new ArrayList<>();
        for (MediaRow row : chosenMedia()) uris.add(row.uri);
        return uris;
    }
    private void showMediaActions(MediaRow row, View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        String[] actions = {"Select", "Share", "Rename", "Compress to ZIP", "File info", "Delete"};
        for (String action : actions) menu.getMenu().add(action);
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getTitle().toString()) {
                case "Select": toggleMediaSelection(row); break;
                case "Share": shareFiles(new ArrayList<>(Collections.singletonList(row.uri)), "Share file"); break;
                case "Rename": requestRename(row); break;
                case "Compress to ZIP": startZip(Collections.singletonList(row.uri), Collections.singletonList(row.name)); break;
                case "File info": showMediaInfo(row); break;
                case "Delete": deleteSelectedMedia(new ArrayList<>(Collections.singletonList(row))); break;
            }
            return true;
        });
        menu.show();
    }
    private void shareFiles(ArrayList<Uri> uris, String title) {
        if (uris.isEmpty()) { toast("Choose at least one file."); return; }
        Intent send = new Intent(uris.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE);
        send.setType("*/*");
        if (uris.size() == 1) send.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        else send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        android.content.ClipData grants = null;
        for (Uri uri : uris) {
            if (grants == null) grants = android.content.ClipData.newRawUri("Shared file", uri);
            else grants.addItem(new android.content.ClipData.Item(uri));
        }
        send.setClipData(grants);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(Intent.createChooser(send, title)); }
        catch (Exception e) { toast("No app is available to share this file."); }
    }
    private void showMediaInfo(MediaRow row) {
        String mime = getContentResolver().getType(row.uri);
        String info = "Name: " + row.name + "\nSize: " + formatSize(row.size)
                + "\nType: " + (mime == null ? row.type : mime)
                + (row.duration > 0 ? "\nDuration: " + formatDuration(row.duration) : "")
                + "\nSaved on this device";
        new AlertDialog.Builder(this).setTitle("File info").setMessage(info)
                .setPositiveButton("Done", null).show();
    }
    private void requestRename(MediaRow row) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(row.name);
        input.selectAll();
        input.setPadding(dp(16), dp(14), dp(16), dp(14));
        new AlertDialog.Builder(this).setTitle("Rename file")
                .setView(input).setNegativeButton("Cancel", null)
                .setPositiveButton("Rename", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty() || name.equals(".") || name.equals("..") || name.contains("/") || name.contains("\\")) {
                        toast("Enter a valid filename."); return;
                    }
                    pendingRename = row; pendingNewName = name;
                    if (Build.VERSION.SDK_INT >= 30) {
                        try {
                            android.app.PendingIntent permission = MediaStore.createWriteRequest(
                                    getContentResolver(), Collections.singletonList(row.uri));
                            startIntentSenderForResult(permission.getIntentSender(), REQ_RENAME_MEDIA,
                                    null, 0, 0, 0);
                        } catch (Exception e) { toast("Android couldn't request permission to rename this file."); }
                    } else applyRename();
                }).show();
    }
    private void applyRename() {
        if (pendingRename == null || pendingNewName == null) return;
        try {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, pendingNewName);
            if (getContentResolver().update(pendingRename.uri, values, null, null) > 0) {
                toast("File renamed"); renderItemsOnly();
            } else toast("Rename wasn't completed.");
        } catch (SecurityException e) { toast("Android denied permission to rename this file."); }
        catch (Exception e) { toast("Couldn't rename this file."); }
        finally { pendingRename = null; pendingNewName = null; }
    }
    private void deleteSelectedMedia(ArrayList<MediaRow> rows) {
        if (rows.isEmpty()) { toast("Choose files first."); return; }
        ArrayList<Uri> uris = new ArrayList<>();
        for (MediaRow row : rows) uris.add(row.uri);
        new AlertDialog.Builder(this).setTitle(rows.size() == 1 ? "Delete file?" : "Delete " + rows.size() + " files?")
                .setMessage("Android may ask you to confirm. Deleted files may not be recoverable.")
                .setNegativeButton("Keep", null).setPositiveButton("Delete", (d, w) -> {
                    pendingDeleteUris.clear(); pendingDeleteUris.addAll(uris);
                    if (Build.VERSION.SDK_INT >= 30) {
                        try {
                            android.app.PendingIntent request = MediaStore.createDeleteRequest(getContentResolver(), uris);
                            startIntentSenderForResult(request.getIntentSender(), REQ_DELETE_MEDIA, null, 0, 0, 0);
                        } catch (Exception e) { toast("Android couldn't request permission to delete these files."); }
                    } else performLegacyMediaDelete();
                }).show();
    }
    private void performLegacyMediaDelete() {
        int deleted = 0;
        for (Uri uri : pendingDeleteUris) {
            try { if (getContentResolver().delete(uri, null, null) > 0) deleted++; }
            catch (Exception ignored) { }
        }
        pendingDeleteUris.clear();
        if (deleted > 0) toast(deleted == 1 ? "File deleted" : deleted + " files deleted");
        else toast("No files deleted. Check Android's file permissions.");
        selectedMedia.clear(); selectingMedia = false;
        renderItemsOnly();
    }
    private void startZip(java.util.List<Uri> uris, java.util.List<String> names) {
        if (uris.isEmpty()) { toast("Choose a file first."); return; }
        pendingZipUris.clear(); pendingZipUris.addAll(uris);
        pendingZipNames.clear(); pendingZipNames.addAll(names);
        Intent output = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        output.addCategory(Intent.CATEGORY_OPENABLE);
        output.setType("application/zip");
        output.putExtra(Intent.EXTRA_TITLE, "Shorts_media.zip");
        launchPicker(output, REQ_EXPORT_ZIP);
    }
    private void writeZip(Uri destination) {
        ArrayList<Uri> inputs = new ArrayList<>(pendingZipUris);
        ArrayList<String> names = new ArrayList<>(pendingZipNames);
        pendingZipUris.clear(); pendingZipNames.clear();
        new Thread(() -> {
            boolean okay = false;
            try (OutputStream output = getContentResolver().openOutputStream(destination, "w");
                 ZipOutputStream zip = new ZipOutputStream(output)) {
                byte[] buffer = new byte[64 * 1024];
                HashSet<String> used = new HashSet<>();
                for (int i = 0; i < inputs.size(); i++) {
                    String name = names.get(i).replace('/', '_').replace('\\', '_');
                    if (name.isEmpty()) name = "file_" + (i + 1);
                    String unique = name; int serial = 2;
                    while (!used.add(unique)) unique = serial++ + "_" + name;
                    try (InputStream source = getContentResolver().openInputStream(inputs.get(i))) {
                        if (source == null) throw new java.io.IOException("Source unavailable");
                        zip.putNextEntry(new ZipEntry(unique));
                        int read;
                        while ((read = source.read(buffer)) != -1) zip.write(buffer, 0, read);
                        zip.closeEntry();
                    }
                }
                okay = true;
            } catch (Exception ignored) { }
            final boolean result = okay;
            runOnUiThread(() -> toast(result ? "ZIP saved" : "Could not create ZIP. Check access and free space."));
        }, "ShortsZipWriter").start();
    }
    private void saveCopy(Uri source, String name) {
        pendingCopyUri = source; pendingCopyName = name;
        Intent output = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        output.addCategory(Intent.CATEGORY_OPENABLE);
        output.setType(getContentResolver().getType(source) == null ? "application/octet-stream" : getContentResolver().getType(source));
        output.putExtra(Intent.EXTRA_TITLE, name);
        launchPicker(output, REQ_SAVE_COPY);
    }
    private void writeCopy(Uri target) {
        Uri original = pendingCopyUri;
        pendingCopyUri = null; pendingCopyName = null;
        if (original == null) return;
        new Thread(() -> {
            boolean success = false;
            try (InputStream input = getContentResolver().openInputStream(original);
                 OutputStream output = getContentResolver().openOutputStream(target, "w")) {
                if (input == null || output == null) throw new java.io.IOException("File access unavailable");
                byte[] buffer = new byte[64 * 1024]; int count;
                while ((count = input.read(buffer)) >= 0) if (count > 0) output.write(buffer, 0, count);
                success = true;
            } catch (Exception ignored) { }
            final boolean result = success;
            runOnUiThread(() -> toast(result ? "Copy saved" : "Couldn't save a copy of this file."));
        }, "ShortsFileCopy").start();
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
            if (file.isDirectory()) {
                addAction("▣", name, "Folder", openSelected);
                shown++;
                continue;
            }
            if (!previewType.isEmpty()) {
                addPreviewAction(file.getUri(), previewType, file.length() ^ (file.lastModified() << 1), name,
                        formatSize(file.length()), openSelected);
            } else {
                DownloadFileType.Kind fileKind = DownloadFileType.fromMetadata(type, lowerName);
                addFileAction(fileTypeIcon(fileKind), name,
                        formatSize(file.length()) + " · " + fileKind.label, openSelected);
            }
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
        if (requestCode == REQ_DELETE_MEDIA) {
            if (resultCode == RESULT_OK) {
                toast(pendingDeleteUris.size() == 1 ? "File deleted" : pendingDeleteUris.size() + " files deleted");
                selectedMedia.clear(); selectingMedia = false; renderItemsOnly();
            } else toast("Deletion canceled");
            pendingDeleteUris.clear(); return;
        }
        if (requestCode == REQ_RENAME_MEDIA) {
            if (resultCode == RESULT_OK) applyRename();
            else { pendingRename = null; pendingNewName = null; toast("Rename canceled"); }
            return;
        }
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQ_EXPORT_ZIP) { writeZip(uri); return; }
        if (requestCode == REQ_SAVE_COPY) { writeCopy(uri); return; }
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
    /** Exact vector glyph for each detected file category; never a generic document for media. */
    private int fileTypeIcon(DownloadFileType.Kind kind) {
        String category = kind == null ? "unknown" : kind.category;
        switch (category) {
            case "video": return R.drawable.ic_file_video;
            case "audio": return R.drawable.ic_file_audio;
            case "pdf":
            case "book":
            case "document": return R.drawable.ic_file_document;
            case "image": return R.drawable.ic_file_image;
            case "archive": return R.drawable.ic_file_archive;
            case "app": return R.drawable.ic_file_app;
            case "webpage":
            case "unknown":
            default: return R.drawable.ic_file_generic;
        }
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
    /** File row with a category vector icon instead of a text glyph. */
    private void addFileAction(int iconRes, String title, String subtitle, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(11), dp(10), dp(10), dp(10));
        row.setBackground(round(card, line, 14));
        android.widget.ImageView icon = new android.widget.ImageView(this);
        icon.setImageResource(iconRes);
        icon.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        icon.setPadding(dp(9), dp(9), dp(9), dp(9));
        icon.setBackground(round(card2, line, 10));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(icon, new LinearLayout.LayoutParams(dp(41), dp(41)));
        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        TextView heading = text(title, 12, ink, true);
        heading.setMaxLines(2);
        heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        details.addView(heading);
        TextView sub = text(subtitle, 10, muted, false);
        sub.setPadding(0, dp(4), 0, 0);
        details.addView(sub);
        LinearLayout.LayoutParams detailsLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        detailsLp.setMargins(dp(11), 0, dp(8), 0);
        row.addView(details, detailsLp);
        row.addView(text("›", 23, muted, false));
        row.setContentDescription(title + ". " + subtitle);
        row.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(8));
        content.addView(row, lp);
    }
    private void addSectionLink(String title, String actionLabel, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(3), dp(6), dp(3), dp(2));
        TextView heading = text(title, 11, muted, false);
        heading.setLetterSpacing(0.03f);
        row.addView(heading, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView link = text(actionLabel, 12, gold, true);
        link.setGravity(Gravity.CENTER);
        link.setMinHeight(dp(44));
        link.setPadding(dp(12), 0, dp(4), 0);
        link.setContentDescription(actionLabel + " " + title);
        link.setOnClickListener(v -> action.run());
        row.addView(link);
        content.addView(row, new LinearLayout.LayoutParams(-1, -2));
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
        if (selectingMedia || selectingDownloads) {
            selectingMedia = false; selectingDownloads = false;
            selectedMedia.clear(); selectedDownloads.clear(); renderItemsOnly(); return;
        }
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
        final long revision, dateAdded;
        MediaRow(Uri uri, String name, long size, long duration, String type) {
            this(uri, name, size, duration, type, size);
        }
        MediaRow(Uri uri, String name, long size, long duration, String type, long revision) {
            this(uri, name, size, duration, type, revision, 0);
        }
        MediaRow(Uri uri, String name, long size, long duration, String type, long revision, long dateAdded) {
            this.uri = uri; this.name = name; this.size = size; this.duration = duration;
            this.type = type; this.revision = revision; this.dateAdded = dateAdded;
        }
    }
}
