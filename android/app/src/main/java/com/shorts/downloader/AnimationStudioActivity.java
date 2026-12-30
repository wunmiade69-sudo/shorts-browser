package com.shorts.downloader;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Choreographer;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** Offline-first native editor for drawing clips, transform keyframes and simple character parts. */
public final class AnimationStudioActivity extends EdgeToEdgeActivity implements Choreographer.FrameCallback {
    private static final int REQUEST_IMAGE = 4101;
    private static final int REQUEST_AUDIO = 4102;
    private static final int REQUEST_EXPORT_MP4 = 4103;
    private static final int REQUEST_EXPORT_GIF = 4104;
    private static final int REQUEST_EXPORT_PACKAGE = 4105;
    private static final int REQUEST_IMPORT_PACKAGE = 4106;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean exportCancelled = new AtomicBoolean(false);
    private final AnimationRenderer renderer = new AnimationRenderer();
    private AnimationProjectStore store;
    private final Map<String, MediaPlayer> audioPlayers = new HashMap<>();
    private final Map<String, MediaPlayer> preparingPlayers = new HashMap<>();
    private final ArrayDeque<EditCommand> undo = new ArrayDeque<>();
    private final ArrayDeque<EditCommand> redo = new ArrayDeque<>();

    private AnimationProject project;
    private AnimationProject.Layer activeLayer;
    private AnimationProject.AnimObject selectedObject;
    private AnimationPreviewView preview;
    private SeekBar timeline;
    private TextView status;
    private TextView modeButton;
    private TextView selectedLabel;
    private TextView timeReadout;
    private TextView playbackControl;
    private boolean focusCanvas;
    private TextView autoKeyButton;
    private LinearLayout autoKeyRow;
    private LinearLayout objectActionsBar;
    private HorizontalScrollView keyframeScroll;
    private LinearLayout keyframeStrip;
    private boolean autoKey = true;
    private final Runnable autosaveTask = () -> saveProject(false);
    private boolean advancedMode;
    private boolean drawMode;
    private boolean eraserMode;
    private boolean onionSkin;
    private int brushColor = Color.WHITE;
    private float brushWidth = 6f;
    private boolean playing;
    private boolean saving;
    private long currentTimeMs;
    private long playbackStartUptime;
    private long playbackStartTimeMs;
    private AnimationProject.Stroke liveStroke;
    private AnimationProject.DrawingFrame liveFrame;
    private Bitmap currentPickedBitmap;
    private ProgressDialog exportDialog;
    private Thread exportThread;
    private boolean exportInProgress;
    private final Paint gesturePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        // Activity Context is not attached during field initialization. Create the store
        // only after super.onCreate(), then retain the application Context for persistence.
        store = new AnimationProjectStore(getApplicationContext());
        getWindow().setStatusBarColor(StudioUi.BG);
        getWindow().setNavigationBarColor(StudioUi.BG);
        String projectId = getIntent().getStringExtra("project_id");
        if (projectId != null) {
            try { project = store.load(projectId); activeLayer = project.firstLayer(); showEditor(); return; }
            catch (Exception ex) { toast("Could not open that animation project. A new project can still be created."); }
        }
        showHome();
    }

    private void showHome() {
        focusCanvas = false;
        stopPlayback();
        LinearLayout content = StudioUi.root(this);
        StudioUi.add(content, StudioUi.compactHeader(this, "Animation Studio", this::finish,
                () -> showInfo("Animation Studio", "Create frame-by-frame cartoons, animate text and shapes, and build editable scenes. Projects are stored locally on this phone.")), this, 16);
        LinearLayout hero = StudioUi.card(this);
        StudioUi.add(hero, StudioUi.text(this, "Make things move.", 25, StudioUi.TEXT, true), this, 5);
        StudioUi.add(hero, StudioUi.paragraph(this, "Start with a drawing or animated text below. Preview as you go; your editable projects stay on this device."), this, 13);
        StudioUi.add(hero, StudioUi.button(this, "＋  New animation", true), this, 0);
        hero.getChildAt(hero.getChildCount() - 1).setOnClickListener(v -> promptNewProject());
        StudioUi.add(content, hero, this, 10);
        StudioUi.add(content, StudioUi.button(this, "Import editable project ZIP", false), this, 4);
        content.getChildAt(content.getChildCount() - 1).setOnClickListener(v -> chooseImportPackage());

        StudioUi.add(content, StudioUi.section(this, "Choose a starting point", "You can change your approach inside the same project."), this, 8);
        addHomeChoice(content, "✎", "Draw a cartoon", "Open directly into drawing with a frame-ready canvas.", () -> promptNewProject("DRAWING"));
        addHomeChoice(content, "◉", "Motion graphics", "Start with animated sample text you can edit.", () -> promptNewProject("MOTION"));
        StudioUi.add(content, StudioUi.section(this, "Recent projects", "Saved locally · Editable"), this, 8);
        List<AnimationProjectStore.ProjectSummary> projects = store.list();
        if (projects.isEmpty()) {
            StudioUi.add(content, StudioUi.status(this, "No animation projects yet. Start a project to see it here."), this, 8);
        } else {
            for (AnimationProjectStore.ProjectSummary summary : projects) {
                LinearLayout card = StudioUi.card(this);
                TextView name = StudioUi.text(this, summary.name, 16, StudioUi.TEXT, true);
                StudioUi.add(card, name, this, 4);
                StudioUi.add(card, StudioUi.text(this, "Edited " + relativeTime(summary.updatedAtMs), 12, StudioUi.MUTED, false), this, 10);
                LinearLayout actions = StudioUi.row(this);
                TextView open = StudioUi.text(this, "OPEN PROJECT  ›", 12, StudioUi.GOLD, true);
                open.setContentDescription("Open animation project " + summary.name);
                open.setFocusable(true);
                open.setMinHeight(StudioUi.dp(this, 48));
                actions.addView(open, new LinearLayout.LayoutParams(0, -2, 1f));
                TextView remove = StudioUi.text(this, "Delete", 12, StudioUi.RED, true);
                remove.setGravity(Gravity.CENTER);
                remove.setFocusable(true);
                remove.setContentDescription("Delete animation project " + summary.name);
                remove.setMinHeight(StudioUi.dp(this, 48));
                actions.addView(remove, new LinearLayout.LayoutParams(StudioUi.dp(this, 64), -2));
                open.setOnClickListener(v -> openProject(summary.id));
                remove.setOnClickListener(v -> confirmDelete(summary));
                card.addView(actions);
                card.setOnClickListener(v -> openProject(summary.id));
                StudioUi.add(content, card, this, 9);
            }
        }
        StudioUi.add(content, StudioUi.paragraph(this,
                "Projects stay editable on this phone. Export an MP4 with audio, a looping GIF, or a portable ZIP package to continue editing elsewhere."), this, 10);
        setContentView(StudioUi.scroll(this, content));
        for (int i = 0; i < content.getChildCount(); i++) StudioUi.animateIn(this, content.getChildAt(i), Math.min(160, i * 18));
    }

    private void addHomeChoice(LinearLayout content, String symbol, String title, String subtitle, Runnable action) {
        LinearLayout card = StudioUi.card(this);
        LinearLayout row = StudioUi.row(this);
        TextView icon = StudioUi.iconTile(this, symbol, StudioUi.GOLD, StudioUi.CARD_ALT);
        row.addView(icon, new LinearLayout.LayoutParams(StudioUi.dp(this, 48), StudioUi.dp(this, 48)));
        LinearLayout copy = new LinearLayout(this); copy.setOrientation(LinearLayout.VERTICAL);
        copy.setPadding(StudioUi.dp(this, 12), 0, 0, 0);
        StudioUi.add(copy, StudioUi.text(this, title, 16, StudioUi.TEXT, true), this, 4);
        StudioUi.add(copy, StudioUi.paragraph(this, subtitle), this, 0);
        row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(row); card.setOnClickListener(v -> action.run());
        card.setFocusable(true);
        card.setContentDescription(title + ". " + subtitle);
        StudioUi.add(content, card, this, 8);
    }

    private void promptNewProject() { promptNewProject("BLANK"); }

    private void promptNewProject(String template) {
        String suggestedName = "DRAWING".equals(template) ? "My cartoon" : "MOTION".equals(template) ? "Motion graphic" : "My first animation";
        EditText name = StudioUi.field(this, suggestedName);
        name.setText(suggestedName);
        LinearLayout body = new LinearLayout(this); body.setPadding(StudioUi.dp(this, 20), StudioUi.dp(this, 8), StudioUi.dp(this, 20), 0);
        body.addView(name, new LinearLayout.LayoutParams(-1, -2));
        String message = "DRAWING".equals(template)
                ? "Creates a portrait canvas and opens drawing mode. Add frames as your cartoon changes."
                : "MOTION".equals(template)
                ? "Creates editable sample text with a simple entrance animation. Preview it, then change the words and motion."
                : "Starts with a portrait 720 × 1280 canvas. Add text, shapes or a drawing clip to begin.";
        new AlertDialog.Builder(this).setTitle("New animation project").setView(body)
                .setMessage(message)
                .setNegativeButton("Cancel", null).setPositiveButton("Create", (dialog, which) -> {
                    project = new AnimationProject(name.getText().toString());
                    project.firstScene().backgroundColor = project.backgroundColor;
                    activeLayer = project.firstLayer();
                    currentTimeMs = 0L; selectedObject = null; advancedMode = "DRAWING".equals(template);
                    drawMode = "DRAWING".equals(template);
                    if ("DRAWING".equals(template)) {
                        ensureDrawingObject();
                    } else if ("MOTION".equals(template)) {
                        AnimationProject.AnimObject sample = AnimationProject.AnimObject.text("Make it move!");
                        sample.name = "Sample title";
                        sample.width = project.canvasWidth * .86f;
                        sample.x = 0f; sample.y = 0f;
                        activeLayer.objects.add(sample);
                        selectedObject = sample;
                        replaceKeyframe(sample, "x", 0L, -project.canvasWidth * .28f, "EASE_OUT");
                        replaceKeyframe(sample, "x", 700L, 0f, "EASE_OUT");
                        replaceKeyframe(sample, "opacity", 0L, 0f, "LINEAR");
                        replaceKeyframe(sample, "opacity", 600L, 1f, "EASE_OUT");
                        remember(new AddObjectCommand(activeLayer, sample));
                    }
                    showEditor(); saveProject(false); showFirstRunGuide(template);
                }).show();
    }

    private void showFirstRunGuide(String template) {
        android.content.SharedPreferences prefs = getSharedPreferences("animation_studio_help", MODE_PRIVATE);
        if (prefs.getBoolean("first_run_guide_seen", false)) return;
        prefs.edit().putBoolean("first_run_guide_seen", true).apply();
        String message;
        if ("DRAWING".equals(template)) {
            message = "1. Draw directly on the canvas.\n2. Tap + Frame to add the next drawing.\n3. Tap Preview to play your cartoon.\n\nTip: Onion skin helps you compare the current drawing with nearby frames.";
        } else if ("MOTION".equals(template)) {
            message = "1. Your sample title is already selected.\n2. Tap Fade or Slide to try another motion preset.\n3. Tap Preview to watch it move.\n\nUse Edit to change the text, and the timeline diamonds to jump to keyframes.";
        } else {
            message = "1. Add text, a shape, an image or a drawing.\n2. Select the object and choose a motion preset.\n3. Tap Preview to watch it move.\n\nEnable Auto-key before dragging an animated object to record its position at the playhead.";
        }
        new AlertDialog.Builder(this).setTitle("Your first animation · Add → Move → Preview")
                .setMessage(message).setPositiveButton("Got it", null)
                .setNeutralButton("Preview now", (dialog, which) -> togglePlayback()).show();
    }

    private void openProject(String id) {
        try { project = store.load(id); activeLayer = project.firstLayer(); currentTimeMs = 0; selectedObject = null; showEditor(); }
        catch (Exception ex) { showError("Could not open project", ex.getMessage()); }
    }

    private void confirmDelete(AnimationProjectStore.ProjectSummary summary) {
        new AlertDialog.Builder(this).setTitle("Delete project?").setMessage("Delete “" + summary.name + "”? This cannot be undone.")
                .setNegativeButton("Cancel", null).setPositiveButton("Delete", (d, w) -> {
                    if (store.delete(summary.id)) { toast("Project deleted"); showHome(); }
                    else toast("Could not delete project");
                }).show();
    }

    private void showEditor() {
        stopPlayback();
        if (project == null) { showHome(); return; }
        LinearLayout root = StudioUi.root(this);
        LinearLayout header = StudioUi.row(this);
        TextView back = StudioUi.text(this, "‹", 30, StudioUi.GOLD, false);
        back.setGravity(Gravity.CENTER); back.setBackground(StudioUi.shape(StudioUi.CARD_ALT, StudioUi.STROKE, 14, this));
        back.setContentDescription("Save and return to animation projects");
        back.setFocusable(true);
        header.addView(back, new LinearLayout.LayoutParams(StudioUi.dp(this, 48), StudioUi.dp(this, 48)));
        back.setOnClickListener(v -> { saveProject(false); project = null; selectedObject = null; drawMode = false; showHome(); });
        LinearLayout titleBox = new LinearLayout(this); titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setPadding(StudioUi.dp(this, 10), 0, StudioUi.dp(this, 8), 0);
        StudioUi.add(titleBox, StudioUi.text(this, project.name, 17, StudioUi.TEXT, true), this, 0);
        StudioUi.add(titleBox, StudioUi.text(this, "ANIMATION EDITOR", 9, StudioUi.GREEN, true), this, 0);
        header.addView(titleBox, new LinearLayout.LayoutParams(0, -2, 1f));
        addToolButton(header, "Focus", () -> { focusCanvas = true; showEditor(); });
        TextView save = StudioUi.text(this, "SAVE", 12, StudioUi.GOLD, true); save.setGravity(Gravity.CENTER);
        save.setPadding(StudioUi.dp(this, 10), 0, StudioUi.dp(this, 10), 0); save.setContentDescription("Save animation project");
        save.setBackground(StudioUi.shape(StudioUi.CARD_ALT, StudioUi.STROKE, 12, this));
        save.setFocusable(true);
        save.setMinWidth(StudioUi.dp(this, 48));
        header.addView(save, new LinearLayout.LayoutParams(-2, StudioUi.dp(this, 48)));
        save.setOnClickListener(v -> saveProject(true));
        StudioUi.add(root, header, this, 10);

        LinearLayout modeRow = StudioUi.row(this);
        modeButton = StudioUi.text(this, advancedMode ? "ADVANCED MODE  ▾" : "SIMPLE MODE  ▾", 12, StudioUi.GOLD, true);
        modeButton.setGravity(Gravity.CENTER); modeButton.setBackground(StudioUi.shape(StudioUi.CARD_ALT, StudioUi.STROKE, 12, this));
        modeButton.setMinHeight(StudioUi.dp(this, 48));
        modeButton.setFocusable(true);
        modeRow.addView(modeButton, new LinearLayout.LayoutParams(0, -2, 1f));
        selectedLabel = StudioUi.text(this, selectedObject == null ? "No object selected" : selectedObject.name, 11, StudioUi.MUTED, false);
        selectedLabel.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        modeRow.addView(selectedLabel, new LinearLayout.LayoutParams(0, -2, 1.1f));
        modeButton.setOnClickListener(v -> chooseMode());
        StudioUi.add(root, modeRow, this, 8);
        objectActionsBar = StudioUi.row(this);
        addSmallButton(objectActionsBar, "Delete", this::deleteSelectedObject);
        addSmallButton(objectActionsBar, "Duplicate", this::duplicateSelectedObject);
        addSmallButton(objectActionsBar, "Edit", this::editSelectedObject);
        objectActionsBar.setVisibility(selectedObject == null ? View.GONE : View.VISIBLE);
        StudioUi.add(root, objectActionsBar, this, 5);

        preview = new AnimationPreviewView();
        preview.setBackground(StudioUi.shape(StudioUi.PREVIEW_BG, StudioUi.STROKE, 18, this));
        preview.setContentDescription("Animation canvas preview. Draw on it when Draw mode is active.");
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(-1, StudioUi.stageHeight(this, 34));
        root.addView(preview, previewParams);

        status = StudioUi.status(this, drawMode ? "Draw on the canvas. Add a frame for the next drawing." : "Add something, choose a motion, then preview.");
        StudioUi.add(root, status, this, 8);
        LinearLayout toolGroups = new LinearLayout(this);
        toolGroups.setOrientation(LinearLayout.VERTICAL);
        StudioUi.add(toolGroups, StudioUi.section(this, "Add to your scene", "Choose what you want on the canvas."), this, 8);
        // The former scrolling tool host now grows vertically so no tools are hidden offscreen.
        LinearLayout toolsScroll = new LinearLayout(this);
        toolsScroll.setOrientation(LinearLayout.VERTICAL);
        LinearLayout tools = new LinearLayout(this); tools.setOrientation(LinearLayout.VERTICAL);
        addToolButton(tools, drawMode ? "✓ Drawing" : "✎ Draw", this::toggleDrawMode);
        addToolButton(tools, "Text", this::addText);
        addToolButton(tools, "Shape", this::addShape);
        addToolButton(tools, "Character", this::addCharacter);
        addToolButton(tools, "Image", this::pickImage);
        toolsScroll.addView(tools, new LinearLayout.LayoutParams(-1, -2));
        StudioUi.add(toolGroups, toolsScroll, this, 12);
        if (advancedMode || drawMode || (selectedObject != null && "DRAWING".equals(selectedObject.type))) {
            StudioUi.add(toolGroups, StudioUi.section(this, "Drawing tools", "Add a frame for each change. Onion skin shows nearby drawings."), this, 8);
            tools = new LinearLayout(this);
            tools.setOrientation(LinearLayout.VERTICAL);
            addToolButton(tools, "＋ Frame", this::addDrawingFrame);
            addToolButton(tools, onionSkin ? "Onion ✓" : "Onion", this::toggleOnionSkin);
            addToolButton(tools, "Brush", this::chooseBrush);
            addToolButton(tools, eraserMode ? "Eraser ✓" : "Eraser", this::toggleEraser);
            addToolButton(tools, "Clear frame", this::clearCurrentFrame);
            StudioUi.add(toolGroups, tools, this, 12);
        }

        StudioUi.add(toolGroups, StudioUi.section(this, "Motion presets", "Select text, a shape or a character, then try a motion."), this, 8);
        if (!advancedMode) {
            LinearLayout presets = StudioUi.row(this);
            addSmallButton(presets, "Fade", () -> applyPreset("FADE"));
            addSmallButton(presets, "Slide", () -> applyPreset("SLIDE"));
            addSmallButton(presets, "Bounce", () -> applyPreset("BOUNCE"));
            StudioUi.add(toolGroups, presets, this, 7);
        } else {
            LinearLayout advanced = StudioUi.row(this);
            addSmallButton(advanced, "Zoom", () -> applyPreset("ZOOM"));
            addSmallButton(advanced, "Rotate", () -> applyPreset("ROTATE"));
            addSmallButton(advanced, "Fade", () -> applyPreset("FADE"));
            StudioUi.add(toolGroups, advanced, this, 7);
        }

        StudioUi.add(toolGroups, StudioUi.section(this, "Project tools", "Layers organise your scene. Keyframes record changes over time."), this, 8);
        LinearLayout projectTools = new LinearLayout(this);
        projectTools.setOrientation(LinearLayout.VERTICAL);
        addToolButton(projectTools, "Layers", this::manageLayers);
        addToolButton(projectTools, "Keyframe", this::addKeyframeAtPlayhead);
        addToolButton(projectTools, "Audio", this::manageAudioTracks);
        StudioUi.add(toolGroups, projectTools, this, 12);

        LinearLayout timelineHeader = StudioUi.row(this);
        StudioUi.equalWeight(timelineHeader, StudioUi.text(this, "TIMELINE", 12, StudioUi.GREEN, true), this, 6);
        timeReadout = StudioUi.text(this, formatTime(currentTimeMs) + " / " + formatTime(project.durationMs), 10, StudioUi.MUTED, false);
        timelineHeader.addView(timeReadout, new LinearLayout.LayoutParams(0, -2, 1f));
        timeReadout.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        StudioUi.add(root, timelineHeader, this, 0);
        timeline = new SeekBar(this);
        timeline.setMax((int) Math.min(Integer.MAX_VALUE, Math.max(100L, project.durationMs)));
        timeline.setProgress((int) Math.min(timeline.getMax(), currentTimeMs));
        timeline.setContentDescription("Animation timeline position");
        timeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                currentTimeMs = progress;
                if (timeReadout != null) timeReadout.setText(formatTime(currentTimeMs) + " / " + formatTime(project.durationMs));
                if (preview != null) preview.invalidate();
                status.setText("Timeline at " + formatTime(currentTimeMs) + (drawMode ? " · draw mode enabled" : ""));
                syncAudioAtCurrentTime();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { if (playing) stopPlayback(); }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        timeline.setMinimumHeight(StudioUi.dp(this, 48));
        timeline.setProgressTintList(android.content.res.ColorStateList.valueOf(StudioUi.GOLD));
        timeline.setThumbTintList(android.content.res.ColorStateList.valueOf(StudioUi.GOLD));
        StudioUi.add(root, timeline, this, 4);
        autoKeyRow = StudioUi.row(this);
        autoKeyButton = StudioUi.text(this, autoKey ? "AUTO-KEY  ON" : "AUTO-KEY  OFF", 11, autoKey ? StudioUi.GREEN : StudioUi.MUTED, true);
        autoKeyButton.setGravity(Gravity.CENTER);
        autoKeyButton.setFocusable(true);
        autoKeyButton.setPadding(StudioUi.dp(this, 12), 0, StudioUi.dp(this, 12), 0);
        autoKeyButton.setBackground(StudioUi.shape(StudioUi.CARD_ALT, StudioUi.STROKE, 10, this));
        autoKeyButton.setOnClickListener(v -> {
            autoKey = !autoKey;
            autoKeyButton.setText(autoKey ? "AUTO-KEY  ON" : "AUTO-KEY  OFF");
            autoKeyButton.setTextColor(autoKey ? StudioUi.GREEN : StudioUi.MUTED);
            toast(autoKey ? "Dragging records a keyframe at the playhead." : "Dragging moves the whole animation path.");
        });
        LinearLayout.LayoutParams autoParams = new LinearLayout.LayoutParams(-2, StudioUi.dp(this, 48));
        autoKeyRow.addView(autoKeyButton, autoParams);
        TextView laneHint = StudioUi.text(this, "Tap a diamond to jump to a keyframe", 10, StudioUi.MUTED, false);
        laneHint.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        autoKeyRow.addView(laneHint, new LinearLayout.LayoutParams(0, StudioUi.dp(this, 34), 1f));
        autoKeyRow.setVisibility(selectedObject == null ? View.GONE : View.VISIBLE);
        StudioUi.add(root, autoKeyRow, this, 3);
        keyframeScroll = new HorizontalScrollView(this);
        keyframeScroll.setVisibility(View.GONE);
        keyframeScroll.setHorizontalScrollBarEnabled(false);
        keyframeStrip = new LinearLayout(this); keyframeStrip.setOrientation(LinearLayout.HORIZONTAL);
        keyframeScroll.addView(keyframeStrip, new HorizontalScrollView.LayoutParams(-2, -2));
        StudioUi.add(root, keyframeScroll, this, 2);
        LinearLayout quickActions = StudioUi.row(this);
        addSmallButton(quickActions, playing ? "Pause" : "▶ Preview", this::togglePlayback);
        playbackControl = (TextView) quickActions.getChildAt(0);
        addSmallButton(quickActions, "Undo", this::undoEdit);
        addSmallButton(quickActions, "Redo", this::redoEdit);
        addSmallButton(quickActions, "Export", this::chooseExportFormat);
        StudioUi.add(root, quickActions, this, 5);
        StudioUi.add(root, toolGroups, this, 12);
        addAudioTimeline(root);
        if (focusCanvas) {
            root.removeView(preview);
            root.removeView(timeline);
            timelineHeader.removeView(timeReadout);
            LinearLayout stage = StudioUi.root(this);
            stage.setPadding(0, 0, 0, 0);
            stage.addView(preview, new LinearLayout.LayoutParams(-1, 0, 1f));
            stage.addView(timeline, new LinearLayout.LayoutParams(-1, -2));
            HorizontalScrollView rail = new HorizontalScrollView(this);
            LinearLayout dock = StudioUi.row(this);
            dock.setBackground(StudioUi.shape(StudioUi.CARD, StudioUi.STROKE, 16, this));
            addToolButton(dock, "Done", this::exitFocus);
            addToolButton(dock, "Play", this::togglePlayback);
            playbackControl = (TextView) dock.getChildAt(1);
            addToolButton(dock, drawMode ? "Select" : "Draw", this::toggleDrawMode);
            addToolButton(dock, "Undo", this::undoEdit);
            addToolButton(dock, "Redo", this::redoEdit);
            if (drawMode) addToolButton(dock, "Brush", this::chooseBrush);
            dock.addView(timeReadout, new LinearLayout.LayoutParams(-2, -2));
            rail.addView(dock);
            stage.addView(rail, new LinearLayout.LayoutParams(-1, -2));
            setContentView(stage);
        } else StudioUi.mountEditor(this, root, preview);
        refreshSelectionStatus();
        updateKeyframeStrip();
        scheduleAutosave();
    }

    private void addToolButton(LinearLayout row, String label, Runnable action) {
        TextView button = StudioUi.text(this, label, 12, StudioUi.TEXT, true);
        button.setGravity(Gravity.CENTER); button.setPadding(StudioUi.dp(this, 12), 0, StudioUi.dp(this, 12), 0);
        button.setMinHeight(StudioUi.dp(this, 48));
        button.setFocusable(true);
        button.setContentDescription(label);
        button.setBackground(StudioUi.shape(StudioUi.CARD_ALT, StudioUi.STROKE, 12, this));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.rightMargin = StudioUi.dp(this, 7);
        if (row.getOrientation() == LinearLayout.VERTICAL) StudioUi.addToolChoice(this, row, button);
        else row.addView(button, params);
        button.setOnClickListener(v -> action.run());
    }

    private void addSmallButton(LinearLayout row, String label, Runnable action) {
        TextView button = StudioUi.text(this, label, 11, StudioUi.GOLD, true);
        button.setGravity(Gravity.CENTER); button.setBackground(StudioUi.shape(StudioUi.CARD, StudioUi.STROKE, 10, this));
        button.setMinHeight(StudioUi.dp(this, 48));
        button.setFocusable(true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
        params.rightMargin = StudioUi.dp(this, 6); row.addView(button, params); button.setOnClickListener(v -> action.run());
    }

    private void chooseMode() {
        String[] choices = {"Simple Mode", "Advanced Mode"};
        new AlertDialog.Builder(this).setTitle("Editing mode")
                .setSingleChoiceItems(choices, advancedMode ? 1 : 0, (dialog, which) -> {
                    advancedMode = which == 1; dialog.dismiss(); showEditor();
                }).setNegativeButton("Cancel", null).show();
    }

    private void toggleDrawMode() {
        if (drawMode) { drawMode = false; status.setText("Draw mode off."); }
        else {
            ensureDrawingObject(); drawMode = true;
            status.setText("DRAW MODE · Touch and drag on the canvas to draw a stroke.");
        }
        showEditor();
    }

    private void ensureDrawingObject() {
        if (selectedObject != null && "DRAWING".equals(selectedObject.type)) return;
        AnimationProject.AnimObject object = AnimationProject.AnimObject.drawing(project.canvasWidth, project.canvasHeight);
        object.durationMs = Math.max(project.durationMs, 1000L);
        object.color = Color.WHITE;
        AnimationProject.Layer layer = getActiveLayer();
        layer.objects.add(object);
        selectedObject = object;
        remember(new AddObjectCommand(layer, object));
    }

    private void addDrawingFrame() {
        String[] options = {"Duplicate current frame", "Blank frame"};
        new AlertDialog.Builder(this).setTitle("Add drawing frame").setItems(options,
                (dialog, which) -> createDrawingFrame(which == 0)).show();
    }

    private void createDrawingFrame(boolean duplicateCurrent) {
        AnimationProject.AnimObject object = selectedObject != null && "DRAWING".equals(selectedObject.type)
                ? selectedObject : findFirstDrawing();
        if (object == null) { ensureDrawingObject(); object = selectedObject; }
        if (object.drawingFrames.size() >= 600) { toast("This drawing clip has reached the 600-frame safety limit."); return; }
        int currentIndex = AnimationEvaluator.drawingFrameIndexAt(object, Math.max(0L, currentTimeMs - object.startMs));
        if (currentIndex < 0) currentIndex = 0;
        AnimationProject.DrawingFrame frame = duplicateCurrent && !object.drawingFrames.isEmpty()
                ? new AnimationProject.DrawingFrame(object.drawingFrames.get(currentIndex))
                : new AnimationProject.DrawingFrame();
        long nextTime = 0L;
        for (AnimationProject.DrawingFrame existing : object.drawingFrames) nextTime += Math.max(1L, existing.durationMs);
        object.drawingFrames.add(frame);
        project.durationMs = Math.max(project.durationMs, nextTime + frame.durationMs);
        object.durationMs = Math.max(object.durationMs, project.durationMs);
        currentTimeMs = Math.min(project.durationMs, nextTime);
        remember(new AddFrameCommand(object, frame));
        showEditor(); scheduleAutosave();
        status.setText((duplicateCurrent ? "Frame duplicated" : "Blank frame added") + " · frame " + object.drawingFrames.size());
    }

    private AnimationProject.AnimObject findFirstDrawing() {
        for (AnimationProject.AnimObject object : project.allObjects()) if ("DRAWING".equals(object.type)) return object;
        return null;
    }

    private void toggleOnionSkin() {
        onionSkin = !onionSkin;
        if (preview != null) preview.invalidate();
        toast(onionSkin ? "Onion skin enabled" : "Onion skin disabled");
        showEditor();
    }

    private void chooseBrush() {
        String[] colors = {"White", "Gold", "Teal", "Coral", "Blue", "Black"};
        int[] values = {Color.WHITE, 0xFFE7C774, 0xFF80CFB7, 0xFFFFB0A6, 0xFF6A8DDE, Color.BLACK};
        new AlertDialog.Builder(this).setTitle("Brush colour").setItems(colors, (dialog, which) -> {
            brushColor = values[which];
            String[] sizes = {"Small · 3 px", "Medium · 6 px", "Large · 12 px"};
            new AlertDialog.Builder(this).setTitle("Brush size").setItems(sizes, (d, size) -> {
                brushWidth = size == 0 ? 3f : size == 1 ? 6f : 12f;
                status.setText("Brush updated · " + colors[which] + " · " + brushWidth + " px");
            }).show();
        }).show();
    }

    private void toggleEraser() {
        eraserMode = !eraserMode;
        drawMode = true;
        ensureDrawingObject();
        showEditor();
        status.setText(eraserMode ? "ERASER MODE · Drag over marks to remove them from this drawing layer." : "BRUSH MODE · Touch and drag to draw.");
    }

    private void clearCurrentFrame() {
        AnimationProject.AnimObject object = selectedObject != null && "DRAWING".equals(selectedObject.type)
                ? selectedObject : findFirstDrawing();
        if (object == null || object.drawingFrames.isEmpty()) { toast("Add a drawing frame first."); return; }
        int index = AnimationEvaluator.drawingFrameIndexAt(object, Math.max(0L, currentTimeMs - object.startMs));
        if (index < 0) index = 0;
        AnimationProject.DrawingFrame frame = object.drawingFrames.get(Math.min(index, object.drawingFrames.size() - 1));
        new AlertDialog.Builder(this).setTitle("Clear this frame?")
                .setMessage("Only the current hand-drawn frame will be cleared. Other frames stay unchanged.")
                .setNegativeButton("Cancel", null).setPositiveButton("Clear frame", (d, w) -> {
                    List<AnimationProject.Stroke> previous = new ArrayList<>(frame.strokes);
                    frame.strokes.clear();
                    remember(new ReplaceStrokesCommand(frame, previous, new ArrayList<>()));
                    if (preview != null) preview.invalidate(); scheduleAutosave();
                }).show();
    }

    private void addText() {
        drawMode = false;
        EditText value = StudioUi.field(this, "Enter text"); value.setText("Your text");
        LinearLayout body = new LinearLayout(this); body.setPadding(StudioUi.dp(this, 20), StudioUi.dp(this, 8), StudioUi.dp(this, 20), 0); body.addView(value);
        new AlertDialog.Builder(this).setTitle("Add animated text").setView(body)
                .setNegativeButton("Cancel", null).setPositiveButton("Add text", (d, w) -> {
                    AnimationProject.AnimObject object = AnimationProject.AnimObject.text(value.getText().toString());
                    object.x = 0f; object.y = 0f; object.height = 72f; object.width = project.canvasWidth * .8f;
                    AnimationProject.Layer layer = getActiveLayer();
                    layer.objects.add(object); selectedObject = object;
                    remember(new AddObjectCommand(layer, object)); showEditor();
                }).show();
    }

    private void addShape() {
        drawMode = false;
        String[] options = {"Rounded rectangle", "Circle", "Oval", "Line"};
        new AlertDialog.Builder(this).setTitle("Add shape").setItems(options, (dialog, which) -> {
            String[] shapes = {"RECT", "CIRCLE", "OVAL", "LINE"};
            AnimationProject.AnimObject object = AnimationProject.AnimObject.shape(shapes[which], which == 1 ? 0xFF80CFB7 : 0xFFE7C774);
            object.x = (project.canvasWidth * .22f) - project.canvasWidth / 2f;
            object.y = -project.canvasHeight * .10f;
            object.width = which == 1 ? 150f : 230f; object.height = which == 1 ? 150f : 110f;
            AnimationProject.Layer layer = getActiveLayer();
            layer.objects.add(object); selectedObject = object;
            remember(new AddObjectCommand(layer, object)); showEditor();
        }).show();
    }

    private void addCharacter() {
        drawMode = false;
        AnimationProject.Layer layer = getActiveLayer();
        AnimationProject.AnimObject root = new AnimationProject.AnimObject();
        root.type = "GROUP"; root.name = "Character root"; root.x = project.canvasWidth * .18f; root.y = -project.canvasHeight * .04f;
        layer.objects.add(root);
        List<AnimationProject.AnimObject> parts = new ArrayList<>();
        parts.add(AnimationProject.AnimObject.characterPart("Body", "RECT", 0xFF6A8DDE, 0, 75, 105, 145, root.id));
        parts.add(AnimationProject.AnimObject.characterPart("Head", "CIRCLE", 0xFFF0BD91, 0, -45, 115, 115, root.id));
        parts.add(AnimationProject.AnimObject.characterPart("Left arm", "LINE", 0xFFF0BD91, -75, 60, 95, 12, root.id));
        AnimationProject.AnimObject arm = AnimationProject.AnimObject.characterPart("Right arm", "LINE", 0xFFF0BD91, 75, 55, 95, 12, root.id);
        arm.keyframes.add(new AnimationProject.Keyframe("rotation", 0, -15, "EASE_IN_OUT"));
        arm.keyframes.add(new AnimationProject.Keyframe("rotation", 500, 45, "EASE_IN_OUT"));
        arm.keyframes.add(new AnimationProject.Keyframe("rotation", 1000, -15, "EASE_IN_OUT"));
        parts.add(arm);
        parts.add(AnimationProject.AnimObject.characterPart("Left leg", "LINE", 0xFFF0BD91, -28, 168, 65, 13, root.id));
        parts.add(AnimationProject.AnimObject.characterPart("Right leg", "LINE", 0xFFF0BD91, 28, 168, 65, 13, root.id));
        layer.objects.addAll(parts); selectedObject = root;
        remember(new AddCharacterCommand(layer, root, parts));
        showEditor(); status.setText("Editable character added with movable parts and a simple wave animation.");
    }

    private AnimationProject.Layer findOwningLayer(AnimationProject.AnimObject object) {
        if (project == null || object == null) return null;
        for (AnimationProject.Layer layer : project.firstScene().layers) if (layer.objects.contains(object)) return layer;
        return null;
    }

    private List<AnimationProject.AnimObject> groupMembers(AnimationProject.Layer layer, AnimationProject.AnimObject rootObject) {
        List<AnimationProject.AnimObject> members = new ArrayList<>();
        if (rootObject == null) return members;
        members.add(rootObject);
        if ("GROUP".equals(rootObject.type) && layer != null) {
            for (AnimationProject.AnimObject object : layer.objects) {
                if (rootObject.id.equals(object.parentId)) members.add(object);
            }
        }
        return members;
    }

    private void deleteSelectedObject() {
        if (selectedObject == null) return;
        AnimationProject.Layer layer = findOwningLayer(selectedObject);
        if (layer == null) { toast("Could not find the selected object's layer."); return; }
        List<AnimationProject.AnimObject> members = groupMembers(layer, selectedObject);
        String label = selectedObject.name;
        List<Integer> positions = new ArrayList<>();
        for (AnimationProject.AnimObject object : members) positions.add(layer.objects.indexOf(object));
        for (AnimationProject.AnimObject object : members) layer.objects.remove(object);
        remember(new RemoveObjectsCommand(layer, members, positions));
        selectedObject = null; drawMode = false; scheduleAutosave(); showEditor(); toast("Deleted " + label + " · Undo restores it");
    }

    private void duplicateSelectedObject() {
        if (selectedObject == null) return;
        AnimationProject.Layer layer = findOwningLayer(selectedObject);
        if (layer == null) { toast("Could not find the selected object's layer."); return; }
        AnimationProject.AnimObject source = selectedObject;
        List<AnimationProject.AnimObject> copies = new ArrayList<>();
        List<AnimationProject.AnimObject> originals = groupMembers(layer, source);
        Map<String, String> ids = new HashMap<>();
        for (AnimationProject.AnimObject original : originals) {
            AnimationProject.AnimObject copy = copyObject(original);
            copy.x += 32f; copy.y += 32f;
            for (AnimationProject.Keyframe key : copy.keyframes) {
                if ("x".equals(key.property)) key.value += 32f;
                else if ("y".equals(key.property)) key.value += 32f;
            }
            ids.put(original.id, copy.id); copies.add(copy);
        }
        for (int i = 0; i < copies.size(); i++) {
            AnimationProject.AnimObject original = originals.get(i);
            AnimationProject.AnimObject copy = copies.get(i);
            if (copy.parentId != null && ids.containsKey(copy.parentId)) copy.parentId = ids.get(copy.parentId);
        }
        layer.objects.addAll(copies);
        selectedObject = copies.get(0);
        if ("GROUP".equals(source.type)) {
            List<AnimationProject.AnimObject> parts = new ArrayList<>(copies.subList(1, copies.size()));
            remember(new AddCharacterCommand(layer, copies.get(0), parts));
        } else {
            remember(new AddObjectCommand(layer, copies.get(0)));
        }
        scheduleAutosave(); showEditor(); toast("Duplicated " + source.name);
    }

    private AnimationProject.AnimObject copyObject(AnimationProject.AnimObject source) {
        AnimationProject.AnimObject copy = new AnimationProject.AnimObject();
        copy.type = source.type; copy.name = source.name + " copy"; copy.text = source.text; copy.shape = source.shape;
        copy.parentId = source.parentId; copy.imageUri = source.imageUri; copy.color = source.color;
        copy.x = source.x; copy.y = source.y; copy.width = source.width; copy.height = source.height;
        copy.scaleX = source.scaleX; copy.scaleY = source.scaleY; copy.rotation = source.rotation; copy.opacity = source.opacity;
        copy.strokeWidth = source.strokeWidth; copy.startMs = source.startMs; copy.durationMs = source.durationMs; copy.visible = source.visible;
        copy.keyframes.addAll(copyKeyframes(source.keyframes));
        for (AnimationProject.DrawingFrame frame : source.drawingFrames) copy.drawingFrames.add(new AnimationProject.DrawingFrame(frame));
        return copy;
    }

    private void editSelectedObject() {
        if (selectedObject == null) return;
        List<String> actions = new ArrayList<>();
        if ("TEXT".equals(selectedObject.type)) actions.add("Edit text");
        actions.add("Change colour"); actions.add("Resize object"); actions.add("Rename object");
        String[] labels = actions.toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle("Edit " + selectedObject.name).setItems(labels, (dialog, which) -> {
            String action = labels[which];
            if ("Edit text".equals(action)) editSelectedText();
            else if ("Change colour".equals(action)) chooseObjectColour();
            else if ("Resize object".equals(action)) resizeSelectedObject();
            else renameSelectedObject();
        }).setNegativeButton("Close", null).show();
    }

    private void editSelectedText() {
        AnimationProject.AnimObject target = selectedObject;
        if (target == null) return;
        EditText field = StudioUi.field(this, "Text content"); field.setText(target.text);
        LinearLayout body = new LinearLayout(this); body.setPadding(StudioUi.dp(this, 20), StudioUi.dp(this, 8), StudioUi.dp(this, 20), 0);
        body.addView(field, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this).setTitle("Edit text").setView(body).setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    ObjectState before = ObjectState.capture(target);
                    target.text = field.getText().toString();
                    remember(new PropertyCommand(target, before, ObjectState.capture(target)));
                    scheduleAutosave(); showEditor(); toast("Text updated");
                }).show();
    }

    private void chooseObjectColour() {
        AnimationProject.AnimObject target = selectedObject;
        if (target == null) return;
        String[] names = {"White", "Gold", "Teal", "Coral", "Blue", "Black"};
        int[] colors = {Color.WHITE, 0xFFE7C774, 0xFF80CFB7, 0xFFFFB0A6, 0xFF6A8DDE, Color.BLACK};
        new AlertDialog.Builder(this).setTitle("Object colour").setItems(names, (d, which) -> {
            ObjectState before = ObjectState.capture(target);
            target.color = colors[which];
            remember(new PropertyCommand(target, before, ObjectState.capture(target)));
            scheduleAutosave(); if (preview != null) preview.invalidate(); showEditor();
        }).show();
    }

    private void resizeSelectedObject() {
        AnimationProject.AnimObject target = selectedObject;
        if (target == null) return;
        LinearLayout fields = new LinearLayout(this); fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(StudioUi.dp(this, 20), StudioUi.dp(this, 8), StudioUi.dp(this, 20), 0);
        EditText width = numberField("Width", target.width), height = numberField("Height", target.height);
        addLabeledField(fields, "Width", width); addLabeledField(fields, "Height", height);
        new AlertDialog.Builder(this).setTitle("Resize object").setView(fields).setNegativeButton("Cancel", null)
                .setPositiveButton("Apply", (d, w) -> {
                    try {
                        float newWidth = Float.parseFloat(width.getText().toString().trim());
                        float newHeight = Float.parseFloat(height.getText().toString().trim());
                        if (!Float.isFinite(newWidth) || !Float.isFinite(newHeight) || newWidth <= 0 || newHeight <= 0) throw new NumberFormatException();
                        ObjectState before = ObjectState.capture(target);
                        target.width = Math.min(project.canvasWidth * 4f, newWidth); target.height = Math.min(project.canvasHeight * 4f, newHeight);
                        remember(new PropertyCommand(target, before, ObjectState.capture(target)));
                        scheduleAutosave(); showEditor();
                    } catch (NumberFormatException ex) { toast("Enter positive width and height values."); }
                }).show();
    }

    private void renameSelectedObject() {
        AnimationProject.AnimObject target = selectedObject;
        if (target == null) return;
        EditText field = StudioUi.field(this, "Object name"); field.setText(target.name);
        LinearLayout body = new LinearLayout(this); body.setPadding(StudioUi.dp(this, 20), StudioUi.dp(this, 8), StudioUi.dp(this, 20), 0);
        body.addView(field, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this).setTitle("Rename object").setView(body).setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    String value = field.getText().toString().trim();
                    ObjectState before = ObjectState.capture(target);
                    if (!value.isEmpty()) target.name = value;
                    remember(new PropertyCommand(target, before, ObjectState.capture(target)));
                    scheduleAutosave(); showEditor();
                }).show();
    }

    private void updateKeyframeStrip() {
        if (keyframeStrip == null) return;
        keyframeStrip.removeAllViews();
        if (selectedObject == null || selectedObject.keyframes.isEmpty()) {
            if (keyframeScroll != null) keyframeScroll.setVisibility(View.GONE);
            return;
        }
        if (keyframeScroll != null) keyframeScroll.setVisibility(View.VISIBLE);
        List<AnimationProject.Keyframe> keys = copyKeyframes(selectedObject.keyframes);
        keys.sort((a, b) -> { int time = Long.compare(a.timeMs, b.timeMs); return time != 0 ? time : a.property.compareTo(b.property); });
        AnimationProject.AnimObject laneObject = selectedObject;
        for (AnimationProject.Keyframe key : keys) {
            String prop = key.property == null ? "?" : key.property.toUpperCase(Locale.ROOT);
            TextView marker = StudioUi.text(this, "◆ " + prop + " " + formatTime(key.timeMs), 10, StudioUi.GOLD, true);
            marker.setGravity(Gravity.CENTER); marker.setPadding(StudioUi.dp(this, 9), 0, StudioUi.dp(this, 9), 0);
            marker.setBackground(StudioUi.shape(StudioUi.CARD_ALT, StudioUi.STROKE, 9, this));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, StudioUi.dp(this, 30));
            params.rightMargin = StudioUi.dp(this, 5);
            keyframeStrip.addView(marker, params);
            marker.setOnClickListener(v -> {
                if (selectedObject != laneObject) return;
                currentTimeMs = Math.min(project.durationMs, Math.max(0L, laneObject.startMs + key.timeMs));
                if (timeline != null) timeline.setProgress((int) Math.min(timeline.getMax(), currentTimeMs));
                if (timeReadout != null) timeReadout.setText(formatTime(currentTimeMs) + " / " + formatTime(project.durationMs));
                if (preview != null) preview.invalidate(); syncAudioAtCurrentTime();
                if (status != null) status.setText("At " + formatTime(currentTimeMs) + " · " + prop + " keyframe");
            });
        }
    }

    private void addKeyframeAtPlayhead() {
        if (selectedObject == null) { toast("Select or add an object first."); return; }
        String[] properties = {"Position X", "Position Y", "Scale X", "Scale Y", "Rotation", "Opacity"};
        String[] keys = {"x", "y", "scaleX", "scaleY", "rotation", "opacity"};
        new AlertDialog.Builder(this).setTitle("Add keyframe at " + formatTime(currentTimeMs)).setItems(properties, (d, which) -> {
            String property = keys[which];
            float fallback = property.equals("x") ? selectedObject.x : property.equals("y") ? selectedObject.y
                    : property.equals("scaleX") ? selectedObject.scaleX : property.equals("scaleY") ? selectedObject.scaleY
                    : property.equals("rotation") ? selectedObject.rotation : selectedObject.opacity;
            float current = AnimationEvaluator.valueAt(selectedObject, property,
                    Math.max(0L, currentTimeMs - selectedObject.startMs), fallback);
            promptKeyframeValue(selectedObject, property, properties[which], current);
        }).show();
    }

    private void promptKeyframeValue(AnimationProject.AnimObject object, String property, String label, float currentValue) {
        EditText value = StudioUi.field(this, "Value");
        value.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        value.setText(String.format(Locale.ROOT, "%.3f", currentValue));
        LinearLayout body = new LinearLayout(this); body.setPadding(StudioUi.dp(this, 20), StudioUi.dp(this, 8), StudioUi.dp(this, 20), 0);
        body.addView(value, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this).setTitle(label + " value").setMessage("Enter the value for this property at " + formatTime(currentTimeMs) + ".")
                .setView(body).setNegativeButton("Cancel", null).setPositiveButton("Add keyframe", (dialog, which) -> {
                    try {
                        float parsed = Float.parseFloat(value.getText().toString().trim());
                        if (!Float.isFinite(parsed)) throw new NumberFormatException();
                        if ("scaleX".equals(property) || "scaleY".equals(property)) parsed = Math.max(.01f, Math.min(10f, parsed));
                        if ("opacity".equals(property)) parsed = Math.max(0f, Math.min(1f, parsed));
                        List<AnimationProject.Keyframe> before = copyKeyframes(object.keyframes);
                        replaceKeyframe(object, property, Math.max(0L, currentTimeMs - object.startMs), parsed, "LINEAR");
                        remember(new KeyframesCommand(object, before, copyKeyframes(object.keyframes)));
                        status.setText(label + " keyframe added at " + formatTime(currentTimeMs));
                        scheduleAutosave(); if (preview != null) preview.invalidate(); updateKeyframeStrip();
                    } catch (NumberFormatException ex) { toast("Enter a valid number."); }
                }).show();
    }

    private void applyPreset(String preset) {
        if (selectedObject == null) { toast("Add or select an object first."); return; }
        AnimationProject.AnimObject object = selectedObject;
        List<AnimationProject.Keyframe> before = copyKeyframes(object.keyframes);
        long end = Math.max(1000L, Math.min(project.durationMs, object.durationMs));
        float x = object.x, y = object.y, sx = object.scaleX, sy = object.scaleY, rotation = object.rotation, opacity = object.opacity;
        switch (preset) {
            case "FADE":
                replaceKeyframe(object, "opacity", 0, 0f, "LINEAR");
                replaceKeyframe(object, "opacity", end / 3, opacity, "EASE_OUT");
                replaceKeyframe(object, "opacity", end, opacity, "LINEAR"); break;
            case "SLIDE":
                replaceKeyframe(object, "x", 0, x - project.canvasWidth * .35f, "EASE_OUT");
                replaceKeyframe(object, "x", end / 2, x, "EASE_OUT");
                replaceKeyframe(object, "x", end, x, "LINEAR"); break;
            case "BOUNCE":
                replaceKeyframe(object, "y", 0, y - 130f, "EASE_OUT");
                replaceKeyframe(object, "y", end / 2, y + 35f, "BOUNCE");
                replaceKeyframe(object, "y", end, y, "EASE_OUT"); break;
            case "ZOOM":
                replaceKeyframe(object, "scaleX", 0, .25f, "EASE_OUT");
                replaceKeyframe(object, "scaleX", end, sx, "EASE_OUT");
                replaceKeyframe(object, "scaleY", 0, .25f, "EASE_OUT");
                replaceKeyframe(object, "scaleY", end, sy, "EASE_OUT"); break;
            case "ROTATE":
                replaceKeyframe(object, "rotation", 0, rotation, "EASE_IN_OUT");
                replaceKeyframe(object, "rotation", end, rotation + 360f, "EASE_IN_OUT"); break;
        }
        remember(new KeyframesCommand(object, before, copyKeyframes(object.keyframes)));
        drawMode = false; showEditor(); scheduleAutosave(); status.setText(preset + " preset applied using editable keyframes.");
    }

    private static List<AnimationProject.Keyframe> copyKeyframes(List<AnimationProject.Keyframe> keys) {
        List<AnimationProject.Keyframe> copies = new ArrayList<>();
        if (keys != null) for (AnimationProject.Keyframe key : keys) {
            copies.add(new AnimationProject.Keyframe(key.property, key.timeMs, key.value, key.easing));
        }
        return copies;
    }

    private void replaceKeyframe(AnimationProject.AnimObject object, String property, long timeMs, float value, String easing) {
        for (int i = object.keyframes.size() - 1; i >= 0; i--) {
            AnimationProject.Keyframe key = object.keyframes.get(i);
            if (property.equals(key.property) && timeMs == key.timeMs) object.keyframes.remove(i);
        }
        object.keyframes.add(new AnimationProject.Keyframe(property, timeMs, value, easing));
    }


    private AnimationProject.Layer getActiveLayer() {
        if (project == null) return null;
        AnimationProject.Scene scene = project.firstScene();
        if (activeLayer != null && scene.layers.contains(activeLayer) && activeLayer.visible) return activeLayer;
        for (AnimationProject.Layer layer : scene.layers) {
            if (layer.visible) { activeLayer = layer; return layer; }
        }
        if (scene.layers.isEmpty()) scene.layers.add(new AnimationProject.Layer("Artwork"));
        activeLayer = scene.layers.get(0);
        activeLayer.visible = true;
        return activeLayer;
    }

    private void manageLayers() {
        AnimationProject.Scene scene = project.firstScene();
        List<String> choices = new ArrayList<>();
        for (AnimationProject.Layer layer : scene.layers) {
            choices.add((layer == activeLayer ? "✓ " : "") + layer.name
                    + (layer.visible ? " · visible" : " · hidden") + (layer.locked ? " · locked" : ""));
        }
        String[] labels = choices.toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle("Layers · active: " + (activeLayer == null ? getActiveLayer().name : activeLayer.name))
                .setItems(labels, (dialog, which) -> {
                    activeLayer = scene.layers.get(which);
                    refreshSelectionStatus();
                    if (status != null) status.setText("Active layer: " + activeLayer.name);
                    scheduleAutosave(); showEditor();
                })
                .setPositiveButton("＋ New layer", (dialog, which) -> promptNewLayer())
                .setNeutralButton(activeLayer == null || activeLayer.visible ? "Hide active" : "Show active", (dialog, which) -> {
                    AnimationProject.Layer target = activeLayer == null ? getActiveLayer() : activeLayer;
                    if (target.visible) {
                        int visibleCount = 0;
                        for (AnimationProject.Layer layer : scene.layers) if (layer.visible) visibleCount++;
                        if (visibleCount <= 1) { toast("Keep at least one layer visible."); return; }
                        target.visible = false;
                        if (selectedObject != null && target.objects.contains(selectedObject)) selectedObject = null;
                        for (AnimationProject.Layer layer : scene.layers) if (layer.visible) { activeLayer = layer; break; }
                    } else {
                        target.visible = true; activeLayer = target;
                    }
                    scheduleAutosave(); showEditor();
                }).setNegativeButton("Close", null).show();
    }

    private void promptNewLayer() {
        if (project.firstScene().layers.size() >= 32) { toast("The 32-layer limit keeps projects responsive on mobile."); return; }
        EditText input = StudioUi.field(this, "Layer name"); input.setText("Layer " + (project.firstScene().layers.size() + 1));
        LinearLayout body = new LinearLayout(this); body.setPadding(StudioUi.dp(this, 20), StudioUi.dp(this, 8), StudioUi.dp(this, 20), 0);
        body.addView(input, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this).setTitle("New layer").setView(body).setNegativeButton("Cancel", null)
                .setPositiveButton("Create", (dialog, which) -> {
                    AnimationProject.Layer layer = new AnimationProject.Layer(input.getText().toString().trim());
                    project.firstScene().layers.add(layer); activeLayer = layer; scheduleAutosave(); showEditor();
                }).show();
    }

    private void manageAudioTracks() {
        List<AnimationProject.AudioClip> clips = project.firstScene().audioClips;
        if (clips.isEmpty()) {
            new AlertDialog.Builder(this).setTitle("Audio tracks")
                    .setMessage("Add a local audio file to place a sound or music clip at the current timeline position.")
                    .setNegativeButton("Close", null).setPositiveButton("＋ Add audio", (d, w) -> pickAudio()).show();
            return;
        }
        String[] labels = new String[clips.size()];
        for (int i = 0; i < clips.size(); i++) {
            AnimationProject.AudioClip clip = clips.get(i);
            labels[i] = clip.displayName + " · starts " + formatTime(clip.startMs) + " · volume " + Math.round(clip.volume * 100) + "%";
        }
        new AlertDialog.Builder(this).setTitle("Audio tracks")
                .setItems(labels, (dialog, which) -> editAudioClip(clips.get(which)))
                .setPositiveButton("＋ Add audio", (dialog, which) -> pickAudio())
                .setNeutralButton("Remove latest", (dialog, which) -> {
                    AnimationProject.AudioClip removed = clips.remove(clips.size() - 1);
                    releasePlayer(removed.id); scheduleAutosave(); showEditor();
                }).setNegativeButton("Close", null).show();
    }

    private void editAudioClip(AnimationProject.AudioClip clip) {
        LinearLayout fields = new LinearLayout(this); fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(StudioUi.dp(this, 20), StudioUi.dp(this, 8), StudioUi.dp(this, 20), 0);
        EditText start = numberField("Start time (seconds)", clip.startMs / 1000f);
        EditText trimIn = numberField("Trim in (seconds)", clip.trimStartMs / 1000f);
        EditText trimOut = numberField("Trim out (seconds, 0 = full track)", clip.trimEndMs > 0 ? clip.trimEndMs / 1000f : 0f);
        EditText volume = numberField("Volume (0 to 1)", clip.volume);
        addLabeledField(fields, "Start time (seconds)", start);
        addLabeledField(fields, "Trim in (seconds)", trimIn);
        addLabeledField(fields, "Trim out (seconds, 0 = full track)", trimOut);
        addLabeledField(fields, "Volume (0 to 1)", volume);
        new AlertDialog.Builder(this).setTitle(clip.displayName).setMessage("Adjust where this audio clip plays and its volume.")
                .setView(fields).setNegativeButton("Cancel", null).setNeutralButton("Delete track", (d, w) -> {
                    AudioState before = captureAudio();
                    project.firstScene().audioClips.remove(clip); releasePlayer(clip.id);
                    remember(new AudioCommand(before, captureAudio()));
                    scheduleAutosave(); showEditor();
                }).setPositiveButton("Save track", (d, w) -> {
                    try {
                        AudioState before = captureAudio();
                        clip.startMs = secondsToMs(start.getText().toString(), 0L);
                        clip.trimStartMs = secondsToMs(trimIn.getText().toString(), 0L);
                        long end = secondsToMs(trimOut.getText().toString(), 0L);
                        clip.trimEndMs = end <= 0 ? -1L : Math.max(clip.trimStartMs + 100L, end);
                        clip.volume = Math.max(0f, Math.min(1f, Float.parseFloat(volume.getText().toString().trim())));
                        releasePlayer(clip.id);
                        remember(new AudioCommand(before, captureAudio()));
                        scheduleAutosave(); showEditor(); toast("Audio track updated");
                    } catch (NumberFormatException ex) { toast("Enter valid seconds and a volume from 0 to 1."); }
                }).show();
    }

    private EditText numberField(String label, float value) {
        EditText field = StudioUi.field(this, label);
        field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        field.setText(String.format(Locale.ROOT, "%.2f", value));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = StudioUi.dp(this, 6);
        field.setLayoutParams(params);
        return field;
    }

    private void addLabeledField(LinearLayout parent, String label, EditText field) {
        TextView heading = StudioUi.text(this, label, 11, StudioUi.GREEN, true);
        heading.setPadding(0, StudioUi.dp(this, 4), 0, StudioUi.dp(this, 2));
        parent.addView(heading);
        parent.addView(field);
    }

    private long secondsToMs(String text, long fallback) {
        String cleaned = text == null ? "" : text.trim();
        if (cleaned.isEmpty()) return fallback;
        float seconds = Float.parseFloat(cleaned);
        if (!Float.isFinite(seconds) || seconds < 0f || seconds > 3600f) throw new NumberFormatException();
        return (long)(seconds * 1000f);
    }

    private void pickImage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT); intent.setType("image/*"); intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(intent, REQUEST_IMAGE); } catch (Exception ex) { toast("No image picker is available on this device."); }
    }

    private void pickAudio() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT); intent.setType("audio/*"); intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(intent, REQUEST_AUDIO); } catch (Exception ex) { toast("No audio picker is available on this device."); }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQUEST_IMPORT_PACKAGE) { importProjectPackage(uri); return; }
        if (requestCode == REQUEST_EXPORT_MP4 || requestCode == REQUEST_EXPORT_GIF || requestCode == REQUEST_EXPORT_PACKAGE) {
            // Keep the SAF destination readable after the export so the MP4 can be reopened
            // in Video Studio and the saved location remains available across process restarts.
            try {
                int grants = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                if (grants != 0) getContentResolver().takePersistableUriPermission(uri, grants);
            } catch (SecurityException ignored) { }
            if (requestCode == REQUEST_EXPORT_MP4) runExportToUri(uri, "MP4");
            else if (requestCode == REQUEST_EXPORT_GIF) runExportToUri(uri, "GIF");
            else runExportToUri(uri, "PACKAGE");
            return;
        }
        if (project == null) return;
        try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
        catch (SecurityException ignored) { }
        if (requestCode == REQUEST_IMAGE) {
            AnimationProject.AnimObject object = new AnimationProject.AnimObject();
            object.type = "IMAGE"; object.name = "Imported image"; object.imageUri = uri.toString();
            object.width = project.canvasWidth * .55f; object.height = project.canvasHeight * .34f;
            object.x = 0f; object.y = 0f;
            AnimationProject.Layer layer = getActiveLayer();
            layer.objects.add(object); selectedObject = object;
            remember(new AddObjectCommand(layer, object));
            showEditor(); status.setText("Image added as an editable, transformable object.");
        } else if (requestCode == REQUEST_AUDIO) {
            AnimationProject.AudioClip clip = new AnimationProject.AudioClip();
            clip.uri = uri.toString(); clip.displayName = displayName(uri); clip.startMs = currentTimeMs;
            AudioState audioBefore = captureAudio();
            project.firstScene().audioClips.add(clip);
            remember(new AudioCommand(audioBefore, captureAudio()));
            saveProject(false); status.setText("Audio track added at " + formatTime(clip.startMs) + ". Preview playback supports local audio clips.");
            toast("Audio track added");
        }
    }

    private void chooseExportFormat() {
        if (project == null || exportInProgress) return;
        String[] formats = {"MP4 video · include audio", "GIF animation · no audio", "Editable project ZIP"};
        new AlertDialog.Builder(this).setTitle("Export animation")
                .setItems(formats, (dialog, which) -> {
                    if (which == 0) requestExportDestination("MP4");
                    else if (which == 1) requestExportDestination("GIF");
                    else requestExportDestination("PACKAGE");
                }).setNegativeButton("Cancel", null).show();
    }

    private void requestExportDestination(String format) {
        if (project == null) return;
        saveProject(false);
        String extension = "MP4".equals(format) ? ".mp4" : "GIF".equals(format) ? ".gif" : ".animproj.zip";
        String mime = "MP4".equals(format) ? "video/mp4" : "GIF".equals(format) ? "image/gif" : "application/zip";
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType(mime);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        intent.putExtra(Intent.EXTRA_TITLE, safeExportName(project.name) + extension);
        int request = "MP4".equals(format) ? REQUEST_EXPORT_MP4 : "GIF".equals(format) ? REQUEST_EXPORT_GIF : REQUEST_EXPORT_PACKAGE;
        try { startActivityForResult(intent, request); }
        catch (Exception ex) { showError("Export unavailable", "This Android device does not provide a file destination picker."); }
    }

    private void chooseImportPackage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("application/zip");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(intent, REQUEST_IMPORT_PACKAGE); }
        catch (Exception ex) { showError("Import unavailable", "This Android device does not provide a file picker."); }
    }

    private void runExportToUri(Uri destination, String format) {
        if (project == null || exportInProgress) return;
        final AnimationProject snapshot;
        try { store.save(project); snapshot = store.load(project.id); }
        catch (Exception ex) { showError("Export unavailable", "Save the animation successfully before exporting. " + ex.getMessage()); return; }
        String extension = "MP4".equals(format) ? ".mp4" : "GIF".equals(format) ? ".gif" : ".animzip";
        File temporary = new File(getCacheDir(), "animation-export-" + UUID.randomUUID() + extension);
        exportCancelled.set(false); exportInProgress = true;
        exportDialog = new ProgressDialog(this);
        exportDialog.setTitle("Exporting animation"); exportDialog.setMessage("Preparing project…");
        exportDialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL); exportDialog.setMax(100); exportDialog.setProgress(0);
        exportDialog.setCancelable(false);
        exportDialog.setButton(ProgressDialog.BUTTON_NEGATIVE, "Cancel", (dialog, which) -> {
            exportCancelled.set(true);
            if (exportThread != null) exportThread.interrupt();
            if (exportDialog != null) { exportDialog.setMessage("Cancelling export safely…"); exportDialog.getButton(ProgressDialog.BUTTON_NEGATIVE).setEnabled(false); }
        });
        exportDialog.show();
        exportThread = new Thread(() -> {
            Exception failure = null;
            try {
                if ("MP4".equals(format)) {
                    AnimationExportManager.exportMp4(getApplicationContext(), snapshot, temporary,
                            (message, percent) -> handler.post(() -> updateExportProgress(message, percent)), exportCancelled);
                } else if ("GIF".equals(format)) {
                    AnimationExportManager.exportGif(getApplicationContext(), snapshot, temporary,
                            (message, percent) -> handler.post(() -> updateExportProgress(message, percent)), exportCancelled);
                } else {
                    store.exportPackage(snapshot, temporary);
                    if (exportCancelled.get()) throw new java.io.IOException("Export cancelled");
                }
                if (exportCancelled.get()) throw new java.io.IOException("Export cancelled");
                try (OutputStream output = getContentResolver().openOutputStream(destination, "w");
                     InputStream input = new java.io.BufferedInputStream(new FileInputStream(temporary))) {
                    if (output == null) throw new java.io.IOException("Android could not open the selected export destination");
                    byte[] buffer = new byte[64 * 1024]; int count;
                    while ((count = input.read(buffer)) != -1) {
                        if (exportCancelled.get()) throw new java.io.IOException("Export cancelled");
                        output.write(buffer, 0, count);
                    }
                    output.flush();
                }
                if (exportCancelled.get()) throw new java.io.IOException("Export cancelled");
            } catch (Exception ex) { failure = ex; }
            final Exception result = failure;
            temporary.delete();
            if (result != null) {
                try { getContentResolver().delete(destination, null, null); } catch (Exception ignored) { }
            }
            handler.post(() -> {
                exportInProgress = false; exportThread = null;
                if (isFinishing() || isDestroyed()) { exportDialog = null; return; }
                if (exportDialog != null && exportDialog.isShowing()) exportDialog.dismiss();
                exportDialog = null;
                if (result == null) {
                    toast("Export saved successfully");
                    if (status != null) status.setText(format + " export completed.");
                    if ("MP4".equals(format)) {
                        new AlertDialog.Builder(AnimationStudioActivity.this).setTitle("Animation exported")
                                .setMessage("Your MP4 is ready. Open it in Video Studio to combine it with footage, captions or additional edits?")
                                .setNegativeButton("Done", null)
                                .setPositiveButton("Open Video Studio", (dialog, which) -> {
                                    Intent intent = new Intent(AnimationStudioActivity.this, VideoStudioActivity.class);
                                    intent.putExtra("animation_export_uri", destination.toString());
                                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                    startActivity(intent);
                                }).show();
                    }
                } else if (!exportCancelled.get()) {
                    showError("Export failed", result.getMessage() == null ? "The export could not be completed. Your editable project is still saved." : result.getMessage());
                } else {
                    toast("Export cancelled. Your editable project is safe.");
                }
                exportCancelled.set(false);
            });
        }, "animation-export-worker");
        exportThread.start();
    }

    private void updateExportProgress(String message, int percent) {
        if (exportDialog != null && exportDialog.isShowing()) {
            exportDialog.setMessage(message); exportDialog.setProgress(percent);
        }
    }

    private void importProjectPackage(Uri source) {
        if (exportInProgress) { toast("Wait for the current export to finish first."); return; }
        ProgressDialog dialog = new ProgressDialog(this);
        dialog.setTitle("Importing animation"); dialog.setMessage("Checking project package and assets…");
        dialog.setIndeterminate(true); dialog.setCancelable(false); dialog.show();
        Thread worker = new Thread(() -> {
            AnimationProject imported = null; Exception failure = null;
            try { imported = store.importPackage(source); } catch (Exception ex) { failure = ex; }
            final AnimationProject result = imported; final Exception error = failure;
            handler.post(() -> {
                if (dialog.isShowing()) dialog.dismiss();
                if (error != null || result == null) {
                    showError("Import failed", error == null ? "The package could not be imported." : error.getMessage());
                    return;
                }
                project = result; activeLayer = project.firstLayer(); selectedObject = null; currentTimeMs = 0L;
                showEditor(); toast("Editable animation imported");
            });
        }, "animation-project-import");
        worker.start();
    }

    private String safeExportName(String value) {
        String name = value == null ? "animation" : value.trim();
        name = name.replaceAll("[^A-Za-z0-9 _-]", "").trim();
        if (name.isEmpty()) name = "animation";
        return name.length() > 60 ? name.substring(0, 60).trim() : name;
    }

    private void addAudioTimeline(LinearLayout root) {
        if (project == null || project.firstScene().audioClips.isEmpty()) return;
        StudioUi.add(root, StudioUi.text(this, "AUDIO TRACKS", 10, StudioUi.GREEN, true), this, 4);
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout rows = new LinearLayout(this); rows.setOrientation(LinearLayout.VERTICAL);
        int laneWidth = StudioUi.dp(this, 280);
        for (AnimationProject.AudioClip clip : project.firstScene().audioClips) {
            FrameLayout lane = new FrameLayout(this);
            lane.setMinimumWidth(laneWidth); lane.setBackground(StudioUi.shape(StudioUi.CARD, StudioUi.STROKE, 8, this));
            FrameLayout.LayoutParams laneParams = new FrameLayout.LayoutParams(laneWidth, StudioUi.dp(this, 34));
            laneParams.bottomMargin = StudioUi.dp(this, 4); lane.setLayoutParams(laneParams);
            long effective = clip.trimEndMs > clip.trimStartMs ? clip.trimEndMs - clip.trimStartMs : Math.max(500L, project.durationMs - clip.startMs);
            int left = (int) Math.round(Math.max(0L, Math.min(project.durationMs, clip.startMs)) / (double) Math.max(1L, project.durationMs) * laneWidth);
            int width = (int) Math.round(Math.min(project.durationMs, effective) / (double) Math.max(1L, project.durationMs) * laneWidth);
            width = Math.max(StudioUi.dp(this, 58), Math.min(laneWidth - left, width));
            TextView chip = StudioUi.text(this, clip.displayName + " · " + Math.round(clip.volume * 100) + "%", 10, StudioUi.TEXT, true);
            chip.setGravity(Gravity.CENTER_VERTICAL); chip.setSingleLine(true); chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
            chip.setPadding(StudioUi.dp(this, 7), 0, StudioUi.dp(this, 7), 0);
            chip.setBackground(StudioUi.shape(StudioUi.CARD_ALT, StudioUi.GOLD, 7, this));
            FrameLayout.LayoutParams chipParams = new FrameLayout.LayoutParams(width, StudioUi.dp(this, 30), Gravity.LEFT | Gravity.CENTER_VERTICAL);
            chipParams.leftMargin = Math.max(0, Math.min(laneWidth - width, left));
            lane.addView(chip, chipParams); chip.setOnClickListener(v -> editAudioClip(clip));
            rows.addView(lane);
        }
        scroll.addView(rows, new HorizontalScrollView.LayoutParams(laneWidth, -2));
        root.addView(scroll);
    }

    private String displayName(Uri uri) {
        String last = uri.getLastPathSegment();
        if (last == null || last.trim().isEmpty()) return "Audio track";
        int colon = last.lastIndexOf(':'); if (colon >= 0) last = last.substring(colon + 1);
        return last.length() > 42 ? last.substring(last.length() - 42) : last;
    }

    private void exitFocus() {
        focusCanvas = false;
        showEditor();
    }

    private void togglePlayback() {
        if (playing) { stopPlayback(); return; }
        if (currentTimeMs >= project.durationMs) currentTimeMs = 0;
        playing = true; playbackStartUptime = SystemClock.uptimeMillis(); playbackStartTimeMs = currentTimeMs;
        if (playbackControl != null) playbackControl.setText("Pause");
        Choreographer.getInstance().postFrameCallback(this);
        syncAudioAtCurrentTime();
        if (status != null) status.setText("Preview playing · frame timing is based on the project clock.");
        if (preview != null) preview.invalidate();
    }

    @Override public void doFrame(long frameTimeNanos) {
        if (!playing || project == null) return;
        long elapsed = Math.max(0L, SystemClock.uptimeMillis() - playbackStartUptime);
        currentTimeMs = Math.min(project.durationMs, playbackStartTimeMs + elapsed);
        syncAudioAtCurrentTime();
        Long audioTime = audioMasterTime();
        if (audioTime != null) {
            currentTimeMs = Math.min(project.durationMs, audioTime);
            // Rebase the fallback clock to the audio clock, so playback can continue
            // smoothly if the currently active audio clip ends before the animation.
            playbackStartTimeMs = currentTimeMs;
            playbackStartUptime = SystemClock.uptimeMillis();
        }
        if (timeline != null) timeline.setProgress((int) Math.min(timeline.getMax(), currentTimeMs));
        if (timeReadout != null) timeReadout.setText(formatTime(currentTimeMs) + " / " + formatTime(project.durationMs));
        if (preview != null) preview.invalidate();
        if (currentTimeMs >= project.durationMs) { stopPlayback(); return; }
        Choreographer.getInstance().postFrameCallback(this);
    }

    private void stopPlayback() {
        if (playbackControl != null) playbackControl.setText(focusCanvas ? "Play" : "▶ Preview");
        if (playing) Choreographer.getInstance().removeFrameCallback(this);
        playing = false;
        releaseAudioPlayers();
        if (preview != null) preview.invalidate();
    }

    /** Use a currently playing local audio clip as the preview clock when available. */
    private Long audioMasterTime() {
        if (project == null) return null;
        for (AnimationProject.AudioClip clip : project.firstScene().audioClips) {
            MediaPlayer player = audioPlayers.get(clip.id);
            if (player == null) continue;
            try {
                if (player.isPlaying()) {
                    long fromClip = Math.max(0L, player.getCurrentPosition() - clip.trimStartMs);
                    return Math.max(clip.startMs, clip.startMs + fromClip);
                }
            } catch (RuntimeException ignored) { }
        }
        return null;
    }

    private void syncAudioAtCurrentTime() {
        if (!playing || project == null) { releaseAudioPlayers(); return; }
        Set<String> shouldPlay = new HashSet<>();
        for (AnimationProject.AudioClip clip : project.firstScene().audioClips) {
            if (clip.uri == null || currentTimeMs < clip.startMs) continue;
            long duration = clip.trimEndMs > clip.trimStartMs ? clip.trimEndMs - clip.trimStartMs : project.durationMs;
            if (currentTimeMs >= clip.startMs + duration) continue;
            shouldPlay.add(clip.id);
            if (!audioPlayers.containsKey(clip.id) && !preparingPlayers.containsKey(clip.id)) prepareAudioClip(clip);
        }
        for (String id : new ArrayList<>(audioPlayers.keySet())) {
            if (!shouldPlay.contains(id)) releasePlayer(id);
        }
    }

    private void prepareAudioClip(AnimationProject.AudioClip clip) {
        try {
            MediaPlayer player = new MediaPlayer();
            preparingPlayers.put(clip.id, player);
            player.setDataSource(this, Uri.parse(clip.uri));
            player.setVolume(clip.volume, clip.volume);
            player.setOnPreparedListener(mp -> {
                preparingPlayers.remove(clip.id);
                if (!playing || project == null || currentTimeMs < clip.startMs) { safeRelease(mp); return; }
                long offset = clip.trimStartMs + Math.max(0L, currentTimeMs - clip.startMs);
                try { mp.seekTo((int)Math.min(Integer.MAX_VALUE, offset)); mp.start(); audioPlayers.put(clip.id, mp); }
                catch (RuntimeException ex) { safeRelease(mp); }
            });
            player.setOnErrorListener((mp, what, extra) -> { preparingPlayers.remove(clip.id); releasePlayer(clip.id); safeRelease(mp); return true; });
            player.prepareAsync();
        } catch (Exception ex) {
            MediaPlayer pending = preparingPlayers.remove(clip.id);
            if (pending != null) safeRelease(pending);
            toast("Could not play audio track: " + clip.displayName);
        }
    }

    private void releaseAudioPlayers() {
        for (String id : new ArrayList<>(audioPlayers.keySet())) releasePlayer(id);
        for (MediaPlayer pending : new ArrayList<>(preparingPlayers.values())) safeRelease(pending);
        preparingPlayers.clear();
    }

    private void releasePlayer(String id) {
        MediaPlayer player = audioPlayers.remove(id);
        if (player != null) safeRelease(player);
        MediaPlayer pending = preparingPlayers.remove(id);
        if (pending != null) safeRelease(pending);
    }

    private void safeRelease(MediaPlayer player) {
        try { if (player.isPlaying()) player.stop(); } catch (RuntimeException ignored) { }
        try { player.reset(); } catch (RuntimeException ignored) { }
        try { player.release(); } catch (RuntimeException ignored) { }
    }

    private void saveProject(boolean showFeedback) {
        if (project == null || saving) return;
        saving = true;
        try {
            store.save(project);
            if (showFeedback) toast("Animation project saved on this device.");
        } catch (Exception ex) {
            showError("Save failed", ex.getMessage());
        } finally { saving = false; }
    }

    private void remember(EditCommand command) {
        undo.push(command); redo.clear();
        while (undo.size() > 100) undo.removeLast(); // bound memory; ArrayDeque.push adds at the head
    }

    private void undoEdit() {
        if (undo.isEmpty()) { toast("Nothing to undo yet."); return; }
        EditCommand command = undo.pop(); command.undo(); redo.push(command);
        selectedObject = null; showEditor(); toast("Last edit undone");
    }

    private interface EditCommand { void undo(); void redo(); }
    private static final class AddObjectCommand implements EditCommand {
        final AnimationProject.Layer layer; final AnimationProject.AnimObject object;
        AddObjectCommand(AnimationProject.Layer layer, AnimationProject.AnimObject object) { this.layer = layer; this.object = object; }
        @Override public void undo() { layer.objects.remove(object); }
        @Override public void redo() { if (!layer.objects.contains(object)) layer.objects.add(object); }
    }
    private static final class AddCharacterCommand implements EditCommand {
        final AnimationProject.Layer layer; final AnimationProject.AnimObject root; final List<AnimationProject.AnimObject> parts;
        AddCharacterCommand(AnimationProject.Layer layer, AnimationProject.AnimObject root, List<AnimationProject.AnimObject> parts) { this.layer = layer; this.root = root; this.parts = new ArrayList<>(parts); }
        @Override public void undo() { layer.objects.remove(root); layer.objects.removeAll(parts); }
        @Override public void redo() { if (!layer.objects.contains(root)) layer.objects.add(root); for (AnimationProject.AnimObject p : parts) if (!layer.objects.contains(p)) layer.objects.add(p); }
    }
    private static final class RemoveObjectsCommand implements EditCommand {
        final AnimationProject.Layer layer;
        final List<AnimationProject.AnimObject> objects;
        final List<Integer> positions;
        RemoveObjectsCommand(AnimationProject.Layer layer, List<AnimationProject.AnimObject> objects, List<Integer> positions) {
            this.layer = layer; this.objects = new ArrayList<>(objects); this.positions = new ArrayList<>(positions);
        }
        @Override public void undo() {
            for (int i = 0; i < objects.size(); i++) {
                AnimationProject.AnimObject object = objects.get(i);
                if (layer.objects.contains(object)) continue;
                int position = Math.max(0, Math.min(positions.get(i), layer.objects.size()));
                layer.objects.add(position, object);
            }
        }
        @Override public void redo() { layer.objects.removeAll(objects); }
    }
    /** Snapshot of the user-editable scalar properties of one object. */
    private static final class ObjectState {
        final String name, text; final int color; final float width, height;
        private ObjectState(AnimationProject.AnimObject o) { name = o.name; text = o.text; color = o.color; width = o.width; height = o.height; }
        static ObjectState capture(AnimationProject.AnimObject o) { return new ObjectState(o); }
        void apply(AnimationProject.AnimObject o) { o.name = name; o.text = text; o.color = color; o.width = width; o.height = height; }
    }
    private final class PropertyCommand implements EditCommand {
        final AnimationProject.AnimObject object; final ObjectState before, after;
        PropertyCommand(AnimationProject.AnimObject object, ObjectState before, ObjectState after) { this.object = object; this.before = before; this.after = after; }
        @Override public void undo() { before.apply(object); scheduleAutosave(); }
        @Override public void redo() { after.apply(object); scheduleAutosave(); }
    }
    /** Snapshot of the scene's audio clip list (same clip instances, their editable fields copied). */
    private static final class AudioState {
        final List<AnimationProject.AudioClip> clips = new ArrayList<>();
        final List<long[]> times = new ArrayList<>(); // startMs, trimStartMs, trimEndMs
        final List<Float> volumes = new ArrayList<>();
    }
    private AudioState captureAudio() {
        AudioState state = new AudioState();
        for (AnimationProject.AudioClip c : project.firstScene().audioClips) {
            state.clips.add(c); state.times.add(new long[]{c.startMs, c.trimStartMs, c.trimEndMs}); state.volumes.add(c.volume);
        }
        return state;
    }
    private void restoreAudio(AudioState state) {
        List<AnimationProject.AudioClip> list = project.firstScene().audioClips;
        for (AnimationProject.AudioClip c : new ArrayList<>(list)) releasePlayer(c.id);
        list.clear();
        for (int i = 0; i < state.clips.size(); i++) {
            AnimationProject.AudioClip c = state.clips.get(i);
            c.startMs = state.times.get(i)[0]; c.trimStartMs = state.times.get(i)[1]; c.trimEndMs = state.times.get(i)[2];
            c.volume = state.volumes.get(i);
            releasePlayer(c.id); list.add(c);
        }
        scheduleAutosave();
    }
    private final class AudioCommand implements EditCommand {
        final AudioState before, after;
        AudioCommand(AudioState before, AudioState after) { this.before = before; this.after = after; }
        @Override public void undo() { restoreAudio(before); }
        @Override public void redo() { restoreAudio(after); }
    }
    private static final class AddFrameCommand implements EditCommand {
        final AnimationProject.AnimObject object; final AnimationProject.DrawingFrame frame;
        AddFrameCommand(AnimationProject.AnimObject object, AnimationProject.DrawingFrame frame) { this.object = object; this.frame = frame; }
        @Override public void undo() { object.drawingFrames.remove(frame); }
        @Override public void redo() { if (!object.drawingFrames.contains(frame)) object.drawingFrames.add(frame); }
    }

    private void refreshSelectionStatus() {
        if (selectedLabel != null) selectedLabel.setText(selectedObject == null ? "No object selected" : selectedObject.name);
        if (objectActionsBar != null) objectActionsBar.setVisibility(selectedObject == null ? View.GONE : View.VISIBLE);
        if (autoKeyRow != null) autoKeyRow.setVisibility(selectedObject == null ? View.GONE : View.VISIBLE);
        updateKeyframeStrip();
        if (status == null) return;
        if (selectedObject == null) status.setText(drawMode ? "DRAW MODE · Touch and drag on the canvas" : "Select a tool, then preview your animation.");
        else status.setText("Selected: " + selectedObject.name + (drawMode ? " · draw mode enabled" : " · editable"));
    }

    private void scheduleAutosave() {
        handler.removeCallbacks(autosaveTask);
        handler.postDelayed(autosaveTask, 650L);
    }

    private void redoEdit() {
        if (redo.isEmpty()) { toast("Nothing to redo yet."); return; }
        EditCommand command = redo.pop(); command.redo(); undo.push(command);
        showEditor(); toast("Last edit restored");
    }

    private String relativeTime(long when) {
        long days = Math.max(0L, (System.currentTimeMillis() - when) / 86_400_000L);
        if (days == 0) return "today"; if (days == 1) return "yesterday"; return days + " days ago";
    }

    private String formatTime(long ms) { return String.format(Locale.ROOT, "%d:%02d.%d", ms / 60000L, (ms / 1000L) % 60L, (ms % 1000L) / 100L); }

    private void showInfo(String title, String message) { new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("OK", null).show(); }
    private void showError(String title, String message) { new AlertDialog.Builder(this).setTitle(title).setMessage(message == null ? "An unexpected problem occurred." : message).setPositiveButton("OK", null).show(); }
    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show(); }

    @Override public void onBackPressed() {
        if (focusCanvas) { exitFocus(); return; }
        if (project != null) { saveProject(false); stopPlayback(); project = null; selectedObject = null; showHome(); }
        else super.onBackPressed();
    }

    @Override protected void onPause() { stopPlayback(); saveProject(false); super.onPause(); }
    @Override protected void onDestroy() {
        if (exportInProgress) {
            exportCancelled.set(true);
            if (exportThread != null) exportThread.interrupt();
            if (exportDialog != null && exportDialog.isShowing()) exportDialog.dismiss();
        }
        handler.removeCallbacks(autosaveTask);
        stopPlayback(); renderer.clearImageCache();
        if (currentPickedBitmap != null && !currentPickedBitmap.isRecycled()) currentPickedBitmap.recycle();
        super.onDestroy();
    }

    private final class AnimationPreviewView extends View {
        AnimationPreviewView() { super(AnimationStudioActivity.this); setLayerType(View.LAYER_TYPE_SOFTWARE, null); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            renderer.draw(canvas, project, currentTimeMs, getWidth(), getHeight(), onionSkin, this::resolveImage);
        }
        private Bitmap resolveImage(String uri) {
            if (uri == null) return null;
            try (InputStream first = getContentResolver().openInputStream(Uri.parse(uri))) {
                if (first == null) return null;
                BitmapFactory.Options bounds = new BitmapFactory.Options(); bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeStream(first, null, bounds);
                int maxSide = Math.max(bounds.outWidth, bounds.outHeight);
                int sample = 1; while (maxSide / sample > 1000) sample *= 2;
                try (InputStream second = getContentResolver().openInputStream(Uri.parse(uri))) {
                    if (second == null) return null;
                    BitmapFactory.Options options = new BitmapFactory.Options(); options.inSampleSize = sample;
                    options.inPreferredConfig = Bitmap.Config.ARGB_8888;
                    return BitmapFactory.decodeStream(second, null, options);
                }
            } catch (Exception ignored) { return null; }
        }
        private AnimationProject.AnimObject movingObject;
        private float downSceneX, downSceneY, originalX, originalY, dragStartX, dragStartY;
        private long dragLocalTime;
        private List<AnimationProject.Keyframe> originalKeyframes = new ArrayList<>();
        private boolean hasMoved;

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (project == null) return super.onTouchEvent(event);
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN && getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            float scale = Math.min(getWidth() / (float) project.canvasWidth, getHeight() / (float) project.canvasHeight);
            float left = (getWidth() - project.canvasWidth * scale) / 2f;
            float top = (getHeight() - project.canvasHeight * scale) / 2f;
            float x = (event.getX() - left) / Math.max(.001f, scale) - project.canvasWidth / 2f;
            float y = (event.getY() - top) / Math.max(.001f, scale) - project.canvasHeight / 2f;
            if (!drawMode) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        if (playing) stopPlayback();
                        movingObject = hitTest(x, y);
                        selectedObject = movingObject;
                        downSceneX = x; downSceneY = y; hasMoved = false;
                        originalX = movingObject == null ? 0f : movingObject.x;
                        originalY = movingObject == null ? 0f : movingObject.y;
                        dragLocalTime = movingObject == null ? 0L : Math.max(0L, currentTimeMs - movingObject.startMs);
                        dragStartX = movingObject == null ? 0f : AnimationEvaluator.valueAt(movingObject, "x", dragLocalTime, movingObject.x);
                        dragStartY = movingObject == null ? 0f : AnimationEvaluator.valueAt(movingObject, "y", dragLocalTime, movingObject.y);
                        originalKeyframes = movingObject == null ? new ArrayList<>() : copyKeyframes(movingObject.keyframes);
                        refreshSelectionStatus(); updateKeyframeStrip(); invalidate(); return true;
                    case MotionEvent.ACTION_MOVE:
                        if (movingObject != null && event.getPointerCount() == 1) {
                            float dx = x - downSceneX, dy = y - downSceneY;
                            if (Math.abs(dx) > 2f || Math.abs(dy) > 2f) hasMoved = true;
                            if (hasMoved) {
                                if (autoKey) {
                                    movingObject.keyframes.clear(); movingObject.keyframes.addAll(copyKeyframes(originalKeyframes));
                                    replaceKeyframe(movingObject, "x", dragLocalTime, dragStartX + dx, "LINEAR");
                                    replaceKeyframe(movingObject, "y", dragLocalTime, dragStartY + dy, "LINEAR");
                                } else {
                                    movingObject.x = originalX + dx; movingObject.y = originalY + dy;
                                    movingObject.keyframes.clear();
                                    for (AnimationProject.Keyframe key : originalKeyframes) {
                                        float shifted = key.value;
                                        if ("x".equals(key.property)) shifted += dx;
                                        else if ("y".equals(key.property)) shifted += dy;
                                        movingObject.keyframes.add(new AnimationProject.Keyframe(key.property, key.timeMs, shifted, key.easing));
                                    }
                                }
                                invalidate(); refreshSelectionStatus();
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (movingObject != null && hasMoved) {
                            remember(new MoveObjectCommand(movingObject, originalX, originalY, originalKeyframes,
                                    movingObject.x, movingObject.y, copyKeyframes(movingObject.keyframes)));
                            scheduleAutosave();
                        }
                        movingObject = null; updateKeyframeStrip(); performClick(); return true;
                    default: return true;
                }
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (playing) stopPlayback();
                    ensureDrawingObject();
                    int frameIndex = AnimationEvaluator.at(project, currentTimeMs).objects.stream()
                            .filter(item -> item.source == selectedObject).mapToInt(item -> item.drawingFrameIndex).findFirst().orElse(0);
                    if (selectedObject.drawingFrames.isEmpty()) selectedObject.drawingFrames.add(new AnimationProject.DrawingFrame());
                    liveFrame = selectedObject.drawingFrames.get(Math.max(0, Math.min(frameIndex, selectedObject.drawingFrames.size() - 1)));
                    liveStroke = new AnimationProject.Stroke(); liveStroke.color = brushColor;
                    liveStroke.erase = eraserMode; liveStroke.width = brushWidth;
                    liveStroke.points.add(new AnimationProject.Point(x, y)); liveFrame.strokes.add(liveStroke);
                    remember(new StrokeCommand(liveFrame, liveStroke)); invalidate(); return true;
                case MotionEvent.ACTION_MOVE:
                    if (liveStroke != null) { for (int i = 0; i < event.getHistorySize(); i++) liveStroke.points.add(new AnimationProject.Point(
                            (event.getHistoricalX(i) - left) / Math.max(.001f, scale) - project.canvasWidth / 2f,
                            (event.getHistoricalY(i) - top) / Math.max(.001f, scale) - project.canvasHeight / 2f));
                        liveStroke.points.add(new AnimationProject.Point(x, y)); invalidate(); }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    liveStroke = null; liveFrame = null; scheduleAutosave(); invalidate(); performClick(); return true;
                default: return true;
            }
        }
        private AnimationProject.AnimObject hitTest(float x, float y) {
            List<AnimationEvaluator.EvaluatedObject> items = AnimationEvaluator.at(project, currentTimeMs).objects;
            // Prefer concrete parts when the user taps an actual part.
            for (int i = items.size() - 1; i >= 0; i--) {
                AnimationEvaluator.EvaluatedObject item = items.get(i);
                AnimationProject.AnimObject object = item.source;
                if ("GROUP".equals(object.type)) continue;
                float halfW = Math.max(22f, Math.abs(object.width * item.scaleX) / 2f);
                float halfH = Math.max(22f, Math.abs(object.height * item.scaleY) / 2f);
                if (Math.abs(x - item.x) <= halfW && Math.abs(y - item.y) <= halfH) return object;
            }
            // Empty space within a character's visible bounds selects its root, so the
            // whole character can be repositioned without stealing direct limb taps.
            for (int i = items.size() - 1; i >= 0; i--) {
                AnimationProject.AnimObject rootObject = items.get(i).source;
                if (!"GROUP".equals(rootObject.type)) continue;
                float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
                float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
                for (AnimationEvaluator.EvaluatedObject child : items) {
                    if (!rootObject.id.equals(child.source.parentId)) continue;
                    float halfW = Math.max(22f, Math.abs(child.source.width * child.scaleX) / 2f);
                    float halfH = Math.max(22f, Math.abs(child.source.height * child.scaleY) / 2f);
                    minX = Math.min(minX, child.x - halfW); maxX = Math.max(maxX, child.x + halfW);
                    minY = Math.min(minY, child.y - halfH); maxY = Math.max(maxY, child.y + halfH);
                }
                if (minX != Float.POSITIVE_INFINITY && x >= minX && x <= maxX && y >= minY && y <= maxY) return rootObject;
            }
            return null;
        }
        @Override public boolean performClick() { super.performClick(); return true; }
    }

    private static final class MoveObjectCommand implements EditCommand {
        final AnimationProject.AnimObject object;
        final float fromX, fromY, toX, toY;
        final List<AnimationProject.Keyframe> beforeKeys, afterKeys;
        MoveObjectCommand(AnimationProject.AnimObject object, float fromX, float fromY,
                          List<AnimationProject.Keyframe> beforeKeys, float toX, float toY,
                          List<AnimationProject.Keyframe> afterKeys) {
            this.object = object; this.fromX = fromX; this.fromY = fromY; this.toX = toX; this.toY = toY;
            this.beforeKeys = copyKeyframes(beforeKeys); this.afterKeys = copyKeyframes(afterKeys);
        }
        @Override public void undo() { object.x = fromX; object.y = fromY; restoreKeys(object, beforeKeys); }
        @Override public void redo() { object.x = toX; object.y = toY; restoreKeys(object, afterKeys); }
    }

    private static final class KeyframesCommand implements EditCommand {
        final AnimationProject.AnimObject object;
        final List<AnimationProject.Keyframe> before, after;
        KeyframesCommand(AnimationProject.AnimObject object, List<AnimationProject.Keyframe> before,
                         List<AnimationProject.Keyframe> after) {
            this.object = object; this.before = copyKeyframes(before); this.after = copyKeyframes(after);
        }
        @Override public void undo() { restoreKeys(object, before); }
        @Override public void redo() { restoreKeys(object, after); }
    }

    private static void restoreKeys(AnimationProject.AnimObject object, List<AnimationProject.Keyframe> keys) {
        object.keyframes.clear(); object.keyframes.addAll(copyKeyframes(keys));
    }

    private static final class ReplaceStrokesCommand implements EditCommand {
        final AnimationProject.DrawingFrame frame;
        final List<AnimationProject.Stroke> before, after;
        ReplaceStrokesCommand(AnimationProject.DrawingFrame frame, List<AnimationProject.Stroke> before, List<AnimationProject.Stroke> after) {
            this.frame = frame; this.before = new ArrayList<>(before); this.after = new ArrayList<>(after);
        }
        @Override public void undo() { frame.strokes.clear(); frame.strokes.addAll(before); }
        @Override public void redo() { frame.strokes.clear(); frame.strokes.addAll(after); }
    }

    private static final class StrokeCommand implements EditCommand {
        final AnimationProject.DrawingFrame frame; final AnimationProject.Stroke stroke;
        StrokeCommand(AnimationProject.DrawingFrame frame, AnimationProject.Stroke stroke) { this.frame = frame; this.stroke = stroke; }
        @Override public void undo() { frame.strokes.remove(stroke); }
        @Override public void redo() { if (!frame.strokes.contains(stroke)) frame.strokes.add(stroke); }
    }
}
