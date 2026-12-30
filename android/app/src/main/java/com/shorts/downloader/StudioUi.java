package com.shorts.downloader;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;

/** Lightweight, consistent visual system for offline tools; no external UI dependency. */
final class StudioUi {
    // Match the main browser's reading surfaces for a coherent app-wide identity.
    static final int BG = Color.rgb(11, 19, 27);
    static final int CARD = Color.rgb(24, 36, 49);
    static final int CARD_ALT = Color.rgb(34, 47, 60);
    static final int TEXT = Color.rgb(245, 247, 246);
    static final int MUTED = Color.rgb(180, 194, 207);
    static final int GOLD = Color.rgb(236, 201, 129);
    static final int GREEN = Color.rgb(130, 207, 183);
    static final int RED = Color.rgb(255, 176, 166);
    static final int STROKE = Color.rgb(52, 67, 81);
    static final int PREVIEW_BG = Color.rgb(8, 14, 20);

    static LinearLayout root(Activity activity) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(activity, 16), dp(activity, 12), dp(activity, 16), dp(activity, 24));
        return root;
    }

    static ScrollView scroll(Activity activity, LinearLayout content) {
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        return scroll;
    }

    static int stageHeight(Activity activity, int percent) {
        android.content.res.Configuration window = activity.getResources().getConfiguration();
        int share = window.screenWidthDp >= 720 ? 54 : percent;
        return dp(activity, Math.max(190, Math.min(520, window.screenHeightDp * share / 100)));
    }

    // Keep the preview in view while tools scroll independently on wide windows.
    static ScrollView mountEditor(Activity activity, LinearLayout content, View lastPreviewItem) {
        ScrollView controls = scroll(activity, content);
        if (activity.getResources().getConfiguration().screenWidthDp < 720) {
            activity.setContentView(controls);
            return controls;
        }
        LinearLayout stage = root(activity);
        int count = content.indexOfChild(lastPreviewItem) + 1;
        for (int i = 0; i < count; i++) {
            View item = content.getChildAt(0);
            content.removeViewAt(0);
            stage.addView(item);
        }
        LinearLayout panes = row(activity);
        panes.setBackgroundColor(BG);
        panes.addView(scroll(activity, stage), new LinearLayout.LayoutParams(0, -1, 1.1f));
        panes.addView(controls, new LinearLayout.LayoutParams(0, -1, 1f));
        activity.setContentView(panes);
        return controls;
    }

    static TextView text(Activity activity, String value, int size, int color, boolean bold) {
        TextView t = new TextView(activity);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setFontFeatureSettings("kern");
        t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setIncludeFontPadding(true);
        return t;
    }

    static TextView heading(Activity activity, String value) {
        TextView t = text(activity, value, 22, TEXT, true);
        androidx.core.view.ViewCompat.setAccessibilityHeading(t, true);
        t.setLetterSpacing(-.025f);
        t.setPadding(0, dp(activity, 4), 0, dp(activity, 3));
        return t;
    }

    static TextView paragraph(Activity activity, String value) {
        TextView t = text(activity, value, 13, MUTED, false);
        t.setGravity(Gravity.TOP);
        t.setLineSpacing(dp(activity, 3), 1.03f);
        t.setPadding(0, dp(activity, 2), 0, dp(activity, 4));
        return t;
    }

    static TextView label(Activity activity, String value) {
        TextView t = text(activity, value, 11, GREEN, true);
        t.setLetterSpacing(.12f);
        t.setPadding(0, dp(activity, 14), 0, dp(activity, 7));
        return t;
    }

    static TextView backLink(Activity activity, String value, Runnable action) {
        TextView back = text(activity, "‹   " + value, 14, GOLD, true);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setPadding(dp(activity, 12), 0, dp(activity, 14), 0);
        back.setMinHeight(dp(activity, 48));
        back.setBackground(shape(CARD, STROKE, 14, activity));
        back.setFocusable(true);
        back.setClickable(true);
        back.setOnClickListener(v -> action.run());
        back.setContentDescription("Go back to " + value);
        return back;
    }

    static LinearLayout hero(Activity activity, String eyebrow, String title, String subtitle) {
        LinearLayout hero = new LinearLayout(activity);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(activity, 19), dp(activity, 18), dp(activity, 19), dp(activity, 18));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(38, 61, 58), Color.rgb(28, 43, 56), Color.rgb(23, 34, 48)});
        bg.setCornerRadius(dp(activity, 23));
        bg.setStroke(dp(activity, 1), Color.rgb(69, 94, 88));
        hero.setBackground(bg);
        TextView kicker = text(activity, eyebrow, 10, GOLD, true);
        kicker.setLetterSpacing(.16f);
        hero.addView(kicker);
        TextView titleView = text(activity, title, 22, TEXT, true);
        titleView.setLetterSpacing(-.035f);
        titleView.setPadding(0, dp(activity, 7), 0, dp(activity, 5));
        hero.addView(titleView);
        TextView desc = paragraph(activity, subtitle);
        desc.setTextColor(Color.rgb(213, 225, 224));
        desc.setPadding(0, dp(activity, 2), 0, 0);
        hero.addView(desc);
        return hero;
    }


    static ImageView iconImage(Activity activity, int drawableResource, String description) {
        ImageView image = new ImageView(activity);
        image.setImageResource(drawableResource);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setContentDescription(description);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        return image;
    }

    static LinearLayout dockItem(Activity activity, int drawableResource, String title) {
        LinearLayout item = new LinearLayout(activity);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setPadding(dp(activity, 10), dp(activity, 9), dp(activity, 10), dp(activity, 8));
        item.setMinimumWidth(dp(activity, 72));
        item.setMinimumHeight(dp(activity, 66));
        item.setBackground(shape(CARD_ALT, STROKE, 15, activity));
        ImageView image = iconImage(activity, drawableResource, title);
        item.addView(image, new LinearLayout.LayoutParams(dp(activity, 24), dp(activity, 24)));
        TextView label = text(activity, title, 12, TEXT, true);
        label.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(-2, -2);
        labelParams.topMargin = dp(activity, 5);
        item.addView(label, labelParams);
        item.setFocusable(true);
        item.setClickable(true);
        item.setContentDescription(title + " editing tools");
        return item;
    }

    /** Two visible choices per row; long labels and system font scaling can grow vertically. */
    static void addToolChoice(Activity activity, LinearLayout grid, View item) {
        LinearLayout line = grid.getChildCount() == 0 ? null
                : (LinearLayout) grid.getChildAt(grid.getChildCount() - 1);
        if (line == null || line.getChildCount() == 2) {
            line = row(activity);
            line.setGravity(Gravity.TOP);
            line.setWeightSum(2f);
            add(grid, line, activity, 8);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
        if (line.getChildCount() == 0) params.rightMargin = dp(activity, 8);
        line.addView(item, params);
    }

    static LinearLayout compactHeader(Activity activity, String title, Runnable onBack, Runnable onHelp) {
        LinearLayout header = row(activity);
        TextView back = text(activity, "‹", 30, GOLD, false);
        back.setGravity(Gravity.CENTER);
        back.setMinWidth(dp(activity, 42));
        back.setMinHeight(dp(activity, 46));
        back.setBackground(shape(CARD_ALT, STROKE, 14, activity));
        back.setContentDescription("Back to Media Studio");
        back.setFocusable(true);
        back.setOnClickListener(v -> onBack.run());
        header.addView(back, new LinearLayout.LayoutParams(dp(activity, 48), dp(activity, 48)));
        TextView heading = text(activity, title, 20, TEXT, true);
        androidx.core.view.ViewCompat.setAccessibilityHeading(heading, true);
        heading.setLetterSpacing(-.025f);
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(0, -2, 1f);
        headingParams.leftMargin = dp(activity, 12);
        header.addView(heading, headingParams);
        TextView help = text(activity, "?", 18, GOLD, true);
        help.setGravity(Gravity.CENTER);
        help.setMinWidth(dp(activity, 42));
        help.setMinHeight(dp(activity, 42));
        help.setBackground(shape(CARD_ALT, STROKE, 14, activity));
        help.setContentDescription("Media tools help");
        help.setFocusable(true);
        help.setOnClickListener(v -> onHelp.run());
        header.addView(help, new LinearLayout.LayoutParams(dp(activity, 48), dp(activity, 48)));
        return header;
    }

    static TextView pill(Activity activity, String value, int foreground, int background) {
        TextView t = text(activity, value, 11, foreground, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(activity, 10), dp(activity, 6), dp(activity, 10), dp(activity, 6));
        t.setBackground(shape(background, background, 30, activity));
        return t;
    }

    static LinearLayout card(Activity activity) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(activity, 16), dp(activity, 15), dp(activity, 16), dp(activity, 15));
        card.setBackground(shape(CARD, STROKE, 19, activity));
        card.setElevation(dp(activity, 1));
        return card;
    }

    static TextView iconTile(Activity activity, String symbol, int foreground, int background) {
        TextView icon = text(activity, symbol, 25, foreground, true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(shape(background, background, 16, activity));
        icon.setContentDescription(symbol + " tool icon");
        return icon;
    }

    static LinearLayout section(Activity activity, String title, String subtitle) {
        LinearLayout section = new LinearLayout(activity);
        section.setOrientation(LinearLayout.VERTICAL);
        TextView h = text(activity, title, 15, TEXT, true);
        h.setPadding(0, dp(activity, 2), 0, dp(activity, 3));
        section.addView(h);
        if (subtitle != null && !subtitle.trim().isEmpty()) {
            TextView s = text(activity, subtitle, 12, MUTED, false);
            s.setGravity(Gravity.TOP);
            s.setLineSpacing(dp(activity, 2), 1f);
            section.addView(s);
        }
        return section;
    }

    static TextView status(Activity activity, String value) {
        TextView t = text(activity, value, 13, MUTED, false);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setLineSpacing(dp(activity, 2), 1f);
        t.setPadding(dp(activity, 13), dp(activity, 12), dp(activity, 13), dp(activity, 12));
        t.setBackground(shape(CARD_ALT, STROKE, 14, activity));
        t.setMinHeight(dp(activity, 48));
        t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        return t;
    }

    static Button button(Activity activity, String value, boolean primary) {
        Button b = new Button(activity);
        b.setText(value);
        b.setTextSize(13);
        b.setAllCaps(false);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setGravity(Gravity.CENTER);
        b.setTextColor(primary ? Color.rgb(22, 32, 37) : TEXT);
        b.setPadding(dp(activity, 14), dp(activity, 8), dp(activity, 14), dp(activity, 8));
        b.setBackground(shape(primary ? GOLD : CARD_ALT, primary ? GOLD : STROKE, 14, activity));
        b.setMinHeight(dp(activity, 48));
        b.setMinimumHeight(dp(activity, 48));
        b.setIncludeFontPadding(true);
        b.setStateListAnimator(null);
        b.setOnTouchListener((v, event) -> {
            if (!animationsAllowed(activity)) return false;
            if (event.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(.985f).scaleY(.985f).setDuration(70).start();
            } else if (event.getAction() == android.view.MotionEvent.ACTION_UP
                    || event.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
            }
            return false;
        });
        return b;
    }

    static EditText field(Activity activity, String hint) {
        EditText input = new EditText(activity);
        input.setSingleLine(true);
        input.setTextSize(16);
        input.setTextColor(TEXT);
        input.setHintTextColor(MUTED);
        input.setHint(hint);
        input.setPadding(dp(activity, 14), 0, dp(activity, 14), 0);
        input.setBackground(shape(CARD_ALT, STROKE, 13, activity));
        input.setSelectAllOnFocus(true);
        input.setMinHeight(dp(activity, 50));
        return input;
    }

    static void add(LinearLayout parent, View child, Activity activity, int bottomDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dp(activity, bottomDp);
        parent.addView(child, p);
    }

    static void animateIn(Activity activity, View view, int delay) {
        view.setAlpha(0f);
        view.setTranslationY(dp(activity, 8));
        view.postDelayed(() -> {
            if (!view.isAttachedToWindow()) return;
            if (animationsAllowed(activity)) view.animate().alpha(1f).translationY(0f).setStartDelay(delay).setDuration(200).start();
            else { view.setAlpha(1f); view.setTranslationY(0f); }
        }, 8);
    }

    static boolean animationsAllowed(Activity activity) {
        try {
            return android.provider.Settings.Global.getFloat(activity.getContentResolver(),
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f;
        } catch (Exception ignored) { return true; }
    }

    static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    static void spacer(LinearLayout parent, Activity activity, int heightDp) {
        View v = new View(activity);
        parent.addView(v, new LinearLayout.LayoutParams(1, dp(activity, heightDp)));
    }

    static LinearLayout row(Activity activity) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    static void equalWeight(LinearLayout row, View child, Activity activity, int endMarginDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
        p.rightMargin = dp(activity, endMarginDp);
        row.addView(child, p);
    }

    static GradientDrawable shape(int color, int stroke, int radiusDp, Activity activity) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(activity, radiusDp));
        if (stroke != color) bg.setStroke(dp(activity, 1), stroke);
        return bg;
    }

    private StudioUi() {}
}
