package com.shorts.downloader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.Gravity;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.SeekBar;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ScrollView;

import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Lightweight local video utility: preview and keyframe-aligned stream-copy trims. */
public final class VideoStudioActivity extends Activity {
    private static final int PICK_VIDEO = 820;
    private static final int SAVE_VIDEO = 821;
    private static final int PICK_SOUNDTRACK = 822;
    private static final int SAVE_PROJECT = 823;
    private static final int PICK_PROJECT = 824;
    private static final long MAX_PROJECT_BYTES = 1024L * 1024L;
    private static final long MAX_CLIP_MS = 30L * 60L * 1000L;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    /** Set when the screen closes so a long export stops instead of running unseen. */
    private volatile boolean exportCancelled;
    private StudioVideoPreview videoView;
    private android.widget.Button playPauseButton;
    private final java.util.LinkedHashMap<String, View> toolPanels = new java.util.LinkedHashMap<>();
    private final java.util.LinkedHashMap<String, View> toolDockItems = new java.util.LinkedHashMap<>();
    private LinearLayout editorPanelHost;
    private ScrollView editorScroll;
    private String activeToolPanel;
    private TextView selectedLabel;
    private TextView status;
    private TextView previewPrompt;
    private android.widget.Button exportButton;
    private android.widget.Button rangePreviewButton;
    private EditText startSeconds;
    private EditText endSeconds;
    private CheckBox muteAudio;
    private SeekBar timelineSeek;
    private TextView playheadLabel;
    private TextView rangeLabel;
    private android.widget.Button markStartButton;
    private android.widget.Button markEndButton;
    private android.widget.Button addSegmentButton;
    private android.widget.Button undoSegmentButton;
    private android.widget.Button cutOutRangeButton;
    private android.widget.Button pickSoundtrackButton;
    private android.widget.Button clearSoundtrackButton;
    private android.widget.Button saveProjectButton;
    private android.widget.Button loadProjectButton;
    private TextView cutListLabel;
    private TextView soundtrackLabel;
    private Uri selectedSoundtrack;
    private final java.util.ArrayList<ClipSegment> keptSegments = new java.util.ArrayList<>();
    private java.util.ArrayList<ClipSegment> pendingSegments = new java.util.ArrayList<>();
    private Uri pendingSoundtrack;
    private boolean pendingMute;
    private String pendingProjectContent;
    private ProjectDraft pendingDraft;

    private static final class ProjectDraft {
        String sourceVideoUri;
        String soundtrackUri;
        boolean muteOriginalAudio;
        long startMs;
        long endMs;
        final java.util.ArrayList<ClipSegment> segments = new java.util.ArrayList<>();
    }

    private static final class ClipSegment {
        final long startMs;
        final long endMs;
        ClipSegment(long start, long end) { startMs = start; endMs = end; }
        long lengthMs() { return endMs - startMs; }
    }
    private final android.os.Handler uiHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable playbackTicker = new Runnable() {
        @Override public void run() {
            if (videoView != null && selectedVideo != null && durationMs > 0) {
                int position = Math.max(0, videoView.getCurrentPosition());
                if (timelineSeek != null && !timelineSeek.isPressed()) timelineSeek.setProgress((int)Math.min(1000L, position * 1000L / durationMs));
                if (playheadLabel != null) playheadLabel.setText(time(position) + " / " + time(durationMs));
                uiHandler.postDelayed(this, 250);
            }
        }
    };
    private Uri selectedVideo;
    private long durationMs;
    private float previewSpeed = 1f;
    private android.media.MediaPlayer activePlayer;
    private boolean busy;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(StudioUi.BG);
        getWindow().setNavigationBarColor(StudioUi.BG);

        LinearLayout content = StudioUi.root(this);

        LinearLayout previewCard = StudioUi.card(this);
        FrameLayout playerFrame = new FrameLayout(this);
        playerFrame.setBackground(StudioUi.shape(StudioUi.PREVIEW_BG, StudioUi.STROKE, 16, this));
        // TextureView avoids SurfaceView z-order/clipping artefacts inside this scrolling editor.
        playerFrame.setClipToOutline(false);
        videoView = new StudioVideoPreview(this);
        // TextureView does not support background drawables/colors on Android 15.
        // The rounded playerFrame behind this transparent preview supplies the background.
        playerFrame.addView(videoView, new FrameLayout.LayoutParams(-1, StudioUi.dp(this, 218)));
        previewPrompt = StudioUi.text(this, "Select a video to preview", 14, StudioUi.MUTED, true);
        previewPrompt.setGravity(Gravity.CENTER);
        previewPrompt.setLineSpacing(StudioUi.dp(this, 7), 1f);
        playerFrame.addView(previewPrompt, new FrameLayout.LayoutParams(-1, StudioUi.dp(this, 218), Gravity.CENTER));
        videoView.setOnFirstFrameRenderedListener(() -> {
            uiHandler.removeCallbacks(previewFrameWatchdog);
            previewPrompt.setVisibility(View.GONE);
            if (status != null) status.setText("Video frame rendering correctly.");
        });
        previewCard.addView(playerFrame, new LinearLayout.LayoutParams(-1, StudioUi.dp(this, 218)));
        selectedLabel = StudioUi.text(this, "NO VIDEO SELECTED", 11, StudioUi.MUTED, true);
        selectedLabel.setLetterSpacing(.075f);
        selectedLabel.setPadding(0, StudioUi.dp(this, 12), 0, 0);
        previewCard.addView(selectedLabel);

        LinearLayout timelineCard = StudioUi.card(this);
        LinearLayout timelineHead = StudioUi.row(this);
        StudioUi.add(timelineHead, StudioUi.text(this, "TIMELINE SCRUBBER", 10, StudioUi.GREEN, true), this, 0);
        playheadLabel = StudioUi.text(this, "0:00 / 0:00", 11, StudioUi.MUTED, true);
        playheadLabel.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        timelineHead.addView(playheadLabel, new LinearLayout.LayoutParams(0, -2, 1f));
        timelineCard.addView(timelineHead);
        timelineSeek = new SeekBar(this); timelineSeek.setMax(1000); timelineSeek.setProgress(0);
        timelineSeek.setContentDescription("Video timeline scrubber");
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            timelineSeek.setProgressTintList(android.content.res.ColorStateList.valueOf(StudioUi.GOLD));
            timelineSeek.setThumbTintList(android.content.res.ColorStateList.valueOf(StudioUi.GOLD));
            timelineSeek.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(StudioUi.STROKE));
        }
        timelineSeek.setEnabled(false); timelineSeek.setAlpha(.5f);
        timelineSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (durationMs > 0 && playheadLabel != null) playheadLabel.setText(time(durationMs * progress / 1000L) + " / " + time(durationMs));
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                if (selectedVideo != null && durationMs > 0) videoView.seekTo((int)(durationMs * bar.getProgress() / 1000L));
            }
        });
        timelineCard.addView(timelineSeek, new LinearLayout.LayoutParams(-1, StudioUi.dp(this, 42)));
        LinearLayout markerRow = StudioUi.row(this);
        markStartButton = StudioUi.button(this, "Set IN point", false); markStartButton.setEnabled(false); markStartButton.setAlpha(.48f);
        markEndButton = StudioUi.button(this, "Set OUT point", false); markEndButton.setEnabled(false); markEndButton.setAlpha(.48f);
        markStartButton.setOnClickListener(v -> setMarker(true));
        markEndButton.setOnClickListener(v -> setMarker(false));
        StudioUi.equalWeight(markerRow, markStartButton, this, 8); StudioUi.equalWeight(markerRow, markEndButton, this, 0);
        timelineCard.addView(markerRow);
        rangeLabel = StudioUi.text(this, "SELECT A VIDEO TO DEFINE YOUR CLIP", 10, StudioUi.MUTED, true);
        rangeLabel.setLetterSpacing(.055f); rangeLabel.setPadding(0, StudioUi.dp(this, 10), 0, 0);
        timelineCard.addView(rangeLabel);

        android.widget.Button choose = StudioUi.button(this, "Choose video", true);
        choose.setOnClickListener(v -> pickVideo());
        playPauseButton = StudioUi.button(this, "Play preview", false);
        playPauseButton.setEnabled(false); playPauseButton.setAlpha(.48f);
        playPauseButton.setOnClickListener(v -> togglePreviewPlayback());
        videoView.setOnClickListener(v -> togglePreviewPlayback());

        LinearLayout projectCard = StudioUi.card(this);
        LinearLayout projectButtons = StudioUi.row(this);
        saveProjectButton = StudioUi.button(this, "Save draft", false);
        loadProjectButton = StudioUi.button(this, "Load draft", false);
        saveProjectButton.setEnabled(false); saveProjectButton.setAlpha(.48f);
        saveProjectButton.setOnClickListener(v -> requestSaveProject());
        loadProjectButton.setOnClickListener(v -> pickProject());
        StudioUi.equalWeight(projectButtons, saveProjectButton, this, 8);
        StudioUi.equalWeight(projectButtons, loadProjectButton, this, 0);
        projectCard.addView(projectButtons);
        StudioUi.add(projectCard, StudioUi.paragraph(this,
                "Drafts store edit decisions and references to the original video/soundtrack; they do not copy the media itself. Keep those files available on this phone."), this, 8);

        LinearLayout trimCard = StudioUi.card(this);
        LinearLayout times = StudioUi.row(this);
        LinearLayout startColumn = new LinearLayout(this);
        startColumn.setOrientation(LinearLayout.VERTICAL);
        TextView startLabel = StudioUi.text(this, "START · SECONDS", 10, StudioUi.GREEN, true);
        startLabel.setLetterSpacing(.09f);
        StudioUi.add(startColumn, startLabel, this, 7);
        startSeconds = StudioUi.field(this, "0.0");
        startSeconds.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        startSeconds.setEnabled(false); startSeconds.setAlpha(.5f);
        startColumn.addView(startSeconds);
        LinearLayout endColumn = new LinearLayout(this);
        endColumn.setOrientation(LinearLayout.VERTICAL);
        TextView endLabel = StudioUi.text(this, "END · SECONDS", 10, StudioUi.GREEN, true);
        endLabel.setLetterSpacing(.09f);
        StudioUi.add(endColumn, endLabel, this, 7);
        endSeconds = StudioUi.field(this, "End time");
        endSeconds.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        endSeconds.setEnabled(false); endSeconds.setAlpha(.5f);
        endColumn.addView(endSeconds);
        StudioUi.equalWeight(times, startColumn, this, 9);
        StudioUi.equalWeight(times, endColumn, this, 0);
        trimCard.addView(times);

        LinearLayout cutsCard = StudioUi.card(this);
        LinearLayout cutsButtons = StudioUi.row(this);
        addSegmentButton = StudioUi.button(this, "＋ Keep segment", true);
        undoSegmentButton = StudioUi.button(this, "Undo last", false);
        addSegmentButton.setEnabled(false); addSegmentButton.setAlpha(.48f);
        undoSegmentButton.setEnabled(false); undoSegmentButton.setAlpha(.48f);
        addSegmentButton.setOnClickListener(v -> addKeptSegment());
        undoSegmentButton.setOnClickListener(v -> undoKeptSegment());
        StudioUi.equalWeight(cutsButtons, addSegmentButton, this, 7);
        StudioUi.equalWeight(cutsButtons, undoSegmentButton, this, 0);
        cutsCard.addView(cutsButtons);
        cutListLabel = StudioUi.text(this, "No segments queued. Export will use the current IN/OUT points.", 12, StudioUi.MUTED, false);
        cutListLabel.setPadding(0, StudioUi.dp(this, 10), 0, 0);
        cutListLabel.setContentDescription("Tap to reorder or remove saved cut segments");
        cutListLabel.setOnClickListener(v -> manageSegments());
        cutsCard.addView(cutListLabel);
        cutOutRangeButton = StudioUi.button(this, "Cut out selected range", false);
        cutOutRangeButton.setEnabled(false); cutOutRangeButton.setAlpha(.48f);
        cutOutRangeButton.setOnClickListener(v -> confirmCutOutRange());
        LinearLayout.LayoutParams cutOutParams = new LinearLayout.LayoutParams(-1, -2);
        cutOutParams.topMargin = StudioUi.dp(this, 10);
        cutsCard.addView(cutOutRangeButton, cutOutParams);

        LinearLayout soundtrackCard = StudioUi.card(this);
        pickSoundtrackButton = StudioUi.button(this, "Choose soundtrack", false);
        pickSoundtrackButton.setOnClickListener(v -> pickSoundtrack());
        soundtrackCard.addView(pickSoundtrackButton, new LinearLayout.LayoutParams(-1, -2));
        clearSoundtrackButton = StudioUi.button(this, "Remove soundtrack", false);
        clearSoundtrackButton.setEnabled(false); clearSoundtrackButton.setAlpha(.48f);
        clearSoundtrackButton.setOnClickListener(v -> {
            selectedSoundtrack = null;
            refreshSoundtrackLabel();
            status.setText("Soundtrack removed. Original video audio will be used unless muted.");
        });
        LinearLayout.LayoutParams clearSoundtrackParams = new LinearLayout.LayoutParams(-1, -2);
        clearSoundtrackParams.topMargin = StudioUi.dp(this, 7);
        soundtrackCard.addView(clearSoundtrackButton, clearSoundtrackParams);
        soundtrackLabel = StudioUi.text(this, "NO SOUNDTRACK SELECTED", 10, StudioUi.MUTED, true);
        soundtrackLabel.setPadding(0, StudioUi.dp(this, 10), 0, 0);
        soundtrackCard.addView(soundtrackLabel);
        StudioUi.add(soundtrackCard, StudioUi.paragraph(this,
                "This lightweight export replaces the original audio with the selected AAC soundtrack; it does not mix two tracks or add audio fades. Choose an M4A/AAC file for best compatibility."), this, 8);

        muteAudio = new CheckBox(this);
        muteAudio.setText("Mute the original audio");
        muteAudio.setTextColor(StudioUi.TEXT);
        muteAudio.setTextSize(14);
        muteAudio.setPadding(0, StudioUi.dp(this, 8), 0, StudioUi.dp(this, 4));
        muteAudio.setButtonTintList(android.content.res.ColorStateList.valueOf(StudioUi.GOLD));
        muteAudio.setEnabled(false); muteAudio.setAlpha(.5f);
        trimCard.addView(muteAudio, new LinearLayout.LayoutParams(-1, StudioUi.dp(this, 47)));
        StudioUi.add(trimCard, StudioUi.paragraph(this,
                "Fast export copies the existing video stream and cuts at nearby keyframes; it does not re-encode, apply effects or change exported playback speed."), this, 7);

        StudioUi.add(trimCard, StudioUi.section(this, "Preview speed", "Preview-only. The exported file keeps the original speed."), this, 8);
        HorizontalScrollView speedRail = new HorizontalScrollView(this); speedRail.setHorizontalScrollBarEnabled(false);
        LinearLayout speedOptions = new LinearLayout(this); speedOptions.setOrientation(LinearLayout.HORIZONTAL);
        addSpeedOption(speedOptions, "0.5×", .5f); addSpeedOption(speedOptions, "0.75×", .75f);
        addSpeedOption(speedOptions, "1×", 1f); addSpeedOption(speedOptions, "1.5×", 1.5f); addSpeedOption(speedOptions, "2×", 2f);
        speedRail.addView(speedOptions); trimCard.addView(speedRail);

        exportButton = StudioUi.button(this, "Trim & export MP4", true);
        exportButton.setEnabled(false); exportButton.setAlpha(.48f);
        exportButton.setOnClickListener(v -> requestOutput());
        android.widget.Button previewRangeButton = StudioUi.button(this, "Preview selected range", false);
        previewRangeButton.setEnabled(false); previewRangeButton.setAlpha(.48f);
        previewRangeButton.setOnClickListener(v -> previewRange());
        // The same readiness gate as export; its reference is retained so invalid files cannot be previewed.
        rangePreviewButton = previewRangeButton;
        status = StudioUi.status(this, "Nothing exported yet. Large clips need free storage space; keep the app open while exporting.");

        StudioUi.add(content, StudioUi.compactHeader(this, "Video Studio", this::finish,
                () -> startActivity(new Intent(this, MediaToolsGuideActivity.class))), this, 8);
        StudioUi.add(content, previewCard, this, 8);
        LinearLayout previewActions = StudioUi.row(this);
        StudioUi.equalWeight(previewActions, choose, this, 7);
        StudioUi.equalWeight(previewActions, playPauseButton, this, 0);
        StudioUi.add(content, previewActions, this, 10);
        StudioUi.add(content, timelineCard, this, 10);
        TextView toolsLabel = StudioUi.text(this, "EDITING TOOLS", 10, StudioUi.GREEN, true);
        toolsLabel.setLetterSpacing(.15f);
        toolsLabel.setPadding(StudioUi.dp(this, 2), StudioUi.dp(this, 2), 0, StudioUi.dp(this, 7));
        StudioUi.add(content, toolsLabel, this, 0);
        HorizontalScrollView toolRail = new HorizontalScrollView(this);
        toolRail.setHorizontalScrollBarEnabled(false);
        toolRail.setClipToPadding(false);
        LinearLayout toolRow = StudioUi.row(this);
        addDockTool(toolRow, "trim", R.drawable.ic_tool_crop, "Trim");
        addDockTool(toolRow, "cuts", R.drawable.ic_tool_cut, "Cut & join");
        addDockTool(toolRow, "audio", R.drawable.ic_tool_audio, "Audio");
        addDockTool(toolRow, "project", R.drawable.ic_tool_project, "Drafts");
        toolRail.addView(toolRow);
        StudioUi.add(content, toolRail, this, 10);
        editorPanelHost = new LinearLayout(this);
        editorPanelHost.setOrientation(LinearLayout.VERTICAL);
        registerToolPanel("trim", "Trim range", R.drawable.ic_tool_crop, trimCard);
        registerToolPanel("cuts", "Cut & join segments", R.drawable.ic_tool_cut, cutsCard);
        registerToolPanel("audio", "Soundtrack", R.drawable.ic_tool_audio, soundtrackCard);
        registerToolPanel("project", "Project drafts", R.drawable.ic_tool_project, projectCard);
        StudioUi.add(content, editorPanelHost, this, 9);
        StudioUi.add(content, exportButton, this, 7);
        StudioUi.add(content, rangePreviewButton, this, 7);
        StudioUi.add(content, status, this, 8);

        editorScroll = StudioUi.scroll(this, content);
        setContentView(editorScroll);
        // Animation Studio can hand off a rendered MP4 directly without making users browse for it.
        Uri animationExport = null;
        String animationExportText = getIntent().getStringExtra("animation_export_uri");
        if (animationExportText != null && !animationExportText.trim().isEmpty()) {
            try { animationExport = Uri.parse(animationExportText); } catch (RuntimeException ignored) { }
        } else if (getIntent().getData() != null) {
            animationExport = getIntent().getData();
        }
        if (animationExport != null) {
            final Uri launchVideo = animationExport;
            editorScroll.post(() -> loadVideo(launchVideo));
        }
        // Keep editor launch deterministic on lower-memory devices. Animated parent transforms
        // around TextureView can interfere with video surfaces on some OEM builds.
    }

    private void addDockTool(LinearLayout row, String key, int icon, String title) {
        LinearLayout item = StudioUi.dockItem(this, icon, title);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.rightMargin = StudioUi.dp(this, 7);
        row.addView(item, params);
        toolDockItems.put(key, item);
        item.setOnClickListener(v -> toggleToolPanel(key));
    }

    private void registerToolPanel(String key, String title, int icon, View controls) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        LinearLayout header = StudioUi.row(this);
        header.setPadding(StudioUi.dp(this, 3), StudioUi.dp(this, 3), StudioUi.dp(this, 2), StudioUi.dp(this, 8));
        header.addView(StudioUi.iconImage(this, icon, title),
                new LinearLayout.LayoutParams(StudioUi.dp(this, 23), StudioUi.dp(this, 23)));
        TextView heading = StudioUi.text(this, title, 16, StudioUi.TEXT, true);
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(0, -2, 1f);
        headingParams.leftMargin = StudioUi.dp(this, 9);
        header.addView(heading, headingParams);
        TextView close = StudioUi.text(this, "Close  ×", 11, StudioUi.GOLD, true);
        close.setGravity(Gravity.CENTER);
        header.addView(close);
        close.setOnClickListener(v -> toggleToolPanel(key));
        panel.addView(header);
        if (controls.getParent() instanceof LinearLayout) ((LinearLayout) controls.getParent()).removeView(controls);
        panel.addView(controls, new LinearLayout.LayoutParams(-1, -2));
        panel.setVisibility(View.GONE);
        toolPanels.put(key, panel);
        editorPanelHost.addView(panel, new LinearLayout.LayoutParams(-1, -2));
    }

    private void toggleToolPanel(String key) {
        View requested = toolPanels.get(key);
        if (requested == null) return;
        boolean show = !key.equals(activeToolPanel) || requested.getVisibility() != View.VISIBLE;
        for (java.util.Map.Entry<String, View> entry : toolPanels.entrySet())
            entry.getValue().setVisibility(show && key.equals(entry.getKey()) ? View.VISIBLE : View.GONE);
        for (java.util.Map.Entry<String, View> entry : toolDockItems.entrySet()) {
            boolean selected = show && key.equals(entry.getKey());
            entry.getValue().setBackground(StudioUi.shape(selected ? StudioUi.CARD : StudioUi.CARD_ALT,
                    selected ? StudioUi.GOLD : StudioUi.STROKE, 15, this));
            entry.getValue().setAlpha(selected ? 1f : .88f);
        }
        activeToolPanel = show ? key : null;
        if (show && editorScroll != null) editorPanelHost.post(() -> {
            if (editorScroll != null) editorScroll.smoothScrollTo(0, editorPanelHost.getTop());
        });
    }

    private final Runnable previewFrameWatchdog = () -> {
        if (selectedVideo != null && videoView != null && videoView.isPlaying()
                && previewPrompt != null && previewPrompt.getVisibility() == View.VISIBLE) {
            videoView.pause();
            if (playPauseButton != null) playPauseButton.setText("Play preview");
            previewPrompt.setText("No picture appeared\nTry another MP4 file");
            previewPrompt.setVisibility(View.VISIBLE);
            if (status != null) status.setText("Playback started but no video frame rendered. Try an H.264 MP4 or another source file.");
        }
    };

    private void togglePreviewPlayback() {
        if (selectedVideo == null || activePlayer == null) return;
        if (videoView.isPlaying()) {
            videoView.pause();
            uiHandler.removeCallbacks(previewFrameWatchdog);
            if (playPauseButton != null) playPauseButton.setText("Play preview");
        } else {
            videoView.start();
            if (playPauseButton != null) playPauseButton.setText("Pause preview");
            if (previewPrompt != null && previewPrompt.getVisibility() == View.VISIBLE)
                uiHandler.postDelayed(previewFrameWatchdog, 3500);
        }
    }

    private void pickVideo() {
        if (busy) { toast("Wait for the current task to finish first."); return; }
        pendingDraft = null;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT); intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("video/*"); intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_VIDEO);
    }

    private void pickSoundtrack() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_SOUNDTRACK);
    }

    private void requestSaveProject() {
        if (selectedVideo == null || busy) { toast("Load a video before saving a project draft."); return; }
        try {
            org.json.JSONObject root = new org.json.JSONObject();
            root.put("format", "shorts-browser-video-project");
            root.put("projectVersion", 1);
            root.put("savedAtEpochMs", System.currentTimeMillis());
            root.put("sourceVideoUri", selectedVideo.toString());
            root.put("soundtrackUri", selectedSoundtrack == null ? org.json.JSONObject.NULL : selectedSoundtrack.toString());
            root.put("muteOriginalAudio", muteAudio != null && muteAudio.isChecked());
            root.put("startMs", parseSeconds(startSeconds, 0L));
            root.put("endMs", parseSeconds(endSeconds, durationMs));
            org.json.JSONArray cuts = new org.json.JSONArray();
            for (ClipSegment segment : keptSegments) {
                org.json.JSONObject cut = new org.json.JSONObject();
                cut.put("startMs", segment.startMs); cut.put("endMs", segment.endMs); cuts.put(cut);
            }
            root.put("segments", cuts);
            pendingProjectContent = root.toString(2);
        } catch (org.json.JSONException e) {
            toast("Could not prepare the project file."); return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, "shorts-video-project.json");
        startActivityForResult(intent, SAVE_PROJECT);
    }

    private void pickProject() {
        if (busy) { toast("Wait for the current task to finish first."); return; }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "application/octet-stream"});
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(intent, PICK_PROJECT); }
        catch (Exception e) { toast("Android's file picker is unavailable."); }
    }

    private void loadProject(Uri projectUri, Intent resultData) {
        try { getContentResolver().takePersistableUriPermission(projectUri, resultData.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION); }
        catch (Exception ignored) { }
        busy = true;
        if (saveProjectButton != null) { saveProjectButton.setEnabled(false); saveProjectButton.setAlpha(.48f); }
        status.setText("Reading project draft…");
        worker.execute(() -> {
            ProjectDraft draft = null; String error = null;
            try (java.io.InputStream in = getContentResolver().openInputStream(projectUri)) {
                if (in == null) throw new IllegalStateException("The project file could not be opened.");
                java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                byte[] buffer = new byte[8192]; int n; long total = 0;
                while ((n = in.read(buffer)) != -1) {
                    total += n; if (total > MAX_PROJECT_BYTES) throw new IllegalArgumentException("Project files above 1 MB are not supported.");
                    bytes.write(buffer, 0, n);
                }
                org.json.JSONObject root = new org.json.JSONObject(new String(bytes.toByteArray(), java.nio.charset.StandardCharsets.UTF_8));
                if (!"shorts-browser-video-project".equals(root.optString("format")) || root.optInt("projectVersion", -1) != 1)
                    throw new IllegalArgumentException("This is not a supported Shorts Browser video project.");
                draft = new ProjectDraft();
                draft.sourceVideoUri = root.optString("sourceVideoUri", "");
                if (draft.sourceVideoUri.isEmpty()) throw new IllegalArgumentException("The project has no source video reference.");
                draft.soundtrackUri = root.isNull("soundtrackUri") ? null : root.optString("soundtrackUri", null);
                draft.muteOriginalAudio = root.optBoolean("muteOriginalAudio", false);
                draft.startMs = Math.max(0L, root.optLong("startMs", 0L));
                draft.endMs = Math.max(0L, root.optLong("endMs", 0L));
                org.json.JSONArray cuts = root.optJSONArray("segments");
                if (cuts != null) {
                    if (cuts.length() > 20) throw new IllegalArgumentException("This project has too many cut segments.");
                    for (int i = 0; i < cuts.length(); i++) {
                        org.json.JSONObject cut = cuts.getJSONObject(i);
                        long start = cut.getLong("startMs"), end = cut.getLong("endMs");
                        if (start < 0 || end <= start) throw new IllegalArgumentException("A cut segment in this project is invalid.");
                        draft.segments.add(new ClipSegment(start, end));
                    }
                }
            } catch (Exception e) { error = e.getMessage() == null ? "Could not read this project draft." : e.getMessage(); }
            final ProjectDraft loadedDraft = draft; final String issue = error;
            runOnUiThread(() -> {
                busy = false;
                if (issue != null || loadedDraft == null) {
                    boolean ready = selectedVideo != null;
                    if (saveProjectButton != null) { saveProjectButton.setEnabled(ready); saveProjectButton.setAlpha(ready ? 1f : .48f); }
                    status.setText("Project could not be loaded: " + (issue == null ? "Invalid project file." : issue));
                    toast(issue == null ? "Invalid project file." : issue); return;
                }
                pendingDraft = loadedDraft;
                status.setText("Project loaded. Reopening the referenced source video…");
                loadVideo(Uri.parse(loadedDraft.sourceVideoUri));
            });
        });
    }

    private void writeProject(Uri destination) {
        final String content = pendingProjectContent;
        pendingProjectContent = null;
        if (content == null) { toast("There is no project draft to save."); return; }
        busy = true; status.setText("Saving project draft…");
        if (saveProjectButton != null) { saveProjectButton.setEnabled(false); saveProjectButton.setAlpha(.48f); }
        worker.execute(() -> {
            String error = null;
            try (OutputStream out = getContentResolver().openOutputStream(destination, "w")) {
                if (out == null) throw new IllegalStateException("The selected destination is not writable.");
                out.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8)); out.flush();
            } catch (Exception e) { error = e.getMessage() == null ? "Could not save the project draft." : e.getMessage(); }
            final String issue = error;
            runOnUiThread(() -> {
                busy = false;
                boolean ready = selectedVideo != null;
                if (saveProjectButton != null) { saveProjectButton.setEnabled(ready); saveProjectButton.setAlpha(ready ? 1f : .48f); }
                status.setText(issue == null ? "Project draft saved. Source media remains in its original location." : "Project save failed: " + issue);
                toast(issue == null ? "Project draft saved." : issue);
            });
        });
    }

    private void manageSegments() {
        if (keptSegments.isEmpty()) { toast("Add a kept segment before managing the cut list."); return; }
        String[] titles = new String[keptSegments.size()];
        for (int i = 0; i < keptSegments.size(); i++) {
            ClipSegment segment = keptSegments.get(i);
            titles[i] = (i + 1) + ".  " + timePrecise(segment.startMs) + "–" + timePrecise(segment.endMs)
                    + "  ·  " + timePrecise(segment.lengthMs());
        }
        new AlertDialog.Builder(this).setTitle("Choose a segment to manage").setItems(titles, (dialog, index) -> showSegmentActions(index)).show();
    }

    private void showSegmentActions(int index) {
        if (index < 0 || index >= keptSegments.size()) return;
        java.util.ArrayList<String> labels = new java.util.ArrayList<>();
        java.util.ArrayList<Integer> actions = new java.util.ArrayList<>();
        if (index > 0) { labels.add("Move earlier"); actions.add(0); }
        if (index < keptSegments.size() - 1) { labels.add("Move later"); actions.add(1); }
        labels.add("Remove segment"); actions.add(2);
        new AlertDialog.Builder(this).setTitle("Segment " + (index + 1)).setItems(labels.toArray(new String[0]), (dialog, which) -> {
            int action = actions.get(which);
            if (action == 0) java.util.Collections.swap(keptSegments, index, index - 1);
            else if (action == 1) java.util.Collections.swap(keptSegments, index, index + 1);
            else keptSegments.remove(index);
            refreshCutList();
            status.setText("Cut list updated. Export will follow the displayed segment order.");
        }).show();
    }

    private void refreshSoundtrackLabel() {
        if (soundtrackLabel == null) return;
        boolean chosen = selectedSoundtrack != null;
        soundtrackLabel.setText(chosen ? ("SOUNDTRACK  ·  " + queryName(selectedSoundtrack)).toUpperCase(Locale.ROOT) : "NO SOUNDTRACK SELECTED");
        clearSoundtrackButton.setEnabled(chosen); clearSoundtrackButton.setAlpha(chosen ? 1f : .48f);
    }

    private void addKeptSegment() {
        if (selectedVideo == null || durationMs <= 0 || busy) return;
        long start = parseSeconds(startSeconds, 0L);
        long end = parseSeconds(endSeconds, durationMs);
        if (start < 0 || end <= start || end > durationMs || end - start < 250) {
            toast("Choose a valid segment of at least 0.25 seconds."); return;
        }
        if (keptSegments.size() >= 20) { toast("You can keep up to 20 segments in one export."); return; }
        keptSegments.add(new ClipSegment(start, end));
        refreshCutList();
        status.setText("Segment " + keptSegments.size() + " added. Adjust IN/OUT to queue another part, or export the segments in this order.");
    }

    private void undoKeptSegment() {
        if (keptSegments.isEmpty()) return;
        keptSegments.remove(keptSegments.size() - 1);
        refreshCutList();
        status.setText("Last queued segment removed.");
    }

    private void confirmCutOutRange() {
        if (selectedVideo == null || durationMs <= 0 || busy) return;
        long start = parseSeconds(startSeconds, 0L);
        long end = parseSeconds(endSeconds, durationMs);
        if (start < 0 || end <= start || end > durationMs) {
            toast("Set a valid start and end before cutting out a range."); return;
        }
        new AlertDialog.Builder(this).setTitle("Cut out selected range?")
                .setMessage("The parts before and after this range will be kept and joined. This replaces the current queued cut list.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Cut range", (dialog, which) -> {
                    java.util.ArrayList<ClipSegment> remaining = new java.util.ArrayList<>();
                    if (start >= 250L) remaining.add(new ClipSegment(0L, start));
                    if (durationMs - end >= 250L) remaining.add(new ClipSegment(end, durationMs));
                    if (remaining.isEmpty()) {
                        toast("That range removes the whole video. Choose a smaller range.");
                        return;
                    }
                    keptSegments.clear(); keptSegments.addAll(remaining);
                    refreshCutList();
                    status.setText("Selected range removed from the cut list. Export will join the remaining parts.");
                }).show();
    }

    private void refreshCutList() {
        if (cutListLabel == null) return;
        if (keptSegments.isEmpty()) cutListLabel.setText("No segments queued. Export will use the current IN/OUT points.");
        else {
            long total = 0;
            StringBuilder detail = new StringBuilder("KEEP ").append(keptSegments.size()).append(" SEGMENT(S)  ·  ");
            for (int i = 0; i < keptSegments.size(); i++) {
                ClipSegment segment = keptSegments.get(i); total += segment.lengthMs();
                if (i > 0) detail.append("  +  ");
                detail.append(timePrecise(segment.startMs)).append("–").append(timePrecise(segment.endMs));
            }
            detail.append("\nTOTAL  ").append(timePrecise(total));
            cutListLabel.setText(detail.toString());
        }
        if (undoSegmentButton != null) {
            boolean canUndo = !keptSegments.isEmpty() && selectedVideo != null && !busy;
            undoSegmentButton.setEnabled(canUndo); undoSegmentButton.setAlpha(canUndo ? 1f : .48f);
        }
        if (cutOutRangeButton != null) {
            boolean canCut = selectedVideo != null && durationMs > 0 && !busy;
            cutOutRangeButton.setEnabled(canCut); cutOutRangeButton.setAlpha(canCut ? 1f : .48f);
        }
    }

    private void loadVideo(Uri uri) {
        busy = true;
        if (saveProjectButton != null) { saveProjectButton.setEnabled(false); saveProjectButton.setAlpha(.48f); }
        selectedVideo = null;
        durationMs = 0;
        if (pendingDraft == null) { selectedSoundtrack = null; refreshSoundtrackLabel(); }
        keptSegments.clear();
        refreshCutList();
        previewPrompt.setText("Loading video details…");
        previewPrompt.setVisibility(View.VISIBLE);
        videoView.stopPlayback();
        videoView.setVideoURI(null);
        if (playPauseButton != null) { playPauseButton.setEnabled(false); playPauseButton.setAlpha(.48f); playPauseButton.setText("Play preview"); }
        startSeconds.setEnabled(false); startSeconds.setAlpha(.5f);
        endSeconds.setEnabled(false); endSeconds.setAlpha(.5f);
        muteAudio.setEnabled(false); muteAudio.setAlpha(.5f);
        exportButton.setEnabled(false); exportButton.setAlpha(.48f);
        if (rangePreviewButton != null) { rangePreviewButton.setEnabled(false); rangePreviewButton.setAlpha(.48f); }
        for (android.widget.Button b : speedOptionButtons) { b.setEnabled(false); b.setAlpha(.48f); }
        timelineSeek.setEnabled(false); timelineSeek.setAlpha(.5f); timelineSeek.setProgress(0);
        markStartButton.setEnabled(false); markStartButton.setAlpha(.48f);
        markEndButton.setEnabled(false); markEndButton.setAlpha(.48f);
        addSegmentButton.setEnabled(false); addSegmentButton.setAlpha(.48f);
        undoSegmentButton.setEnabled(false); undoSegmentButton.setAlpha(.48f);
        cutOutRangeButton.setEnabled(false); cutOutRangeButton.setAlpha(.48f);
        uiHandler.removeCallbacks(playbackTicker);
        activePlayer = null;
        status.setText("Reading video details…");
        worker.execute(() -> {
            long foundDuration = 0; int width = 0, height = 0; String error = null;
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try {
                retriever.setDataSource(this, uri);
                String duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                if (duration != null) foundDuration = Long.parseLong(duration);
                String w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
                String h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
                if (w != null) width = Integer.parseInt(w); if (h != null) height = Integer.parseInt(h);
                if (foundDuration <= 0) throw new IllegalArgumentException("This file has no readable video duration.");
            } catch (Exception e) { error = e.getMessage() == null ? "This video could not be read." : e.getMessage(); }
            finally { try { retriever.release(); } catch (Exception ignored) { } }
            final long d = foundDuration; final int ww = width, hh = height; final String issue = error;
            runOnUiThread(() -> {
                busy = false;
                if (issue != null) {
                    selectedVideo = null; pendingDraft = null; previewPrompt.setText("Video could not be loaded"); previewPrompt.setVisibility(View.VISIBLE);
                    if (saveProjectButton != null) { saveProjectButton.setEnabled(false); saveProjectButton.setAlpha(.48f); }
                    startSeconds.setEnabled(false); startSeconds.setAlpha(.5f);
                    endSeconds.setEnabled(false); endSeconds.setAlpha(.5f);
                    muteAudio.setEnabled(false); muteAudio.setAlpha(.5f);
                    exportButton.setEnabled(false); exportButton.setAlpha(.48f);
                    status.setText(issue); toast(issue); return;
                }
                durationMs = d;
                selectedVideo = uri;
                selectedLabel.setText((queryName(uri) + "  ·  " + ww + " × " + hh + "  ·  " + time(d)).toUpperCase(Locale.ROOT));
                previewPrompt.setText("Loading preview…");
                previewPrompt.setVisibility(View.VISIBLE);
                startSeconds.setEnabled(true); startSeconds.setAlpha(1f);
                endSeconds.setEnabled(true); endSeconds.setAlpha(1f);
                muteAudio.setEnabled(true); muteAudio.setAlpha(1f);
                exportButton.setEnabled(true); exportButton.setAlpha(1f);
                if (rangePreviewButton != null) { rangePreviewButton.setEnabled(true); rangePreviewButton.setAlpha(1f); }
                for (android.widget.Button b : speedOptionButtons) { b.setEnabled(true); b.setAlpha(1f); }
                timelineSeek.setEnabled(true); timelineSeek.setAlpha(1f); timelineSeek.setProgress(0);
                markStartButton.setEnabled(true); markStartButton.setAlpha(1f);
                markEndButton.setEnabled(true); markEndButton.setAlpha(1f);
                addSegmentButton.setEnabled(true); addSegmentButton.setAlpha(1f);
                cutOutRangeButton.setEnabled(true); cutOutRangeButton.setAlpha(1f);
                boolean restoredProject = pendingDraft != null && uri.toString().equals(pendingDraft.sourceVideoUri);
                if (restoredProject) {
                    ProjectDraft draft = pendingDraft; pendingDraft = null;
                    long restoredStart = Math.max(0L, Math.min(d, draft.startMs));
                    long restoredEnd = Math.max(0L, Math.min(d, draft.endMs));
                    if (restoredEnd <= restoredStart) { restoredStart = 0L; restoredEnd = d; }
                    startSeconds.setText(String.format(Locale.ROOT, "%.2f", restoredStart / 1000d));
                    endSeconds.setText(String.format(Locale.ROOT, "%.2f", restoredEnd / 1000d));
                    keptSegments.clear();
                    for (ClipSegment segment : draft.segments) {
                        if (segment.startMs < d && segment.endMs <= d && segment.endMs > segment.startMs) keptSegments.add(segment);
                    }
                    selectedSoundtrack = null;
                    if (draft.soundtrackUri != null && !draft.soundtrackUri.isEmpty()) {
                        try { selectedSoundtrack = Uri.parse(draft.soundtrackUri); } catch (Exception ignored) { }
                    }
                    muteAudio.setChecked(draft.muteOriginalAudio);
                    refreshSoundtrackLabel();
                    status.setText("Project draft restored. Check the source and soundtrack before exporting.");
                } else {
                    startSeconds.setText("0.0"); endSeconds.setText(String.format(Locale.ROOT, "%.2f", d / 1000d));
                    muteAudio.setChecked(false);
                }
                if (saveProjectButton != null) { saveProjectButton.setEnabled(true); saveProjectButton.setAlpha(1f); }
                refreshCutList();
                long previewStart = parseSeconds(startSeconds, 0L), previewEnd = parseSeconds(endSeconds, d);
                playheadLabel.setText(time(previewStart) + " / " + time(d)); updateRangeLabel(previewStart, previewEnd);
                activePlayer = null;
                videoView.setOnPreparedListener(mp -> {
                    activePlayer = mp;
                    mp.setLooping(false);
                    if (android.os.Build.VERSION.SDK_INT >= 23) {
                        try { mp.setPlaybackParams(mp.getPlaybackParams().setSpeed(previewSpeed)); } catch (Exception ignored) { }
                    }
                    previewPrompt.setText("Ready to preview\nTap Play preview");
                    previewPrompt.setVisibility(View.VISIBLE);
                    if (playPauseButton != null) { playPauseButton.setEnabled(true); playPauseButton.setAlpha(1f); playPauseButton.setText("Play preview"); }
                    videoView.setOnCompletionListener(done -> {
                        uiHandler.removeCallbacks(rangeStopper);
                        uiHandler.removeCallbacks(previewFrameWatchdog);
                        if (playPauseButton != null) playPauseButton.setText("Play preview");
                        status.setText("Playback finished.");
                    });
                    uiHandler.removeCallbacks(playbackTicker); uiHandler.post(playbackTicker);
                    status.setText("Preview ready. Tap Play preview to start playback.");
                });
                videoView.setOnErrorListener((mp, what, extra) -> {
                    previewPrompt.setText("Preview unavailable\nTry another video file");
                    previewPrompt.setVisibility(View.VISIBLE);
                    if (playPauseButton != null) { playPauseButton.setEnabled(false); playPauseButton.setAlpha(.48f); playPauseButton.setText("Preview unavailable"); }
                    status.setText("The phone could read the file details but could not decode its video preview. Try a standard H.264 MP4.");
                    return true;
                });
                videoView.setVideoURI(uri);
                status.setText("Loading video preview…");
            });
        });
    }

    private String queryName(Uri uri) {
        try (android.database.Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) { int i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME); if (i >= 0) return c.getString(i); }
        } catch (Exception ignored) { }
        return "Selected video";
    }

    private void previewRange() {
        if (selectedVideo == null || busy) return;
        long start = parseSeconds(startSeconds, 0L), end = parseSeconds(endSeconds, durationMs);
        if (start < 0 || end <= start || end > durationMs) { toast("Set a valid IN point before the OUT point."); return; }
        videoView.seekTo((int)Math.min(Integer.MAX_VALUE, start));
        videoView.setOnCompletionListener(mp -> {
            uiHandler.removeCallbacks(rangeStopper);
            if (playPauseButton != null) playPauseButton.setText("Play preview");
            status.setText("Playback reached the end of the video.");
        });
        videoView.start();
        if (previewPrompt.getVisibility() == View.VISIBLE) uiHandler.postDelayed(previewFrameWatchdog, 3500);
        if (playPauseButton != null) playPauseButton.setText("Pause preview");
        status.setText("Previewing the selected clip range.");
        rangeStopRunnableEnd = end;
        uiHandler.removeCallbacks(rangeStopper); uiHandler.postDelayed(rangeStopper, 100);
    }

    private long rangeStopRunnableEnd;
    private final Runnable rangeStopper = new Runnable() {
        @Override public void run() {
            if (videoView == null || selectedVideo == null) return;
            if (videoView.isPlaying() && videoView.getCurrentPosition() >= rangeStopRunnableEnd) {
                videoView.pause(); status.setText("Selected range preview complete."); return;
            }
            if (videoView.isPlaying()) uiHandler.postDelayed(this, 100);
        }
    };

    private void addSpeedOption(LinearLayout parent, String label, float speed) {
        android.widget.Button option = StudioUi.button(this, label, speed == 1f);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.rightMargin = StudioUi.dp(this, 7); parent.addView(option, p);
        option.setEnabled(false); option.setAlpha(.48f);
        speedOptionButtons.add(option);
        option.setOnClickListener(v -> {
            previewSpeed = speed;
            for (int i = 0; i < speedOptionButtons.size(); i++) {
                android.widget.Button b = speedOptionButtons.get(i);
                b.setAlpha(1f);
                b.setBackground(StudioUi.shape(b == option ? StudioUi.GOLD : StudioUi.CARD_ALT,
                        b == option ? StudioUi.GOLD : StudioUi.STROKE, 14, this));
                b.setTextColor(b == option ? android.graphics.Color.rgb(22, 32, 37) : StudioUi.TEXT);
            }
            if (activePlayer != null && android.os.Build.VERSION.SDK_INT >= 23) {
                try {
                    activePlayer.setPlaybackParams(activePlayer.getPlaybackParams().setSpeed(speed));
                    status.setText("Preview speed set to " + label + ". The exported file keeps the original speed.");
                } catch (Exception e) {
                    status.setText("This device could not change playback speed. The export remains unaffected.");
                }
            } else status.setText("Preview speed set to " + label + ". It will apply when playback is ready; the exported file keeps original speed.");
        });
    }

    private final java.util.ArrayList<android.widget.Button> speedOptionButtons = new java.util.ArrayList<>();

    private void setMarker(boolean start) {
        if (selectedVideo == null || durationMs <= 0) return;
        long position = Math.max(0L, Math.min(durationMs, videoView.getCurrentPosition()));
        EditText target = start ? startSeconds : endSeconds;
        target.setText(String.format(Locale.ROOT, "%.2f", position / 1000d));
        long a = parseSeconds(startSeconds, 0L), b = parseSeconds(endSeconds, durationMs);
        updateRangeLabel(a, b);
        status.setText((start ? "IN point" : "OUT point") + " set at " + timePrecise(position) + ". Check the selected range before exporting.");
    }

    private long parseSeconds(EditText field, long fallbackMs) {
        try { return Math.round(Double.parseDouble(field.getText().toString().trim()) * 1000d); }
        catch (Exception ignored) { return fallbackMs; }
    }

    private void updateRangeLabel(long start, long end) {
        if (rangeLabel == null) return;
        if (start < 0 || end <= start || end > durationMs) {
            rangeLabel.setText("CHECK IN/OUT POINTS"); return;
        }
        rangeLabel.setText("SELECTED  " + timePrecise(start) + "  →  " + timePrecise(end) + "    ·    " + timePrecise(end - start));
    }

    private String timePrecise(long millis) {
        long total = Math.max(0, millis);
        return String.format(Locale.ROOT, "%d:%02d.%1d", total / 60000L, (total / 1000L) % 60L, (total % 1000L) / 100L);
    }

    private void requestOutput() {
        if (busy) { toast("An export is already running."); return; }
        if (selectedVideo == null || durationMs <= 0) { toast("Choose a video first."); return; }
        java.util.ArrayList<ClipSegment> segments = new java.util.ArrayList<>();
        if (!keptSegments.isEmpty()) {
            segments.addAll(keptSegments);
        } else {
            long start = parseSeconds(startSeconds, 0L), end = parseSeconds(endSeconds, durationMs);
            if (start < 0 || end <= start || end > durationMs) { toast("Set a valid IN and OUT range."); return; }
            segments.add(new ClipSegment(start, end));
        }
        long totalMs = 0;
        for (ClipSegment segment : segments) {
            if (segment.startMs < 0 || segment.endMs <= segment.startMs || segment.endMs > durationMs) {
                toast("One queued segment is outside the video duration. Remove it and add it again."); return;
            }
            totalMs += segment.lengthMs();
            if (totalMs > MAX_CLIP_MS) {
                toast("This lightweight editor exports up to 30 minutes in one file. Shorten the queued segments."); return;
            }
        }
        if (selectedSoundtrack != null && !muteAudio.isChecked()) {
            // A selected soundtrack takes precedence over the original audio checkbox.
            pendingMute = true;
        } else pendingMute = muteAudio.isChecked();
        pendingSegments = segments;
        pendingSoundtrack = selectedSoundtrack;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT); intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("video/mp4"); intent.putExtra(Intent.EXTRA_TITLE, "shorts-edited.mp4");
        startActivityForResult(intent, SAVE_VIDEO);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (request == PICK_VIDEO) {
            try { getContentResolver().takePersistableUriPermission(uri, data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch (Exception ignored) { }
            loadVideo(uri);
        } else if (request == PICK_SOUNDTRACK) {
            try { getContentResolver().takePersistableUriPermission(uri, data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch (Exception ignored) { }
            selectedSoundtrack = uri;
            refreshSoundtrackLabel();
            status.setText("Soundtrack selected. During export it replaces the video's original audio.");
        } else if (request == SAVE_VIDEO) {
            exportVideo(uri, pendingSegments, pendingMute, pendingSoundtrack);
        } else if (request == SAVE_PROJECT) {
            writeProject(uri);
        } else if (request == PICK_PROJECT) {
            loadProject(uri, data);
        }
    }

    private void exportVideo(Uri destination, java.util.ArrayList<ClipSegment> segments, boolean mute, Uri soundtrack) {
        final Uri sourceVideo = selectedVideo;
        if (sourceVideo == null) { status.setText("Choose a readable video before exporting."); return; }
        final java.util.ArrayList<ClipSegment> stableSegments = new java.util.ArrayList<>(segments);
        busy = true; uiHandler.removeCallbacks(rangeStopper);
        status.setText(soundtrack != null ? "Joining clips and adding soundtrack… keep the app open." :
                (stableSegments.size() > 1 ? "Joining selected clips… keep the app open." : "Exporting MP4… keep the app open."));
        exportButton.setEnabled(false); exportButton.setAlpha(.48f);
        addSegmentButton.setEnabled(false); addSegmentButton.setAlpha(.48f);
        undoSegmentButton.setEnabled(false); undoSegmentButton.setAlpha(.48f);
        worker.execute(() -> {
            File temp = new File(getCacheDir(), "shorts_video_" + System.currentTimeMillis() + ".mp4");
            String error = null;
            try {
                trimSegmentsToFile(sourceVideo, soundtrack, temp, stableSegments, mute);
                try (FileInputStream in = new FileInputStream(temp); OutputStream out = getContentResolver().openOutputStream(destination, "w")) {
                    if (out == null) throw new IllegalStateException("The save destination is not writable.");
                    byte[] buffer = new byte[64 * 1024]; int n; while ((n = in.read(buffer)) >= 0) { if (exportCancelled) throw new IllegalStateException("Export cancelled."); out.write(buffer, 0, n); }
                }
            } catch (Exception e) { error = e.getMessage() == null ? "Could not export this video. Try an M4A/AAC soundtrack and a shorter clip." : e.getMessage(); }
            finally { if (temp.exists()) temp.delete(); }
            final String issue = error;
            runOnUiThread(() -> {
                busy = false;
                boolean ready = selectedVideo != null;
                exportButton.setEnabled(ready); exportButton.setAlpha(ready ? 1f : .48f);
                addSegmentButton.setEnabled(ready); addSegmentButton.setAlpha(ready ? 1f : .48f);
                cutOutRangeButton.setEnabled(ready); cutOutRangeButton.setAlpha(ready ? 1f : .48f);
                refreshCutList();
                if (issue == null) status.setText("Export completed. A new MP4 was saved; your original video and audio files are unchanged.");
                else status.setText("Export failed: " + issue);
                toast(issue == null ? "Edited video saved." : issue);
            });
        });
    }

    private void trimSegmentsToFile(Uri inputUri, Uri soundtrackUri, File output,
                                    java.util.ArrayList<ClipSegment> segments, boolean mute) throws Exception {
        if (segments == null || segments.isEmpty()) throw new IllegalArgumentException("Add at least one clip segment first.");
        MediaExtractor extractor = new MediaExtractor();
        MediaExtractor soundtrackExtractor = null;
        MediaMuxer muxer = null;
        boolean muxerStarted = false;
        try {
            extractor.setDataSource(this, inputUri, null);
            int count = extractor.getTrackCount();
            int[] mapping = new int[count]; java.util.Arrays.fill(mapping, -1);
            boolean[] selectedInputTrack = new boolean[count];
            int videoInput = -1; int rotation = 0; int maxBuffer = 4 * 1024 * 1024;
            long totalDurationUs = 0;
            for (ClipSegment segment : segments) totalDurationUs += segment.lengthMs() * 1000L;
            for (int i = 0; i < count; i++) {
                MediaFormat fmt = extractor.getTrackFormat(i);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                if (mime == null) continue;
                boolean video = mime.startsWith("video/"); boolean audio = mime.startsWith("audio/");
                if (!video && !audio) continue;
                if (audio && (mute || soundtrackUri != null)) continue;
                extractor.selectTrack(i);
                selectedInputTrack[i] = true;
                if (video && videoInput < 0) {
                    videoInput = i;
                    if (fmt.containsKey(MediaFormat.KEY_ROTATION)) rotation = fmt.getInteger(MediaFormat.KEY_ROTATION);
                }
                if (fmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) maxBuffer = Math.max(maxBuffer, fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) + 65536);
            }
            if (videoInput < 0) throw new IllegalArgumentException("This file has no supported video track.");
            if (maxBuffer > 32 * 1024 * 1024) throw new IllegalArgumentException("This video's encoded frames are too large for this phone.");
            if (output.exists()) output.delete();
            muxer = new MediaMuxer(output.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            for (int i = 0; i < count; i++) {
                if (!selectedInputTrack[i]) continue;
                MediaFormat fmt = extractor.getTrackFormat(i);
                mapping[i] = muxer.addTrack(fmt);
            }
            if (rotation != 0) muxer.setOrientationHint(((rotation % 360) + 360) % 360);

            int soundtrackInputTrack = -1;
            int soundtrackOutputTrack = -1;
            if (soundtrackUri != null) {
                soundtrackExtractor = new MediaExtractor();
                soundtrackExtractor.setDataSource(this, soundtrackUri, null);
                for (int i = 0; i < soundtrackExtractor.getTrackCount(); i++) {
                    MediaFormat fmt = soundtrackExtractor.getTrackFormat(i);
                    String mime = fmt.getString(MediaFormat.KEY_MIME);
                    if (mime != null && mime.startsWith("audio/")) {
                        if (!"audio/mp4a-latm".equals(mime)) {
                            throw new IllegalArgumentException("For soundtrack export, choose an M4A/AAC audio file. This lightweight editor does not transcode MP3/Opus yet.");
                        }
                        soundtrackInputTrack = i;
                        soundtrackOutputTrack = muxer.addTrack(fmt);
                        soundtrackExtractor.selectTrack(i);
                        break;
                    }
                }
                if (soundtrackInputTrack < 0) throw new IllegalArgumentException("The selected soundtrack has no readable audio track.");
            }
            muxer.start(); muxerStarted = true;

            java.nio.ByteBuffer buffer = java.nio.ByteBuffer.allocateDirect(maxBuffer);
            android.media.MediaCodec.BufferInfo info = new android.media.MediaCodec.BufferInfo();
            long written = 0; int samples = 0; long outputBaseUs = 0;
            for (ClipSegment segment : segments) {
                long startUs = segment.startMs * 1000L;
                long endUs = segment.endMs * 1000L;
                // Video can only start on a keyframe, so the segment's true start is the first
                // video keyframe at or after the requested time. Audio is aligned to that same
                // moment, which removes the picture/sound drift a plain offset would cause.
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_NEXT_SYNC);
                long segmentStartUs = -1L;
                boolean[] trackFinished = new boolean[count];
                int activeTracks = 0;
                for (int i = 0; i < count; i++) if (selectedInputTrack[i]) activeTracks++;
                int finishedTracks = 0;
                while (true) {
                    if (exportCancelled) throw new IllegalStateException("Export cancelled.");
                    int track = extractor.getSampleTrackIndex();
                    if (track < 0) break;
                    long pts = extractor.getSampleTime();
                    if (pts < 0) break;
                    // Safety stop: never read far past the end if a track is sparse.
                    if (pts >= endUs + 2_000_000L) break;
                    if (track < trackFinished.length && !trackFinished[track] && pts >= endUs) {
                        trackFinished[track] = true;
                        if (++finishedTracks >= activeTracks) break;
                    }
                    boolean skip = pts < startUs || pts >= endUs
                            || (track < trackFinished.length && trackFinished[track]);
                    if (!skip && segmentStartUs < 0L) {
                        if (track == videoInput) segmentStartUs = pts;
                        else skip = true; // wait for the first video keyframe
                    }
                    int mapped = track < mapping.length ? mapping[track] : -1;
                    if (!skip && mapped >= 0) {
                        SampleRead read = readSampleSafely(extractor, buffer);
                        buffer = read.buffer;
                        int size = read.size;
                        if (size > 0) {
                            info.offset = 0; info.size = size;
                            info.presentationTimeUs = outputBaseUs + Math.max(0L, pts - segmentStartUs);
                            info.flags = extractor.getSampleFlags();
                            muxer.writeSampleData(mapped, buffer, info); written += size; samples++;
                        }
                    }
                    if (!extractor.advance()) break;
                }
                outputBaseUs += segmentStartUs >= 0L ? Math.max(0L, endUs - segmentStartUs) : segment.lengthMs() * 1000L;
            }
            totalDurationUs = outputBaseUs; // the real joined length, used to fit the soundtrack

            if (soundtrackExtractor != null && soundtrackOutputTrack >= 0) {
                MediaFormat soundtrackFormat = soundtrackExtractor.getTrackFormat(soundtrackInputTrack);
                int audioBufferSize = 1024 * 1024;
                if (soundtrackFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE))
                    audioBufferSize = Math.max(audioBufferSize, soundtrackFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) + 65536);
                if (audioBufferSize > 32 * 1024 * 1024) throw new IllegalArgumentException("Soundtrack audio frames are too large for this phone.");
                long soundtrackDurationUs = soundtrackFormat.containsKey(MediaFormat.KEY_DURATION)
                        ? soundtrackFormat.getLong(MediaFormat.KEY_DURATION) : 0L;
                if (soundtrackDurationUs <= 0L) {
                    MediaMetadataRetriever audioMetadata = new MediaMetadataRetriever();
                    try {
                        audioMetadata.setDataSource(this, soundtrackUri);
                        String d = audioMetadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                        if (d != null) soundtrackDurationUs = Long.parseLong(d) * 1000L;
                    } catch (Exception ignored) { }
                    finally { try { audioMetadata.release(); } catch (Exception ignored) { } }
                }
                java.nio.ByteBuffer audioBuffer = java.nio.ByteBuffer.allocateDirect(audioBufferSize);
                long soundtrackBaseUs = 0L;
                do {
                    soundtrackExtractor.seekTo(0L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                    long firstAudioPts = -1L;
                    while (true) {
                        if (exportCancelled) throw new IllegalStateException("Export cancelled.");
                        int track = soundtrackExtractor.getSampleTrackIndex();
                        if (track < 0) break;
                        long pts = soundtrackExtractor.getSampleTime();
                        if (pts < 0) break;
                        if (firstAudioPts < 0) firstAudioPts = pts;
                        long relativePts = pts - firstAudioPts;
                        if (soundtrackDurationUs > 0L && relativePts >= soundtrackDurationUs) break;
                        long outputPts = soundtrackBaseUs + relativePts;
                        if (outputPts >= totalDurationUs) break;
                        SampleRead read = readSampleSafely(soundtrackExtractor, audioBuffer);
                        audioBuffer = read.buffer;
                        int size = read.size;
                        if (size > 0) {
                            info.offset = 0; info.size = size; info.presentationTimeUs = outputPts;
                            info.flags = soundtrackExtractor.getSampleFlags();
                            muxer.writeSampleData(soundtrackOutputTrack, audioBuffer, info);
                        }
                        if (!soundtrackExtractor.advance()) break;
                    }
                    // Short background tracks repeat to cover the joined clip; the original audio is replaced, not mixed.
                    if (soundtrackDurationUs <= 0L) break;
                    soundtrackBaseUs += soundtrackDurationUs;
                } while (soundtrackBaseUs < totalDurationUs);
            }
            if (samples < 2 || written == 0) throw new IllegalArgumentException("No usable frames found in the selected cut(s). Try another start time.");
            // A failed stop() means the MP4 index was never written: report it, never "success".
            try { muxer.stop(); muxerStarted = false; }
            catch (RuntimeException stopFailure) {
                muxerStarted = false;
                throw new IllegalStateException("The video could not be finalised. Try a different start or end point.");
            }
            if (output.length() <= 0) throw new IllegalArgumentException("Android did not produce an MP4 file.");
        } finally {
            if (muxer != null) {
                try { if (muxerStarted) muxer.stop(); } catch (Exception ignored) { }
                try { muxer.release(); } catch (Exception ignored) { }
            }
            if (soundtrackExtractor != null) try { soundtrackExtractor.release(); } catch (Exception ignored) { }
            try { extractor.release(); } catch (Exception ignored) { }
        }
    }

    private static final class SampleRead {
        final java.nio.ByteBuffer buffer;
        final int size;
        SampleRead(java.nio.ByteBuffer sampleBuffer, int sampleSize) { buffer = sampleBuffer; size = sampleSize; }
    }

    private SampleRead readSampleSafely(MediaExtractor extractor, java.nio.ByteBuffer buffer) {
        buffer = ensureSampleBuffer(extractor, buffer);
        while (true) {
            buffer.clear();
            try {
                return new SampleRead(buffer, extractor.readSampleData(buffer, 0));
            } catch (IllegalArgumentException tooSmall) {
                if (buffer.capacity() >= 32 * 1024 * 1024) {
                    throw new IllegalArgumentException("An encoded frame is too large for this phone.");
                }
                int nextCapacity = Math.min(32 * 1024 * 1024, buffer.capacity() * 2);
                buffer = java.nio.ByteBuffer.allocateDirect(nextCapacity);
            }
        }
    }

    private java.nio.ByteBuffer ensureSampleBuffer(MediaExtractor extractor, java.nio.ByteBuffer buffer) {
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            long sampleSize = extractor.getSampleSize();
            if (sampleSize > 32L * 1024 * 1024) throw new IllegalArgumentException("An encoded frame is too large for this phone.");
            if (sampleSize > buffer.capacity()) return java.nio.ByteBuffer.allocateDirect((int) sampleSize + 65536);
        }
        return buffer;
    }

    private String time(long duration) {
        long total = Math.max(0, duration / 1000); long mins = total / 60; long secs = total % 60;
        return String.format(Locale.ROOT, "%d:%02d", mins, secs);
    }
    private void toast(String msg) { Toast.makeText(this, msg, Toast.LENGTH_LONG).show(); }

    @Override protected void onDestroy() {
        uiHandler.removeCallbacks(playbackTicker); uiHandler.removeCallbacks(rangeStopper);
        uiHandler.removeCallbacks(previewFrameWatchdog);
        exportCancelled = true;
        worker.shutdownNow();
        if (videoView != null) { try { videoView.stopPlayback(); } catch (Exception ignored) { } }
        super.onDestroy();
    }
}
