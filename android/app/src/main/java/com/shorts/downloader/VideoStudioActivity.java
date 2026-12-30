package com.shorts.downloader;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.Gravity;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.SeekBar;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ScrollView;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Native multi-track video editor with GPU effects, captions and H.264/AAC export. */
public final class VideoStudioActivity extends EdgeToEdgeActivity {
    private static final int PICK_VIDEO = 820;
    private static final int SAVE_VIDEO = 821;
    private static final int PICK_SOUNDTRACK = 822;
    private static final int SAVE_PROJECT = 823;
    private static final int PICK_PROJECT = 824;
    private static final int PICK_EXTRA_AUDIO = 825;
    private static final int PICK_EXTRA_VIDEO = 826;
    private static final int PICK_SUBTITLES = 827;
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
    private android.widget.Button openExportButton;
    private android.widget.Button shareExportButton;
    private LinearLayout exportActionsRow;
    private Uri lastExportedUri;
    private ProgressDialog exportProgressDialog;
    private volatile int lastExportProgress = -1;
    private android.widget.Button rangePreviewButton;
    private EditText startSeconds;
    private EditText endSeconds;
    private CheckBox muteAudio;
    private SeekBar timelineSeek;
    private TrimTrack trimTrack;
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
    private final java.util.ArrayList<Uri> extraAudioTracks = new java.util.ArrayList<>();
    private final java.util.LinkedHashMap<String, Integer> audioTrackVolumes = new java.util.LinkedHashMap<>();
    private final java.util.ArrayList<Uri> extraVideoClips = new java.util.ArrayList<>();
    private Uri selectedSrtUri;
    private Spinner filterSpinner, aspectSpinner, resolutionSpinner, qualitySpinner;
    private Spinner exportSpeedSpinner, transitionSpinner;
    private SeekBar musicVolumeSeek, audioFadeInSeek, audioFadeOutSeek;
    private TextView musicVolumeLabel, audioFadeInLabel, audioFadeOutLabel;
    private TextView advancedTrackSummary, subtitleTrackLabel;
    private LinearLayout timelineTracksLanes;
    private EditText titleCaptionEdit;
    private android.widget.Button addAudioTracksButton, addVideoClipsButton;
    private android.widget.Button pickSubtitlesButton, undoEditsButton, redoEditsButton;
    private final java.util.ArrayDeque<EditorSnapshot> undoHistory = new java.util.ArrayDeque<>();
    private final java.util.ArrayDeque<EditorSnapshot> redoHistory = new java.util.ArrayDeque<>();
    private boolean restoringEditorState;
    private androidx.media3.transformer.Transformer activeTransformer;
    private final androidx.media3.transformer.ProgressHolder exportProgressHolder = new androidx.media3.transformer.ProgressHolder();
    private final Runnable transformerProgressTicker = new Runnable() {
        @Override public void run() {
            androidx.media3.transformer.Transformer transformer = activeTransformer;
            if (transformer == null || !busy || exportCancelled) return;
            try {
                int state = transformer.getProgress(exportProgressHolder);
                if (state == androidx.media3.transformer.Transformer.PROGRESS_STATE_AVAILABLE) {
                    int progress = Math.max(3, Math.min(90, exportProgressHolder.progress));
                    reportExportProgress("Rendering edited video… " + progress + "%", progress);
                }
            } catch (RuntimeException ignored) { }
            if (activeTransformer != null && busy) uiHandler.postDelayed(this, 450L);
        }
    };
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
        final java.util.ArrayList<String> extraAudioUris = new java.util.ArrayList<>();
        final java.util.ArrayList<String> extraVideoUris = new java.util.ArrayList<>();
        final java.util.LinkedHashMap<String, Integer> audioVolumes = new java.util.LinkedHashMap<>();
        String subtitlesUri, titleText, filter, aspect, resolution, quality, speed, transition;
        int musicVolume = 72, fadeInMs, fadeOutMs;
    }

    private static final class EditorSnapshot {
        final java.util.ArrayList<ClipSegment> segments = new java.util.ArrayList<>();
        final java.util.ArrayList<Uri> extraAudio = new java.util.ArrayList<>();
        final java.util.ArrayList<Uri> extraVideo = new java.util.ArrayList<>();
        final java.util.LinkedHashMap<String, Integer> audioVolumes = new java.util.LinkedHashMap<>();
        Uri soundtrack, subtitles;
        long startMs, endMs;
        boolean mute;
        String title, filter, aspect, resolution, quality, speed, transition;
        int musicVolume, fadeInMs, fadeOutMs;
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
        playerFrame.addView(videoView, new FrameLayout.LayoutParams(-1, -1));
        previewPrompt = StudioUi.text(this, "Select a video to preview", 14, StudioUi.MUTED, true);
        previewPrompt.setGravity(Gravity.CENTER);
        previewPrompt.setOnClickListener(v -> pickVideo());
        previewPrompt.setFocusable(true);
        previewPrompt.setContentDescription("Choose a video to start editing");
        previewPrompt.setLineSpacing(StudioUi.dp(this, 7), 1f);
        playerFrame.addView(previewPrompt, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        videoView.setOnFirstFrameRenderedListener(() -> {
            uiHandler.removeCallbacks(previewFrameWatchdog);
            previewPrompt.setVisibility(View.GONE);
            if (status != null) status.setText("Video frame rendering correctly.");
        });
        previewCard.addView(playerFrame, new LinearLayout.LayoutParams(-1, StudioUi.stageHeight(this, 32)));
        selectedLabel = StudioUi.text(this, "NO VIDEO SELECTED", 11, StudioUi.MUTED, true);
        selectedLabel.setLetterSpacing(.075f);
        selectedLabel.setPadding(0, StudioUi.dp(this, 12), 0, 0);
        previewCard.addView(selectedLabel);

        LinearLayout timelineCard = StudioUi.card(this);
        LinearLayout timelineHead = StudioUi.row(this);
        StudioUi.equalWeight(timelineHead, StudioUi.text(this, "TIMELINE SCRUBBER", 12, StudioUi.GREEN, true), this, 6);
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
                if (trimTrack != null) trimTrack.invalidate();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                if (selectedVideo != null && durationMs > 0) videoView.seekTo((int)(durationMs * bar.getProgress() / 1000L));
            }
        });
        timelineCard.addView(timelineSeek, new LinearLayout.LayoutParams(-1, StudioUi.dp(this, 48)));
        trimTrack = new TrimTrack();
        timelineCard.addView(trimTrack, new LinearLayout.LayoutParams(-1, StudioUi.dp(this, 66)));
        timelineCard.addView(StudioUi.text(this, "Drag the gold handles to choose what to keep. Green marks saved segments.", 12, StudioUi.MUTED, false));
        LinearLayout markerRow = StudioUi.row(this);
        markStartButton = StudioUi.button(this, "Set start", false); markStartButton.setEnabled(false); markStartButton.setAlpha(.48f);
        markEndButton = StudioUi.button(this, "Set end", false); markEndButton.setEnabled(false); markEndButton.setAlpha(.48f);
        markStartButton.setContentDescription("Set trim start to the current playback position");
        markEndButton.setContentDescription("Set trim end to the current playback position");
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
        startSeconds.setOnFocusChangeListener((v, hasFocus) -> { if (hasFocus && !restoringEditorState) recordEditorUndo(); });
        startColumn.addView(startSeconds);
        LinearLayout endColumn = new LinearLayout(this);
        endColumn.setOrientation(LinearLayout.VERTICAL);
        TextView endLabel = StudioUi.text(this, "END · SECONDS", 10, StudioUi.GREEN, true);
        endLabel.setLetterSpacing(.09f);
        StudioUi.add(endColumn, endLabel, this, 7);
        endSeconds = StudioUi.field(this, "End time");
        endSeconds.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        endSeconds.setEnabled(false); endSeconds.setAlpha(.5f);
        endSeconds.setOnFocusChangeListener((v, hasFocus) -> { if (hasFocus && !restoringEditorState) recordEditorUndo(); });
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
            if (busy) { toast("Wait for the current task to finish first."); return; }
            recordEditorUndo();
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
                "The soundtrack is mixed with the source audio unless you mute it below. Advanced export can combine up to four audio layers and apply fades."), this, 8);

        LinearLayout advancedCard = buildAdvancedEditorCard();

        muteAudio = new CheckBox(this);
        muteAudio.setText("Mute the original audio");
        muteAudio.setTextColor(StudioUi.TEXT);
        muteAudio.setTextSize(14);
        muteAudio.setPadding(0, StudioUi.dp(this, 8), 0, StudioUi.dp(this, 4));
        muteAudio.setButtonTintList(android.content.res.ColorStateList.valueOf(StudioUi.GOLD));
        muteAudio.setOnTouchListener((v, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_DOWN) recordEditorUndo();
            return false;
        });
        muteAudio.setEnabled(false); muteAudio.setAlpha(.5f);
        trimCard.addView(muteAudio, new LinearLayout.LayoutParams(-1, StudioUi.dp(this, 47)));
        StudioUi.add(trimCard, StudioUi.paragraph(this,
                "Advanced export re-renders the selected clips for precise edits, filters, transitions, speed changes, captions and output sizing. Rendering can take longer and needs free storage space."), this, 7);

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
        StudioUi.add(content, StudioUi.text(this,
                "Choose a video, trim the ends, then export a copy.", 12, StudioUi.MUTED, false), this, 12);
        StudioUi.add(content, previewCard, this, 8);
        LinearLayout previewActions = StudioUi.row(this);
        StudioUi.equalWeight(previewActions, choose, this, 7);
        StudioUi.equalWeight(previewActions, playPauseButton, this, 0);
        StudioUi.add(content, previewActions, this, 10);
        StudioUi.add(content, timelineCard, this, 10);
        TextView toolsLabel = StudioUi.text(this, "More editing tools", 14, StudioUi.TEXT, true);
        toolsLabel.setLetterSpacing(.15f);
        toolsLabel.setPadding(StudioUi.dp(this, 2), StudioUi.dp(this, 2), 0, StudioUi.dp(this, 7));
        StudioUi.add(content, toolsLabel, this, 0);
        LinearLayout toolRow = StudioUi.row(this);
        toolRow.setOrientation(LinearLayout.VERTICAL);
        addDockTool(toolRow, "trim", R.drawable.ic_tool_crop, "Trim");
        addDockTool(toolRow, "cuts", R.drawable.ic_tool_cut, "Cut & join");
        addDockTool(toolRow, "audio", R.drawable.ic_tool_audio, "Audio");
        addDockTool(toolRow, "effects", R.drawable.ic_tool_project, "Effects & tracks");
        addDockTool(toolRow, "project", R.drawable.ic_tool_project, "Drafts");
        StudioUi.add(content, toolRow, this, 10);
        editorPanelHost = new LinearLayout(this);
        editorPanelHost.setOrientation(LinearLayout.VERTICAL);
        registerToolPanel("trim", "Trim range", R.drawable.ic_tool_crop, trimCard);
        registerToolPanel("cuts", "Cut & join segments", R.drawable.ic_tool_cut, cutsCard);
        registerToolPanel("audio", "Soundtrack", R.drawable.ic_tool_audio, soundtrackCard);
        registerToolPanel("effects", "Timeline, captions & effects", R.drawable.ic_tool_project, advancedCard);
        registerToolPanel("project", "Project drafts", R.drawable.ic_tool_project, projectCard);
        StudioUi.add(content, editorPanelHost, this, 9);
        StudioUi.add(content, exportButton, this, 7);
        StudioUi.add(content, rangePreviewButton, this, 7);
        exportActionsRow = StudioUi.row(this);
        openExportButton = StudioUi.button(this, "Open saved video", false);
        shareExportButton = StudioUi.button(this, "Share video", false);
        openExportButton.setEnabled(false); openExportButton.setAlpha(.48f);
        shareExportButton.setEnabled(false); shareExportButton.setAlpha(.48f);
        openExportButton.setOnClickListener(v -> openLastExport());
        shareExportButton.setOnClickListener(v -> shareLastExport());
        StudioUi.equalWeight(exportActionsRow, openExportButton, this, 8);
        StudioUi.equalWeight(exportActionsRow, shareExportButton, this, 0);
        exportActionsRow.setVisibility(View.GONE);
        StudioUi.add(content, exportActionsRow, this, 7);
        StudioUi.add(content, status, this, 8);

        startSeconds.addTextChangedListener(trimTrack);
        endSeconds.addTextChangedListener(trimTrack);
        editorScroll = StudioUi.mountEditor(this, content, previewActions);
        setEditorBusy(false);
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
        StudioUi.addToolChoice(this, row, item);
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
        close.setMinWidth(StudioUi.dp(this, 64));
        close.setMinHeight(StudioUi.dp(this, 48));
        close.setFocusable(true);
        close.setContentDescription("Close " + title);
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
            entry.getValue().setSelected(selected);
            androidx.core.view.ViewCompat.setStateDescription(entry.getValue(), selected ? "Expanded" : "Collapsed");
            entry.getValue().setBackground(StudioUi.shape(selected ? StudioUi.CARD : StudioUi.CARD_ALT,
                    selected ? StudioUi.GOLD : StudioUi.STROKE, 15, this));
            entry.getValue().setAlpha(selected ? 1f : .88f);
        }
        activeToolPanel = show ? key : null;
        if (show && editorScroll != null) editorPanelHost.post(() -> {
            if (editorScroll != null) editorScroll.smoothScrollTo(0, editorPanelHost.getTop());
        });
    }

    private LinearLayout buildAdvancedEditorCard() {
        LinearLayout card = StudioUi.card(this);
        StudioUi.add(card, StudioUi.paragraph(this,
                "Build a real multi-track edit. Add clips in sequence, layer up to four audio files, style the picture, add timed SRT captions and choose the final render settings."), this, 8);

        LinearLayout historyRow = StudioUi.row(this);
        undoEditsButton = StudioUi.button(this, "Undo edit", false);
        redoEditsButton = StudioUi.button(this, "Redo edit", false);
        undoEditsButton.setEnabled(false); undoEditsButton.setAlpha(.48f);
        redoEditsButton.setEnabled(false); redoEditsButton.setAlpha(.48f);
        undoEditsButton.setOnClickListener(v -> undoEditorEdit());
        redoEditsButton.setOnClickListener(v -> redoEditorEdit());
        StudioUi.equalWeight(historyRow, undoEditsButton, this, 8);
        StudioUi.equalWeight(historyRow, redoEditsButton, this, 0);
        card.addView(historyRow);

        advancedTrackSummary = StudioUi.text(this, "VIDEO TRACK  ·  SOURCE CLIPS\nAUDIO TRACKS  ·  NONE\nCAPTIONS  ·  NONE", 11, StudioUi.MUTED, true);
        advancedTrackSummary.setPadding(StudioUi.dp(this, 11), StudioUi.dp(this, 11), StudioUi.dp(this, 11), StudioUi.dp(this, 11));
        advancedTrackSummary.setBackground(StudioUi.shape(StudioUi.CARD_ALT, StudioUi.STROKE, 13, this));
        advancedTrackSummary.setOnClickListener(v -> manageAddedTracks());
        card.addView(advancedTrackSummary, new LinearLayout.LayoutParams(-1, -2));
        timelineTracksLanes = new LinearLayout(this);
        timelineTracksLanes.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lanesParams = new LinearLayout.LayoutParams(-1, -2);
        lanesParams.topMargin = StudioUi.dp(this, 7);
        card.addView(timelineTracksLanes, lanesParams);

        LinearLayout videoAudioButtons = StudioUi.row(this);
        addVideoClipsButton = StudioUi.button(this, "+ Add video clips", true);
        addAudioTracksButton = StudioUi.button(this, "+ Add audio tracks", false);
        addVideoClipsButton.setOnClickListener(v -> pickExtraVideos());
        addAudioTracksButton.setOnClickListener(v -> pickExtraAudio());
        StudioUi.equalWeight(videoAudioButtons, addVideoClipsButton, this, 7);
        StudioUi.equalWeight(videoAudioButtons, addAudioTracksButton, this, 0);
        LinearLayout.LayoutParams trackButtonsParams = new LinearLayout.LayoutParams(-1, -2);
        trackButtonsParams.topMargin = StudioUi.dp(this, 9);
        card.addView(videoAudioButtons, trackButtonsParams);

        pickSubtitlesButton = StudioUi.button(this, "Import SRT subtitles", false);
        pickSubtitlesButton.setOnClickListener(v -> pickSubtitles());
        LinearLayout.LayoutParams subtitleParams = new LinearLayout.LayoutParams(-1, -2);
        subtitleParams.topMargin = StudioUi.dp(this, 8);
        card.addView(pickSubtitlesButton, subtitleParams);
        subtitleTrackLabel = StudioUi.text(this, "No subtitle file selected. You can still add a short animated title below.", 11, StudioUi.MUTED, false);
        subtitleTrackLabel.setPadding(0, StudioUi.dp(this, 7), 0, 0);
        card.addView(subtitleTrackLabel);

        titleCaptionEdit = StudioUi.field(this, "Optional animated title");
        titleCaptionEdit.setSingleLine(true);
        titleCaptionEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        titleCaptionEdit.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});
        titleCaptionEdit.setOnFocusChangeListener((v, hasFocus) -> { if (hasFocus && !restoringEditorState) recordEditorUndo(); });
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, -2);
        titleParams.topMargin = StudioUi.dp(this, 10);
        card.addView(titleCaptionEdit, titleParams);

        StudioUi.add(card, StudioUi.section(this, "Picture style", "Effects are baked into the exported video."), this, 10);
        filterSpinner = addSpinner(card, "Filter", new String[]{"Original", "Black & white", "Warm", "Cool", "Vivid", "Cinema", "Bright"});
        aspectSpinner = addSpinner(card, "Frame / crop", new String[]{"Original", "9:16 Vertical", "16:9 Landscape", "1:1 Square"});
        transitionSpinner = addSpinner(card, "Clip transition", new String[]{"None", "Fade through black"});

        StudioUi.add(card, StudioUi.section(this, "Motion & export", "Speed applies to the video clips; the final output is re-encoded."), this, 10);
        exportSpeedSpinner = addSpinner(card, "Export playback speed", new String[]{"0.5× Slow motion", "0.75× Slow motion", "1× Normal", "1.5× Fast", "2× Fast"});
        resolutionSpinner = addSpinner(card, "Output resolution", new String[]{"480p", "720p", "1080p"});
        qualitySpinner = addSpinner(card, "Encoding quality", new String[]{"Smaller file", "Balanced", "High quality"});

        StudioUi.add(card, StudioUi.section(this, "Audio mix", "Extra audio tracks loop to cover the edit. Volume applies to added music; fade affects the final mix."), this, 10);
        musicVolumeSeek = addTunableSeek(card, "Music volume", 100, 72);
        musicVolumeLabel = lastSeekLabel;
        audioFadeInSeek = addTunableSeek(card, "Audio fade in", 20, 0);
        audioFadeInLabel = lastSeekLabel;
        audioFadeOutSeek = addTunableSeek(card, "Audio fade out", 20, 0);
        audioFadeOutLabel = lastSeekLabel;
        refreshAdvancedTrackSummary();
        refreshUndoRedoButtons();
        return card;
    }

    private TextView lastSeekLabel;

    private Spinner addSpinner(LinearLayout parent, String label, String[] choices) {
        LinearLayout field = new LinearLayout(this);
        field.setOrientation(LinearLayout.VERTICAL);
        TextView caption = StudioUi.text(this, label.toUpperCase(Locale.ROOT), 10, StudioUi.MUTED, true);
        caption.setLetterSpacing(.06f);
        caption.setPadding(StudioUi.dp(this, 2), StudioUi.dp(this, 7), 0, StudioUi.dp(this, 2));
        field.addView(caption);
        Spinner spinner = new Spinner(this, Spinner.MODE_DROPDOWN);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, choices);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        field.addView(spinner, new LinearLayout.LayoutParams(-1, StudioUi.dp(this, 48)));
        spinner.setOnTouchListener((v, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_DOWN && !restoringEditorState) recordEditorUndo();
            return false;
        });
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parentView, View view, int position, long id) {
                refreshAdvancedTrackSummary();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parentView) { }
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = StudioUi.dp(this, 3);
        parent.addView(field, params);
        return spinner;
    }

    private SeekBar addTunableSeek(LinearLayout parent, String label, int max, int initial) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout head = StudioUi.row(this);
        TextView name = StudioUi.text(this, label, 12, StudioUi.TEXT, true);
        TextView value = StudioUi.text(this, "", 11, StudioUi.GOLD, true);
        head.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(value);
        wrap.addView(head);
        SeekBar seek = new SeekBar(this);
        seek.setMax(max); seek.setProgress(Math.max(0, Math.min(max, initial)));
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            seek.setProgressTintList(android.content.res.ColorStateList.valueOf(StudioUi.GOLD));
            seek.setThumbTintList(android.content.res.ColorStateList.valueOf(StudioUi.GOLD));
        }
        Runnable updateLabel = () -> {
            if (label.equals("Music volume")) value.setText(seek.getProgress() + "%");
            else value.setText((seek.getProgress() * 250) + " ms");
        };
        updateLabel.run();
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) { updateLabel.run(); }
            @Override public void onStartTrackingTouch(SeekBar bar) { if (!restoringEditorState) recordEditorUndo(); }
            @Override public void onStopTrackingTouch(SeekBar bar) { refreshAdvancedTrackSummary(); }
        });
        wrap.addView(seek, new LinearLayout.LayoutParams(-1, StudioUi.dp(this, 43)));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = StudioUi.dp(this, 6);
        parent.addView(wrap, params);
        lastSeekLabel = value;
        return seek;
    }

    private void manageAddedTracks() {
        java.util.ArrayList<String> labels = new java.util.ArrayList<>();
        java.util.ArrayList<Runnable> actions = new java.util.ArrayList<>();
        for (int i = 0; i < extraVideoClips.size(); i++) {
            final int index = i; Uri uri = extraVideoClips.get(i);
            labels.add("Remove video clip " + (i + 1) + " · " + queryName(uri));
            actions.add(() -> extraVideoClips.remove(index));
        }
        for (int i = 0; i < extraAudioTracks.size(); i++) {
            Uri uri = extraAudioTracks.get(i);
            labels.add("Audio layer " + (i + 1) + " · " + queryName(uri) + " · " + audioVolume(uri) + "% (adjust / remove)");
            actions.add(() -> showAudioTrackSettings(uri, "Audio layer " + queryName(uri)));
        }
        if (selectedSrtUri != null) {
            labels.add("Remove SRT subtitles · " + queryName(selectedSrtUri));
            actions.add(() -> selectedSrtUri = null);
        }
        if (selectedSoundtrack != null) {
            Uri soundtrack = selectedSoundtrack;
            labels.add("Soundtrack · " + queryName(soundtrack) + " · " + audioVolume(soundtrack) + "% (adjust / remove)");
            actions.add(() -> showAudioTrackSettings(soundtrack, "Soundtrack · " + queryName(soundtrack)));
        }
        if (labels.isEmpty()) { toast("No added tracks to manage yet."); return; }
        new AlertDialog.Builder(this).setTitle("Manage timeline tracks")
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    recordEditorUndo();
                    actions.get(which).run();
                    refreshAdvancedTrackSummary(); refreshSoundtrackLabel();
                    status.setText("Timeline track removed. The original source files remain unchanged.");
                }).setNegativeButton("Close", null).show();
    }

    private int audioVolume(Uri uri) {
        if (uri == null) return 100;
        Integer value = audioTrackVolumes.get(uri.toString());
        return value == null ? 100 : Math.max(0, Math.min(100, value));
    }

    private void showAudioTrackSettings(Uri uri, String label) {
        if (uri == null || busy) return;
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(StudioUi.dp(this, 20), StudioUi.dp(this, 12),
                StudioUi.dp(this, 20), StudioUi.dp(this, 4));
        TextView valueLabel = StudioUi.text(this, "Track volume · " + audioVolume(uri) + "%", 13, StudioUi.TEXT, true);
        SeekBar volume = new SeekBar(this);
        volume.setMax(100); volume.setProgress(audioVolume(uri));
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            volume.setProgressTintList(android.content.res.ColorStateList.valueOf(StudioUi.GOLD));
            volume.setThumbTintList(android.content.res.ColorStateList.valueOf(StudioUi.GOLD));
        }
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                valueLabel.setText("Track volume · " + progress + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        panel.addView(valueLabel);
        panel.addView(volume, new LinearLayout.LayoutParams(-1, StudioUi.dp(this, 48)));
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(label)
                .setView(panel)
                .setPositiveButton("Save volume", (d, which) -> {
                    audioTrackVolumes.put(uri.toString(), volume.getProgress());
                    refreshAdvancedTrackSummary();
                    status.setText("Audio layer level saved. The master Music volume slider also affects all added audio.");
                })
                .setNeutralButton("Remove track", (d, which) -> {
                    if (uri.equals(selectedSoundtrack)) selectedSoundtrack = null;
                    else extraAudioTracks.remove(uri);
                    audioTrackVolumes.remove(uri.toString());
                    refreshSoundtrackLabel(); refreshAdvancedTrackSummary();
                    status.setText("Audio layer removed from the timeline.");
                })
                .setNegativeButton("Cancel", null).create();
        dialog.show();
    }

    private void pickExtraAudio() {
        if (busy) { toast("Wait for the current task to finish first."); return; }
        int current = extraAudioTracks.size() + (selectedSoundtrack == null ? 0 : 1);
        if (current >= 4) { toast("This project supports up to four audio layers."); return; }
        recordEditorUndo();
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("audio/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_EXTRA_AUDIO);
    }

    private void pickExtraVideos() {
        if (busy) { toast("Wait for the current task to finish first."); return; }
        if (extraVideoClips.size() >= 8) { toast("This project supports up to eight added video clips."); return; }
        recordEditorUndo();
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("video/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_EXTRA_VIDEO);
    }

    private void pickSubtitles() {
        if (busy) { toast("Wait for the current task to finish first."); return; }
        recordEditorUndo();
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("text/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/plain", "application/x-subrip", "application/octet-stream"});
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_SUBTITLES);
    }

    private void refreshAdvancedTrackSummary() {
        if (advancedTrackSummary == null) return;
        int videoCount = (selectedVideo == null ? 0 : Math.max(1, keptSegments.isEmpty() ? 1 : keptSegments.size())) + extraVideoClips.size();
        int audioCount = extraAudioTracks.size() + (selectedSoundtrack == null ? 0 : 1);
        String filter = selectedText(filterSpinner, "Original");
        String aspect = selectedText(aspectSpinner, "Original");
        String speed = selectedText(exportSpeedSpinner, "1× Normal");
        String caption = selectedSrtUri == null ? (titleCaptionEdit != null && titleCaptionEdit.length() > 0 ? "Animated title" : "None") : queryName(selectedSrtUri);
        advancedTrackSummary.setText("VIDEO TRACK  ·  " + videoCount + " CLIP(S)\nAUDIO TRACKS  ·  " + audioCount + " LAYER(S)\nCAPTIONS  ·  " + caption + "\nLOOK  ·  " + filter + "  ·  " + aspect + "  ·  " + speed);
        refreshTimelineLaneViews();
        if (subtitleTrackLabel != null) subtitleTrackLabel.setText(selectedSrtUri == null ? "No subtitle file selected. You can still add a short animated title below." : "SRT  ·  " + queryName(selectedSrtUri));
        if (addAudioTracksButton != null) {
            boolean canAdd = audioCount < 4 && !busy;
            addAudioTracksButton.setEnabled(canAdd); addAudioTracksButton.setAlpha(canAdd ? 1f : .48f);
        }
        if (addVideoClipsButton != null) {
            boolean canAdd = extraVideoClips.size() < 8 && !busy;
            addVideoClipsButton.setEnabled(canAdd); addVideoClipsButton.setAlpha(canAdd ? 1f : .48f);
        }
    }

    private void refreshTimelineLaneViews() {
        if (timelineTracksLanes == null) return;
        timelineTracksLanes.removeAllViews();
        java.util.ArrayList<String> videoNames = new java.util.ArrayList<>();
        if (selectedVideo != null) {
            if (keptSegments.isEmpty()) videoNames.add("Source video · full selected range");
            else for (int i = 0; i < keptSegments.size(); i++) videoNames.add("Source cut " + (i + 1));
        }
        for (int i = 0; i < extraVideoClips.size(); i++) videoNames.add("Added clip " + (i + 1));
        addTimelineLane("VIDEO", videoNames, StudioUi.GREEN);
        int audioIndex = 1;
        if (selectedSoundtrack != null) addTimelineLane("AUDIO " + (audioIndex++), java.util.Collections.singletonList(queryName(selectedSoundtrack)), StudioUi.GOLD);
        for (Uri audio : extraAudioTracks) addTimelineLane("AUDIO " + (audioIndex++), java.util.Collections.singletonList(queryName(audio)), StudioUi.GOLD);
        if (audioIndex == 1) addTimelineLane("AUDIO", java.util.Collections.singletonList("No added music tracks"), StudioUi.MUTED);
        if (selectedSrtUri != null || (titleCaptionEdit != null && titleCaptionEdit.length() > 0)) {
            String label = selectedSrtUri == null ? "Animated title" : queryName(selectedSrtUri);
            addTimelineLane("TEXT", java.util.Collections.singletonList(label), StudioUi.GREEN);
        }
    }

    private void addTimelineLane(String name, java.util.List<String> clips, int accent) {
        LinearLayout lane = new LinearLayout(this);
        lane.setOrientation(LinearLayout.HORIZONTAL);
        lane.setGravity(Gravity.CENTER_VERTICAL);
        lane.setPadding(0, StudioUi.dp(this, 3), 0, StudioUi.dp(this, 3));
        TextView laneName = StudioUi.text(this, name, 9, accent, true);
        laneName.setGravity(Gravity.CENTER_VERTICAL);
        laneName.setMinWidth(StudioUi.dp(this, 61));
        lane.addView(laneName, new LinearLayout.LayoutParams(StudioUi.dp(this, 61), StudioUi.dp(this, 38)));
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        if (clips.isEmpty()) clips = java.util.Collections.singletonList("No video selected");
        for (String clip : clips) {
            TextView chip = StudioUi.text(this, clip, 10, StudioUi.TEXT, true);
            chip.setSingleLine(true); chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setPadding(StudioUi.dp(this, 10), 0, StudioUi.dp(this, 10), 0);
            chip.setBackground(StudioUi.shape(StudioUi.CARD_ALT, accent, 10, this));
            LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(-2, StudioUi.dp(this, 34));
            chipParams.rightMargin = StudioUi.dp(this, 6);
            chips.addView(chip, chipParams);
        }
        scroll.addView(chips);
        lane.addView(scroll, new LinearLayout.LayoutParams(0, StudioUi.dp(this, 38), 1f));
        timelineTracksLanes.addView(lane, new LinearLayout.LayoutParams(-1, -2));
    }

    private String selectedText(Spinner spinner, String fallback) {
        if (spinner == null || spinner.getSelectedItem() == null) return fallback;
        return spinner.getSelectedItem().toString();
    }

    private void recordEditorUndo() {
        if (restoringEditorState || busy || selectedVideo == null) return;
        undoHistory.addLast(captureEditorSnapshot());
        while (undoHistory.size() > 40) undoHistory.removeFirst();
        redoHistory.clear();
        refreshUndoRedoButtons();
    }

    private EditorSnapshot captureEditorSnapshot() {
        EditorSnapshot snapshot = new EditorSnapshot();
        snapshot.segments.addAll(keptSegments);
        snapshot.extraAudio.addAll(extraAudioTracks);
        snapshot.extraVideo.addAll(extraVideoClips);
        snapshot.audioVolumes.putAll(audioTrackVolumes);
        snapshot.soundtrack = selectedSoundtrack; snapshot.subtitles = selectedSrtUri;
        snapshot.startMs = parseSeconds(startSeconds, 0L);
        snapshot.endMs = parseSeconds(endSeconds, durationMs);
        snapshot.mute = muteAudio != null && muteAudio.isChecked();
        snapshot.title = titleCaptionEdit == null ? "" : titleCaptionEdit.getText().toString();
        snapshot.filter = selectedText(filterSpinner, "Original");
        snapshot.aspect = selectedText(aspectSpinner, "Original");
        snapshot.resolution = selectedText(resolutionSpinner, "720p");
        snapshot.quality = selectedText(qualitySpinner, "Balanced");
        snapshot.speed = selectedText(exportSpeedSpinner, "1× Normal");
        snapshot.transition = selectedText(transitionSpinner, "None");
        snapshot.musicVolume = musicVolumeSeek == null ? 72 : musicVolumeSeek.getProgress();
        snapshot.fadeInMs = audioFadeInSeek == null ? 0 : audioFadeInSeek.getProgress() * 250;
        snapshot.fadeOutMs = audioFadeOutSeek == null ? 0 : audioFadeOutSeek.getProgress() * 250;
        return snapshot;
    }

    private void undoEditorEdit() {
        if (undoHistory.isEmpty() || busy) return;
        redoHistory.addLast(captureEditorSnapshot());
        applyEditorSnapshot(undoHistory.removeLast());
        status.setText("Last editor change undone.");
    }

    private void redoEditorEdit() {
        if (redoHistory.isEmpty() || busy) return;
        undoHistory.addLast(captureEditorSnapshot());
        applyEditorSnapshot(redoHistory.removeLast());
        status.setText("Editor change restored.");
    }

    private void applyEditorSnapshot(EditorSnapshot snapshot) {
        restoringEditorState = true;
        keptSegments.clear(); keptSegments.addAll(snapshot.segments);
        extraAudioTracks.clear(); extraAudioTracks.addAll(snapshot.extraAudio);
        extraVideoClips.clear(); extraVideoClips.addAll(snapshot.extraVideo);
        audioTrackVolumes.clear(); audioTrackVolumes.putAll(snapshot.audioVolumes);
        selectedSoundtrack = snapshot.soundtrack; selectedSrtUri = snapshot.subtitles;
        if (startSeconds != null) startSeconds.setText(String.format(Locale.ROOT, "%.3f", snapshot.startMs / 1000d));
        if (endSeconds != null) endSeconds.setText(String.format(Locale.ROOT, "%.3f", snapshot.endMs / 1000d));
        if (muteAudio != null) muteAudio.setChecked(snapshot.mute);
        if (titleCaptionEdit != null) titleCaptionEdit.setText(snapshot.title);
        selectSpinner(filterSpinner, snapshot.filter); selectSpinner(aspectSpinner, snapshot.aspect);
        selectSpinner(resolutionSpinner, snapshot.resolution); selectSpinner(qualitySpinner, snapshot.quality);
        selectSpinner(exportSpeedSpinner, snapshot.speed); selectSpinner(transitionSpinner, snapshot.transition);
        if (musicVolumeSeek != null) musicVolumeSeek.setProgress(snapshot.musicVolume);
        if (audioFadeInSeek != null) audioFadeInSeek.setProgress(Math.min(20, snapshot.fadeInMs / 250));
        if (audioFadeOutSeek != null) audioFadeOutSeek.setProgress(Math.min(20, snapshot.fadeOutMs / 250));
        restoringEditorState = false;
        refreshSoundtrackLabel(); refreshCutList(); refreshAdvancedTrackSummary(); refreshUndoRedoButtons();
    }

    private void selectSpinner(Spinner spinner, String value) {
        if (spinner == null || spinner.getAdapter() == null) return;
        for (int i = 0; i < spinner.getAdapter().getCount(); i++) {
            if (value.equals(spinner.getAdapter().getItem(i).toString())) { spinner.setSelection(i); return; }
        }
    }

    private void refreshUndoRedoButtons() {
        if (undoEditsButton != null) {
            boolean enabled = !busy && !undoHistory.isEmpty();
            undoEditsButton.setEnabled(enabled); undoEditsButton.setAlpha(enabled ? 1f : .48f);
        }
        if (redoEditsButton != null) {
            boolean enabled = !busy && !redoHistory.isEmpty();
            redoEditsButton.setEnabled(enabled); redoEditsButton.setAlpha(enabled ? 1f : .48f);
        }
    }

    private void addPersistableReadPermission(Uri uri, Intent data) {
        if (uri == null || data == null) return;
        try { getContentResolver().takePersistableUriPermission(uri, data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION); }
        catch (Exception ignored) { }
    }

    private java.util.ArrayList<Uri> getPickedUris(Intent data) {
        java.util.ArrayList<Uri> uris = new java.util.ArrayList<>();
        if (data.getClipData() != null) {
            android.content.ClipData clips = data.getClipData();
            for (int i = 0; i < clips.getItemCount(); i++) {
                Uri uri = clips.getItemAt(i).getUri(); if (uri != null && !uris.contains(uri)) uris.add(uri);
            }
        }
        if (data.getData() != null && !uris.contains(data.getData())) uris.add(data.getData());
        return uris;
    }

    private String readTextDocument(Uri uri, int maxBytes) throws Exception {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IllegalArgumentException("The subtitle file could not be opened.");
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192]; int read;
            while ((read = in.read(buffer)) != -1) {
                if (out.size() + read > maxBytes) throw new IllegalArgumentException("Subtitle files must be 1 MB or smaller.");
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        }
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
        if (busy) { toast("Wait for the current task to finish first."); return; }
        recordEditorUndo();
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
            root.put("projectVersion", 2);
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
            org.json.JSONArray audioLayers = new org.json.JSONArray();
            for (Uri audio : extraAudioTracks) audioLayers.put(audio.toString());
            org.json.JSONArray videoLayers = new org.json.JSONArray();
            for (Uri video : extraVideoClips) videoLayers.put(video.toString());
            root.put("extraAudioUris", audioLayers);
            root.put("extraVideoUris", videoLayers);
            org.json.JSONObject audioVolumes = new org.json.JSONObject();
            for (java.util.Map.Entry<String, Integer> entry : audioTrackVolumes.entrySet()) {
                audioVolumes.put(entry.getKey(), Math.max(0, Math.min(100, entry.getValue())));
            }
            root.put("audioTrackVolumes", audioVolumes);
            root.put("subtitlesUri", selectedSrtUri == null ? org.json.JSONObject.NULL : selectedSrtUri.toString());
            root.put("titleText", titleCaptionEdit == null ? "" : titleCaptionEdit.getText().toString());
            root.put("filter", selectedText(filterSpinner, "Original"));
            root.put("aspect", selectedText(aspectSpinner, "Original"));
            root.put("resolution", selectedText(resolutionSpinner, "720p"));
            root.put("quality", selectedText(qualitySpinner, "Balanced"));
            root.put("speed", selectedText(exportSpeedSpinner, "1× Normal"));
            root.put("transition", selectedText(transitionSpinner, "None"));
            root.put("musicVolume", musicVolumeSeek == null ? 72 : musicVolumeSeek.getProgress());
            root.put("fadeInMs", audioFadeInSeek == null ? 0 : audioFadeInSeek.getProgress() * 250);
            root.put("fadeOutMs", audioFadeOutSeek == null ? 0 : audioFadeOutSeek.getProgress() * 250);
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
                int projectVersion = root.optInt("projectVersion", -1);
                if (!"shorts-browser-video-project".equals(root.optString("format")) || projectVersion < 1 || projectVersion > 2)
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
                org.json.JSONArray audioLayers = root.optJSONArray("extraAudioUris");
                if (audioLayers != null) {
                    if (audioLayers.length() > 4) throw new IllegalArgumentException("This project has too many audio layers.");
                    for (int i = 0; i < audioLayers.length(); i++) draft.extraAudioUris.add(audioLayers.getString(i));
                }
                org.json.JSONArray videoLayers = root.optJSONArray("extraVideoUris");
                if (videoLayers != null) {
                    if (videoLayers.length() > 8) throw new IllegalArgumentException("This project has too many extra video clips.");
                    for (int i = 0; i < videoLayers.length(); i++) draft.extraVideoUris.add(videoLayers.getString(i));
                }
                org.json.JSONObject audioVolumes = root.optJSONObject("audioTrackVolumes");
                if (audioVolumes != null) {
                    java.util.Iterator<String> keys = audioVolumes.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        draft.audioVolumes.put(key, Math.max(0, Math.min(100, audioVolumes.optInt(key, 100))));
                    }
                }
                draft.subtitlesUri = root.isNull("subtitlesUri") ? null : root.optString("subtitlesUri", null);
                draft.titleText = root.optString("titleText", "");
                draft.filter = root.optString("filter", "Original");
                draft.aspect = root.optString("aspect", "Original");
                draft.resolution = root.optString("resolution", "720p");
                draft.quality = root.optString("quality", "Balanced");
                draft.speed = root.optString("speed", "1× Normal");
                draft.transition = root.optString("transition", "None");
                draft.musicVolume = Math.max(0, Math.min(100, root.optInt("musicVolume", 72)));
                draft.fadeInMs = Math.max(0, Math.min(5000, root.optInt("fadeInMs", 0)));
                draft.fadeOutMs = Math.max(0, Math.min(5000, root.optInt("fadeOutMs", 0)));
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
            recordEditorUndo();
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
        recordEditorUndo();
        keptSegments.add(new ClipSegment(start, end));
        refreshCutList();
        status.setText("Segment " + keptSegments.size() + " added. Adjust IN/OUT to queue another part, or export the segments in this order.");
    }

    private void undoKeptSegment() {
        if (keptSegments.isEmpty()) return;
        recordEditorUndo();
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
                    recordEditorUndo();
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
        if (trimTrack != null) trimTrack.invalidate();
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
        setEditorBusy(true);
        if (saveProjectButton != null) { saveProjectButton.setEnabled(false); saveProjectButton.setAlpha(.48f); }
        selectedVideo = null;
        durationMs = 0;
        if (pendingDraft == null) {
            selectedSoundtrack = null; selectedSrtUri = null;
            extraAudioTracks.clear(); extraVideoClips.clear(); audioTrackVolumes.clear();
            undoHistory.clear(); redoHistory.clear();
            refreshSoundtrackLabel(); refreshAdvancedTrackSummary(); refreshUndoRedoButtons();
        }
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
                setEditorBusy(false);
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
                    extraAudioTracks.clear();
                    for (String value : draft.extraAudioUris) try { extraAudioTracks.add(Uri.parse(value)); } catch (Exception ignored) { }
                    audioTrackVolumes.clear(); audioTrackVolumes.putAll(draft.audioVolumes);
                    if (selectedSoundtrack != null && !audioTrackVolumes.containsKey(selectedSoundtrack.toString())) audioTrackVolumes.put(selectedSoundtrack.toString(), 100);
                    for (Uri audio : extraAudioTracks) if (!audioTrackVolumes.containsKey(audio.toString())) audioTrackVolumes.put(audio.toString(), 100);
                    extraVideoClips.clear();
                    for (String value : draft.extraVideoUris) try { extraVideoClips.add(Uri.parse(value)); } catch (Exception ignored) { }
                    try { selectedSrtUri = draft.subtitlesUri == null ? null : Uri.parse(draft.subtitlesUri); } catch (Exception ignored) { selectedSrtUri = null; }
                    muteAudio.setChecked(draft.muteOriginalAudio);
                    titleCaptionEdit.setText(draft.titleText == null ? "" : draft.titleText);
                    selectSpinner(filterSpinner, draft.filter); selectSpinner(aspectSpinner, draft.aspect);
                    selectSpinner(resolutionSpinner, draft.resolution); selectSpinner(qualitySpinner, draft.quality);
                    selectSpinner(exportSpeedSpinner, draft.speed); selectSpinner(transitionSpinner, draft.transition);
                    musicVolumeSeek.setProgress(draft.musicVolume);
                    audioFadeInSeek.setProgress(Math.min(20, draft.fadeInMs / 250));
                    audioFadeOutSeek.setProgress(Math.min(20, draft.fadeOutMs / 250));
                    refreshSoundtrackLabel(); refreshAdvancedTrackSummary();
                    status.setText("Project draft restored with its edit tracks, captions and export settings. Check source files before exporting.");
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

    private final class TrimTrack extends View implements android.text.TextWatcher {
        private final android.graphics.Paint ink = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int edge = StudioUi.dp(VideoStudioActivity.this, 16);
        private boolean draggingStart;
        private long leftMs, rightMs;

        TrimTrack() {
            super(VideoStudioActivity.this);
            setContentDescription("Trim selection. Use the IN and OUT buttons or time fields for precise trimming.");
        }

        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
        @Override public void afterTextChanged(android.text.Editable s) {
            if (durationMs <= 0) { invalidate(); return; }
            leftMs = Math.min(durationMs, parseSeconds(startSeconds, 0));
            rightMs = Math.min(durationMs, parseSeconds(endSeconds, durationMs));
            updateRangeLabel(parseSeconds(startSeconds, 0), parseSeconds(endSeconds, durationMs));
            invalidate();
        }

        private float x(long ms) {
            return edge + (getWidth() - 2f * edge) * ms / Math.max(1L, durationMs);
        }

        @Override protected void onDraw(android.graphics.Canvas c) {
            float h = getHeight();
            ink.setColor(StudioUi.STROKE);
            c.drawRoundRect(edge, h*.15f, getWidth()-edge, h*.68f, 8, 8, ink);
            if (durationMs <= 0) return;
            float a = x(leftMs), b = x(rightMs);
            ink.setColor(0x665f91ba);
            if (a < b) c.drawRect(a, h*.15f, b, h*.68f, ink);
            ink.setColor(StudioUi.GREEN);
            for (ClipSegment cut : keptSegments) c.drawRoundRect(x(cut.startMs), h*.78f, x(cut.endMs), h*.92f, 4, 4, ink);
            ink.setColor(StudioUi.GOLD);
            c.drawRoundRect(a-edge*.65f, 0, a, h*.75f, 6, 6, ink);
            c.drawRoundRect(b, 0, b+edge*.65f, h*.75f, 6, 6, ink);
            ink.setColor(StudioUi.TEXT);
            float cursor = x(durationMs * timelineSeek.getProgress() / 1000L);
            c.drawRect(cursor-2, 0, cursor+2, h, ink);
        }

        @Override public boolean onTouchEvent(android.view.MotionEvent event) {
            if (busy || !timelineSeek.isEnabled() || durationMs <= 0 || getWidth() <= edge*2) return false;
            int action = event.getActionMasked();
            if (action == android.view.MotionEvent.ACTION_DOWN) {
                draggingStart = event.getX() < (x(leftMs) + x(rightMs)) / 2;
                getParent().requestDisallowInterceptTouchEvent(true);
                recordEditorUndo();
            }
            if (action == android.view.MotionEvent.ACTION_CANCEL) return true;
            long at = Math.round(durationMs * (double)(event.getX()-edge) / (getWidth()-2*edge));
            long gap = Math.min(100, durationMs);
            long bound = draggingStart ? Math.max(0, Math.min(at, rightMs-gap))
                    : Math.min(durationMs, Math.max(at, leftMs+gap));
            (draggingStart ? startSeconds : endSeconds).setText(String.format(Locale.ROOT, "%.3f", bound / 1000d));
            if (action == android.view.MotionEvent.ACTION_UP) {
                videoView.seekTo((int) Math.min(Integer.MAX_VALUE, bound));
                timelineSeek.setProgress((int)(bound * 1000 / durationMs));
                performClick();
            }
            return true;
        }

        @Override public boolean performClick() { super.performClick(); return true; }
    }

    private void setMarker(boolean start) {
        if (selectedVideo == null || durationMs <= 0) return;
        recordEditorUndo();
        long position = Math.max(0L, Math.min(durationMs, videoView.getCurrentPosition()));
        EditText target = start ? startSeconds : endSeconds;
        target.setText(String.format(Locale.ROOT, "%.2f", position / 1000d));
        long a = parseSeconds(startSeconds, 0L), b = parseSeconds(endSeconds, durationMs);
        updateRangeLabel(a, b);
        status.setText((start ? "IN point" : "OUT point") + " set at " + timePrecise(position) + ". Check the selected range before exporting.");
    }

    private long parseSeconds(EditText field, long fallbackMs) {
        try {
            double seconds = Double.parseDouble(field.getText().toString().trim());
            if (Double.isNaN(seconds) || Double.isInfinite(seconds)) return fallbackMs;
            if (seconds < 0d || seconds > MAX_CLIP_MS / 1000d * 24d) return fallbackMs;
            return Math.round(seconds * 1000d);
        } catch (Exception ignored) { return fallbackMs; }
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
        if (extraVideoClips.size() > 8 || extraAudioTracks.size() + (selectedSoundtrack == null ? 0 : 1) > 4) {
            toast("This project exceeds the supported track limits."); return;
        }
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
                toast("The source segments exceed the 30-minute export limit. Shorten the cut list."); return;
            }
        }
        pendingMute = muteAudio.isChecked();
        pendingSegments = segments;
        pendingSoundtrack = selectedSoundtrack;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("video/mp4");
        intent.putExtra(Intent.EXTRA_TITLE, "shorts-edited.mp4");
        try { startActivityForResult(intent, SAVE_VIDEO); }
        catch (Exception e) { toast("Android's save picker is unavailable."); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (request == PICK_VIDEO) {
            if (uri == null) return;
            addPersistableReadPermission(uri, data);
            loadVideo(uri);
        } else if (request == PICK_SOUNDTRACK) {
            if (uri == null) return;
            addPersistableReadPermission(uri, data);
            selectedSoundtrack = uri;
            if (!audioTrackVolumes.containsKey(uri.toString())) audioTrackVolumes.put(uri.toString(), 100);
            refreshSoundtrackLabel(); refreshAdvancedTrackSummary();
            status.setText("Soundtrack selected. It will mix with source audio unless you enable mute original audio.");
        } else if (request == PICK_EXTRA_AUDIO) {
            int allowed = Math.max(0, 4 - extraAudioTracks.size() - (selectedSoundtrack == null ? 0 : 1));
            java.util.ArrayList<Uri> picked = getPickedUris(data);
            int added = 0;
            for (Uri audio : picked) {
                if (allowed <= 0) break;
                if (!extraAudioTracks.contains(audio) && !audio.equals(selectedSoundtrack)) {
                    addPersistableReadPermission(audio, data);
                    extraAudioTracks.add(audio);
                    if (!audioTrackVolumes.containsKey(audio.toString())) audioTrackVolumes.put(audio.toString(), 100);
                    allowed--; added++;
                }
            }
            refreshAdvancedTrackSummary();
            status.setText(added > 0 ? (added + " audio layer(s) added to the timeline.") : "No additional audio layers were added. Maximum: four audio layers.");
        } else if (request == PICK_EXTRA_VIDEO) {
            int allowed = Math.max(0, 8 - extraVideoClips.size());
            java.util.ArrayList<Uri> picked = getPickedUris(data);
            int added = 0;
            for (Uri video : picked) {
                if (allowed <= 0) break;
                if (!extraVideoClips.contains(video) && !video.equals(selectedVideo)) {
                    addPersistableReadPermission(video, data);
                    extraVideoClips.add(video); allowed--; added++;
                }
            }
            refreshAdvancedTrackSummary();
            status.setText(added > 0 ? (added + " video clip(s) added after the source segments.") : "No additional clips were added. Maximum: eight extra clips.");
        } else if (request == PICK_SUBTITLES) {
            if (uri == null) return;
            addPersistableReadPermission(uri, data);
            selectedSrtUri = uri;
            refreshAdvancedTrackSummary();
            status.setText("Subtitles selected. SRT timings are read against the rendered timeline from 00:00.");
        } else if (request == SAVE_VIDEO) {
            if (uri == null) return;
            exportVideo(uri, pendingSegments, pendingMute, pendingSoundtrack);
        } else if (request == SAVE_PROJECT) {
            if (uri != null) writeProject(uri);
        } else if (request == PICK_PROJECT) {
            if (uri != null) loadProject(uri, data);
        }
    }

    private void exportVideo(Uri destination, java.util.ArrayList<ClipSegment> segments, boolean mute, Uri soundtrack) {
        final Uri sourceVideo = selectedVideo;
        if (sourceVideo == null) { status.setText("Choose a readable video before exporting."); return; }
        final File temp = new File(getCacheDir(), "shorts_video_render_" + System.currentTimeMillis() + ".mp4");
        final AdvancedVideoExportEngine.Config config = new AdvancedVideoExportEngine.Config();
        config.sourceVideo = sourceVideo;
        for (ClipSegment segment : segments) config.segments.add(new AdvancedVideoExportEngine.Segment(segment.startMs, segment.endMs));
        config.extraVideoClips.addAll(extraVideoClips);
        config.soundtrack = soundtrack;
        config.soundtrackVolumePercent = soundtrack == null ? 100 : audioVolume(soundtrack);
        config.extraAudioTracks.addAll(extraAudioTracks);
        for (Uri audio : extraAudioTracks) config.extraAudioTrackVolumes.add(audioVolume(audio));
        config.muteOriginalAudio = mute;
        config.musicVolume = musicVolumeSeek == null ? .72f : Math.max(0f, Math.min(1f, musicVolumeSeek.getProgress() / 100f));
        config.fadeInMs = audioFadeInSeek == null ? 0 : audioFadeInSeek.getProgress() * 250;
        config.fadeOutMs = audioFadeOutSeek == null ? 0 : audioFadeOutSeek.getProgress() * 250;
        config.filter = selectedText(filterSpinner, "Original");
        config.aspect = selectedText(aspectSpinner, "Original");
        config.resolutionShortSide = selectedText(resolutionSpinner, "720p").startsWith("480") ? 480
                : (selectedText(resolutionSpinner, "720p").startsWith("1080") ? 1080 : 720);
        config.videoSpeed = parseExportSpeed(selectedText(exportSpeedSpinner, "1× Normal"));
        config.fadeThroughBlack = "Fade through black".equals(selectedText(transitionSpinner, "None"));
        config.titleText = titleCaptionEdit == null ? "" : titleCaptionEdit.getText().toString().trim();
        int baseBitrate = config.resolutionShortSide <= 480 ? 1_300_000
                : (config.resolutionShortSide >= 1080 ? 8_000_000 : 4_000_000);
        String quality = selectedText(qualitySpinner, "Balanced");
        float qualityFactor = "Smaller file".equals(quality) ? .68f : ("High quality".equals(quality) ? 1.32f : 1f);
        config.bitrate = Math.max(500_000, Math.min(18_000_000, Math.round(baseBitrate * qualityFactor)));
        long sourceLength = 0L;
        for (ClipSegment segment : segments) sourceLength += Math.round(segment.lengthMs() / config.videoSpeed);
        config.totalTimelineDurationMs = sourceLength;

        exportCancelled = false;
        lastExportProgress = -1;
        busy = true;
        uiHandler.removeCallbacks(rangeStopper);
        uiHandler.removeCallbacks(playbackTicker);
        if (videoView != null && videoView.isPlaying()) videoView.pause();
        if (playPauseButton != null) playPauseButton.setText("Play preview");
        setEditorBusy(true);
        showExportProgress();
        status.setText("Preparing video, audio, captions and render settings…");
        refreshAdvancedTrackSummary();

        final Uri subtitleDocument = selectedSrtUri;
        worker.execute(() -> {
            String error = null;
            String subtitleText = null;
            try {
                reportExportProgress("Reading media tracks…", 2);
                long projectedDurationMs = config.totalTimelineDurationMs;
                for (Uri clip : config.extraVideoClips) {
                    if (exportCancelled) throw new IllegalStateException("Export cancelled.");
                    long clipDuration = AdvancedVideoExportEngine.clipDurationMs(this, clip);
                    config.extraVideoClipDurationsMs.add(clipDuration);
                    projectedDurationMs += Math.round(clipDuration / config.videoSpeed);
                    if (projectedDurationMs > MAX_CLIP_MS) {
                        throw new IllegalArgumentException("The complete timeline exceeds the 30-minute export limit. Remove clips or increase playback speed.");
                    }
                }
                if (projectedDurationMs > MAX_CLIP_MS) {
                    throw new IllegalArgumentException("The complete timeline exceeds the 30-minute export limit.");
                }
                if (subtitleDocument != null) subtitleText = readTextDocument(subtitleDocument, 1024 * 1024);
                if (exportCancelled) throw new IllegalStateException("Export cancelled.");
            } catch (Exception e) {
                error = e.getMessage() == null ? "Could not prepare the selected media." : e.getMessage();
            }
            final String issue = error;
            final String stableSubtitles = subtitleText;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) { temp.delete(); return; }
                if (issue != null || exportCancelled) {
                    finishAdvancedExport(temp, destination, issue == null ? "Export cancelled." : issue, exportCancelled);
                    return;
                }
                try {
                    config.captions = AdvancedVideoExportEngine.parseSrt(stableSubtitles);
                    androidx.media3.transformer.Composition composition = AdvancedVideoExportEngine.buildComposition(this, config);
                    activeTransformer = AdvancedVideoExportEngine.createTransformer(this, config.bitrate,
                            new androidx.media3.transformer.Transformer.Listener() {
                                @Override public void onCompleted(androidx.media3.transformer.Composition completedComposition,
                                                                  androidx.media3.transformer.ExportResult exportResult) {
                                    activeTransformer = null;
                                    uiHandler.removeCallbacks(transformerProgressTicker);
                                    if (exportCancelled) {
                                        finishAdvancedExport(temp, destination, "Export cancelled.", true);
                                    } else {
                                        copyAdvancedExport(temp, destination);
                                    }
                                }

                                @Override public void onError(androidx.media3.transformer.Composition failedComposition,
                                                              androidx.media3.transformer.ExportResult exportResult,
                                                              androidx.media3.transformer.ExportException exception) {
                                    activeTransformer = null;
                                    uiHandler.removeCallbacks(transformerProgressTicker);
                                    String message = exception == null || exception.getMessage() == null
                                            ? "The phone could not render this combination of media/effects." : exception.getMessage();
                                    finishAdvancedExport(temp, destination, message, exportCancelled);
                                }
                            });
                    activeTransformer.start(composition, temp.getAbsolutePath());
                    uiHandler.removeCallbacks(transformerProgressTicker);
                    uiHandler.post(transformerProgressTicker);
                    status.setText("Rendering your timeline. You can cancel safely; the original files stay unchanged.");
                } catch (Exception e) {
                    String message = e.getMessage() == null ? "Could not start the video renderer." : e.getMessage();
                    finishAdvancedExport(temp, destination, message, false);
                }
            });
        });
    }

    private float parseExportSpeed(String value) {
        if (value != null && value.startsWith("0.5")) return .5f;
        if (value != null && value.startsWith("0.75")) return .75f;
        if (value != null && value.startsWith("1.5")) return 1.5f;
        if (value != null && value.startsWith("2")) return 2f;
        return 1f;
    }

    private void copyAdvancedExport(File temp, Uri destination) {
        if (isFinishing() || isDestroyed() || exportCancelled) {
            finishAdvancedExport(temp, destination, "Export cancelled.", true);
            return;
        }
        try { worker.execute(() -> {
            String error = null;
            try {
                if (exportCancelled) throw new IllegalStateException("Export cancelled.");
                if (!temp.isFile() || temp.length() < 1024) throw new IllegalArgumentException("The renderer did not produce a valid MP4 file.");
                long totalBytes = Math.max(1L, temp.length());
                long copiedBytes = 0L;
                reportExportProgress("Saving rendered MP4…", 92);
                try (FileInputStream in = new FileInputStream(temp);
                     OutputStream out = getContentResolver().openOutputStream(destination, "w")) {
                    if (out == null) throw new IllegalStateException("The selected save destination is not writable.");
                    byte[] buffer = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buffer)) != -1) {
                        if (exportCancelled) throw new IllegalStateException("Export cancelled.");
                        out.write(buffer, 0, n);
                        copiedBytes += n;
                        int progress = 92 + (int) Math.min(7L, copiedBytes * 7L / totalBytes);
                        reportExportProgress("Saving rendered MP4… " + Math.min(99, progress) + "%", progress);
                    }
                    out.flush();
                }
                if (exportCancelled) throw new IllegalStateException("Export cancelled.");
                reportExportProgress("Finalising saved video…", 100);
            } catch (Exception e) {
                error = e.getMessage() == null ? "Could not save the rendered video." : e.getMessage();
                try { getContentResolver().delete(destination, null, null); } catch (Exception ignored) { }
            } finally { if (temp.exists()) temp.delete(); }
            final String issue = error;
            runOnUiThread(() -> finishAdvancedExport(temp, destination, issue, exportCancelled));
        }); } catch (java.util.concurrent.RejectedExecutionException stopped) {
            finishAdvancedExport(temp, destination, "Export cancelled because the editor was closed.", true);
        }
    }

    private void finishAdvancedExport(File temp, Uri destination, String error, boolean cancelled) {
        uiHandler.removeCallbacks(transformerProgressTicker);
        if (temp != null && temp.exists()) temp.delete();
        if (error != null || cancelled) {
            try { getContentResolver().delete(destination, null, null); } catch (Exception ignored) { }
        }
        if (isFinishing() || isDestroyed()) return;
        activeTransformer = null;
        dismissExportProgress();
        busy = false;
        setEditorBusy(false);
        refreshCutList(); refreshAdvancedTrackSummary(); refreshUndoRedoButtons();
        if (error == null && !cancelled) {
            lastExportedUri = destination;
            if (exportActionsRow != null) exportActionsRow.setVisibility(View.VISIBLE);
            openExportButton.setEnabled(true); openExportButton.setAlpha(1f);
            shareExportButton.setEnabled(true); shareExportButton.setAlpha(1f);
            status.setText("Advanced export completed. The selected clips, effects, captions, audio mix and output settings were rendered into a new MP4.");
            toast("Edited video saved.");
        } else if (cancelled || exportCancelled) {
            status.setText("Export cancelled. No incomplete MP4 was kept.");
            toast("Export cancelled.");
        } else {
            status.setText("Export failed: " + error);
            toast(error);
        }
        exportCancelled = false;
        lastExportProgress = -1;
        if (videoView != null && selectedVideo != null) uiHandler.post(playbackTicker);
    }

    private void showExportProgress() {
        ProgressDialog dialog = new ProgressDialog(this);
        dialog.setTitle("Exporting video");
        dialog.setMessage("Preparing video…");
        dialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        dialog.setMax(100);
        dialog.setProgress(0);
        dialog.setCancelable(false);
        dialog.setButton(ProgressDialog.BUTTON_NEGATIVE, "Cancel", (d, which) -> { });
        dialog.show();
        dialog.getButton(ProgressDialog.BUTTON_NEGATIVE).setOnClickListener(v -> {
            if (!exportCancelled) {
                exportCancelled = true;
                uiHandler.removeCallbacks(transformerProgressTicker);
                androidx.media3.transformer.Transformer transformer = activeTransformer;
                if (transformer != null) {
                    try { transformer.cancel(); } catch (RuntimeException ignored) { }
                }
                dialog.setMessage("Cancelling safely…");
                dialog.getButton(ProgressDialog.BUTTON_NEGATIVE).setEnabled(false);
                status.setText("Cancellation requested. Finishing the current media operation safely…");
            }
        });
        exportProgressDialog = dialog;
    }

    private void reportExportProgress(String message, int progress) {
        int safe = Math.max(0, Math.min(100, progress));
        if (safe < 100 && safe <= lastExportProgress) return;
        lastExportProgress = safe;
        runOnUiThread(() -> {
            if (exportProgressDialog != null && exportProgressDialog.isShowing()) {
                exportProgressDialog.setMessage(message);
                exportProgressDialog.setProgress(safe);
            }
        });
    }

    private void dismissExportProgress() {
        if (exportProgressDialog != null) {
            try { if (exportProgressDialog.isShowing()) exportProgressDialog.dismiss(); }
            catch (RuntimeException ignored) { }
            exportProgressDialog = null;
        }
    }

    private void setEditorBusy(boolean locked) {
        boolean ready = !locked && selectedVideo != null && durationMs > 0;
        if (exportButton != null) { exportButton.setEnabled(ready); exportButton.setAlpha(ready ? 1f : .48f); }
        if (startSeconds != null) { startSeconds.setEnabled(ready); startSeconds.setAlpha(ready ? 1f : .5f); }
        if (endSeconds != null) { endSeconds.setEnabled(ready); endSeconds.setAlpha(ready ? 1f : .5f); }
        if (muteAudio != null) { muteAudio.setEnabled(ready); muteAudio.setAlpha(ready ? 1f : .5f); }
        if (timelineSeek != null) { timelineSeek.setEnabled(ready); timelineSeek.setAlpha(ready ? 1f : .5f); }
        if (markStartButton != null) { markStartButton.setEnabled(ready); markStartButton.setAlpha(ready ? 1f : .48f); }
        if (markEndButton != null) { markEndButton.setEnabled(ready); markEndButton.setAlpha(ready ? 1f : .48f); }
        if (addSegmentButton != null) { addSegmentButton.setEnabled(ready); addSegmentButton.setAlpha(ready ? 1f : .48f); }
        if (cutOutRangeButton != null) { cutOutRangeButton.setEnabled(ready); cutOutRangeButton.setAlpha(ready ? 1f : .48f); }
        boolean canUndo = ready && !keptSegments.isEmpty();
        if (undoSegmentButton != null) { undoSegmentButton.setEnabled(canUndo); undoSegmentButton.setAlpha(canUndo ? 1f : .48f); }
        if (pickSoundtrackButton != null) { pickSoundtrackButton.setEnabled(!locked); pickSoundtrackButton.setAlpha(locked ? .48f : 1f); }
        if (clearSoundtrackButton != null) {
            boolean canClear = !locked && selectedSoundtrack != null;
            clearSoundtrackButton.setEnabled(canClear); clearSoundtrackButton.setAlpha(canClear ? 1f : .48f);
        }
        if (saveProjectButton != null) { saveProjectButton.setEnabled(ready); saveProjectButton.setAlpha(ready ? 1f : .48f); }
        if (loadProjectButton != null) { loadProjectButton.setEnabled(!locked); loadProjectButton.setAlpha(locked ? .48f : 1f); }
        if (playPauseButton != null) { playPauseButton.setEnabled(ready && activePlayer != null && !locked); playPauseButton.setAlpha(ready && activePlayer != null && !locked ? 1f : .48f); }
        if (rangePreviewButton != null) { rangePreviewButton.setEnabled(ready); rangePreviewButton.setAlpha(ready ? 1f : .48f); }
        for (android.widget.Button button : speedOptionButtons) { button.setEnabled(ready); button.setAlpha(ready ? 1f : .48f); }
        if (cutListLabel != null) cutListLabel.setEnabled(!locked && !keptSegments.isEmpty());
        for (View control : new View[]{filterSpinner, aspectSpinner, resolutionSpinner, qualitySpinner,
                exportSpeedSpinner, transitionSpinner, musicVolumeSeek, audioFadeInSeek, audioFadeOutSeek,
                titleCaptionEdit, pickSubtitlesButton, addAudioTracksButton, addVideoClipsButton}) {
            if (control != null) control.setEnabled(!locked && selectedVideo != null);
        }
        if (undoEditsButton != null) undoEditsButton.setEnabled(!locked && !undoHistory.isEmpty());
        if (redoEditsButton != null) redoEditsButton.setEnabled(!locked && !redoHistory.isEmpty());
        refreshAdvancedTrackSummary();
        refreshUndoRedoButtons();
    }

    private void openLastExport() {
        if (lastExportedUri == null) { toast("Export a video first."); return; }
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(lastExportedUri, "video/mp4");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(Intent.createChooser(intent, "Open edited video")); }
        catch (Exception ex) { toast("No compatible video player is available."); }
    }

    private void shareLastExport() {
        if (lastExportedUri == null) { toast("Export a video first."); return; }
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("video/mp4");
        intent.putExtra(Intent.EXTRA_STREAM, lastExportedUri);
        intent.setClipData(android.content.ClipData.newUri(getContentResolver(), "Edited video", lastExportedUri));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(Intent.createChooser(intent, "Share edited video")); }
        catch (Exception ex) { toast("No compatible sharing app is available."); }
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
        uiHandler.removeCallbacks(transformerProgressTicker);
        if (activeTransformer != null) { try { activeTransformer.cancel(); } catch (RuntimeException ignored) { } activeTransformer = null; }
        dismissExportProgress();
        worker.shutdownNow();
        if (videoView != null) { try { videoView.stopPlayback(); } catch (Exception ignored) { } }
        super.onDestroy();
    }
}
