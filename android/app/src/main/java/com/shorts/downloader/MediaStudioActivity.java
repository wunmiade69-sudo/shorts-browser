package com.shorts.downloader;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Offline-first, polished entry point for the local editing and archive tools. */
public final class MediaStudioActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(StudioUi.BG);
        getWindow().setNavigationBarColor(StudioUi.BG);

        LinearLayout content = StudioUi.root(this);
        StudioUi.add(content, StudioUi.backLink(this, "Shorts Browser", this::finish), this, 14);
        StudioUi.add(content, StudioUi.hero(this, "OFFLINE WORKSPACE", "Media Studio",
                "Make quick edits, prepare clips and manage downloaded files in one place. Your files stay on this device unless you choose to share them."), this, 12);

        LinearLayout badges = StudioUi.row(this);
        TextView privateTag = StudioUi.pill(this, "●  ON-DEVICE", StudioUi.GREEN, Color.rgb(26, 53, 48));
        TextView lightweightTag = StudioUi.pill(this, "LOW-MEMORY FRIENDLY", StudioUi.GOLD, Color.rgb(54, 49, 36));
        LinearLayout.LayoutParams privateParams = new LinearLayout.LayoutParams(-2, -2);
        privateParams.rightMargin = StudioUi.dp(this, 8);
        badges.addView(privateTag, privateParams);
        badges.addView(lightweightTag, new LinearLayout.LayoutParams(-2, -2));
        StudioUi.add(content, badges, this, 20);

        StudioUi.add(content, StudioUi.section(this, "Choose a tool", "Three focused tools. Choose one to get started."), this, 12);
        addTool(content, "▧", StudioUi.GREEN, Color.rgb(25, 55, 50), "Photo Studio",
                "Apply colour looks, frame your shot with standard crop ratios, fine-tune light and colour, add a caption and save a new copy.",
                "IMAGE EDITOR", () -> startActivity(new Intent(this, PhotoStudioActivity.class)));
        addTool(content, "▶", StudioUi.GOLD, Color.rgb(55, 49, 36), "Video Studio",
                "Scrub the timeline, mark IN/OUT points from playback, preview the selected range, adjust preview speed and export an MP4.",
                "CLIP TRIMMER", () -> startActivity(new Intent(this, VideoStudioActivity.class)));
        addTool(content, "▤", Color.rgb(183, 196, 245), Color.rgb(38, 47, 72), "ZIP & APK tools",
                "Inspect ZIP contents, extract to a folder you pick and start APK installation yourself.",
                "FILE MANAGER", () -> startActivity(new Intent(this, ArchiveManagerActivity.class)));

        LinearLayout note = StudioUi.card(this);
        LinearLayout noteRow = StudioUi.row(this);
        TextView shield = StudioUi.iconTile(this, "✓", StudioUi.GREEN, Color.rgb(25, 55, 50));
        noteRow.addView(shield, new LinearLayout.LayoutParams(StudioUi.dp(this, 44), StudioUi.dp(this, 44)));
        LinearLayout noteCopy = new LinearLayout(this);
        noteCopy.setOrientation(LinearLayout.VERTICAL);
        noteCopy.setPadding(StudioUi.dp(this, 12), 0, 0, 0);
        StudioUi.add(noteCopy, StudioUi.text(this, "Made for everyday Android phones", 14, StudioUi.TEXT, true), this, 4);
        StudioUi.add(noteCopy, StudioUi.paragraph(this,
                "Previews are scaled to reduce memory use. Large clips can take longer to export and need enough free storage."), this, 0);
        noteRow.addView(noteCopy, new LinearLayout.LayoutParams(0, -2, 1f));
        note.addView(noteRow);
        StudioUi.add(content, note, this, 14);

        ScrollView scroll = StudioUi.scroll(this, content);
        setContentView(scroll);
        for (int i = 1; i < content.getChildCount(); i++) StudioUi.animateIn(this, content.getChildAt(i), Math.min(150, i * 25));
    }

    private void addTool(LinearLayout content, String symbol, int iconColor, int iconBg,
                         String title, String detail, String type, Runnable action) {
        LinearLayout card = StudioUi.card(this);
        LinearLayout row = StudioUi.row(this);
        TextView icon = StudioUi.iconTile(this, symbol, iconColor, iconBg);
        row.addView(icon, new LinearLayout.LayoutParams(StudioUi.dp(this, 54), StudioUi.dp(this, 54)));

        LinearLayout copy = new LinearLayout(this);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setPadding(StudioUi.dp(this, 13), 0, 0, 0);
        StudioUi.add(copy, StudioUi.text(this, title, 17, StudioUi.TEXT, true), this, 4);
        StudioUi.add(copy, StudioUi.paragraph(this, detail), this, 0);
        row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(row);

        LinearLayout footer = StudioUi.row(this);
        TextView typeLabel = StudioUi.text(this, type, 10, iconColor, true);
        typeLabel.setLetterSpacing(.1f);
        footer.addView(typeLabel, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView open = StudioUi.text(this, "OPEN TOOL   ›", 11, StudioUi.GOLD, true);
        open.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        open.setLetterSpacing(.035f);
        footer.addView(open);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
        fp.topMargin = StudioUi.dp(this, 13);
        card.addView(footer, fp);

        card.setOnClickListener(v -> action.run());
        card.setFocusable(true);
        card.setClickable(true);
        card.setContentDescription(title + ". " + detail + " Open tool.");
        StudioUi.add(content, card, this, 11);
    }
}
