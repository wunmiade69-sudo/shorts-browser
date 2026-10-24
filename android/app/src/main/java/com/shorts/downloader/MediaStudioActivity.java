package com.shorts.downloader;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Offline-first entry point for the editing and archive tools. */
public final class MediaStudioActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(StudioUi.BG);
        getWindow().setNavigationBarColor(StudioUi.BG);
        LinearLayout content = StudioUi.root(this);
        TextView back = StudioUi.text(this, "‹   Shorts Browser", 14, StudioUi.GOLD, true);
        back.setPadding(0, 0, 0, StudioUi.dp(this, 8));
        back.setOnClickListener(v -> finish());
        content.addView(back);
        StudioUi.add(content, StudioUi.heading(this, "Media Studio"), this, 1);
        StudioUi.add(content, StudioUi.paragraph(this,
                "Edit photos and videos or open ZIP archives. Your files stay on this device unless you choose to share them."), this, 12);

        addTool(content, "▧", "Photo Studio", "Crop, rotate, adjust colour, add text and save a copy.",
                () -> startActivity(new Intent(this, PhotoStudioActivity.class)), 0);
        addTool(content, "▶", "Video Studio", "Preview, trim a clip, mute its audio and export MP4.",
                () -> startActivity(new Intent(this, VideoStudioActivity.class)), 45);
        addTool(content, "▤", "ZIP & APK tools", "View ZIP contents, extract safely, then choose whether to install an APK.",
                () -> startActivity(new Intent(this, ArchiveManagerActivity.class)), 90);

        LinearLayout note = StudioUi.card(this);
        StudioUi.add(note, StudioUi.text(this, "Designed for everyday phones", 15, StudioUi.TEXT, true), this, 6);
        StudioUi.add(note, StudioUi.paragraph(this,
                "The editor uses local processing and lightweight previews. Large videos may take time to export and need free storage space."), this, 0);
        StudioUi.add(content, note, this, 14);
        ScrollView scroll = StudioUi.scroll(this, content);
        setContentView(scroll);
        for (int i = 1; i < content.getChildCount(); i++) StudioUi.animateIn(this, content.getChildAt(i), Math.min(140, i * 35));
    }

    private void addTool(LinearLayout content, String symbol, String title, String detail, Runnable action, int delay) {
        LinearLayout card = StudioUi.card(this);
        LinearLayout row = StudioUi.row(this);
        TextView icon = StudioUi.text(this, symbol, 27, StudioUi.GOLD, true);
        icon.setGravity(android.view.Gravity.CENTER);
        icon.setBackground(roundRect(StudioUi.CARD_ALT));
        row.addView(icon, new LinearLayout.LayoutParams(StudioUi.dp(this, 56), StudioUi.dp(this, 56)));
        LinearLayout copy = new LinearLayout(this);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setPadding(StudioUi.dp(this, 12), 0, 0, 0);
        StudioUi.add(copy, StudioUi.text(this, title, 16, StudioUi.TEXT, true), this, 4);
        StudioUi.add(copy, StudioUi.paragraph(this, detail), this, 0);
        row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(row);
        card.setOnClickListener(v -> action.run());
        card.setFocusable(true);
        card.setClickable(true);
        card.setContentDescription(title + ". " + detail);
        StudioUi.add(content, card, this, 12);
        StudioUi.animateIn(this, card, delay);
    }

    private android.graphics.drawable.Drawable roundRect(int color) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color); d.setCornerRadius(StudioUi.dp(this, 15)); return d;
    }
}
