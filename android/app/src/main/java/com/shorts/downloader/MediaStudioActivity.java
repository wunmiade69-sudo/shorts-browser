package com.shorts.downloader;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Compact creative-tool launcher. Detailed instructions live in MediaToolsGuideActivity. */
public final class MediaStudioActivity extends EdgeToEdgeActivity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(StudioUi.BG);
        getWindow().setNavigationBarColor(StudioUi.BG);

        LinearLayout content = StudioUi.root(this);
        LinearLayout header = StudioUi.row(this);
        TextView back = StudioUi.text(this, "‹", 30, StudioUi.GOLD, false);
        back.setGravity(Gravity.CENTER);
        back.setMinHeight(StudioUi.dp(this, 48));
        back.setFocusable(true);
        back.setBackground(StudioUi.shape(StudioUi.CARD_ALT, StudioUi.STROKE, 14, this));
        back.setContentDescription("Back to Shorts Browser");
        back.setOnClickListener(v -> finish());
        header.addView(back, new LinearLayout.LayoutParams(StudioUi.dp(this, 48), StudioUi.dp(this, 48)));

        LinearLayout heading = new LinearLayout(this);
        heading.setOrientation(LinearLayout.VERTICAL);
        heading.setPadding(StudioUi.dp(this, 12), 0, 0, 0);
        StudioUi.add(heading, StudioUi.text(this, "Media Studio", 23, StudioUi.TEXT, true), this, 1);
        StudioUi.add(heading, StudioUi.text(this, "Create something of your own", 12, StudioUi.MUTED, false), this, 0);
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView help = StudioUi.text(this, "?", 18, StudioUi.GOLD, true);
        help.setGravity(Gravity.CENTER);
        help.setBackground(StudioUi.shape(StudioUi.CARD_ALT, StudioUi.STROKE, 14, this));
        help.setContentDescription("Open media tools guide");
        help.setFocusable(true);
        help.setOnClickListener(v -> openGuide());
        header.addView(help, new LinearLayout.LayoutParams(StudioUi.dp(this, 48), StudioUi.dp(this, 48)));
        StudioUi.add(content, header, this, 16);

        TextView privacy = StudioUi.pill(this, "ON-DEVICE EDITING", StudioUi.GREEN,
                android.graphics.Color.rgb(26, 53, 48));
        privacy.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams privacyParams = new LinearLayout.LayoutParams(-2, -2);
        privacyParams.bottomMargin = StudioUi.dp(this, 16);
        content.addView(privacy, privacyParams);

        StudioUi.add(content, StudioUi.section(this, "Choose a tool",
                "Pick what you want to make. You can learn as you go."), this, 14);
        addTool(content, R.drawable.ic_media_photo, "Edit photo",
                "Crop a picture, try a look or add a caption.", "Photo Studio",
                () -> startActivity(new Intent(this, PhotoStudioActivity.class)));
        addTool(content, R.drawable.ic_media_video, "Edit video",
                "Trim a clip, join moments and save a new video.", "Video Studio",
                () -> startActivity(new Intent(this, VideoStudioActivity.class)));
        addTool(content, R.drawable.ic_tool_frame, "Create animation",
                "Start with a drawing or make text and shapes move.", "Animation Studio",
                () -> startActivity(new Intent(this, AnimationStudioActivity.class)));
        StudioUi.add(content, StudioUi.section(this, "File utilities",
                "Working with a file instead of an edit?"), this, 12);
        addTool(content, R.drawable.ic_media_archive, "ZIP & APK tools",
                "Inspect archives and install APKs", "Local files",
                () -> startActivity(new Intent(this, ArchiveManagerActivity.class)));

        LinearLayout footer = StudioUi.row(this);
        ImageView shield = StudioUi.iconImage(this, R.drawable.ic_tool_project, "Local files icon");
        footer.addView(shield, new LinearLayout.LayoutParams(StudioUi.dp(this, 25), StudioUi.dp(this, 25)));
        TextView copy = StudioUi.paragraph(this,
                "Your originals stay unchanged. Help explains editing steps and export limits.");
        LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(0, -2, 1f);
        copyParams.leftMargin = StudioUi.dp(this, 10);
        footer.addView(copy, copyParams);
        StudioUi.add(content, footer, this, 12);

        ScrollView scroll = StudioUi.scroll(this, content);
        setContentView(scroll);
        for (int i = 1; i < content.getChildCount(); i++)
            StudioUi.animateIn(this, content.getChildAt(i), Math.min(120, i * 20));
    }

    private void addTool(LinearLayout content, int icon, String title, String subtitle,
                         String category, Runnable action) {
        LinearLayout card = StudioUi.card(this);
        card.setPadding(StudioUi.dp(this, 14), StudioUi.dp(this, 14),
                StudioUi.dp(this, 14), StudioUi.dp(this, 13));
        LinearLayout row = StudioUi.row(this);
        LinearLayout tile = new LinearLayout(this);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(StudioUi.shape(StudioUi.CARD_ALT, StudioUi.STROKE, 16, this));
        ImageView image = StudioUi.iconImage(this, icon, title);
        tile.addView(image, new LinearLayout.LayoutParams(StudioUi.dp(this, 30), StudioUi.dp(this, 30)));
        row.addView(tile, new LinearLayout.LayoutParams(StudioUi.dp(this, 54), StudioUi.dp(this, 54)));

        LinearLayout copy = new LinearLayout(this);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setPadding(StudioUi.dp(this, 13), 0, 0, 0);
        StudioUi.add(copy, StudioUi.text(this, title, 17, StudioUi.TEXT, true), this, 3);
        StudioUi.add(copy, StudioUi.text(this, subtitle, 12, StudioUi.MUTED, false), this, 0);
        row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView arrow = StudioUi.text(this, "›", 26, StudioUi.GOLD, true);
        arrow.setGravity(Gravity.CENTER);
        row.addView(arrow, new LinearLayout.LayoutParams(StudioUi.dp(this, 26), -2));
        card.addView(row);

        LinearLayout footer = StudioUi.row(this);
        TextView label = StudioUi.text(this, category, 10, StudioUi.GREEN, true);
        label.setLetterSpacing(.12f);
        footer.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView open = StudioUi.text(this, "Open", 12, StudioUi.GOLD, true);
        open.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        footer.addView(open);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
        fp.topMargin = StudioUi.dp(this, 12);
        card.addView(footer, fp);
        card.setOnClickListener(v -> action.run());
        card.setFocusable(true);
        card.setClickable(true);
        card.setContentDescription(title + ". " + subtitle + ". Open tool.");
        StudioUi.add(content, card, this, 14);
    }

    private void openGuide() {
        startActivity(new Intent(this, MediaToolsGuideActivity.class));
    }
}
