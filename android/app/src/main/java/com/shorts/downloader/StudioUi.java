package com.shorts.downloader;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Small, dependency-free design helpers shared by the offline media tools. */
final class StudioUi {
    static final int BG = Color.rgb(15, 17, 22);
    static final int CARD = Color.rgb(25, 30, 39);
    static final int CARD_ALT = Color.rgb(31, 37, 48);
    static final int TEXT = Color.rgb(244, 246, 250);
    static final int MUTED = Color.rgb(166, 176, 190);
    static final int GOLD = Color.rgb(232, 190, 91);
    static final int GREEN = Color.rgb(120, 222, 166);
    static final int RED = Color.rgb(245, 127, 137);
    static final int STROKE = Color.rgb(55, 63, 78);

    static LinearLayout root(Activity activity) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(activity, 18), dp(activity, 14), dp(activity, 18), dp(activity, 18));
        return root;
    }

    static ScrollView scroll(Activity activity, LinearLayout content) {
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        return scroll;
    }

    static TextView text(Activity activity, String value, int size, int color, boolean bold) {
        TextView t = new TextView(activity);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setIncludeFontPadding(true);
        return t;
    }

    static TextView heading(Activity activity, String value) {
        TextView t = text(activity, value, 25, TEXT, true);
        t.setPadding(0, dp(activity, 8), 0, dp(activity, 4));
        return t;
    }

    static TextView paragraph(Activity activity, String value) {
        TextView t = text(activity, value, 13, MUTED, false);
        t.setGravity(Gravity.TOP);
        t.setLineSpacing(dp(activity, 2), 1f);
        t.setPadding(0, dp(activity, 2), 0, dp(activity, 8));
        return t;
    }

    static TextView label(Activity activity, String value) {
        TextView t = text(activity, value, 12, GOLD, true);
        t.setLetterSpacing(.04f);
        t.setPadding(0, dp(activity, 14), 0, dp(activity, 7));
        return t;
    }

    static LinearLayout card(Activity activity) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(activity, 15), dp(activity, 14), dp(activity, 15), dp(activity, 14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(activity, 19));
        bg.setStroke(dp(activity, 1), STROKE);
        card.setBackground(bg);
        card.setElevation(dp(activity, 2));
        return card;
    }

    static Button button(Activity activity, String value, boolean primary) {
        Button b = new Button(activity);
        b.setText(value);
        b.setTextSize(13);
        b.setAllCaps(false);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setTextColor(primary ? BG : TEXT);
        b.setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 12), dp(activity, 8));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(primary ? GOLD : CARD_ALT);
        shape.setCornerRadius(dp(activity, 13));
        if (!primary) shape.setStroke(dp(activity, 1), STROKE);
        b.setBackground(shape);
        b.setMinHeight(dp(activity, 46));
        b.setOnTouchListener((v, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                if (animationsAllowed(activity)) v.animate().scaleX(.975f).scaleY(.975f).setDuration(70).start();
            } else if (event.getAction() == android.view.MotionEvent.ACTION_UP
                    || event.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                if (animationsAllowed(activity)) v.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
            }
            return false;
        });
        return b;
    }

    static void add(LinearLayout parent, View child, Activity activity, int bottomDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dp(activity, bottomDp);
        parent.addView(child, p);
    }

    static void animateIn(Activity activity, View view, int delay) {
        view.setAlpha(0f);
        view.setTranslationY(dp(activity, 10));
        view.postDelayed(() -> {
            if (!view.isAttachedToWindow()) return;
            if (animationsAllowed(activity)) view.animate().alpha(1f).translationY(0f).setStartDelay(delay).setDuration(220).start();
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

    private StudioUi() {}
}
