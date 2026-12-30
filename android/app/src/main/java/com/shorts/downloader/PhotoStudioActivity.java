package com.shorts.downloader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ScrollView;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Offline bitmap editor with sampled loading to stay usable on low-memory devices. */
public final class PhotoStudioActivity extends EdgeToEdgeActivity {
    private static final int PICK_IMAGE = 810;
    private static final int SAVE_IMAGE = 811;
    private static final int SAVE_PNG = 812;
    private static final int SAVE_WEBP = 813;
    /** Longest side written on export. The on-screen preview is smaller to save memory. */
    private static final int EXPORT_MAX_SIDE = 4096;
    private static final int MAX_HISTORY_STATES = 30;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ArrayList<View> editingControls = new ArrayList<>();
    private final ArrayList<SeekBar> editSliders = new ArrayList<>();
    private final ArrayList<Integer> editSliderDefaults = new ArrayList<>();
    private final java.util.HashMap<String, TextView> editSliderLabels = new java.util.HashMap<>();
    private ImageView preview;
    private TextView status;
    private TextView imageInfo;
    private TextView emptyPrompt;
    private View emptyPlaceholder;
    private android.widget.Button saveButton;
    private android.widget.Button cropButton;
    private android.widget.Button textPlateButton;
    private android.widget.Button undoButton;
    private android.widget.Button redoButton;
    private Bitmap original;
    private Bitmap rendered;
    private Uri inputUri;
    private volatile int sourceWidth, sourceHeight;
    private int rotation;
    private boolean flipped;
    private float cropAspect = 0f; // 0 keeps the source composition; otherwise width / height.
    private String filterPreset = "Original";
    private TextView filterSelection;
    private float brightness;
    private float saturation = 1f;
    private float contrast = 1f;
    private float temperature = 0f; // -45 cool, +45 warm.
    private float vignette = 0f;
    private int frameColor = Color.TRANSPARENT;
    private String caption = "";
    private int captionColor = Color.WHITE;
    private int captionPosition = 2; // 0 top, 1 centre, 2 bottom.
    private boolean captionPlate = true;
    private boolean compareOriginal;
    private Bitmap sample;
    private ImageView adjustmentPreview;
    private final java.util.Map<String, android.widget.Button> looks = new java.util.LinkedHashMap<>();
    private boolean busy;
    private boolean suppressHistory;
    private EditState lastRenderedState;
    private final ArrayList<EditState> undoHistory = new ArrayList<>();
    private final ArrayList<EditState> redoHistory = new ArrayList<>();
    private final LinkedHashMap<String, View> toolPanels = new LinkedHashMap<>();
    private final LinkedHashMap<String, View> toolDockItems = new LinkedHashMap<>();
    private LinearLayout editorPanelHost;
    private ScrollView editorScroll;
    private String activeToolPanel;

    /** A compact, bitmap-free snapshot makes undo safe on low-memory Android phones. */
    private static final class EditState {
        int rotation, captionColor, captionPosition, frameColor;
        boolean flipped, captionPlate;
        float cropAspect, brightness, saturation, contrast, temperature, vignette;
        String caption, filterPreset;
        EditState copy() {
            EditState c = new EditState();
            c.rotation = rotation; c.captionColor = captionColor; c.captionPosition = captionPosition;
            c.frameColor = frameColor; c.flipped = flipped; c.captionPlate = captionPlate;
            c.cropAspect = cropAspect; c.brightness = brightness; c.saturation = saturation;
            c.contrast = contrast; c.temperature = temperature; c.vignette = vignette;
            c.caption = caption; c.filterPreset = filterPreset; return c;
        }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(StudioUi.BG);
        getWindow().setNavigationBarColor(StudioUi.BG);

        LinearLayout content = StudioUi.root(this);
        StudioUi.add(content, StudioUi.backLink(this, "Media Studio", this::finish), this, 14);
        StudioUi.add(content, StudioUi.hero(this, "IMAGE EDITOR", "Photo Studio",
                "Make a clean edit and save it as a new image. The original file is never overwritten."), this, 14);

        StudioUi.add(content, StudioUi.section(this, "Preview", "Choose an image to see it here."), this, 9);
        LinearLayout imageCard = StudioUi.card(this);
        FrameLayout stage = new FrameLayout(this);
        stage.setBackground(StudioUi.shape(StudioUi.PREVIEW_BG, StudioUi.STROKE, 16, this));
        stage.setClipToOutline(true);
        preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setBackgroundColor(Color.TRANSPARENT);
        preview.setContentDescription("Photo edit preview");
        preview.setOnClickListener(v -> {
            if (busy || original == null) return;
            compareOriginal = !compareOriginal;
            showBitmap();
        });
        FrameLayout.LayoutParams imageParams = new FrameLayout.LayoutParams(-1, -1);
        stage.addView(preview, imageParams);
        LinearLayout placeholder = new LinearLayout(this);
        placeholder.setOrientation(LinearLayout.VERTICAL);
        placeholder.setGravity(Gravity.CENTER);
        placeholder.setOnClickListener(v -> pickImage());
        placeholder.setFocusable(true);
        placeholder.setContentDescription("Choose a photo to start editing");
        placeholder.setPadding(StudioUi.dp(this, 24), StudioUi.dp(this, 18), StudioUi.dp(this, 24), StudioUi.dp(this, 18));
        TextView placeholderIcon = StudioUi.text(this, "＋", 34, StudioUi.GREEN, true);
        placeholderIcon.setGravity(Gravity.CENTER);
        placeholder.addView(placeholderIcon, new LinearLayout.LayoutParams(-1, StudioUi.dp(this, 45)));
        emptyPrompt = StudioUi.text(this, "Choose a photo to start", 15, StudioUi.TEXT, true);
        emptyPrompt.setGravity(Gravity.CENTER);
        placeholder.addView(emptyPrompt);
        TextView placeholderHint = StudioUi.text(this, "JPG · PNG · other supported image types", 11, StudioUi.MUTED, false);
        placeholderHint.setGravity(Gravity.CENTER);
        placeholder.addView(placeholderHint);
        emptyPlaceholder = placeholder;
        stage.addView(placeholder, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        imageCard.addView(stage, new LinearLayout.LayoutParams(-1, StudioUi.stageHeight(this, 38)));
        imageInfo = StudioUi.text(this, "NO IMAGE SELECTED", 10, StudioUi.MUTED, true);
        imageInfo.setLetterSpacing(.09f);
        imageInfo.setPadding(0, StudioUi.dp(this, 12), 0, 0);
        imageCard.addView(imageInfo);
        StudioUi.add(content, imageCard, this, 12);

        LinearLayout primary = StudioUi.row(this);
        android.widget.Button choose = StudioUi.button(this, "Choose photo", true);
        choose.setOnClickListener(v -> pickImage());
        saveButton = StudioUi.button(this, "Save a copy", false);
        saveButton.setEnabled(false);
        saveButton.setAlpha(.48f);
        saveButton.setOnClickListener(v -> saveCopy());
        StudioUi.equalWeight(primary, choose, this, 8);
        StudioUi.equalWeight(primary, saveButton, this, 0);
        StudioUi.add(content, primary, this, 8);
        LinearLayout historyRow = StudioUi.row(this);
        undoButton = StudioUi.button(this, "↶ Undo", false);
        redoButton = StudioUi.button(this, "↷ Redo", false);
        undoButton.setEnabled(false); undoButton.setAlpha(.48f);
        redoButton.setEnabled(false); redoButton.setAlpha(.48f);
        undoButton.setOnClickListener(v -> undoEdit());
        redoButton.setOnClickListener(v -> redoEdit());
        StudioUi.equalWeight(historyRow, undoButton, this, 8);
        StudioUi.equalWeight(historyRow, redoButton, this, 0);
        editingControls.add(undoButton); editingControls.add(redoButton);
        StudioUi.add(content, historyRow, this, 13);

        StudioUi.add(content, StudioUi.section(this, "Quick edits", "Tap a tool to apply it to the preview."), this, 9);
        LinearLayout transformCard = StudioUi.card(this);
        LinearLayout transforms = StudioUi.row(this);
        android.widget.Button rotate = StudioUi.button(this, "Rotate", false);
        rotate.setOnClickListener(v -> { rotation = (rotation + 90) % 360; renderEdits(); });
        editingControls.add(rotate);
        rotate.setEnabled(false);
        rotate.setAlpha(.48f);
        android.widget.Button flip = StudioUi.button(this, "Flip", false);
        flip.setOnClickListener(v -> { flipped = !flipped; renderEdits(); });
        editingControls.add(flip);
        flip.setEnabled(false);
        flip.setAlpha(.48f);
        cropButton = StudioUi.button(this, "Crop", false);
        cropButton.setText("Reset crop");
        cropButton.setOnClickListener(v -> { cropAspect = 0f; cropButton.setText("Reset crop"); renderEdits(); });
        editingControls.add(cropButton);
        cropButton.setEnabled(false);
        cropButton.setAlpha(.48f);
        StudioUi.equalWeight(transforms, rotate, this, 6);
        StudioUi.equalWeight(transforms, flip, this, 6);
        StudioUi.equalWeight(transforms, cropButton, this, 0);
        transformCard.addView(transforms);
        LinearLayout textRow = StudioUi.row(this);
        android.widget.Button addText = StudioUi.button(this, "Add caption", false);
        addText.setOnClickListener(v -> askCaption());
        editingControls.add(addText);
        addText.setEnabled(false);
        addText.setAlpha(.48f);
        android.widget.Button compare = StudioUi.button(this, "Hold to compare", false);
        compare.setOnTouchListener((v, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_DOWN) { compareOriginal = true; showBitmap(); return true; }
            if (event.getAction() == android.view.MotionEvent.ACTION_UP || event.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                compareOriginal = false; showBitmap(); return true;
            }
            return true;
        });
        editingControls.add(compare);
        compare.setEnabled(false);
        compare.setAlpha(.48f);
        StudioUi.equalWeight(textRow, addText, this, 8);
        StudioUi.equalWeight(textRow, compare, this, 0);
        LinearLayout.LayoutParams textRowParams = new LinearLayout.LayoutParams(-1, -2);
        textRowParams.topMargin = StudioUi.dp(this, 9);
        transformCard.addView(textRow, textRowParams);
        LinearLayout styleRow = StudioUi.row(this);
        android.widget.Button textStyle = StudioUi.button(this, "Text style", false);
        textStyle.setOnClickListener(v -> askTextStyle());
        editingControls.add(textStyle); textStyle.setEnabled(false); textStyle.setAlpha(.48f);
        textPlateButton = StudioUi.button(this, "Text plate: On", false);
        textPlateButton.setOnClickListener(v -> {
            captionPlate = !captionPlate;
            textPlateButton.setText("Text plate: " + (captionPlate ? "On" : "Off"));
            renderEdits();
        });
        editingControls.add(textPlateButton); textPlateButton.setEnabled(false); textPlateButton.setAlpha(.48f);
        StudioUi.equalWeight(styleRow, textStyle, this, 8);
        StudioUi.equalWeight(styleRow, textPlateButton, this, 0);
        LinearLayout.LayoutParams styleRowParams = new LinearLayout.LayoutParams(-1, -2);
        styleRowParams.topMargin = StudioUi.dp(this, 9);
        transformCard.addView(styleRow, styleRowParams);
        transformCard.removeView(textRow);
        transformCard.removeView(styleRow);
        LinearLayout textCard = StudioUi.card(this);
        textCard.addView(textRow);
        textCard.addView(styleRow);
        StudioUi.add(content, transformCard, this, 15);

        StudioUi.add(content, StudioUi.section(this, "Crop & composition", "Use a standard frame for social posts, stories or landscape images."), this, 8);
        LinearLayout cropCard = StudioUi.card(this);
        HorizontalScrollView cropRail = new HorizontalScrollView(this);
        cropRail.setHorizontalScrollBarEnabled(false);
        LinearLayout cropOptions = new LinearLayout(this); cropOptions.setOrientation(LinearLayout.HORIZONTAL);
        addCropOption(cropOptions, "Original", 0f);
        addCropOption(cropOptions, "Square 1:1", 1f);
        addCropOption(cropOptions, "Portrait 4:5", .8f);
        addCropOption(cropOptions, "Story 9:16", 9f / 16f);
        addCropOption(cropOptions, "Landscape 16:9", 16f / 9f);
        cropRail.addView(cropOptions);
        cropCard.addView(cropRail);
        StudioUi.add(content, cropCard, this, 13);

        StudioUi.add(content, StudioUi.section(this, "Looks", "Apply a colour grade, then fine-tune it with the sliders below."), this, 8);
        LinearLayout filterCard = StudioUi.card(this);
        filterSelection = StudioUi.text(this, "CURRENT LOOK  ·  ORIGINAL", 10, StudioUi.GREEN, true);
        filterSelection.setLetterSpacing(.08f);
        StudioUi.add(filterCard, filterSelection, this, 10);
        HorizontalScrollView filterRail = new HorizontalScrollView(this);
        filterRail.setHorizontalScrollBarEnabled(false);
        LinearLayout filterOptions = new LinearLayout(this); filterOptions.setOrientation(LinearLayout.HORIZONTAL);
        addFilterOption(filterOptions, "Original");
        addFilterOption(filterOptions, "Vivid");
        addFilterOption(filterOptions, "Mono");
        addFilterOption(filterOptions, "Warm");
        addFilterOption(filterOptions, "Cool");
        addFilterOption(filterOptions, "Fade");
        addFilterOption(filterOptions, "Vintage");
        filterRail.addView(filterOptions);
        filterCard.addView(filterRail);
        android.widget.Button resetAll = StudioUi.button(this, "Reset all edits", false);
        resetAll.setOnClickListener(v -> resetEdits());
        editingControls.add(resetAll); resetAll.setEnabled(false); resetAll.setAlpha(.48f);
        LinearLayout.LayoutParams resetP = new LinearLayout.LayoutParams(-1, -2);
        resetP.topMargin = StudioUi.dp(this, 10);
        filterCard.addView(resetAll, resetP);
        StudioUi.add(content, filterCard, this, 13);

        StudioUi.add(content, StudioUi.section(this, "Frame presets", "Add a clean edge to finish a social post or photo."), this, 8);
        LinearLayout frameCard = StudioUi.card(this);
        HorizontalScrollView frameRail = new HorizontalScrollView(this);
        frameRail.setHorizontalScrollBarEnabled(false);
        LinearLayout frameOptions = new LinearLayout(this); frameOptions.setOrientation(LinearLayout.HORIZONTAL);
        addFrameOption(frameOptions, "None", Color.TRANSPARENT);
        addFrameOption(frameOptions, "White", Color.WHITE);
        addFrameOption(frameOptions, "Black", Color.BLACK);
        addFrameOption(frameOptions, "Gold", Color.rgb(236, 201, 129));
        addFrameOption(frameOptions, "Teal", Color.rgb(74, 192, 165));
        frameRail.addView(frameOptions); frameCard.addView(frameRail);
        StudioUi.add(content, frameCard, this, 13);

        StudioUi.add(content, StudioUi.section(this, "Light & colour", "Changes appear in the preview after you release each slider."), this, 8);
        int sliderCardsStart = content.getChildCount();
        addSlider(content, "Brightness", -60, 60, 100, (value) -> { brightness = value; });
        addSlider(content, "Contrast", 0, 200, 100, (value) -> { contrast = value / 100f; });
        addSlider(content, "Saturation", 0, 200, 100, (value) -> { saturation = value / 100f; });
        addSlider(content, "Temperature", -45f, 45f, 100, (value) -> { temperature = value; });
        addSlider(content, "Vignette", 0f, .82f, 0, (value) -> { vignette = value; });
        LinearLayout adjustCard = StudioUi.card(this);
        adjustmentPreview = new ImageView(this);
        adjustmentPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        adjustmentPreview.setContentDescription("Live adjustment preview");
        adjustCard.addView(adjustmentPreview, new LinearLayout.LayoutParams(-1, StudioUi.dp(this, 150)));
        ArrayList<View> sliderCards = new ArrayList<>();
        for (int i = sliderCardsStart; i < content.getChildCount(); i++) sliderCards.add(content.getChildAt(i));
        for (View sliderCard : sliderCards) {
            content.removeView(sliderCard);
            adjustCard.addView(sliderCard);
        }
        status = StudioUi.status(this, "Choose a photo to unlock editing and export.");

        // Rebuild the screen around the image preview and a compact tool dock. Keep detailed controls
        // in one-at-a-time panels instead of exposing every slider and description on first entry.
        content.removeAllViews();
        StudioUi.add(content, StudioUi.compactHeader(this, "Photo Studio", this::finish,
                () -> startActivity(new Intent(this, MediaToolsGuideActivity.class))), this, 10);
        StudioUi.add(content, StudioUi.text(this,
                "Choose a photo, pick a tool, then save a copy.", 12, StudioUi.MUTED, false), this, 12);
        StudioUi.add(content, imageCard, this, 8);
        StudioUi.add(content, primary, this, 7);
        StudioUi.add(content, historyRow, this, 9);
        TextView toolsLabel = StudioUi.text(this, "Editing tools", 14, StudioUi.TEXT, true);
        toolsLabel.setLetterSpacing(.15f);
        toolsLabel.setPadding(StudioUi.dp(this, 2), StudioUi.dp(this, 2), 0, StudioUi.dp(this, 7));
        StudioUi.add(content, toolsLabel, this, 0);
        LinearLayout toolRow = StudioUi.row(this);
        toolRow.setOrientation(LinearLayout.VERTICAL);
        addDockTool(toolRow, "transform", R.drawable.ic_tool_transform, "Transform");
        addDockTool(toolRow, "crop", R.drawable.ic_tool_crop, "Crop");
        addDockTool(toolRow, "looks", R.drawable.ic_tool_looks, "Looks");
        addDockTool(toolRow, "adjust", R.drawable.ic_tool_adjust, "Adjust");
        addDockTool(toolRow, "frame", R.drawable.ic_tool_frame, "Frame");
        addDockTool(toolRow, "text", R.drawable.ic_tool_text, "Text");
        StudioUi.add(content, toolRow, this, 11);
        editorPanelHost = new LinearLayout(this);
        editorPanelHost.setOrientation(LinearLayout.VERTICAL);
        registerToolPanel("transform", "Transform", R.drawable.ic_tool_transform, transformCard);
        registerToolPanel("crop", "Crop & composition", R.drawable.ic_tool_crop, cropCard);
        registerToolPanel("looks", "Looks", R.drawable.ic_tool_looks, filterCard);
        registerToolPanel("adjust", "Light & colour", R.drawable.ic_tool_adjust, adjustCard);
        registerToolPanel("frame", "Frames", R.drawable.ic_tool_frame, frameCard);
        registerToolPanel("text", "Text & captions", R.drawable.ic_tool_text, textCard);
        StudioUi.add(content, editorPanelHost, this, 9);
        StudioUi.add(content, status, this, 8);

        editorScroll = StudioUi.mountEditor(this, content, historyRow);
        for (int i = 1; i < content.getChildCount(); i++) StudioUi.animateIn(this, content.getChildAt(i), Math.min(120, i * 15));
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

    private interface SliderChange { void set(float value); }

    private void addCropOption(LinearLayout parent, String title, float aspect) {
        android.widget.Button option = StudioUi.button(this, title, false);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.rightMargin = StudioUi.dp(this, 7);
        parent.addView(option, p);
        option.setOnClickListener(v -> {
            cropAspect = aspect;
            cropButton.setText(aspect > 0f ? "Reset crop" : "Reset crop");
            status.setText("Crop frame: " + title + ". Preview will be recentered; your original stays untouched.");
            renderEdits();
        });
        editingControls.add(option); option.setEnabled(false); option.setAlpha(.48f);
    }

    private void addFilterOption(LinearLayout parent, String title) {
        android.widget.Button option = StudioUi.button(this, title, false);
        looks.put(title, option);
        option.setCompoundDrawablePadding(StudioUi.dp(this, 6));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.rightMargin = StudioUi.dp(this, 7);
        parent.addView(option, p);
        option.setOnClickListener(v -> {
            filterPreset = title;
            filterSelection.setText("CURRENT LOOK  ·  " + title.toUpperCase(Locale.ROOT));
            renderEdits();
        });
        editingControls.add(option); option.setEnabled(false); option.setAlpha(.48f);
    }

    private void addFrameOption(LinearLayout parent, String title, int color) {
        android.widget.Button option = StudioUi.button(this, title, false);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.rightMargin = StudioUi.dp(this, 7);
        parent.addView(option, p);
        option.setOnClickListener(v -> { frameColor = color; renderEdits(); });
        editingControls.add(option); option.setEnabled(false); option.setAlpha(.48f);
    }

    private EditState captureState() {
        EditState state = new EditState();
        state.rotation = rotation; state.flipped = flipped; state.cropAspect = cropAspect;
        state.brightness = brightness; state.saturation = saturation; state.contrast = contrast;
        state.temperature = temperature; state.vignette = vignette; state.caption = caption;
        state.filterPreset = filterPreset; state.captionColor = captionColor;
        state.captionPosition = captionPosition; state.captionPlate = captionPlate; state.frameColor = frameColor;
        return state;
    }

    private void applyState(EditState state) {
        rotation = state.rotation; flipped = state.flipped; cropAspect = state.cropAspect;
        brightness = state.brightness; saturation = state.saturation; contrast = state.contrast;
        temperature = state.temperature; vignette = state.vignette; caption = state.caption;
        filterPreset = state.filterPreset; captionColor = state.captionColor;
        captionPosition = state.captionPosition; captionPlate = state.captionPlate; frameColor = state.frameColor;
        if (filterSelection != null) filterSelection.setText("CURRENT LOOK  ·  " + filterPreset.toUpperCase(java.util.Locale.ROOT));
        if (textPlateButton != null) textPlateButton.setText("Text plate: " + (captionPlate ? "On" : "Off"));
        if (cropButton != null) cropButton.setText(cropAspect > 0f ? "Crop preset active" : "Reset crop");
        setSliderValue("Brightness", Math.round((brightness + 60f) / 120f * 200f));
        setSliderValue("Contrast", Math.round(contrast * 100f));
        setSliderValue("Saturation", Math.round(saturation * 100f));
        setSliderValue("Temperature", Math.round((temperature + 45f) / 90f * 200f));
        setSliderValue("Vignette", Math.round(vignette / .82f * 200f));
    }

    private void setSliderValue(String title, int progress) {
        for (int i = 0; i < editSliders.size(); i++) {
            SeekBar bar = editSliders.get(i);
            if (title.equals(bar.getContentDescription())) {
                bar.setOnSeekBarChangeListener(null);
                int safeProgress = Math.max(0, Math.min(200, progress));
                bar.setProgress(safeProgress);
                bar.setOnSeekBarChangeListener(sliderListeners.get(i));
                TextView label = editSliderLabels.get(title);
                if (label != null) label.setText(title + " · " + displayValue(title, safeProgress));
                return;
            }
        }
    }

    private final ArrayList<SeekBar.OnSeekBarChangeListener> sliderListeners = new ArrayList<>();

    private void updateHistoryButtons() {
        boolean canUndo = original != null && !busy && !undoHistory.isEmpty();
        boolean canRedo = original != null && !busy && !redoHistory.isEmpty();
        if (undoButton != null) { undoButton.setEnabled(canUndo); undoButton.setAlpha(canUndo ? 1f : .48f); }
        if (redoButton != null) { redoButton.setEnabled(canRedo); redoButton.setAlpha(canRedo ? 1f : .48f); }
    }

    private void setEditingControlsEnabled(boolean enabled) {
        for (View control : editingControls) { control.setEnabled(enabled); control.setAlpha(enabled ? 1f : .48f); }
        updateHistoryButtons();
    }

    private void undoEdit() {
        if (busy || original == null || undoHistory.isEmpty()) return;
        EditState target = undoHistory.remove(undoHistory.size() - 1);
        redoHistory.add(captureState().copy());
        applyState(target); suppressHistory = true; renderEdits();
    }

    private void redoEdit() {
        if (busy || original == null || redoHistory.isEmpty()) return;
        EditState target = redoHistory.remove(redoHistory.size() - 1);
        undoHistory.add(captureState().copy());
        applyState(target); suppressHistory = true; renderEdits();
    }

    private boolean sameState(EditState a, EditState b) {
        if (a == null || b == null) return false;
        return a.rotation == b.rotation && a.flipped == b.flipped && a.captionColor == b.captionColor
                && a.captionPosition == b.captionPosition && a.captionPlate == b.captionPlate
                && a.frameColor == b.frameColor && Math.abs(a.cropAspect - b.cropAspect) < .0001f
                && Math.abs(a.brightness - b.brightness) < .001f && Math.abs(a.saturation - b.saturation) < .001f
                && Math.abs(a.contrast - b.contrast) < .001f && Math.abs(a.temperature - b.temperature) < .001f
                && Math.abs(a.vignette - b.vignette) < .001f
                && java.util.Objects.equals(a.caption, b.caption) && java.util.Objects.equals(a.filterPreset, b.filterPreset);
    }

    private void resetEdits() {
        if (original == null || busy) return;
        rotation = 0; flipped = false; cropAspect = 0f; brightness = 0f; saturation = 1f; contrast = 1f;
        temperature = 0f; frameColor = Color.TRANSPARENT; vignette = 0f; filterPreset = "Original"; caption = ""; captionColor = Color.WHITE; captionPosition = 2; captionPlate = true;
        if (textPlateButton != null) textPlateButton.setText("Text plate: On");
        cropButton.setText("Reset crop");
        if (filterSelection != null) filterSelection.setText("CURRENT LOOK  ·  ORIGINAL");
        for (int i = 0; i < editSliders.size(); i++) editSliders.get(i).setProgress(editSliderDefaults.get(i));
        renderEdits();
        status.setText("All edits reset. Start from the original preview again.");
    }

    private void addSlider(LinearLayout parent, String title, float min, float max, int initial, SliderChange change) {
        LinearLayout card = StudioUi.card(this);
        TextView label = StudioUi.text(this, title + " · " + displayValue(title, initial), 12, StudioUi.TEXT, true);
        card.addView(label);
        editSliderLabels.put(title, label);
        SeekBar seek = new SeekBar(this);
        seek.setMax(200); seek.setProgress(initial); seek.setContentDescription(title);
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            seek.setProgressTintList(android.content.res.ColorStateList.valueOf(StudioUi.GOLD));
            seek.setThumbTintList(android.content.res.ColorStateList.valueOf(StudioUi.GOLD));
            seek.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(StudioUi.STROKE));
        }
        editSliders.add(seek);
        editSliderDefaults.add(initial);
        card.addView(seek, new LinearLayout.LayoutParams(-1, StudioUi.dp(this, 42)));
        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                label.setText(title + " · " + displayValue(title, progress));
                if (!fromUser || busy || sample == null) return;
                change.set(min + (max - min) * progress / 200f);
                adjustmentPreview.removeCallbacks(liveAdjustment);
                adjustmentPreview.postOnAnimation(liveAdjustment);
                if (!bar.isPressed()) {
                    bar.removeCallbacks(commitAdjustment);
                    bar.postDelayed(commitAdjustment, 220);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { bar.removeCallbacks(commitAdjustment); }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                bar.removeCallbacks(commitAdjustment);
                adjustmentPreview.removeCallbacks(liveAdjustment);
                float value = min + (max - min) * bar.getProgress() / 200f;
                change.set(value);
                renderEdits();
            }
        };
        sliderListeners.add(listener);
        seek.setOnSeekBarChangeListener(listener);
        seek.setEnabled(false);
        seek.setAlpha(.48f);
        editingControls.add(seek);
        StudioUi.add(parent, card, this, 8);
    }

    private String displayValue(String title, int progress) {
        if ("Brightness".equals(title)) return String.valueOf(Math.round(-60 + 120 * progress / 200f));
        if ("Vignette".equals(title)) return Math.round(progress / 2f) + "%";
        if ("Temperature".equals(title)) {
            int value = Math.round(-45 + 90 * progress / 200f);
            return value == 0 ? "Neutral" : (value < 0 ? value + " · cool" : "+" + value + " · warm");
        }
        return Math.round(progress) + "%";
    }

    private void pickImage() {
        if (busy) { toast("Wait for the current task to finish first."); return; }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_IMAGE);
    }

    private void loadImage(Uri uri) {
        inputUri = uri; busy = true; status.setText("Loading a memory-friendly preview…");
        worker.execute(() -> {
            Bitmap bmp = null; String issue = null; int exifRotation = 0; boolean exifFlip = false;
            try {
                try (InputStream exifStream = getContentResolver().openInputStream(uri)) {
                    if (exifStream != null) {
                        android.media.ExifInterface exif = new android.media.ExifInterface(exifStream);
                        int orientation = exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,
                                android.media.ExifInterface.ORIENTATION_NORMAL);
                        switch (orientation) {
                            case android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL: exifFlip = true; break;
                            case android.media.ExifInterface.ORIENTATION_ROTATE_180: exifRotation = 180; break;
                            case android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL: exifRotation = 180; exifFlip = true; break;
                            case android.media.ExifInterface.ORIENTATION_TRANSPOSE: exifRotation = 90; exifFlip = true; break;
                            case android.media.ExifInterface.ORIENTATION_ROTATE_90: exifRotation = 90; break;
                            case android.media.ExifInterface.ORIENTATION_TRANSVERSE: exifRotation = 270; exifFlip = true; break;
                            case android.media.ExifInterface.ORIENTATION_ROTATE_270: exifRotation = 270; break;
                            default: break;
                        }
                    }
                } catch (Exception ignored) { /* Not every image format contains EXIF orientation. */ }
                BitmapFactory.Options bounds = new BitmapFactory.Options(); bounds.inJustDecodeBounds = true;
                try (InputStream in = getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, bounds); }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw new IllegalArgumentException("This image format could not be read.");
                sourceWidth = bounds.outWidth; sourceHeight = bounds.outHeight;
                int sample = 1;
                while (Math.max(bounds.outWidth / sample, bounds.outHeight / sample) > 2200) sample *= 2;
                BitmapFactory.Options options = new BitmapFactory.Options(); options.inSampleSize = sample;
                options.inPreferredConfig = Bitmap.Config.ARGB_8888;
                try (InputStream in = getContentResolver().openInputStream(uri)) { bmp = BitmapFactory.decodeStream(in, null, options); }
                if (bmp == null) throw new IllegalArgumentException("The selected image could not be opened.");
            } catch (Exception e) { issue = e.getMessage() == null ? "Could not load this image." : e.getMessage(); }
            final Bitmap loaded = bmp; final String error = issue;
            final int loadedRotation = exifRotation; final boolean loadedFlip = exifFlip;
            runOnUiThread(() -> {
                busy = false;
                if (error != null) {
                    if (original == null) { emptyPlaceholder.setVisibility(View.VISIBLE); emptyPrompt.setVisibility(View.VISIBLE); }
                    else { emptyPlaceholder.setVisibility(View.GONE); }
                    status.setText(error); toast(error); return;
                }
                if (original != null && !original.isRecycled()) original.recycle();
                if (rendered != null && !rendered.isRecycled()) rendered.recycle();
                original = loaded; rendered = loaded; rotation = loadedRotation; flipped = loadedFlip; cropAspect = 0f;
                compareOriginal = false;
                prepareLooks(loaded);
                brightness = 0f; saturation = 1f; contrast = 1f; temperature = 0f; caption = ""; filterPreset = "Original";
                frameColor = Color.TRANSPARENT; cropButton.setText("Reset crop");
                if (filterSelection != null) filterSelection.setText("CURRENT LOOK  ·  ORIGINAL");
                vignette = 0f; captionColor = Color.WHITE; captionPosition = 2; captionPlate = true;
                if (textPlateButton != null) textPlateButton.setText("Text plate: On");
                for (int i = 0; i < editSliders.size(); i++) editSliders.get(i).setProgress(editSliderDefaults.get(i));
                undoHistory.clear(); redoHistory.clear(); lastRenderedState = captureState(); suppressHistory = true;
                imageInfo.setText((loaded.getWidth() + " × " + loaded.getHeight() + " px  ·  ORIGINAL PRESERVED").toUpperCase(java.util.Locale.ROOT));
                emptyPrompt.setVisibility(View.GONE);
                emptyPlaceholder.setVisibility(View.GONE);
                saveButton.setEnabled(true);
                saveButton.setAlpha(1f);
                for (View control : editingControls) { control.setEnabled(true); control.setAlpha(1f); }
                updateHistoryButtons();
                status.setText("Photo ready. Original file remains unchanged; edits apply to this preview.");
                if (rotation != 0 || flipped) renderEdits(); else { suppressHistory = false; showBitmap(); }
            });
        });
    }

    private void renderEdits() {
        if (original == null || busy) { if (original == null) toast("Choose a photo first."); return; }
        busy = true; status.setText("Updating preview…"); setEditingControlsEnabled(false);
        final EditState snapshot = captureState();
        final Bitmap src = original;
        final int r = rotation; final boolean f = flipped; final float ca = cropAspect;
        final float br = brightness, sat = saturation, con = contrast, temp = temperature, vig = vignette;
        final int frColor = frameColor;
        final String txt = caption; final String preset = filterPreset;
        final int textColor = captionColor, textPosition = captionPosition; final boolean usePlate = captionPlate;
        worker.execute(() -> {
            Bitmap output = null; String issue = null;
            try { output = transform(src, r, f, ca, br, sat, con, temp, vig, txt, preset, textColor, textPosition, usePlate, frColor); }
            catch (OutOfMemoryError | Exception e) { issue = "This edit needs more memory. Try a smaller image or reset the crop."; }
            final Bitmap result = output; final String error = issue;
            runOnUiThread(() -> {
                busy = false;
                if (error != null) { setEditingControlsEnabled(original != null); status.setText(error); toast(error); return; }
                if (lastRenderedState != null && !suppressHistory && !sameState(lastRenderedState, snapshot)) {
                    undoHistory.add(lastRenderedState.copy());
                    if (undoHistory.size() > MAX_HISTORY_STATES) undoHistory.remove(0);
                    redoHistory.clear();
                }
                suppressHistory = false;
                lastRenderedState = snapshot.copy();
                if (rendered != null && rendered != original && !rendered.isRecycled()) rendered.recycle();
                rendered = result; compareOriginal = false; showBitmap(); setEditingControlsEnabled(original != null); updateHistoryButtons();
                status.setText("Preview updated. Save a copy to keep these edits.");
            });
        });
    }

    private Bitmap transform(Bitmap source, int degrees, boolean flip, float targetAspect,
                             float bright, float sat, float con, float temp, float vignetteAmount,
                             String text, String preset, int textColor, int textPosition, boolean textPlate, int frameColor) {
        Matrix rotateMatrix = new Matrix(); rotateMatrix.postRotate(degrees);
        Bitmap work = degrees % 360 == 0 ? source : Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(), rotateMatrix, true);
        boolean ownWork = work != source;
        if (flip) {
            Matrix fm = new Matrix(); fm.setScale(-1f, 1f, work.getWidth() / 2f, work.getHeight() / 2f);
            Bitmap next = Bitmap.createBitmap(work, 0, 0, work.getWidth(), work.getHeight(), fm, true);
            if (ownWork && work != source) work.recycle(); work = next; ownWork = true;
        }
        if (targetAspect > 0f) {
            float sourceAspect = work.getWidth() / (float) work.getHeight();
            int cw = work.getWidth(), ch = work.getHeight();
            if (sourceAspect > targetAspect) cw = Math.max(1, Math.round(ch * targetAspect));
            else ch = Math.max(1, Math.round(cw / targetAspect));
            if (cw != work.getWidth() || ch != work.getHeight()) {
                Bitmap next = Bitmap.createBitmap(work, (work.getWidth() - cw) / 2, (work.getHeight() - ch) / 2, cw, ch);
                if (ownWork && work != source) work.recycle(); work = next; ownWork = true;
            }
        }
        Bitmap output = Bitmap.createBitmap(work.getWidth(), work.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        float presetSat = sat, presetCon = con, presetBright = bright;
        if ("Vivid".equals(preset)) { presetSat *= 1.28f; presetCon *= 1.08f; }
        else if ("Mono".equals(preset)) presetSat = 0f;
        else if ("Fade".equals(preset)) { presetSat *= .78f; presetCon *= .82f; presetBright += 10f; }
        else if ("Vintage".equals(preset)) { presetSat *= .82f; presetCon *= .92f; presetBright += 4f; }
        ColorMatrix cm = new ColorMatrix(); cm.setSaturation(Math.max(0f, presetSat));
        float translate = 128f * (1f - presetCon);
        ColorMatrix contrastMatrix = new ColorMatrix(new float[]{presetCon,0,0,0,translate, 0,presetCon,0,0,translate, 0,0,presetCon,0,translate, 0,0,0,1,0});
        ColorMatrix brightnessMatrix = new ColorMatrix(new float[]{1,0,0,0,presetBright, 0,1,0,0,presetBright, 0,0,1,0,presetBright, 0,0,0,1,0});
        cm.postConcat(contrastMatrix); cm.postConcat(brightnessMatrix);
        if ("Warm".equals(preset)) cm.postConcat(new ColorMatrix(new float[]{1.08f,0,0,0,7, 0,1.01f,0,0,1, 0,0,.88f,0,-5, 0,0,0,1,0}));
        else if ("Cool".equals(preset)) cm.postConcat(new ColorMatrix(new float[]{.91f,0,0,0,-3, 0,1.01f,0,0,0, 0,0,1.12f,0,8, 0,0,0,1,0}));
        else if ("Vintage".equals(preset)) cm.postConcat(new ColorMatrix(new float[]{1.04f,.02f,0,0,3, .01f,1f,0,0,1, 0,0,.90f,0,-2, 0,0,0,1,0}));
        float warm = Math.max(-1f, Math.min(1f, temp / 45f));
        if (Math.abs(warm) > .001f) cm.postConcat(new ColorMatrix(new float[]{
                1f + .10f * warm,0,0,0,10f * warm,
                0,1f + .015f * warm,0,0,1f * warm,
                0,0,1f - .10f * warm,0,-10f * warm,
                0,0,0,1,0}));
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        p.setColorFilter(new ColorMatrixColorFilter(cm)); canvas.drawBitmap(work, 0, 0, p);
        if (vignetteAmount > 0f) {
            float radius = (float) Math.hypot(output.getWidth() / 2f, output.getHeight() / 2f);
            int alpha = Math.min(205, Math.max(0, Math.round(215f * vignetteAmount)));
            Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
            edge.setShader(new RadialGradient(output.getWidth() / 2f, output.getHeight() / 2f,
                    Math.max(1f, radius),
                    new int[]{Color.TRANSPARENT, Color.TRANSPARENT, (alpha << 24) | Color.BLACK},
                    new float[]{0f, .48f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, output.getWidth(), output.getHeight(), edge);
        }
        if (text != null && !text.trim().isEmpty()) drawStyledCaption(canvas, output.getWidth(), output.getHeight(),
                text.trim(), textColor, textPosition, textPlate);
        if (frameColor != Color.TRANSPARENT) {
            Paint frame = new Paint(Paint.ANTI_ALIAS_FLAG);
            frame.setStyle(Paint.Style.STROKE);
            frame.setColor(frameColor);
            frame.setStrokeWidth(Math.max(3f, Math.min(output.getWidth(), output.getHeight()) * .028f));
            float inset = frame.getStrokeWidth() / 2f + 1f;
            canvas.drawRect(inset, inset, output.getWidth() - inset, output.getHeight() - inset, frame);
        }

        if (ownWork && work != source && !work.isRecycled()) work.recycle();
        return output;
    }

    private final Runnable commitAdjustment = this::renderEdits;
    private final Runnable liveAdjustment = () -> {
        if (busy || sample == null || sample.isRecycled()) return;
        Bitmap draft = transform(sample, rotation, flipped, cropAspect, brightness, saturation,
                contrast, temperature, vignette, caption, filterPreset, captionColor, captionPosition, captionPlate, frameColor);
        adjustmentPreview.setImageBitmap(draft);
        preview.setImageBitmap(draft);
    };

    private void prepareLooks(Bitmap source) {
        float scale = Math.min(1f, 320f / Math.max(source.getWidth(), source.getHeight()));
        sample = Bitmap.createScaledBitmap(source, Math.max(1, Math.round(source.getWidth() * scale)),
                Math.max(1, Math.round(source.getHeight() * scale)), true);
        Bitmap square = android.media.ThumbnailUtils.extractThumbnail(sample, 96, 96);
        int side = StudioUi.dp(this, 62);
        for (java.util.Map.Entry<String, android.widget.Button> look : looks.entrySet()) {
            Bitmap thumb = transform(square, rotation, flipped, 0, 0, 1, 1, 0, 0,
                    "", look.getKey(), Color.WHITE, 0, false, Color.TRANSPARENT);
            android.graphics.drawable.BitmapDrawable icon = new android.graphics.drawable.BitmapDrawable(getResources(), thumb);
            icon.setBounds(0, 0, side, side);
            look.getValue().setCompoundDrawables(null, icon, null, null);
        }
    }

    private void showBitmap() {
        Bitmap shown = compareOriginal ? original : rendered;
        if (preview != null && shown != null && !shown.isRecycled()) {
            preview.setImageBitmap(shown);
            adjustmentPreview.setImageBitmap(shown);
            String hint = compareOriginal ? "Original · Tap to see edits" : "Edited preview · Tap to see original";
            preview.setContentDescription(hint);
            imageInfo.setText(shown.getWidth() + " × " + shown.getHeight() + " px  ·  " + hint);
            for (java.util.Map.Entry<String, android.widget.Button> look : looks.entrySet()) {
                look.getValue().setTextColor(look.getKey().equals(filterPreset) ? StudioUi.GOLD : StudioUi.TEXT);
            }
        }
    }

    private void askCaption() {
        EditText input = new EditText(this); input.setSingleLine(true); input.setText(caption);
        input.setHint("Caption or watermark text"); input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        new AlertDialog.Builder(this).setTitle("Add text to photo").setView(input)
                .setNegativeButton("Cancel", null).setNeutralButton("Remove text", (d, w) -> { caption = ""; renderEdits(); })
                .setPositiveButton("Apply", (d, w) -> { caption = input.getText().toString().trim(); renderEdits(); }).show();
    }

    private void askTextStyle() {
        final String[] styles = {"White · bottom", "Yellow · bottom", "Cyan · bottom", "Black · bottom",
                "White · top", "White · centre", "Yellow · centre", "Cyan · top"};
        new AlertDialog.Builder(this).setTitle("Caption style").setItems(styles, (dialog, which) -> {
            switch (which) {
                case 1: captionColor = Color.YELLOW; captionPosition = 2; break;
                case 2: captionColor = Color.CYAN; captionPosition = 2; break;
                case 3: captionColor = Color.BLACK; captionPosition = 2; break;
                case 4: captionColor = Color.WHITE; captionPosition = 0; break;
                case 5: captionColor = Color.WHITE; captionPosition = 1; break;
                case 6: captionColor = Color.YELLOW; captionPosition = 1; break;
                case 7: captionColor = Color.CYAN; captionPosition = 0; break;
                default: captionColor = Color.WHITE; captionPosition = 2; break;
            }
            renderEdits();
        }).show();
    }

    private void drawStyledCaption(Canvas canvas, int width, int height, String text,
                                   int textColor, int position, boolean plate) {
        Paint type = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        type.setColor(textColor);
        type.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        type.setTextSize(Math.max(22f, Math.min(72f, width * .055f)));
        type.setShadowLayer(3f, 1.5f, 1.5f, Color.BLACK);
        float margin = Math.max(18f, width * .05f);
        float maxLineWidth = Math.max(100f, width - margin * 2f);
        java.util.ArrayList<String> lines = new java.util.ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split("\s+")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (type.measureText(candidate) > maxLineWidth && line.length() > 0) {
                lines.add(line.toString()); line.setLength(0); line.append(word);
            } else {
                if (line.length() > 0) line.append(' ');
                line.append(word);
            }
        }
        if (line.length() > 0) lines.add(line.toString());
        float lineHeight = type.getTextSize() * 1.25f;
        float totalHeight = lines.size() * lineHeight;
        float top;
        if (position == 0) top = margin;
        else if (position == 1) top = Math.max(margin, (height - totalHeight) / 2f);
        else top = Math.max(margin, height - margin - totalHeight);
        Paint platePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        platePaint.setColor(textColor == Color.BLACK ? 0xDDFFFFFF : 0xB8000000);
        Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
        outline.setStyle(Paint.Style.STROKE); outline.setStrokeWidth(Math.max(1f, width * .0015f));
        outline.setColor(textColor == Color.BLACK ? 0x44000000 : 0x66FFFFFF);
        float padX = Math.max(8f, width * .018f), padY = Math.max(5f, width * .012f);
        for (int i = 0; i < lines.size(); i++) {
            float baseline = top + type.getTextSize() + i * lineHeight;
            float textWidth = type.measureText(lines.get(i));
            float rectTop = baseline - type.getTextSize() - padY;
            float rectBottom = baseline + padY * .55f;
            if (plate) {
                RectF rect = new RectF(margin - padX, rectTop, Math.min(width - margin, margin + textWidth + padX), rectBottom);
                canvas.drawRoundRect(rect, Math.max(5f, width * .012f), Math.max(5f, width * .012f), platePaint);
                canvas.drawRoundRect(rect, Math.max(5f, width * .012f), Math.max(5f, width * .012f), outline);
            }
            canvas.drawText(lines.get(i), margin, baseline, type);
        }
    }

    private void saveCopy() {
        if (rendered == null || busy) { toast("Choose a photo and wait for the preview to finish."); return; }
        final boolean webp = android.os.Build.VERSION.SDK_INT >= 30;
        String[] choices = webp
                ? new String[]{"JPEG · smaller file", "PNG · lossless", "WebP · small and sharp"}
                : new String[]{"JPEG · smaller file", "PNG · lossless"};
        new AlertDialog.Builder(this).setTitle("Save edited photo (full quality)")
                .setItems(choices, (dialog, which) -> {
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    if (which == 0) {
                        intent.setType("image/jpeg"); intent.putExtra(Intent.EXTRA_TITLE, "shorts-photo-edited.jpg");
                        startActivityForResult(intent, SAVE_IMAGE);
                    } else if (which == 1) {
                        intent.setType("image/png"); intent.putExtra(Intent.EXTRA_TITLE, "shorts-photo-edited.png");
                        startActivityForResult(intent, SAVE_PNG);
                    } else {
                        intent.setType("image/webp"); intent.putExtra(Intent.EXTRA_TITLE, "shorts-photo-edited.webp");
                        startActivityForResult(intent, SAVE_WEBP);
                    }
                }).show();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (request == PICK_IMAGE) {
            try { getContentResolver().takePersistableUriPermission(uri, data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch (Exception ignored) { }
            loadImage(uri);
        } else if (request == SAVE_IMAGE) writeImage(uri, Bitmap.CompressFormat.JPEG);
        else if (request == SAVE_PNG) writeImage(uri, Bitmap.CompressFormat.PNG);
        else if (request == SAVE_WEBP && android.os.Build.VERSION.SDK_INT >= 30)
            writeImage(uri, Bitmap.CompressFormat.WEBP_LOSSY);
    }

    private void writeImage(Uri uri, Bitmap.CompressFormat format) {
        final Bitmap previewBitmap = rendered;
        if (previewBitmap == null || original == null) return;
        // Capture every edit now; the export re-applies them to a larger decode of the original file.
        final Uri source = inputUri;
        final int fullW = sourceWidth, fullH = sourceHeight;
        final int previewSide = Math.max(original.getWidth(), original.getHeight());
        final int r = rotation; final boolean f = flipped; final float ca = cropAspect;
        final float br = brightness, sat = saturation, con = contrast, temp = temperature, vig = vignette;
        final int frColor = frameColor;
        final String txt = caption; final String preset = filterPreset;
        final int textColor = captionColor, textPosition = captionPosition; final boolean usePlate = captionPlate;
        busy = true;
        status.setText("Saving edited photo at full quality…");
        worker.execute(() -> {
            String error = null;
            boolean fullSize = false;
            Bitmap exportBitmap = previewBitmap;
            Bitmap full = null;
            try {
                // Only worth doing when the original is clearly larger than the preview.
                if (source != null && Math.max(fullW, fullH) > previewSide * 1.2f) {
                    Bitmap decoded = null;
                    try {
                        int sample = 1;
                        while (Math.max(fullW / sample, fullH / sample) > EXPORT_MAX_SIDE) sample *= 2;
                        BitmapFactory.Options options = new BitmapFactory.Options();
                        options.inSampleSize = sample; options.inPreferredConfig = Bitmap.Config.ARGB_8888;
                        try (InputStream in = getContentResolver().openInputStream(source)) {
                            decoded = BitmapFactory.decodeStream(in, null, options);
                        }
                        if (decoded != null) {
                            full = transform(decoded, r, f, ca, br, sat, con, temp, vig, txt, preset, textColor, textPosition, usePlate, frColor);
                            exportBitmap = full; fullSize = true;
                        }
                    } catch (OutOfMemoryError | Exception tooLarge) {
                        // Not enough memory for the larger image: save the preview-size result instead.
                        full = null; exportBitmap = previewBitmap; fullSize = false;
                    } finally {
                        if (decoded != null && decoded != full && !decoded.isRecycled()) decoded.recycle();
                    }
                }
                try (OutputStream out = getContentResolver().openOutputStream(uri, "w")) {
                    if (out == null) throw new IllegalStateException("Destination is not writable.");
                    int quality = format == Bitmap.CompressFormat.PNG ? 100 : 94;
                    if (!exportBitmap.compress(format, quality, out)) throw new IllegalStateException("The image couldn't be encoded.");
                }
            } catch (Exception e) { error = e.getMessage() == null ? "Could not save this image." : e.getMessage(); }
            finally { if (full != null && !full.isRecycled()) full.recycle(); }
            final String issue = error; final boolean wasFull = fullSize;
            runOnUiThread(() -> {
                busy = false;
                String kind = format == Bitmap.CompressFormat.PNG ? "PNG" : (format == Bitmap.CompressFormat.JPEG ? "JPEG" : "WebP");
                String note = wasFull ? " at full quality" : (Math.max(fullW, fullH) > previewSide * 1.2f ? " (reduced size: this phone ran low on memory)" : "");
                status.setText(issue == null ? ("Saved a new " + kind + " copy" + note + ". Your original remains unchanged.") : issue);
                toast(issue == null ? (kind + " photo saved.") : issue);
            });
        });
    }

    private void toast(String msg) { Toast.makeText(this, msg, Toast.LENGTH_LONG).show(); }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        if (original != null && !original.isRecycled()) original.recycle();
        if (rendered != null && rendered != original && !rendered.isRecycled()) rendered.recycle();
        super.onDestroy();
    }
}
